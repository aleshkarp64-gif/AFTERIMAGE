package ui;

import data.Database;
import game.*;
import java.util.*;
import javafx.geometry.Rectangle2D;
import javafx.scene.Scene;
import javafx.scene.SnapshotParameters;
import javafx.scene.image.WritableImage;
import javafx.scene.input.KeyCode;
import static ui.Preview.*;
import static ui.Sound.Tone.*;
import static game.Game.*;

/** Проверка русской и английской вёрстки в том же размере, в котором рисуется игра. */
final class ThemeChecks {
    static void check(boolean ok, String label) {
        if (!ok) throw new AssertionError(label);
    }

    static class Audit extends Screen {
        int lines;

        @Override protected void text(int x, int y, String label, int color, int scale) {
            lines++;
            check(x >= 0 && x + (6 * label.length() - 1) * scale <= SIZE && y >= 0 && y + 7 * scale <= SIZE,
                    "text outside screen: " + label + " at " + x + "," + y);
            for (char c : label.toCharArray())
                check(c == ' ' || LETTERS.indexOf(c) >= 0, "missing character " + c + " in " + label);
            if (english && !label.equals("РУССКИЙ") && !label.equals("LANGUAGE / ЯЗЫК"))
                check(label.chars().noneMatch(c -> c >= 'А' || c == 'Ё'), "untranslated: " + label);
            super.text(x, y, label, color, scale);
        }
    }

    static void render(Audit screen, Main app, String name) throws Exception {
        if (name == null) return;
        var gc = app.canvas.getGraphicsContext2D();
        gc.setImageSmoothing(false);
        gc.drawImage(screen.image(), 0, 0, 576, 576);
        save(app, name);
    }

    // Снимок всей области окна, включая поля за пределами квадратного холста.
    static WritableImage window(Main app, int w, int h) {
        app.view.resize(w, h);
        app.fitWindow(w, h);
        app.draw();
        app.view.layout();
        var params = new SnapshotParameters();
        params.setFill(app.view.getScene().getFill());
        params.setViewport(new Rectangle2D(0, 0, w, h));
        return app.view.snapshot(params, null);
    }

    static void menuWindows() throws Exception {
        try (var sound = new Sound(null, false)) {
            var app = new Main(sound);
            app.levels = Level.loadAll();
            app.screen.english = true;
            new Scene(app.view, 1920, 1080);
            for (Level level : app.levels) {
                app.level = level;
                app.page = "MENU";
                app.selected = 2;
                app.frame = 304;
                int base = 0xff000000 | app.screen.backdrop(level);
                boolean classic = level.theme == Level.Theme.CLASSIC;
                for (int[] size : new int[][]{{1920,1080}, {1917,991}, {600,1000}, {768,768}}) {
                    int w = size[0], h = size[1], scale = Math.min(w, h) / Pixels.SIZE;
                    String id = level.theme + " " + w + "x" + h;
                    var frame = window(app, w, h);
                    if (w == 1920 || w == 1917) save(frame, "Menu-" + level.theme + "-" + w);
                    int left = (int) app.canvas.getLayoutX(), top = (int) app.canvas.getLayoutY();
                    int side = Pixels.SIZE * scale;
                    check(app.canvas.getWidth() == side && app.canvas.getHeight() == side
                            && Math.abs(w - side - 2 * left) <= 1 && Math.abs(h - side - 2 * top) <= 1,
                            "menu size/position " + id);
                    var reader = frame.getPixelReader();
                    var center = app.screen.image().getPixelReader();
                    for (int y = 0; y < Pixels.SIZE; y++) for (int x = 0; x < Pixels.SIZE; x++)
                        check(reader.getArgb(left + x * scale, top + y * scale) == center.getArgb(x, y), id);
                    if (w == h) {
                        check(app.screen.margins() == null, "square " + id);
                        continue;
                    }
                    app.frame += 48;
                    var later = window(app, w, h).getPixelReader();
                    for (int edge = 0; edge < 2; edge++) {
                        int changed = 0, detail = 0;
                        for (int y = 0; y < h; y += scale) for (int x = 0; x < w; x += scale) {
                            boolean outside = w > h ? (edge == 0 ? x < left : x >= left + side)
                                    : (edge == 0 ? y < top : y >= top + side);
                            if (!outside) continue;
                            int color = reader.getArgb(x, y);
                            if (color != base) detail++;
                            if (color != later.getArgb(x, y)) changed++;
                        }
                        check(classic ? detail == 0 && changed == 0 : detail > 0 && changed > 0,
                                "margin " + id + " edge " + edge + ", detail=" + detail + ", movement=" + changed);
                    }
                }
                app.game = new Game(level, 42);
                app.page = "PLAY";
                window(app, 1920, 1080);
                check(app.screen.margins() == null, "menu background in game " + level.theme);
            }
            System.out.println("JavaFX: 4 menu themes, 4 window sizes, animated margins, centered UI and arena OK");
        }
    }

