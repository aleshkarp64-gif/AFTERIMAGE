package game;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Клетка с координатами x, y имеет номер y * WIDTH + x. */
public class Level {
    public static final int WIDTH = 15, HEIGHT = 15;

    public enum Theme {
        CLASSIC("КОНТУР", "CONTOUR", "РОМБ", "DIAMOND", "РОМБЫ", "DIAMONDS"),
        REEF("РИФ", "REEF", "ПУЗЫРЁК", "BUBBLE", "ПУЗЫРЬКИ", "BUBBLES"),
        FORGE("КУЗНЯ", "FORGE", "ИСКРА", "SPARK", "ИСКРЫ", "SPARKS"),
        ORBIT("ОРБИТА", "ORBIT", "ЗВЕЗДА", "STAR", "ЗВЁЗДЫ", "STARS");

        public final String title, english, item, itemEn, items, itemsEn;

        Theme(String title, String english, String item, String itemEn, String items, String itemsEn) {
            this.title = title;
            this.english = english;
            this.item = item;
            this.itemEn = itemEn;
            this.items = items;
            this.itemsEn = itemsEn;
        }
    }

    public final Theme theme;
    public final List<Integer> floor = new ArrayList<>();
    public final List<Integer> gold = new ArrayList<>();
    public final String map;
    public final int start;

    private Level(Theme theme, String map) throws IOException {
        this.theme = theme;
        this.map = map;
        start = map.indexOf('S');
        for (int i = 0; i < map.length(); i++) {
            if (wall(i)) continue;
            if (i % WIDTH == 0 || i % WIDTH == WIDTH - 1 || i / WIDTH == 0 || i / WIDTH == HEIGHT - 1)
                throw new IOException("Arena border must be closed");
            floor.add(i);
            if (map.charAt(i) == '*') gold.add(i);
        }
        if (start < 0 || start != map.lastIndexOf('S') || gold.size() != 4)
            throw new IOException("Bad start or gems in " + theme);
        // Проверяем, что до каждого возможного места появления ромба есть путь.
        var visited = new HashSet<Integer>();
        var queue = new ArrayDeque<Integer>();
        queue.add(start);
        visited.add(start);
        int[] steps = { 1, -1, WIDTH, -WIDTH };
        while (!queue.isEmpty()) {
            int here = queue.remove();
            for (int d : steps) if (!wall(here + d) && visited.add(here + d)) queue.add(here + d);
        }
        if (visited.size() != floor.size()) throw new IOException("Unreachable floor in " + theme);
    }

    public boolean wall(int cell) { return cell < 0 || cell >= map.length() || map.charAt(cell) == '#'; }

    public static int distance(int a, int b) {
        return Math.abs(a % WIDTH - b % WIDTH) + Math.abs(a / WIDTH - b / WIDTH);
    }

    public static Level load() throws IOException { return loadAll().getFirst(); }

    public static List<Level> loadAll() throws IOException {
        var levels = new ArrayList<Level>();
        try (var input = Level.class.getResourceAsStream("/levels.txt")) {
            if (input == null) throw new IOException("Missing levels.txt");
            var reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8));
            for (Theme theme : Theme.values()) {
                if (!("[" + theme + "]").equals(reader.readLine()))
                    throw new IOException("Expected " + theme);
                StringBuilder map = new StringBuilder();
                for (int y = 0; y < HEIGHT; y++) {
                    String row = reader.readLine();
                    if (row == null || row.length() != WIDTH || !row.matches("[#.*S]+"))
                        throw new IOException("Bad row " + y + " in " + theme);
                    map.append(row);
                }
                levels.add(new Level(theme, map.toString()));
            }
            if (reader.readLine() != null) throw new IOException("Unexpected arena");
        }
        return List.copyOf(levels);
    }
}
