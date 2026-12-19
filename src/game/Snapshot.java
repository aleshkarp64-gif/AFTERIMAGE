package game;

import java.io.*;
import java.util.*;
import static game.Game.*;

/** Снимок для SQLite. Порядок чтения полей повторяет порядок записи. */
public class Snapshot {
    private static final int VERSION = 10;

    public static byte[] write(Game g) throws IOException {
        var bytes = new ByteArrayOutputStream();
        try (var out = new DataOutputStream(bytes)) {
            out.writeInt(VERSION);
            out.writeInt(g.level.map.hashCode());
            for (int n : new int[] { g.seed, g.ticks, g.lives, g.position, g.direction, g.turn,
                    g.bonus, g.gems, g.catches, g.combo, g.comboLeft, g.shield, g.hitPixel,
                    g.reward, g.rewardCell, g.rewardTime, g.hurt, g.heal })
                out.writeInt(n);
            out.writeBoolean(g.charged);
            out.writeBoolean(g.bannerTop);
            out.writeInt(g.nextTurn);
            out.writeBoolean(g.triedTurn);
            // С формата 8: буст на поле и его действие на игрока.
            for (int n : new int[] { g.boostCell, g.boostKind, g.boostLeft }) out.writeInt(n);
            out.writeBoolean(g.armor);
            for (int n : new int[] { g.speedBoost, g.boostFlash, g.guardHit }) out.writeInt(n);
            out.writeInt(g.echoFlash);
            writePath(out, g);
            writeHunters(out, g);
            writeHazards(out, g);
        }
        return bytes.toByteArray();
    }

    private static void writePath(DataOutputStream out, Game g) throws IOException {
        for (Collection<Integer> group : List.of(g.gold, g.history)) {
            out.writeInt(group.size());
            for (int n : group) out.writeInt(n);
        }
        out.writeInt(g.trail.size());
        for (var entry : g.trail.entrySet()) {
            out.writeInt(entry.getKey());
            out.writeInt(entry.getValue());
        }
    }

    private static void writeHunters(DataOutputStream out, Game g) throws IOException {
        out.writeInt(g.hazards.hunters.size());
        for (var h : g.hazards.hunters) {
            out.writeInt(h.from);
            out.writeInt(h.to);
            out.writeInt(h.elapsed);
            out.writeInt(h.wait);
            out.writeBoolean(h.flanker);
            out.writeBoolean(h.sprinter);
            out.writeInt(h.aim);
            out.writeInt(h.dashStep);
            out.writeInt(h.stepsLeft);
            out.writeInt(h.cooldown);
            out.writeInt(h.grace);
        }
    }

    private static void writeHazards(DataOutputStream out, Game g) throws IOException {
        out.writeInt(g.hazards.tiles.size());
        for (var t : g.hazards.tiles) {
            out.writeInt(t.cell);
            out.writeInt(t.age);
        }
        out.writeInt(g.hazards.lastWall);
        var spikes = g.hazards.spikes;
        out.writeBoolean(spikes != null);
        if (spikes != null) {
            out.writeInt(spikes.first);
            out.writeInt(spikes.normal);
            out.writeInt(spikes.size);
            out.writeInt(spikes.age);
        }
        var laser = g.hazards.laser;
        out.writeBoolean(laser != null);
        if (laser != null) {
            out.writeInt(laser.origin);
            out.writeBoolean(laser.diagonal);
            out.writeInt(laser.warning);
            out.writeInt(laser.age);
        }
    }

    private static void check(boolean valid) throws IOException {
        if (!valid) throw new IOException("Invalid survival snapshot");
    }

