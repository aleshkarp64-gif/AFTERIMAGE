package data;

import game.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.sql.*;
import java.util.*;

/** У каждой арены своё сохранение и свои рекорды в общей базе. */
public class Database implements AutoCloseable {
    private final Connection connection;

    /** Первый запуск. SQLite копирует согласованное состояние старой базы, открытой для чтения. */
    public static Database openProfile(Path folder) throws SQLException, IOException {
        Path file = folder.resolve("survival-2.3.2/game.db");
        // Берём самую новую из прежних баз. Сама прежняя база не меняется.
        Path previous = null;
        for (String old : List.of("survival-2.3.1", "survival-2.3", "survival-2.2", "survival-2.1.1", "survival-2.1",
                "survival")) {
            Path candidate = folder.resolve(old + "/game.db");
            if (Files.isRegularFile(candidate)) {
                previous = candidate;
                break;
            }
        }
        Files.createDirectories(file.getParent());
        if (!Files.exists(file) && previous != null) {
            String url = "jdbc:sqlite:" + previous.toUri().toASCIIString() + "?mode=ro";
            try (Connection source = DriverManager.getConnection(url);
                    PreparedStatement copy = source.prepareStatement("VACUUM INTO ?")) {
                copy.setString(1, file.toAbsolutePath().toString());
                copy.execute();
            }
        }
        return new Database(file.toString());
    }

    public Database(String file) throws SQLException, IOException {
        connection = DriverManager.getConnection("jdbc:sqlite:" + file);
        try (InputStream stream = Database.class.getResourceAsStream("/schema.sql");
                Statement stmt = connection.createStatement()) {
            String schema = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            connection.setAutoCommit(false);
            boolean legacy;
            try (var columns = stmt
                    .executeQuery("SELECT 1 FROM pragma_table_info('progress') WHERE name='slot'")) {
                legacy = columns.next();
            }
            if (legacy) {
                // В копии старой базы был единственный slot=1 с ограничением CHECK.
                stmt.execute("ALTER TABLE progress RENAME TO progress_legacy");
                stmt.execute("ALTER TABLE runs ADD COLUMN arena TEXT NOT NULL DEFAULT 'CLASSIC'");
            }
            for (String sql : schema.split(";")) if (!sql.isBlank()) stmt.execute(sql);
            if (legacy) stmt.execute("INSERT INTO progress SELECT 'CLASSIC',state,1 FROM progress_legacy");
            connection.commit();
            connection.setAutoCommit(true);
        } catch (IOException | SQLException ex) {
            connection.close();
            throw ex;
        }
    }

    public int setting(String key, int fallback) throws SQLException {
        try (var stmt = connection.prepareStatement("SELECT value FROM settings WHERE name=?")) {
            stmt.setString(1, key);
            try (var row = stmt.executeQuery()) {
                return row.next() ? row.getInt(1) : fallback;
            }
        }
    }

    public void saveSetting(String key, int value) throws SQLException {
        String sql = "INSERT INTO settings(name,value) VALUES(?,?) ON CONFLICT(name) DO UPDATE SET value=excluded.value";
        try (var stmt = connection.prepareStatement(sql)) {
            stmt.setString(1, key);
            stmt.setInt(2, value);
            stmt.executeUpdate();
        }
    }

    public Level.Theme lastArena() throws SQLException {
        try (Statement stmt = connection.createStatement();
                var row = stmt.executeQuery("SELECT arena FROM progress ORDER BY played DESC LIMIT 1")) {
            return row.next() ? Level.Theme.valueOf(row.getString(1)) : Level.Theme.CLASSIC;
        }
    }

    public record Run(int score, int ticks, int wave) {
    }

    public record Stats(int bestScore, int longest, int count, List<Run> top) {
        public Stats() { this(0, 0, 0, List.of()); }
    }

    public void save(Game game) throws SQLException, IOException { store(game.level, Snapshot.write(game)); }

    private void store(Level level, byte[] state) throws SQLException {
        String sql = "INSERT INTO progress(arena,state,played) VALUES(?,?,(SELECT COALESCE(MAX(played),0)+1 FROM progress)) "
                + "ON CONFLICT(arena) DO UPDATE SET state=excluded.state,played=excluded.played";
        try (PreparedStatement stmt = connection.prepareStatement(sql)) {
            stmt.setString(1, level.theme.name());
            stmt.setBytes(2, state);
            stmt.executeUpdate();
        }
    }

    public Game load(Level level) throws SQLException, IOException {
        try (var stmt = connection
                .prepareStatement("SELECT state FROM progress WHERE arena=? AND state IS NOT NULL")) {
            stmt.setString(1, level.theme.name());
            try (ResultSet row = stmt.executeQuery()) {
                return row.next() ? Snapshot.read(level, row.getBytes(1)) : null;
            }
        }
    }

    /** Результат и завершение текущей попытки сохраняются вместе. */
    public void finish(Game g) throws SQLException {
        connection.setAutoCommit(false);
        String sql = "INSERT INTO runs(score,ticks,wave,gems,catches,arena) VALUES(?,?,?,?,?,?)";
        try (PreparedStatement stmt = connection.prepareStatement(sql)) {
            stmt.setInt(1, g.score());
            stmt.setInt(2, g.ticks);
            stmt.setInt(3, g.wave());
            stmt.setInt(4, g.gems);
            stmt.setInt(5, g.catches);
            stmt.setString(6, g.level.theme.name());
            stmt.executeUpdate();
            store(g.level, null);
            connection.commit();
        } catch (SQLException ex) {
            connection.rollback();
            throw ex;
        } finally {
            connection.setAutoCommit(true);
        }
    }

    public Stats stats(Level level) throws SQLException {
        var top = new ArrayList<Run>();
        try (var stmt = connection.prepareStatement(
                "SELECT score,ticks,wave FROM runs WHERE arena=? ORDER BY score DESC,ticks DESC LIMIT 5")) {
            stmt.setString(1, level.theme.name());
            try (var rows = stmt.executeQuery()) {
                while (rows.next()) top.add(new Run(rows.getInt(1), rows.getInt(2), rows.getInt(3)));
            }
        }
        try (var stmt = connection
                .prepareStatement("SELECT MAX(score),MAX(ticks),COUNT(*) FROM runs WHERE arena=?")) {
            stmt.setString(1, level.theme.name());
            try (var row = stmt.executeQuery()) {
                row.next();
                return new Stats(row.getInt(1), row.getInt(2), row.getInt(3), top);
            }
        }
    }

    public void close() throws SQLException { connection.close(); }
}