    static void events() throws Exception {
        try (var signals = new Signals()) {
            var app = new Main(signals);
            app.levels = Level.loadAll();
            app.level = app.levels.getFirst();
            app.page = "PLAY";
            app.game = new Game(app.level, 18);
            Game g = app.game;
            g.ticks = WAVE * 3 + 150;
            g.hazards.begin(g);
            var jelly = g.hazards.hunters.get(2);
            jelly.wait = 0;
            jelly.from = jelly.to = app.level.start - 4;
            app.update();
            check(jelly.aim == Hazards.WINDUP, "windup");
            advance(app, Hazards.WINDUP - 1);
            signals.expect();
            app.update();
            signals.expect(DASH);
            advance(app, 12);
            signals.expect();
            var beam = new Hazards.Laser(app.level, app.level.start, false, 120);
            g.hazards.laser = beam;
            beam.age = beam.warning - 2;
            var spikes = new Hazards.Spikes(16, 15, 3);
            g.hazards.spikes = spikes;
            spikes.age = Hazards.Spikes.RISE - 2;
            app.update();
            signals.expect();
            app.update();
            signals.expect(LASER, SPIKES);
            advance(app, 10);
            signals.expect();
            System.out.println("Laser, spikes and jelly sounds at activation, once per attack OK");
        }
    }