    public static Game read(Level level, byte[] bytes) throws IOException {
        try (var in = new DataInputStream(new ByteArrayInputStream(bytes))) {
            int version = in.readInt();
            check(version >= 4 && version <= VERSION && in.readInt() == level.map.hashCode());
            Game g = new Game(level, in.readInt());
            g.ticks = in.readInt();
            g.lives = in.readInt();
            g.position = in.readInt();
            g.direction = in.readInt();
            if (version >= 6) g.turn = in.readInt();
            else {
                // В форматах 4 и 5 здесь были координаты эха и метки.
                // Теперь эхо вычисляется по истории последних 180 тактов.
                in.readInt();
                in.readInt();
            }
            g.bonus = in.readInt();
            g.gems = in.readInt();
            g.catches = in.readInt();
            g.combo = in.readInt();
            g.comboLeft = in.readInt();
            g.shield = in.readInt();
            int oldDuration = version == 4 ? in.readInt() : 0;
            g.hitPixel = version == 4 ? g.position : in.readInt();
            g.reward = in.readInt();
            g.rewardCell = in.readInt();
            g.rewardTime = in.readInt();
            g.hurt = in.readInt();
            g.heal = in.readInt();
            g.charged = in.readBoolean();
            g.bannerTop = version == 4 ? g.position / STRIDE >= Level.HEIGHT * TILE / 2 : in.readBoolean();
            if (version >= 7) {
                g.nextTurn = in.readInt();
                g.triedTurn = in.readBoolean();
            }
            if (version >= 8) {
                g.boostCell = in.readInt();
                g.boostKind = in.readInt();
                g.boostLeft = in.readInt();
                g.armor = in.readBoolean();
                g.speedBoost = in.readInt();
                g.boostFlash = in.readInt();
                g.guardHit = in.readInt();
                check(g.boostCell == -1 ? g.boostLeft == 0
                        : !level.wall(g.boostCell) && g.boostLeft > 0 && g.boostLeft <= BOOST_LIFE);
                check(g.boostKind == SHIELD || g.boostKind == SPEED);
                check(g.speedBoost >= 0 && g.speedBoost <= SPEED_TIME && g.boostFlash >= 0
                        && g.boostFlash <= FLASH);
                check(g.guardHit >= 0 && g.guardHit <= 36);
            }
            if (version >= 9) {
                g.echoFlash = in.readInt();
                check(g.echoFlash >= 0 && g.echoFlash <= REWARD_FLASH);
            }
            check(g.ticks >= 0 && g.lives > 0 && g.lives <= MAX_LIVES && !level.wall(cell(g.position)));
            var directions = List.of(-Level.WIDTH, -1, 0, 1, Level.WIDTH);
            check(directions.contains(g.direction) && directions.contains(g.turn)
                    && directions.contains(g.nextTurn));
            check(g.turn != 0 || (g.nextTurn == 0 && !g.triedTurn));
            readPath(in, g, version, oldDuration);
            readHunters(in, g, version);
            readHazards(in, g, version);
            check(in.available() == 0);
            return g;
        }
    }

    // Порядок разделов совпадает с записью. До версии 6 в истории была отдельная метка.
    private static void readPath(DataInputStream in, Game g, int version, int oldDuration)
            throws IOException {
        Level level = g.level;
        for (Collection<Integer> group : List.of(g.gold, g.history)) {
            int count = in.readInt();
            check(count >= 0 && count <= DELAY);
            group.clear();
            for (int i = 0; i < count; i++) {
                int n = in.readInt();
                check(!level.wall(group == g.history ? cell(n) : n));
                group.add(n);
            }
        }
        check(g.gold.size() == 4);
        if (version == 5) {
            // Пропускаем длинный маршрут от старой метки.
            int count = in.readInt();
            check(count >= 0 && count <= level.floor.size());
            in.skipNBytes((long) count * Integer.BYTES);
        }
        int trailSize = in.readInt();
        check(trailSize >= 0 && trailSize <= level.floor.size());
        for (int j = 0; j < trailSize; j++) {
            int n = in.readInt(), end = version == 4 ? g.ticks + oldDuration : in.readInt();
            check(!level.wall(n) && end > g.ticks && end - g.ticks <= TRAP);
            g.trail.put(n, end);
        }
    }

