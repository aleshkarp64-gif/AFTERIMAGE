package data;

import game.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.sql.*;
import java.util.*;

/** В базе хранится один текущий забег и результаты завершённых попыток. */
public class Database implements AutoCloseable {
    private final Connection connection;

    /** Первый запуск 2.1. SQLite копирует согласованное состояние старой базы, открытой для чтения. */
    public static Database openProfile(Path folder) throws SQLException,IOException {
        Path file=folder.resolve("survival-2.1/game.db");
        Path previous=folder.resolve("survival/game.db");
        Files.createDirectories(file.getParent());
        if (!Files.exists(file) && Files.isRegularFile(previous)) {
            String url="jdbc:sqlite:"+previous.toUri().toASCIIString()+"?mode=ro";
            try (Connection source=DriverManager.getConnection(url);
                 PreparedStatement copy=source.prepareStatement("VACUUM INTO ?")) {
                copy.setString(1,file.toAbsolutePath().toString());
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
            for (String sql : schema.split(";")) if (!sql.isBlank()) stmt.execute(sql);
        }
    }

    public record Run(int score,int ticks,int wave) {}
    public record Stats(int bestScore,int longest,int count,List<Run> top) {
        public Stats() { this(0,0,0,List.of()); }
    }

    public void save(Game game) throws SQLException,IOException {
        String sql="INSERT INTO progress VALUES(1,?) ON CONFLICT(slot) DO UPDATE SET state=excluded.state";
        try (PreparedStatement stmt=connection.prepareStatement(sql)) {
            stmt.setBytes(1,game==null ? null : Snapshot.write(game));
            stmt.executeUpdate();
        }
    }

    public Game load(Level level) throws SQLException,IOException {
        try (Statement stmt=connection.createStatement();
             ResultSet row=stmt.executeQuery("SELECT state FROM progress WHERE slot=1 AND state IS NOT NULL")) {
            return row.next() ? Snapshot.read(level,row.getBytes(1)) : null;
        }
    }

    /** Результат и завершение текущей попытки сохраняются вместе. */
    public void finish(Game g) throws SQLException,IOException {
        connection.setAutoCommit(false);
        String sql="INSERT INTO runs(score,ticks,wave,gems,catches) VALUES(?,?,?,?,?)";
        try (PreparedStatement stmt=connection.prepareStatement(sql)) {
            stmt.setInt(1,g.score());
            stmt.setInt(2,g.ticks);
            stmt.setInt(3,g.wave());
            stmt.setInt(4,g.gems);
            stmt.setInt(5,g.catches);
            stmt.executeUpdate();
            save(null);
            connection.commit();
        } catch (SQLException | IOException ex) {
            connection.rollback();
            throw ex;
        } finally {
            connection.setAutoCommit(true);
        }
    }

    public Stats stats() throws SQLException {
        var top=new ArrayList<Run>();
        try (Statement stmt=connection.createStatement();
             ResultSet rows=stmt.executeQuery("SELECT score,ticks,wave FROM runs ORDER BY score DESC,ticks DESC LIMIT 5")) {
            while (rows.next()) top.add(new Run(rows.getInt(1),rows.getInt(2),rows.getInt(3)));
        }
        try (Statement stmt=connection.createStatement();
             ResultSet row=stmt.executeQuery("SELECT MAX(score),MAX(ticks),COUNT(*) FROM runs")) {
            row.next();
            return new Stats(row.getInt(1),row.getInt(2),row.getInt(3),top);
        }
    }

    public void close() throws SQLException { connection.close(); }
}