    static void drawPages() throws Exception {
        try (var sound = new Sound(null, false)) {
            var app = new Main(sound);
            app.canvas.setWidth(576);
            app.canvas.setHeight(576);
            app.levels = Level.loadAll();
            var screen = new Audit();
            var items = new HashSet<Integer>();
            var beams = new HashSet<Integer>();
            var spikes = new HashSet<Integer>();
            var stats = new Database.Stats(10345, 9241, 45, List.of(new Database.Run(10345, 9241, 7)));
            for (Level level : app.levels) for (boolean en : new boolean[]{false, true}) {
                String id = level.theme.name() + (en ? "-EN" : "-RU");
                screen.english = en;
                int index = app.levels.indexOf(level);
                screen.begin(180, level);
                screen.menu(1, level, null);
                render(screen, app, "Menu-" + id);
                screen.begin(180, level);
                screen.maps(index, app.levels, Map.of());
                screen.begin(180, level);
                screen.records(stats, app.levels, index);
                if (en && index == 3) render(screen, app, "Records-EN");
                for (int i = 0; i < 2; i++) {
                    screen.begin(180, level);
                    screen.help(i);
                    if (en && index == 1) render(screen, app, i == 0 ? "Help-EN" : "HelpHazards-EN");
                    screen.begin(180, level);
                    screen.categories(i, i == 1);
                }
                for (int i = 0; i < 6; i++) {
                    screen.begin(180, level);
                    screen.settings(i, sound, level, i == 3);
                }
                screen.quit(10, 0, true);
                Game g = new Game(level, 57);
                screen.begin(180, level);
                screen.play(g);
                render(screen, app, "Boot-" + id);
                if (!en) items.add(Arrays.hashCode(screen.capture(41, 4, 8, 8).argb));
                int[] titleGap = screen.capture(31, 29, 15, 22).argb;
                int[] tipGap = screen.capture(160, 151, 11, 22).argb;
                g.ticks = 1;
                screen.begin(180, level);
                screen.play(g);
                check(Arrays.equals(titleGap, screen.capture(31, 29, 15, 22).argb), "title plate " + id);
                check(Arrays.equals(tipGap, screen.capture(160, 151, 11, 22).argb), "tip plate " + id);
                g.ticks = WAVE + 432;
                g.armor = true;
                g.speedBoost = 218;
                g.combo = 5;
                g.comboLeft = 185;
                g.bonus = 15945;
                g.gems = 368;
                g.catches = 19;
                g.hazards.begin(g);
                var wall = new Hazards.Spikes(18, 15, 3);
                check(wall.attached(level), "example spike group");
                wall.age = Hazards.Spikes.RISE;
                g.hazards.spikes = wall;
                var beam = new Hazards.Laser(level, level.start + 1, false, 120);
                beam.age = beam.warning + 13;
                g.hazards.laser = beam;
                screen.begin(180, level);
                screen.play(g);
                if (!en) {
                    spikes.add(Arrays.hashCode(screen.capture(42, 18, 12, 9).argb));
                    // Поперечное сечение включает цветное свечение, середина у всех лучей белая.
                    beams.add(Arrays.hashCode(screen.capture(104, 89, 8, 1).argb));
                }
                for (int left : new int[]{121, 134})
                    for (int pixel : screen.capture(left, 3, 3, 10).argb)
                        check((pixel & 0xffffff) == screen.backdrop(level), "HUD separation " + id);
                render(screen, app, "Hazards-" + id);
                screen.paused(30, 2, true);
                if (en && index == 1) render(screen, app, "Pause-EN");
                screen.countdown(g, 15);
                g.hazards.laser = null;
                screen.begin(180, level);
                screen.play(g);
                int[] before = screen.capture(92, 80, 8, 9).argb;
                g.hazards.tiles.add(new Hazards.HotTile(level.start));
                screen.begin(180, level);
                screen.play(g);
                int[] after = screen.capture(92, 80, 8, 9).argb;
                check(before[0] == after[0] && before[7] == after[7] && !Arrays.equals(before, after),
                        "transparent warning " + id);
                if (index == 1 && !en) render(screen, app, "Warning");
                g.hazards.tiles.clear();
                for (int event = 0; event < 7; event++) {
                    g.boostFlash = event < 2 ? 60 : 0;
                    g.boostKind = event % 2;
                    g.boostCell = event == 2 || event == 3 ? level.gold.getFirst() : -1;
                    g.boostLeft = g.boostCell < 0 ? 0 : BOOST_LIFE;
                    g.guardHit = event == 4 ? 30 : 0;
                    g.hurt = event == 5 ? 8 : 0;
                    g.shield = event == 5 ? 120 : 0;
                    g.hitPixel = g.player();
                    screen.begin(180, level);
                    screen.play(g);
                }
                for (int wave = 2; wave <= 6; wave++) {
                    g.ticks = (wave - 1) * WAVE + 24;
                    g.heal = g.echoFlash = wave == 6 ? 60 : 0;
                    screen.begin(180, level);
                    screen.play(g);
                }
                screen.begin(180, level);
                var best = new Database.Stats(g.score(), g.ticks, 1, List.of());
                screen.result(g, best, true, true, 120, 0);
                int[] top = screen.capture(12, 17, 168, 6).argb;
                int[] bottom = screen.capture(12, 59, 168, 6).argb;
                render(screen, app, "Result-" + id);
                screen.begin(180, level);
                screen.result(g, best, true, true, 129, 0);
                check(!Arrays.equals(top, screen.capture(12, 17, 168, 6).argb)
                        && !Arrays.equals(bottom, screen.capture(12, 59, 168, 6).argb), "animated borders");
            }
            check(items.size() == 4 && beams.size() == 4 && spikes.size() == 4,
                    "skin counts " + items.size() + "/" + beams.size() + "/" + spikes.size());
            System.out.println("Both languages, 4 themes, transparent overlays, HUD gaps, borders, "
                    + screen.lines + " strings within bounds OK");
        }
    }
}