    private static void readHunters(DataInputStream in, Game g, int version) throws IOException {
        Level level = g.level;
        g.hazards.hunters.clear();
        int hunters = in.readInt();
        check(hunters == g.hazards.count(g.wave()));
        for (int i = 0; i < hunters; i++) {
            int from = in.readInt(), to = in.readInt(), elapsed = in.readInt(), wait = in.readInt();
            check(!level.wall(from) && !level.wall(to) && Level.distance(from, to) <= 1);
            check(elapsed >= 0 && elapsed < g.hazards.period(g.wave()) && wait >= 0 && wait <= 180);
            var h = new Hazards.Hunter(from, in.readBoolean(), wait);
            h.to = to;
            h.elapsed = elapsed;
            h.sprinter = version == 4 ? i == 2 : in.readBoolean();
            if (version >= 5) {
                h.aim = in.readInt();
                h.dashStep = in.readInt();
                h.stepsLeft = in.readInt();
                h.cooldown = in.readInt();
                check(h.aim >= 0 && h.aim <= Hazards.WINDUP && h.stepsLeft >= 0
                        && h.stepsLeft <= Math.max(Level.WIDTH, Level.HEIGHT) - 3);
                check(h.cooldown >= 0 && h.cooldown <= 180);
                if (h.stepsLeft > 0) {
                    check(h.sprinter && (Math.abs(h.dashStep) == 1 || Math.abs(h.dashStep) == Level.WIDTH));
                    check(h.elapsed < Hazards.DASH_SPEED);
                    check(h.elapsed == 0 || (h.aim == 0 && to == from + h.dashStep));
                    for (int k = 1; k <= h.stepsLeft; k++) check(!level.wall(from + k * h.dashStep));
                    // Старые сохранения могли запомнить лишь часть прямого коридора.
                    if (version < 7)
                        while (!level.wall(from + (h.stepsLeft + 1) * h.dashStep)) h.stepsLeft++;
                    check(level.wall(from + (h.stepsLeft + 1) * h.dashStep));
                } else check(h.aim == 0 && h.dashStep == 0);
            }
            if (version >= 10) {
                h.grace = in.readInt();
                check(h.grace >= 0 && h.grace <= Hazards.ARRIVAL);
                if (h.grace > 0) check(wait == 0 && from == to && elapsed == 0 && h.stepsLeft == 0);
            }
            g.hazards.hunters.add(h);
        }
    }

    private static void readHazards(DataInputStream in, Game g, int version) throws IOException {
        Level level = g.level;
        int tiles = in.readInt();
        check(tiles >= 0 && tiles <= 4);
        for (int i = 0; i < tiles; i++) {
            var t = new Hazards.HotTile(in.readInt());
            t.age = in.readInt();
            check(!level.wall(t.cell) && t.age >= 0 && t.age <= Hazards.WARNING + Hazards.HOT_LIFE);
            g.hazards.tiles.add(t);
        }
        if (version >= 5) {
            g.hazards.lastWall = in.readInt();
            check(g.hazards.lastWall == -1 || !level.wall(g.hazards.lastWall));
            if (in.readBoolean()) {
                var s = new Hazards.Spikes(in.readInt(), in.readInt(), in.readInt());
                s.age = in.readInt();
                check(s.attached(level) && s.age >= 0 && s.age < Hazards.Spikes.END);
                g.hazards.spikes = s;
            }
            if (in.readBoolean()) {
                int origin = in.readInt();
                check(!level.wall(origin));
                var laser = new Hazards.Laser(level, origin, in.readBoolean(), in.readInt());
                laser.age = in.readInt();
                check(laser.warning >= 96 && laser.warning <= WAVE && laser.age >= 0 && !laser.ended());
                g.hazards.laser = laser;
            }
        }
    }
}
