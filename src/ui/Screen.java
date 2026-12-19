package ui;

import game.*;
import data.Database;
import java.util.*;
import static game.Game.*;
import static game.Level.WIDTH;

/** Вид комнаты и экранов меню. Состояние игры здесь только читается. Картинки лежат в resources/textures. */
public class Screen extends Pixels {
    static final int PAUSE_OPTIONS = 68, MENU_OPTIONS = 96, QUIT_BUTTONS = 114;
    static final int SLIDERS = 32, ROW_HEIGHT = 27, SLIDER_LEFT = 36, SLIDER_RIGHT = 156;
    static final Sound.Channel[] CHANNELS = Sound.Channel.values();
    static final int MUTE_ROW = CHANNELS.length, BACK_ROW = MUTE_ROW + 1;
    private static final int MINT = 0x5bffb0, AMBER = 0xff9c32, PINK = 0xff477e, PEACH = 0xffce78;
    // Эхо под логотипом меняет цвет на каждом круге, как три образца: синий, красный, жёлтый.
    private static final int[] ECHO = { BLUE, RED, YELLOW };
    private static final Sheet ITEMS = new Sheet("items", 8, 8);
    private static final Sheet[] TEETH = { new Sheet("spikes", 14, 14), new Sheet("spikes-reef", 14, 14),
            new Sheet("spikes-forge", 14, 14), new Sheet("spikes-orbit", 14, 14) };
    private static final Sheet MARKS = new Sheet("marks", 9, 2);
    private static final Sheet BOOSTS = new Sheet("boosts", 10, 10);
    private static final Sheet ARMOR = new Sheet("shield-frame", 12, 12);
    private static final Sheet LOGO = new Sheet("logo", 180, 25), BAND = new Sheet("band", 200, 9),
            RING = new Sheet("ring", 8, 8), DIAMOND = new Sheet("diamond", 8, 8),
            HEART = new Sheet("heart", 8, 7),
            TRAP_ICON = new Sheet("trap", 8, 8), ENEMIES = new Sheet("enemies", 10, 10),
            HOT = new Sheet("hot-tile", 12, 12),
            CLASSIC_TILES = new Sheet("tiles-classic", 12, 12), REEF_TILES = new Sheet("tiles-reef", 12, 12),
            FORGE_TILES = new Sheet("tiles-forge", 12, 12), ORBIT_TILES = new Sheet("tiles-orbit", 12, 12),
            WATER = new Sheet("reef-water", 180, 180), RAYS = new Sheet("reef-rays", 80, 180),
            BUBBLES = new Sheet("reef-bubbles", 4, 4), FISH = new Sheet("reef-fish", 14, 7),
            SPACE = new Sheet("orbit-space", 180, 180), STARS = new Sheet("orbit-stars", 180, 180);
    private int clock;
    private Screen preview;
    private MenuBackground background;
    private boolean sceneryVisible;
    // Неподвижная часть каждой арены собирается из плиток один раз.
    private final Map<Level, Sheet> arenas = new HashMap<>();

    // Палитра одна для всей страницы, включая рамку окна и игровые показатели.
    private record Palette(int background, int main, int shadow, int panel, int muted, int secondary,
                           int item, int beam, int core) {}
    private static final Palette CONTOUR = new Palette(BLACK, YELLOW, OLIVE, DARK, GRAY, ICE,
            YELLOW, 0xff344a, 0xff232e);
    private static final Palette REEF = new Palette(0x031a20, 0x56f9cb, 0x18877f, 0x103c46, 0x98cfc8, 0x75caff,
            0x85fbff, 0x258bff, 0x68eaff);
    private static final Palette FORGE = new Palette(0x130e13, 0xffb76b, 0xb55822, 0x412629, 0xe3bca9, 0xffdf95,
            0xffdc58, 0xff5a10, 0xffbc3e);
    private static final Palette ORBIT = new Palette(0x090720, 0xc99aff, 0x7746bf, 0x302456, 0xbeb7eb, 0x83dfff,
            0xf5c4ff, 0xb540ff, 0xff82fc);
    private static Palette palette(Level.Theme theme) {
        return switch (theme) {
            case CLASSIC -> CONTOUR;
            case REEF -> REEF;
            case FORGE -> FORGE;
            case ORBIT -> ORBIT;
        };
    }

    boolean english;
    private Level.Theme theme = Level.Theme.CLASSIC;
    private Palette style = CONTOUR;
    private final Map<Level.Theme, Sheet> logos = new EnumMap<>(Level.Theme.class);

    String say(String ru, String en) { return english ? en : ru; }
    private String name(Level.Theme t) { return say(t.title, t.english); }
    private String itemName() { return say(theme.item, theme.itemEn); }
    private String itemNames() { return say(theme.items, theme.itemsEn); }
    private int accent(Level level) { return palette(level.theme).main; }

    public static String two(int n) { return n < 10 ? "0" + n : "" + n; }

    private String time(int ticks) { return two(ticks / 3600) + ":" + two(ticks / 60 % 60); }

    private int x(int cell) { return 6 + cell % WIDTH * TILE; }

    private int y(int cell) { return 6 + cell / WIDTH * TILE; }

    private int px(int p) { return 6 + p % STRIDE; }

    private int py(int p) { return 6 + p / STRIDE; }

    public void begin(int frame, Level level) {
        clock = frame;
        theme = level.theme;
        style = palette(theme);
        sceneryVisible = false;
        box(0, 0, SIZE, SIZE, style.background);
    }

    void fitMenu(int width, int height) {
        if (background == null || background.width != width || background.height != height)
            background = new MenuBackground(width, height);
    }

    Pixels margins() {
        return sceneryVisible && (background.width > SIZE || background.height > SIZE) ? background : null;
    }

    // Весь фон рисуется за один проход. Поверх его середины рисуем обычное меню 192 × 192.
    private void scenery() {
        if (theme == Level.Theme.CLASSIC) return;
        if (background == null) fitMenu(SIZE, SIZE);
        sceneryVisible = true;
        background.render(theme, clock);
        copyCenter(background);
    }

    private static final class MenuBackground extends Pixels {
        private final int[] startX, startY;

        MenuBackground(int width, int height) {
            super(width, height);
            // Позиции задаём один раз. При смене темы фигуры сохраняют свой размер.
            int count = count(140);
            startX = new int[count];
            startY = new int[count];
            Random random = new Random(42);
            for (int i = 0; i < count; i++) {
                startX[i] = (int) (random.nextDouble() * width);
                startY[i] = (int) (random.nextDouble() * height);
            }
        }

        // Сколько частиц нужно, чтобы на большой площади фон не становился разреженным.
        private int count(int perSquare) { return perSquare * width * height / (SIZE * SIZE); }

        void render(Level.Theme theme, int ticks) {
            int base = palette(theme).background;
            box(0, 0, width, height, base);
            switch (theme) {
                case FORGE -> sparks(ticks);
                case ORBIT -> stars(ticks);
                case REEF -> reef(ticks);
                case CLASSIC -> { return; }
            }
            shade(0, 0, width, height, base, theme == Level.Theme.FORGE ? 67 : 58);
        }

        private void sparks(int ticks) {
            for (int i = 0; i < count(64); i++) {
                int y = height - 1 - Math.floorMod(startY[i] + ticks / (3 + i % 6), height + 2);
                int x = (startX[i] + y / 9) % width;
                box(x, y, 1, 1 + i % 3, i % 3 == 0 ? FORGE.main : FORGE.shadow);
            }
        }

        private void stars(int ticks) {
            // В центре остаются исходная планета и её звёзды. Дальше рисуем отдельные звёзды.
            int left = (width - SPACE.frameWidth) / 2, top = (height - SPACE.frameHeight) / 2;
            draw(SPACE, 0, 0, left, top);
            draw(STARS, ticks / 24 % 7, 0, left, top);
            for (int i = 0; i < startX.length; i++) {
                int x = startX[i], y = startY[i];
                if (Math.abs(x - width / 2) < 75 && Math.abs(y - height / 2) < 75) continue;
                // В каждом кадре orbit-stars звезда 5 × 5 начинается в (17, 15), точка в (160, 17).
                int frame = (ticks / 24 + i) % 7;
                int offset = frame * STARS.frameWidth;
                if (i % 10 == 0) region(STARS, offset + 17, 15, 5, 5, x - 2, y - 2, -1, 1);
                else region(STARS, offset + 160, 17, 1, 1, x, y, -1, 1);
            }
        }

        private void reef(int ticks) {
            // В reef-water каждая строка однотонная. Продолжаем её до краёв окна.
            for (int y = 0; y < height; y++) {
                int depth = Math.min(y, WATER.frameHeight - 1);
                box(0, y, width, 1, WATER.argb[depth * WATER.width]);
            }
            for (int k = -1; k * 54 - 30 < width; k++) {
                int sway = (int) (3 * Math.sin(ticks / 100.0 + k));
                draw(RAYS, Math.floorMod(k, 4), 0, k * 54 - 27 + sway, 0);
            }
            // Лучи гаснут в глубине, даже если окно выше исходной текстуры.
            for (int y = RAYS.frameHeight - 24; y < RAYS.frameHeight; y++)
                shade(0, y, width, 1, WATER.argb[y * WATER.width], 100 - (RAYS.frameHeight - 1 - y) * 4);

            int bubbles = count(26);
            for (int i = 0; i < bubbles; i++) {
                int x = startX[i] + (int) (2 * Math.sin(ticks / 55.0 + i));
                int y = height - 1 - Math.floorMod(startY[i] + ticks / (7 + i % 7), height + BUBBLES.frameHeight);
                draw(BUBBLES, i % 3 == 0 ? 0 : i % 2 == 1 ? 1 : 2, 0, x, y);
            }
            int fish = count(6);
            for (int i = 0; i < fish; i++) {
                int x = Math.floorMod(startX[i] + ticks / (12 + i % 5), width + FISH.frameWidth);
                draw(FISH, 0, 0, x - FISH.frameWidth, startY[i]);
            }
        }
    }

    public javafx.scene.image.Image icon() {
        return new javafx.scene.image.Image(Screen.class.getResourceAsStream("/textures/icon.png"));
    }

    // У игрока, эха и отпечатков ускорения один обод из версии 2.2.
    private void ring(int x, int y, int color) { paint(RING, 0, 0, x - 4, y - 4, color); }

    /** Тёмный цвет карты для полей вокруг игры, когда окно шире картинки. */
    public int backdrop(Level level) { return palette(level.theme).background; }

    private void item(int x, int y, int frame) {
        if (theme == Level.Theme.CLASSIC) draw(DIAMOND, frame, 0, x - 4, y - 4);
        else draw(ITEMS, frame, theme.ordinal() - 1, x - 4, y - 4);
    }

    private Sheet logo() {
        if (theme == Level.Theme.CLASSIC) return LOGO;
        return logos.computeIfAbsent(theme, key -> LOGO.recolor(color -> switch (color) {
            case YELLOW -> style.main;
            case DARK -> style.panel;
            default -> style.shadow;
        }));
    }

    // Главное меню, выбор карты и рекорды

    // Полосы с квадратными вырезами повторяют ритм первого референса и едут вправо.
    private void band(int y) { paint(BAND, 0, 0, clock / 10 % 8 - 8, y, style.main); }

    private void title(int y, String label, int c, int size) {
        int left = (192 - (label.length() * 6 - 1) * size) / 2;
        text(left + size, y + size + 1, label, style.panel, size);
        for (int i = size - 1; i > 0; i--) text(left + i, y + i, label, tint(c, 55), size);
        text(left, y, label, c, size);
    }

    public void options(int top, int selected, String... lines) {
        for (int i = 0; i < lines.length; i++) {
            int y = top + 16 * i;
            if (i == selected) {
                box(33, y + 2, 128, 14, style.shadow);
                box(31, y, 128, 14, style.main);
                text(36 + clock / 20 % 2, y + 3, ">", style.background, 1);
                text(149 - clock / 20 % 2, y + 3, "<", style.background, 1);
            }
            center(y + 3, lines[i], i == selected ? style.background : WHITE, 1);
        }
    }

    public void menu(int selected, Level level, Game saved) {
        scenery();
        // Два кольца идут по одной ломаной с разницей во времени.
        for (int j = 0; j < 2; j++) {
            for (int i = 0; i < 6; i++)
                box(j == 0 ? 6 + i * 6 : 183 - i * 6, 7, 3, 6, i < 3 ? style.main : style.shadow);
        }
        center(6, say("ВЫЖИВАНИЕ", "SURVIVAL"), WHITE, 1);
        band(21);
        draw(logo(), 0, 0, 7, 36);
        int lead = (clock / 2) % 212 - 10;
        for (int i = 0; i <= 54; i++) {
            int x = lead - i;
            if (x < 0) x += 212;
            int y = 72 - Math.max(0, 8 - Math.abs(x - 96));
            // Номер круга этой точки. Цвет меняется за правым краем, поэтому смена не видна.
            int lap = Math.floorDiv(clock / 2 - 10 - i, 212) + 1;
            int echo = ECHO[Math.floorMod(lap, ECHO.length)];
            if (i == 0) ring(x, y, WHITE);
            else if (i == 54) ring(x, y, echo);
            else if (i > 5 && i % 4 == 0) box(x, y, 2, 2, echo);
        }
        band(81);
        String play = saved != null && saved.ticks > 0 ? say("ПРОДОЛЖИТЬ", "CONTINUE") : say("ИГРАТЬ", "PLAY");
        options(MENU_OPTIONS, selected, play, say("КАРТА - ", "MAP - ") + name(level.theme),
                say("РЕКОРДЫ", "RECORDS"), say("КАК ИГРАТЬ", "HOW TO PLAY"), say("НАСТРОЙКИ", "SETTINGS"));
        center(180, say("W S  /  ENTER  /  ESC - ВЫХОД", "W S  /  ENTER  /  ESC - QUIT"), style.muted, 1);
    }

    private static final int CATEGORIES = 78;

    static int categoryAt(int x, int y) {
        int dy = y - CATEGORIES;
        return x >= 31 && x < 161 && dy >= 0 && dy < 48 ? dy / 16 : -1;
    }

    public void categories(int selected, boolean languages) {
        scenery();
        title(16, languages ? say("ЯЗЫК", "LANGUAGE") : say("НАСТРОЙКИ", "SETTINGS"), style.main, 2);
        band(41);
        center(59, say("ТЕКУЩИЙ ЯЗЫК - РУССКИЙ", "LANGUAGE - ENGLISH"), style.secondary, 1);
        options(CATEGORIES, selected, languages ? "РУССКИЙ" : say("ЗВУКИ", "SOUNDS"),
                languages ? "ENGLISH" : say("ЯЗЫК / LANGUAGE", "LANGUAGE / ЯЗЫК"), say("НАЗАД", "BACK"));
        band(142);
        center(162, say("W S - ВЫБОР   ENTER - ОК", "W S - SELECT   ENTER - OK"), WHITE, 1);
        center(177, say("ESC - НАЗАД", "ESC - BACK"), style.muted, 1);
    }

    static int settingAt(int x, int y) {
        if (x < 10 || x >= 182) return -1;
        if (y >= SLIDERS && y < SLIDERS + ROW_HEIGHT * MUTE_ROW) return (y - SLIDERS) / ROW_HEIGHT;
        if (y >= 146 && y < 161) return x < 100 ? MUTE_ROW : BACK_ROW;
        return -1;
    }

    static boolean onTrack(int x, int y) {
        return x >= SLIDER_LEFT - 5 && x <= SLIDER_RIGHT + 5 && (y - SLIDERS) % ROW_HEIGHT >= 11;
    }

    static int sliderValue(int x) {
        int step = Math.round(20f * (x - SLIDER_LEFT) / (SLIDER_RIGHT - SLIDER_LEFT));
        return Math.clamp(step, 0, 20) * 5;
    }

    // Знака процента нет в старом пиксельном шрифте. Добавляем две точки к косой черте.
    private void percent(int x, int y, int value, int color) {
        String digits = String.valueOf(value);
        text(x - 6 * digits.length() - 2, y, digits, color, 1);
        text(x, y, "/", color, 1);
        box(x, y, 2, 2, color);
        box(x + 3, y + 5, 2, 2, color);
    }

    private void slider(int row, Sound sound, boolean selected) {
        var channel = CHANNELS[row];
        int value = sound.volume(channel);
        int y = SLIDERS + row * ROW_HEIGHT;
        int color = selected ? style.main : WHITE;
        int fill = !sound.enabled() ? style.muted : selected ? style.main : style.secondary;
        if (selected) box(10, y, 172, 25, tint(style.main, 17));
        text(SLIDER_LEFT, y + 3, say(channel.label, channel.english), color, 1);
        percent(SLIDER_RIGHT - 5, y + 3, value, color);
        int bar = y + 17;
        for (int i = 0; i < 20; i++) {
            box(SLIDER_LEFT + 6 * i, bar - 2, 5, 5, i * 5 < value ? fill : style.panel);
        }
        int handle = SLIDER_LEFT + (SLIDER_RIGHT - SLIDER_LEFT) * value / 100;
        box(handle - 3, bar - 5, 7, 11, style.background);
        box(handle - 2, bar - 4, 5, 9, color);
        for (int x : new int[] { 15, 164 }) {
            box(x, y + 6, 13, 13, selected ? style.main : style.panel);
            text(x + 4, y + 9, x < 96 ? "<" : ">", selected ? style.background : WHITE, 1);
        }
    }

    public void settings(int selected, Sound sound, Level level, boolean preview) {
        scenery();
        title(8, say("ЗВУКИ", "SOUNDS"), style.main, 2);
        for (int i = 0; i < 7; i++) {
            int h = 3 + Math.abs((clock / 6 + i * 3) % 18 - 9);
            if (!sound.enabled()) h = 2;
            box(12 + 4 * i, 21 - h, 2, h, i < 4 ? style.shadow : style.main);
            box(178 - 4 * i, 21 - h, 2, h, i < 4 ? style.shadow : style.main);
        }
        for (int i = 0; i < CHANNELS.length; i++) slider(i, sound, selected == i);
        box(10, 146, 88, 15, selected == MUTE_ROW ? style.main : style.panel);
        text(19, 150, sound.enabled() ? say("M  ЗВУК ВКЛ", "M  SOUND ON") : say("M  ЗВУК ВЫКЛ", "M  SOUND OFF"),
                selected == MUTE_ROW ? style.background : sound.enabled() ? WHITE : PEACH, 1);
        box(102, 146, 80, 15, selected == BACK_ROW ? style.main : style.panel);
        text(113, 150, say("ESC  НАЗАД", "ESC  BACK"), selected == BACK_ROW ? style.background : WHITE, 1);
        center(168, say("W S - ВЫБОР   A D - ГРОМКОСТЬ", "W S - SELECT   A D - VOLUME"), style.muted, 1);
        String hint = selected == Sound.Channel.MUSIC.ordinal() ? say("ENTER - ТЕМА ", "ENTER - PLAY ") + name(level.theme)
                : say("ENTER - ПРОВЕРИТЬ ЗВУК", "ENTER - TEST SOUND");
        if (selected >= MUTE_ROW) hint = say("ENTER - ВЫБРАТЬ", "ENTER - SELECT");
        if (!sound.enabled()) hint = say("M - ВКЛЮЧИТЬ ЗВУК", "M - TURN SOUND ON");
        if (preview) hint = say("ИГРАЕТ - ", "PLAYING - ") + name(level.theme);
        center(180, hint, preview ? accent(level) : style.muted, 1);
    }

    static int mapAt(int x, int y) {
        x -= 12;
        y -= 17;
        if (x < 0 || y < 0 || x >= 168 || y >= 157 || x % 88 >= 80 || y % 80 >= 77) return -1;
        return x / 88 + 2 * (y / 80);
    }

    public void maps(int selected, List<Level> levels, Map<Level, Game> saves) {
        scenery();
        center(4, say("ВЫБОР КАРТЫ", "SELECT MAP"), style.main, 1);
        text(12, 4, "< ESC", style.muted, 1);
        for (int k = 0; k < 11; k++) box(136 + k * 4, 5, 2, 5, k % 3 == clock / 20 % 3 ? style.main : style.shadow);
        if (preview == null) preview = new Screen();
        for (int i = 0; i < levels.size(); i++) {
            Level arena = levels.get(i);
            int x = 12 + i % 2 * 88, y = 17 + i / 2 * 80;
            int c = accent(arena);
            boolean picked = i == selected;
            box(x, y, 80, 77, picked ? c : tint(c, 32));
            box(x + 1, y + 1, 78, 75, backdrop(arena));
            preview.begin(0, arena);
            preview.terrain(arena, 0, -100);
            miniature(preview, x + 10, y + 3);
            for (int n : arena.gold) {
                int a = x + 12 + n % WIDTH * 4, b = y + 5 + n / WIDTH * 4;
                box(a - 1, b - 1, 2, 2, palette(arena.theme).item);
            }
            int s = arena.start;
            box(x + 10 + s % WIDTH * 4, y + 3 + s / WIDTH * 4, 4, 4, WHITE);
            box(x + 11 + s % WIDTH * 4, y + 4 + s / WIDTH * 4, 2, 2, backdrop(arena));
            if (picked) {
                box(x, y + 65, 80, 12, c);
                text(x + 4 + clock / 20 % 2, y + 67, ">", BLACK, 1);
                text(x + 71 - clock / 20 % 2, y + 67, "<", BLACK, 1);
            }
            String name = name(arena.theme);
            text(x + 41 - name.length() * 3, y + 67, name, picked ? BLACK : c, 1);
            var saved = saves.get(arena);
            if (saved != null && saved.ticks > 0) {
                box(x + 3, y + 5, 2, 6, c);
                box(x + 6, y + 5, 2, 6, c);
            }
        }
        Game game = saves.get(levels.get(selected));
        boolean resume = game != null && game.ticks > 0;
        center(180, resume ? say("ENTER - ВЫБРАТЬ   ЗАБЕГ ", "ENTER - SELECT   RUN ") + time(game.ticks)
                : say("WASD  /  ENTER - ВЫБРАТЬ", "WASD  /  ENTER - SELECT"),
                WHITE, 1);
    }

    /** Щелчок по строке с названием карты на экране рекордов: -1 — назад, 1 — вперёд, 0 — мимо. */
    static int recordsArrow(int x, int y) {
        if (y < 26 || y > 45) return 0;
        return x < 96 ? -1 : 1;
    }

    public void records(Database.Stats stats, List<Level> levels, int index) {
        Level level = levels.get(index);
        scenery();
        title(9, say("РЕКОРДЫ", "RECORDS"), style.main, 2);
        // Переключатель карты: стрелки по бокам и метки всех карт в их цветах.
        int color = accent(level);
        center(31, name(level.theme), color, 1);
        text(60 - clock / 20 % 2, 31, "<", color, 1);
        text(127 + clock / 20 % 2, 31, ">", color, 1);
        for (int k = 0; k < levels.size(); k++) {
            int tab = accent(levels.get(k));
            box(73 + k * 12, 41, 10, 2, k == index ? tab : tint(tab, 30));
        }
        text(11, 49, say("МЕСТО", "RANK"), style.muted, 1);
        text(58, 49, say("ОЧКИ", "SCORE"), style.muted, 1);
        text(102, 49, say("ВРЕМЯ", "TIME"), style.muted, 1);
        text(149, 49, say("ВОЛНА", "WAVE"), style.muted, 1);
        for (int i = 0; i < 5; i++) {
            int y = 63 + i * 14, c = i == 0 ? style.main : WHITE;
            text(19, y, two(i + 1), c, 1);
            if (i >= stats.top().size()) {
                text(58, y, "---", style.shadow, 1);
                text(102, y, "--:--", style.shadow, 1);
                text(155, y, "--", style.shadow, 1);
                continue;
            }
            var r = stats.top().get(i);
            text(52, y, "" + r.score(), c, 1);
            text(102, y, time(r.ticks()), c, 1);
            text(155, y, two(r.wave()), c, 1);
        }
        box(10, 134, 172, 1, style.panel);
        center(143, say("ЛУЧШЕЕ ВРЕМЯ - ", "BEST TIME - ") + time(stats.longest()), style.secondary, 1);
        center(156, say("ЗАБЕГОВ - ", "RUNS - ") + stats.count(), WHITE, 1);
        center(178, say("A D - КАРТА    ESC - НАЗАД", "A D - MAP    ESC - BACK"), style.muted, 1);
    }

    // Враг рисуется в три слоя: тёмный контур, тело нужного цвета и глаза.
    // Контур отделяет врага от пола любой карты, чёрного квадрата под ним больше нет.
    private void bug(int x, int y, int color, boolean flanker) {
        int kind = flanker ? 1 : 0;
        paint(ENEMIES, kind, 2, x - 5, y - 5, tint(color, 30));
        paint(ENEMIES, kind, 0, x - 5, y - 5, color);
        draw(ENEMIES, kind, 1, x - 5, y - 5);
    }

    // Щупальца медузы качаются: два кадра сменяются каждые 10 тактов.
    private void jelly(int a, int b, int c, boolean aiming, int ticks) {
        int sway = 2 + ticks / 10 % 2;
        paint(ENEMIES, sway, 2, a - 5, b - 5, tint(c, 30));
        paint(ENEMIES, sway, 0, a - 5, b - 5, c);
        draw(ENEMIES, aiming ? 3 : 2, 1, a - 5, b - 5);
    }

    // Короткие строки с обычным дефисом из font.png. Подписи и пояснения выровнены по одной оси.
    private void rule(int y, String ru, String en, int color) {
        text(23, y, say(ru, en), color, 1);
    }

    public void help(int page) {
        scenery();
        title(5, say("КАК ИГРАТЬ", "HOW TO PLAY"), style.main, 2);
        for (int i = 0; i < 2; i++) {
            boolean active = page == i;
            int x = 6 + 92 * i;
            box(x, 26, 88, 13, active ? style.main : style.panel);
            String label = i == 0 ? say("ОСНОВЫ", "BASICS") : say("ОПАСНОСТИ", "HAZARDS");
            text(x + 44 - 3 * label.length(), 29, label, active ? style.background : WHITE, 1);
        }
        if (page == 0) {
            ring(13, 50, WHITE);
            rule(46, "WASD / СТРЕЛКИ - ДВИЖЕНИЕ", "WASD / ARROWS - MOVE", WHITE);
            rule(57, "ОДНО НАЖАТИЕ - ДО СТЕНЫ", "TAP ONCE TO MOVE TO A WALL", WHITE);
            rule(68, "ЗАЖМИ КЛАВИШУ ДО ПОВОРОТА", "HOLD TO TURN AT AN OPENING", WHITE);
            item(13, 86, 0);
            text(23, 82, itemName() + say(" - 10 ОЧКОВ И ЗАРЯД", " - 10 PTS + CHARGE"), style.item, 1);
            rule(93, "БЕРИ ЕЩЁ ЗА 5 С - ДО X5", "CHAIN IN 5 S - UP TO X5", style.item);
            ring(13, 111, ICE);
            rule(107, "ПРОБЕЛ - НА 3 С НАЗАД", "SPACE - REWIND 3 SECONDS", ICE);
            paint(TRAP_ICON, 0, 0, 9, 118, ICE);
            rule(118, "ЗАРЯД ЭХА - ЛОВУШКА НА 2 С", "CHARGED ECHO - 2 S TRAP", ICE);
            rule(129, "ПОЙМАННЫЙ ВРАГ - 25 ОЧКОВ", "TRAPPED ENEMY - 25 POINTS", ICE);
            clockIcon(13, 147, style.main);
            rule(143, "СЕКУНДА В ИГРЕ - 1 ОЧКО", "SURVIVE 1 SECOND - 1 POINT", style.main);
            rule(154, "ESC - ПАУЗА   R - ЗАНОВО", "ESC - PAUSE   R - RETRY", WHITE);
            rule(165, "F11 - ПОЛНЫЙ ЭКРАН", "F11 - FULL SCREEN", WHITE);
        } else {
            bug(13, 50, RED, false);
            rule(46, "ИЗБЕГАЙ КРАСНЫХ ВРАГОВ", "DODGE THE RED ENEMIES", WHITE);
            text(11, 58, "!", AMBER, 1);
            rule(58, "ОРАНЖЕВЫЙ - СКОРО УДАР", "ORANGE - DANGER AHEAD", AMBER);
            rule(69, "УЙДИ С КЛЕТКИ И ОТ ШИПОВ", "AVOID HOT TILES AND SPIKES", AMBER);
            text(10, 81, "+", style.core, 1);
            rule(81, "ЛАЗЕР - УЙДИ С ЛИНИИ ОГНЯ", "LASER - LEAVE THE BEAM PATH", WHITE);
            jelly(13, 97, PINK, false, clock);
            rule(93, "МЕДУЗА - РЫВОК ДО СТЕНЫ", "JELLYFISH - DASH TO WALL", PINK);
            box(8, 105, 176, 1, style.panel);
            draw(BOOSTS, SHIELD, 0, 8, 110);
            rule(111, "ЩИТ - ЗАЩИТА ОТ 1 УДАРА", "SHIELD - BLOCKS ONE HIT", ICE);
            draw(BOOSTS, SPEED, 0, 8, 122);
            rule(123, "СКОРОСТЬ X1.5 - НА 5 С", "SPEED X1.5 - FOR 5 SECONDS", MINT);
            rule(135, "БОНУС КАЖДЫЕ 45 С", "A BOOST EVERY 45 SECONDS", WHITE);
            paint(HEART, 0, 0, 9, 150, style.main);
            rule(150, "КАЖДЫЕ 5 ВОЛН - 1 СЕРДЦЕ", "EVERY 5 WAVES - HEAL 1 HP", style.main);
            rule(161, "И ЗАРЯД ПУСТОГО ЭХА", "AND REFILL AN EMPTY ECHO", style.main);
        }
        box(6, 176, 180, 1, style.panel);
        text(9, 181, "< A", style.main, 1);
        center(181, say("ESC - НАЗАД", "ESC - BACK"), style.muted, 1);
        text(166, 181, "D >", style.main, 1);
    }

    // Фон и стены арены

    // Номер от 0 до 15: какие стороны стены выходят в коридор. 1 — верх, 2 — право, 4 — низ, 8 — лево.
    // Для «Рифа» и «Кузни» внешний край арены тоже считается открытым.
    private int sides(Level l, int i, boolean border) {
        int a = x(i), b = y(i), mask = 0;
        if (!l.wall(i - WIDTH) || border && b == 6) mask |= 1;
        if (!l.wall(i + 1) || border && a == 174) mask |= 2;
        if (!l.wall(i + WIDTH) || border && b == 174) mask |= 4;
        if (!l.wall(i - 1) || border && a == 6) mask |= 8;
        return mask;
    }

    // «Контур»: узор, кромка открытых сторон, внутренние углы и рамка арены.
    private void classicWall(Level l, int i) {
        int a = x(i), b = y(i);
        int pattern = switch ((i + i / WIDTH * 3) % 5) {
            case 0, 1 -> 0;
            case 2 -> 1;
            default -> 2;
        };
        draw(CLASSIC_TILES, pattern, 0, a, b);
        draw(CLASSIC_TILES, sides(l, i, false), 1, a, b);
        int[][] corners = { { -1, -1 }, { 1, -1 }, { 1, 1 }, { -1, 1 } };
        for (int k = 0; k < 4; k++) {
            int dx = corners[k][0], dy = corners[k][1];
            // Внутренний угол виден, когда открыта только клетка по диагонали.
            if (!l.wall(i + dx + dy * WIDTH) && l.wall(i + dx) && l.wall(i + dy * WIDTH))
                draw(CLASSIC_TILES, 3 + k, 0, a, b);
        }
        if (a == 6) draw(CLASSIC_TILES, 7, 0, a, b);
        if (a == 174) draw(CLASSIC_TILES, 8, 0, a, b);
        if (b == 6) draw(CLASSIC_TILES, 9, 0, a, b);
        if (b == 174) draw(CLASSIC_TILES, 10, 0, a, b);
        if ((a == 6 || a == 174) && (b == 6 || b == 174)) draw(CLASSIC_TILES, 11, 0, a, b);
        else if ((b == 6 || b == 174) && i % 5 == 2) draw(CLASSIC_TILES, 12, 0, a, b);
    }

    // «Кузня»: торцы балок, штриховка или раскалённая щель.
    private int forgeKind(Level l, int i) {
        boolean end = !l.wall(i - 1) || !l.wall(i + 1) || i % WIDTH == 0 || i % WIDTH == WIDTH - 1;
        return end ? 0 : (i / WIDTH + i / 3) % 3 == 0 ? 1 : 2;
    }

    // «Орбита»: секции корпуса по краю и кристаллы внутри.
    private int orbitKind(int i) {
        int a = x(i), b = y(i);
        if (a == 6 || a == 174) return i / WIDTH % 3 == 1 ? 0 : 1;
        return b == 6 || b == 174 ? 2 : 3;
    }

    // Одна клетка неподвижной части арены.
    private void tile(Level l, int i) {
        int a = x(i), b = y(i);
        if (!l.wall(i)) {
            if (l.theme == Level.Theme.CLASSIC) draw(CLASSIC_TILES, 13, 0, a, b);
            if (l.theme == Level.Theme.FORGE) draw(FORGE_TILES, i / WIDTH % 2, 3, a, b);
            return;
        }
        switch (l.theme) {
            case CLASSIC -> classicWall(l, i);
            case REEF -> {
                draw(REEF_TILES, sides(l, i, true), (i * 7 + i / WIDTH) % 5, a, b);
                if (!l.wall(i - WIDTH)) draw(REEF_TILES, 0, 5, a, b);
            }
            case FORGE -> draw(FORGE_TILES, sides(l, i, true), forgeKind(l, i), a, b);
            case ORBIT -> draw(ORBIT_TILES, orbitKind(i), 0, a, b);
        }
    }

    private Sheet arena(Level level) {
        Sheet layer = arenas.get(level);
        if (layer == null) {
            Screen canvas = new Screen();
            canvas.clear();
            for (int i = 0; i < level.map.length(); i++) canvas.tile(level, i);
            layer = canvas.capture(6, 6, 180, 180);
            arenas.put(level, layer);
        }
        return layer;
    }

    // Подводный риф: вода, четыре качающихся луча, пузырьки и рыбы.
    private void water(int ticks) {
        draw(WATER, 0, 0, 6, 6);
        for (int k = 0; k < 4; k++)
            draw(RAYS, k, 0, k * 54 - 27 + (int) (3 * Math.sin(ticks / 100.0 + k)), 6);
        for (int i = 0; i < 26; i++) {
            int a = 19 + (i * 43 + 2 * (ticks / 45 + i) % 5) % 151;
            int b = 171 - Math.floorMod(i * 71 + ticks / (7 + i % 7), 151);
            draw(BUBBLES, i % 3 == 0 ? 0 : i % 2 == 1 ? 1 : 2, 0, a, b);
        }
        for (int i = 0; i < 6; i++)
            draw(FISH, 0, 0, 15 + Math.floorMod(23 * i + ticks / 14, 145), 35 + i * 23);
    }

    // Далёкая планета неподвижна. Каждые 24 такта загорается другая седьмая часть звёзд.
    private void space(int ticks) {
        draw(SPACE, 0, 0, 6, 6);
        draw(STARS, ticks / 24 % 7, 0, 6, 6);
    }

    private void terrain(Level level, int ticks, int sweep) {
        switch (level.theme) {
            case REEF -> water(ticks);
            case FORGE -> box(6, 6, 180, 180, 0x130e13);
            case ORBIT -> space(ticks);
            case CLASSIC -> box(6, 6, 180, 180, BLACK);
        }
        draw(arena(level), 0, 0, 6, 6);
        for (int i = 0; i < level.map.length(); i++) {
            boolean wall = level.wall(i);
            if (wall && level.theme == Level.Theme.FORGE && forgeKind(level, i) == 2) {
                int glow = (int) (82 + 16 * Math.sin(ticks / 15.0 + i));
                paint(FORGE_TILES, 2, 3, x(i), y(i), tint(0xffaf45, glow));
            }
            // Волна света от центра при смене волны.
            int distance = Math.max(Math.abs(x(i) + 6 - 96), Math.abs(y(i) + 6 - 96));
            int age = sweep - distance;
            if (age < 0 || age >= 30) continue;
            if (wall) shade(x(i), y(i), 12, 12, age < 10 ? WHITE : ICE, 72 - age * 2);
            else {
                box(x(i), y(i), 12, 12, tint(BLUE, 18 - age / 2));
                box(x(i) + 5, y(i) + 5, 1, 1, ICE);
            }
        }
        box(0, 0, 6, 192, backdrop(level));
        box(186, 0, 6, 192, backdrop(level));
    }

    private void corners(int x, int y, int radius, int c) {
        for (int dx : new int[] { -1, 1 }) for (int dy : new int[] { -1, 1 }) {
            int a = x + (dx < 0 ? -radius : radius - 1);
            int b = y + (dy < 0 ? -radius : radius - 1);
            box(a, b, 1, 1, c);
            box(a - dx, b, 1, 1, c);
            box(a, b - dy, 1, 1, c);
        }
    }

    // След эха, ловушки и опасности

    private void drawTrail(Game g) {
        // Подсветка показывает только те клетки, которые поймают врагов после пробела.
        for (var entry : g.trail.entrySet()) {
            int i = entry.getKey(), left = entry.getValue() - g.ticks;
            int power = Math.min(100, 25 + left * 3);
            box(x(i), y(i), 12, 12, tint(BLUE, power / 2));
            box(x(i) + 1, y(i) + 1, 10, 10, tint(BLUE, power));
            paint(TRAP_ICON, 0, 0, x(i) + 2, y(i) + 2, tint(ICE, power));
            if (left > TRAP - 10) shade(x(i), y(i), 12, 12, WHITE, (left - TRAP + 10) * 5);
        }
        int color = g.charged ? ICE : BLUE;
        int k = 0;
        for (int p : g.history) {
            if (k++ % 5 != 0) continue;
            // Неподвижный след не должен выглядеть как заряд внутри пустого кольца.
            if (Math.abs(px(p) - px(g.player())) < 5 && Math.abs(py(p) - py(g.player())) < 5) continue;
            box(px(p) - 1, py(p) - 1, 2, 2, color);
        }
        if (g.speedBoost > 0) speedTrail(g);
    }

    private void speedTrail(Game g) {
        // Те же координаты, что у эха, поэтому отпечатки следуют за поворотами.
        for (int back = 10; back >= 5; back -= 5) {
            if (g.history.size() < back) continue;
            int p = g.history.get(g.history.size() - back);
            if (p == g.player()) continue;
            ring(px(p), py(p), tint(MINT, back == 10 ? 36 : 73));
        }
    }

    // Полоска вдоль стены. Глубина отсчитывается от основания, в любом из четырёх направлений.
    private void strip(int i, int normal, int depth, int left, int width, int color) {
        int pos = normal > 0 ? depth : TILE - 1 - depth;
        if (Math.abs(normal) == 1) box(x(i) + pos, y(i) + left, 1, width, color);
        else box(x(i) + left, y(i) + pos, width, 1, color);
    }

    // Кадры spikes.png: строка — сторона стены, столбец — состояние × 10 + длина шипа.
    private void drawSpikes(Hazards.Spikes s) {
        boolean warning = s.age < Hazards.Spikes.RISE;
        int state = warning ? 0 : s.active() ? 1 : 2;
        int side = switch (s.normal) {
            case 1 -> 0;
            case -1 -> 1;
            case WIDTH -> 2;
            default -> 3;
        };
        for (int k = 0; k < s.size; k++) {
            int i = s.at(k);
            draw(TEETH[theme.ordinal()], state * 10 + s.length(), side, x(i) - 1, y(i) - 1);
            if (warning) {
                // Световые риски сходятся к основанию по мере приближения удара.
                int left = 1 + s.age * 4 / Hazards.Spikes.RISE;
                strip(i, s.normal, 10, left, 12 - left * 2, AMBER);
            }
        }
    }

    private void hotTile(Hazards.HotTile t) {
        int a = x(t.cell), b = y(t.cell);
        if (t.active()) {
            shade(a, b, 12, 12, WINE, 85);
            draw(HOT, t.age / 5 % 5, 0, a, b);
        } else {
            corners(a + 6, b + 6, 6, AMBER);
            box(a, b + 10, t.age * 12 / Hazards.WARNING, 2, AMBER);
            text(a + 4, b + 2, "!", AMBER, 1);
        }
    }

    // Красим сразу четыре луча, от внешнего свечения к сердцевине.
    // Диагональ проходит непрерывно через углы соседних клеток.
    private void laserStroke(Hazards.Laser laser, int radius, int color, boolean dashed) {
        int cx = x(laser.origin) + TILE / 2;
        int cy = y(laser.origin) + TILE / 2;
        int spread = (int) Math.round(radius * Math.sqrt(2));
        for (var ray : laser.rays) {
            int dx = ray.dx(), dy = ray.dy();
            for (int d = 0; d < ray.length(); d++) {
                if (dashed && (d + laser.age / 3) % 6 >= 3) continue;
                int a = cx + dx * d - (dx < 0 ? 1 : 0);
                int b = cy + dy * d - (dy < 0 ? 1 : 0);
                if (dx == 0) box(cx - radius, b, radius * 2, 1, color);
                else if (dy == 0) box(a, cy - radius, 1, radius * 2, color);
                else {
                    // Обрезаем только у последней стены, а не каждые 12 пикселей.
                    int end = ray.length() - d - 1;
                    int above = dy < 0 ? Math.min(spread, end) : spread;
                    int below = dy > 0 ? Math.min(spread, end) : spread;
                    box(a, b - above, 1, above + below + 1, color);
                }
            }
        }
    }

    private void drawLaser(Hazards.Laser laser) {
        int cx = x(laser.origin) + TILE / 2;
        int cy = y(laser.origin) + TILE / 2;
        if (laser.aiming()) {
            int left = laser.warning - laser.age;
            int glow = left < 36 && left / 4 % 2 == 0 ? PEACH : AMBER;
            laserStroke(laser, 1, 0x73320f, false);
            laserStroke(laser, 1, glow, true);
            corners(cx, cy, 6 + 6 * left / laser.warning, glow);
            corners(cx, cy, 5, AMBER);
            return;
        }
        if (!laser.active()) return;

        // Все темы используют одну геометрию и сохраняют видимое ядро до конца урона.
        int left = Math.min(laser.remaining(), Hazards.Laser.FADE);
        int light = 42 + 58 * left / Hazards.Laser.FADE;
        boolean flash = laser.age - laser.warning < 5;
        int glow = tint(style.beam, light);
        if (flash) laserStroke(laser, 5, tint(glow, 34), false);
        if (left > 9) laserStroke(laser, 4, tint(glow, 52), false);
        if (left > 5) laserStroke(laser, 3, tint(glow, 77), false);
        if (left > 2) laserStroke(laser, 2, glow, false);
        laserStroke(laser, 1, left > 5 ? WHITE : style.core, false);
        if (flash) laserStroke(laser, 2, WHITE, false);
        if (left <= 5) return;
        // На Рифе вдоль луча расходятся пузырьки, в Кузне искры, на Орбите световые кольца.
        if (theme != Level.Theme.CLASSIC) for (var ray : laser.rays) {
            int phase = (laser.age - laser.warning) * 2 % 19;
            for (int d = 6 + phase; d < ray.length() - 4; d += 19) {
                int a = cx + ray.dx() * d, b = cy + ray.dy() * d;
                switch (theme) {
                    case REEF -> corners(a, b, 3, style.core);
                    case FORGE -> {
                        box(a - ray.dy() * 3, b + ray.dx() * 3, 2, 2, style.core);
                        box(a + ray.dy() * 3, b - ray.dx() * 3, 1, 1, WHITE);
                    }
                    case ORBIT -> ring(a, b, style.core);
                }
            }
        }
        corners(cx, cy, 6, WHITE);
    }

    private void hunter(Game g, Hazards.Hunter h) {
        if (!h.visible(g.ticks)) return;
        int p = h.pixel(g.hazards.period(g.wave())), a = px(p), b = py(p);
        if (h.wait > 0 || h.grace > 0) corners(a, b, 6, AMBER);
        if (h.grace > 0) box(a - 5, b + 5, 1 + 9 * h.grace / Hazards.ARRIVAL, 1, AMBER);
        boolean dim = h.wait > 0 && g.ticks / 12 % 2 == 0;
        if (!h.sprinter) {
            bug(a, b, dim ? WINE : h.flanker ? 0xff6344 : RED, h.flanker);
            return;
        }
        int dx = h.dashStep % WIDTH, dy = h.dashStep / WIDTH;
        if (h.aim > 0 || h.running()) {
            // Стрелки на пути рывка не двигаются за игроком.
            for (int k = 1; k <= h.stepsLeft; k++) {
                int cell = h.from + h.dashStep * k;
                int x = x(cell) + 6, y = y(cell) + 6;
                if (Math.abs(x - a) + Math.abs(y - b) < 7) continue;
                int c = h.running() ? 0xbc3c77 : h.aim < 15 ? WHITE : PINK;
                for (int j = -2; j <= 2; j++)
                    box(x - Math.abs(j) * dx + j * dy, y - Math.abs(j) * dy + j * dx, 1, 1, c);
            }
        }
        if (h.aim > 0) corners(a, b, 6 + h.aim / 18, PINK);
        else if (h.running()) {
            for (int k = 5; k < 10; k++) box(a - dx * k - 1, b - dy * k - 1, 2, 2, tint(PINK, 110 - 10 * k));
        }
        jelly(a, b, dim ? WINE : PINK, h.aim > 0, g.ticks);
    }

    // Порядок слоёв арены. След под опасностями, игрок поверх них.
    private void drawArena(Game g) {
        terrain(g.level, g.ticks, g.wave() > 1 ? (g.ticks % WAVE) * 3 : -100);
        drawTrail(g);
        int back = g.returnCell();
        if (back >= 0) ring(x(back) + 6, y(back) + 6, BLUE);
        // При совпадении клетки возврата и опасности видны и ободок, и источник урона.
        for (var t : g.hazards.tiles) hotTile(t);
        if (g.hazards.spikes != null) drawSpikes(g.hazards.spikes);
        if (g.hazards.laser != null) drawLaser(g.hazards.laser);
        if (back >= 0 && g.hazards.dangerous(back)) corners(x(back) + 6, y(back) + 6, 6, ICE);
        for (int i : g.gold) {
            int a = x(i) + 6, b = y(i) + 6;
            item(a, b, (g.ticks / 8 + i) % 5 == 0 ? 2 : 1);
        }
        // Буст покачивается в рамке своего цвета и мигает последние 3 секунды.
        if (g.boostCell >= 0 && (g.boostLeft > 180 || g.ticks / 6 % 2 == 0)) {
            int a = x(g.boostCell) + 6, b = y(g.boostCell) + 6 - g.ticks / 16 % 2;
            corners(a, b, 6 + g.ticks / 10 % 2, g.boostKind == SHIELD ? ICE : MINT);
            draw(BOOSTS, g.boostKind, 0, a - 5, b - 5);
        }
        for (var h : g.hazards.hunters) hunter(g, h);
    }

    // Игрок и эффекты попаданий

    private void drawPlayer(Game g) {
        int a = px(g.player()), b = py(g.player());
        if (g.shield > 0) corners(a, b, 6, g.shield < 30 && g.ticks / 4 % 2 == 0 ? BLUE : ICE);
        int here = cell(g.player());
        var spikes = g.hazards.spikes;
        boolean warning = spikes != null && spikes.age < Hazards.Spikes.RISE && spikes.contains(here);
        for (var t : g.hazards.tiles) if (t.cell == here && !t.active()) warning = true;
        if (warning) {
            corners(a, b, 7, AMBER);
            int top = b < 32 ? b + 8 : b - 15;
            text(a - 1, top + 1, "!", style.background, 1);
            text(a - 2, top, "!", AMBER, 1);
        }
        // Чётная рамка 12×12 и кольцо 8×8 имеют общий центр.
        if (g.armor) draw(ARMOR, g.ticks / 7 % 4, 0, a - 6, b - 6);
        ring(a, b, g.hurt > 29 ? 0xff8989 : WHITE);
        if (g.charged) {
            boolean flash = g.echoFlash > 0 && g.echoFlash / 8 % 2 == 0;
            box(a - 1, b - 1, 2, 2, flash ? WHITE : ICE);
        }
        int turn = g.queuedTurn();
        if (turn != 0) {
            int dx = turn % WIDTH, dy = turn / WIDTH;
            // Маленький указатель подтверждает нажатие до самого поворота.
            for (int k = -1; k <= 1; k++)
                box(a + dx * (5 - Math.abs(k)) + dy * k, b + dy * (5 - Math.abs(k)) + dx * k, 1, 1, MINT);
        }
        if (g.heal > REWARD_FLASH - 60) healing(g, a, b);
        else if (g.rewardTime > 0 && g.hurt < 20) pointsPopup(g, a, b);
    }

    private void pointsPopup(Game g, int a, int b) {
        int left = Math.clamp(x(g.rewardCell) - 2, 7, 166);
        int top = Math.max(18, y(g.rewardCell) - 6 - (42 - g.rewardTime) / 5);
        if (Math.abs(top - b) < 9 && a > left - 5 && a < left + 23) top = b > 154 ? b - 16 : b + 7;
        for (var h : g.hazards.hunters) {
            int p = h.pixel(g.hazards.period(g.wave()));
            if (px(p) > left - 5 && px(p) < left + 23 && Math.abs(py(p) - top - 3) < 9) return;
        }
        String label = "+" + g.reward;
        for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++)
            text(left + dx, top + dy, label, BLACK, 1);
        text(left, top, label, g.reward == CATCH_POINTS ? ICE : style.item, 1);
    }

    // Сердце всплывает за секунду. У верхней стены переносим его под кольцо.
    private void healing(Game g, int a, int b) {
        int age = REWARD_FLASH - g.heal;
        int rise = age * (120 - age) / 500;
        int top = b < 42 ? b + 15 - rise : b - 15 - rise;
        int left = Math.clamp(a - 4, 14, 170);
        int power = Math.min(100, (60 - age) * 6);
        int color = age < 7 ? WHITE : tint(MINT, power);
        for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++)
            paint(HEART, 0, 0, left + dx, top + dy, BLACK);
        paint(HEART, 0, 0, left, top, color);
        for (int side : new int[] { -1, 1 }) {
            int x = left + 4 + side * (7 + rise / 2);
            int y = top + 3 + side * (3 - age / 6);
            int size = age < 30 ? 1 : 0;
            box(x - size, y, size * 2 + 1, 1, color);
            box(x, y - size, 1, size * 2 + 1, color);
        }
    }

    private void impact(Game g, int age) {
        int x = px(g.hitPixel), y = py(g.hitPixel);
        // Частицы расходятся от места попадания, пока кольцо уже может уходить.
        if (age < 10) shade(6, 16, 180, 160, RED, 22 - age * 2);
        int glow = tint(RED, 100 - age * 2);
        for (int k = 0; k < 3; k++) {
            int opacity = (36 - age) * (3 - k) / 2;
            shade(6 + k * 2, 16, 2, 160, RED, opacity);
            shade(184 - k * 2, 16, 2, 160, RED, opacity);
            shade(6, 16 + k * 2, 180, 2, RED, opacity);
            shade(6, 174 - k * 2, 180, 2, RED, opacity);
        }
        if (age < 18) corners(x, y, 5 + age, age < 5 ? WHITE : glow);
        for (int i = 0; i < 12; i++) {
            double angle = i * Math.PI / 6.0;
            int r = 5 + age * (i % 3 + 2) / 3;
            int px = x + (int) Math.round(Math.cos(angle) * r);
            int py = y + (int) Math.round(Math.sin(angle) * r) + age * age / 130;
            int size = age < 12 ? 2 : 1;
            box(px, py, size, size, i % 3 == 0 && age < 10 ? WHITE : glow);
        }
    }

    // Щит принял удар: голубая рамка расходится, осколки летят в восемь сторон.
    private void guardBreak(Game g, int age) {
        int x = px(g.hitPixel), y = py(g.hitPixel);
        if (age < 18) corners(x, y, 7 + age, age < 6 ? WHITE : ICE);
        int[][] ways = { { 1, 0 }, { 1, 1 }, { 0, 1 }, { -1, 1 }, { -1, 0 }, { -1, -1 }, { 0, -1 },
                { 1, -1 } };
        int r = 7 + age * 2 / 3, size = age < 20 ? 2 : 1;
        for (int[] w : ways)
            box(x + w[0] * r - size / 2, y + w[1] * r - size / 2, size, size, age < 8 ? WHITE : ICE);
    }

    // Смена волны и показатели забега

    private boolean waveBannerVisible(Game g) {
        int top = g.bannerTop ? 34 : 133;
        return g.wave() > 1 && g.ticks % WAVE < 84 && Math.abs(py(g.player()) - top - 11) >= 22;
    }

    private void waveBanner(Game g) {
        if (!waveBannerVisible(g)) return;
        int t = g.ticks % WAVE;
        int y = g.bannerTop ? 34 : 133;
        int width = Math.min(54, Math.min(t + 1, 84 - t) * 5);
        int color = g.heal > 0 ? MINT : style.secondary;
        shade(96 - width, y, 2 * width, 23, style.background, 77);
        box(96 - width, y, 2 * width, 1, color);
        box(96 - width, y + 22, 2 * width, 1, color);
        if (width < 54) return;
        for (int k = 0; k < 3; k++) {
            box(45 + k * 3, y + 4, 2, 5, k <= t / 12 % 3 ? color : style.shadow);
            box(145 - k * 3, y + 4, 2, 5, k <= t / 12 % 3 ? color : style.shadow);
        }
        center(y + 3, say("ВОЛНА ", "WAVE ") + two(g.wave()), WHITE, 1);
        String label = switch (g.wave()) {
            case 2 -> say("ЛАЗЕРЫ + / X", "LASERS + / X");
            case 3 -> say("ГОРЯЧИЕ КЛЕТКИ", "HOT TILES");
            case 4 -> say("РЫВОК ДО СТЕНЫ", "JELLY DASH");
            default -> waveReward(g);
        };
        center(y + 12, label, color, 1);
    }

    private String waveReward(Game g) {
        if (g.heal > 0 && g.echoFlash > 0) return say("+1 ЖИЗНЬ И ЭХО", "+1 LIFE AND ECHO");
        if (g.heal > 0) return say("+1 ЖИЗНЬ", "+1 LIFE");
        if (g.echoFlash > 0) return say("ЭХО ЗАРЯЖЕНО", "ECHO CHARGED");
        return say("ВРАГОВ - ", "ENEMIES - ") + g.hazards.hunters.size();
    }

    private void hearts(Game g) {
        for (int i = 0; i < MAX_LIVES; i++) {
            int x = 6 + i * 11;
            if (g.hurt > 0 && i == g.lives) {
                paint(HEART, 1, 0, x, 4, tint(RED, 25 + 2 * g.hurt));
            } else if (g.heal > 0 && i == g.lives - 1) {
                // Новое сердце заполняется снизу вверх, подпрыгивает и становится золотым.
                int age = REWARD_FLASH - g.heal;
                int lift = Math.max(0, 2 - Math.abs(age - 30) / 4);
                int color = age < 24 ? MINT : age < 32 ? WHITE : age < 76 ? MINT : style.main;
                paint(HEART, 0, 0, x, 4 - lift, style.panel);
                paintBottom(HEART, x, 4 - lift, color, 1 + age / 3);
            } else {
                int color = i >= g.lives ? style.panel : g.hurt > 30 ? PEACH : style.main;
                paint(HEART, 0, 0, x, 4, color);
            }
        }
    }

    private void hud(Game g) {
        box(0, 0, 192, 16, style.background);
        box(0, 176, 192, 16, style.background);
        hearts(g);
        if (g.shield > 0 && !g.lost()) box(6, 13, 30 * g.shield / PROTECTION, 1, ICE);
        item(45, 8, 0);
        text(52, 4, "" + g.score(), style.item, 1);
        if (g.combo > 0) {
            text(94, 4, "X" + g.combo, style.main, 1);
            box(92, 13, 15 * g.comboLeft / COMBO, 1, style.main);
        }
        // Каждый значок занимает 10 пикселей. Между ними 3, до обычного таймера ещё 7.
        if (g.armor) draw(BOOSTS, SHIELD, 0, 111, 3);
        if (g.speedBoost > 0 && (g.speedBoost > 60 || g.ticks / 4 % 2 == 0)) draw(BOOSTS, SPEED, 0, 124, 3);
        if (g.speedBoost > 0) box(124, 13, 9 * g.speedBoost / SPEED_TIME + 1, 1, MINT);
        String timer = time(g.ticks);
        text(171 - timer.length() * 6, 4, timer, WHITE, 1);
        box(177, 3, 3, 9, WHITE);
        box(183, 3, 3, 9, WHITE);
        int edge = g.hurt > 0 ? RED : tint(accent(g.level), 74);
        if (g.wave() > 1 && g.ticks % WAVE < 90 && g.hurt == 0) edge = ICE;
        box(6, 15, 180, 1, edge);
        box(6, 176, 180, 1, style.panel);
        box(6, 175, 180 * (g.ticks % WAVE) / WAVE, 2, edge);
        text(6, 181, say("ВОЛНА ", "WAVE ") + two(g.wave()), WHITE, 1);
        status(g);
    }

    private void status(Game g) {
        var l = g.hazards.laser;
        if (l != null && l.aiming()) {
            int tenths = (l.warning - l.age + 5) / 6;
            String type = l.diagonal ? "X" : "+";
            text(68, 181, say("ЛАЗЕР ", "LASER ") + type + " " + tenths / 10 + "." + tenths % 10 + say(" С", " S"), AMBER, 1);
            box(158, 182, 27, 5, style.panel);
            box(158, 182, 27 * (l.warning - l.age) / l.warning, 5, AMBER);
        } else if (l != null && l.active()) text(70, 181, say("ЛАЗЕР - УДАР", "LASER FIRING"), style.core, 1);
        else if (g.guardHit > 0) text(64, 181, say("ЩИТ ПОГЛОТИЛ УДАР", "SHIELD BLOCKED HIT"), ICE, 1);
        else if ((g.heal > 0 || g.echoFlash > 0) && !waveBannerVisible(g)) {
            int color = g.heal > 0 ? MINT : ICE;
            text(68, 181, waveReward(g), color, 1);
        } else if (g.hurt > 0) {
            int tenths = (g.shield + 5) / 6;
            text(62, 181, say("-1 ЖИЗНЬ", "-1 LIFE"), RED, 1);
            if (!g.lost()) text(114, 181, say("ЗАЩИТА ", "SAFE ") + tenths / 10 + "." + tenths % 10 + say(" С", " S"), ICE, 1);
        } else if (g.boostFlash > 0) {
            boolean shieldBoost = g.boostKind == SHIELD;
            text(64, 181, shieldBoost ? say("ЩИТ - НА 1 УДАР", "SHIELD - ONE HIT")
                    : say("СКОРОСТЬ X1.5 - 5 С", "SPEED X1.5 - 5 S"),
                    shieldBoost ? ICE : MINT, 1);
        } else if (g.boostCell >= 0 && g.boostLeft > BOOST_LIFE - 120) {
            boolean shieldBoost = g.boostKind == SHIELD;
            text(64, 181, shieldBoost ? say("НА ПОЛЕ - ЩИТ", "SHIELD SPAWNED")
                    : say("НА ПОЛЕ - УСКОРЕНИЕ", "SPEED BOOST SPAWNED"), shieldBoost ? ICE : MINT, 1);
        } else if (g.ticks == 0) text(66, 181, say("WASD - НАЖМИ РАЗ", "TAP WASD TO MOVE"), style.main, 1);
        else if (g.canRewind())
            text(70, 181, g.charged ? say("ПРОБЕЛ - ЛОВУШКА", "SPACE - TRAP")
                    : say("ПРОБЕЛ - ВОЗВРАТ", "SPACE - REWIND"), g.charged ? ICE : style.muted, 1);
        else {
            text(70, 181, say("ЭХО", "ECHO"), ICE, 1);
            box(96, 182, 88, 5, style.panel);
            box(96, 182, 88 * g.history.size() / DELAY, 5, g.charged ? ICE : BLUE);
        }
    }

    public void play(Game g) {
        drawArena(g);
        if (g.hurt > 0) impact(g, 36 - g.hurt);
        if (g.guardHit > 0) guardBreak(g, 36 - g.guardHit);
        drawPlayer(g);
        waveBanner(g);
        hud(g);
        if (g.ticks == 0) {
            // У заголовка и подсказок нет подложки. Тонкий контур идёт только вдоль букв.
            String title = name(theme);
            int left = 97 - title.length() * 6;
            outlined(left, 18, title, style.main, 2);
            paint(MARKS, 0, 0, left - 15, 24, style.main);
            paint(MARKS, 1, 0, SIZE - left + 6, 24, style.main);
            // У всех четырёх карт здесь открытый коридор. Две подсказки стоят в один ряд.
            bug(46, 168, RED, false);
            outlined(54, 165, say("БЕГИ", "DODGE"), WHITE, 1);
            box(88, 164, 1, 9, style.shadow);
            item(98, 168, 0);
            outlined(106, 165, say("СОБИРАЙ", "COLLECT"), style.item, 1);
        }
    }

    private void outlined(int x, int y, String label, int color, int scale) {
        for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++)
            if (dx != 0 || dy != 0) text(x + dx, y + dy, label, style.background, scale);
        text(x, y, label, color, scale);
    }

    public void defeat(Game g, int age) {
        drawArena(g);
        impact(g, age);
        hud(g);
        if (age > 12) shade(0, 0, SIZE, SIZE, style.background, (age - 12) * 8);
    }

    // Пауза и обратный отсчёт

    // Горизонтальная линия раскрывается в меню со срезанными пиксельными углами.
    private void pausePanel(int middle, int width, int height) {
        int x = (SIZE - width) / 2, y = middle - height / 2;
        int cut = width == SIZE ? 0 : Math.min(2, height / 2);
        box(x + cut, y, width - cut * 2, height, style.main);
        box(x, y + cut, width, height - cut * 2, style.main);
    }

    public void paused(int age, int selected, boolean saved) {
        scanlines(Math.min(100, (age + 1) * 8), Math.max(0, 8 - age / 2));
        if (age < 9) return;
        int t = Math.clamp(24 - age, 0, 10);
        pausePanel(96, 128 + 64 * t * t / 100, 118 - 116 * t * t / 100);
        if (t > 0) return;

        center(44, say("ПАУЗА", "PAUSE"), style.background, 2);
        for (int x : new int[] { 46, 138 }) {
            box(x, 46, 3, 10, style.background);
            box(x + 5, 46, 3, 10, style.background);
        }
        for (int y : new int[] { 62, 134 }) {
            box(55, y, 82, 1, style.background);
            for (int x = 40; x <= 52; x += 3) {
                box(x, y, 1, 1, style.background);
                box(191 - x, y, 1, 1, style.background);
            }
        }
        String[] labels = { say("ПРОДОЛЖИТЬ", "RESUME"), say("ЗАНОВО", "RESTART"),
                say("НАСТРОЙКИ", "SETTINGS"), say("ГЛАВНОЕ МЕНЮ", "MAIN MENU") };
        for (int i = 0; i < labels.length; i++) {
            int y = PAUSE_OPTIONS + i * 16;
            if (selected == i) {
                box(40, y, 112, 14, style.background);
                text(45 + clock / 20 % 2, y + 3, ">", style.main, 1);
                text(142 - clock / 20 % 2, y + 3, "<", style.main, 1);
            }
            center(y + 3, labels[i], selected == i ? style.main : style.background, 1);
        }
        center(141, saved ? say("ИГРА СОХРАНЕНА", "GAME SAVED") : say("ОШИБКА ЗАПИСИ", "SAVE ERROR"), saved ? style.background : WINE, 1);
    }

    public void countdown(Game g, int age) {
        // Плашка уходит от игрока, чтобы до старта были видны ближайшие опасности.
        int target = py(g.player()) >= 96 ? 71 : 121;
        int t = Math.max(0, 10 - age);
        if (t > 0) scanlines(t * 10, t / 2);
        int middle = target + (96 - target) * t * t / 100;
        int height = 22 + 96 * t * t / 100, width = SIZE - 64 * t * t / 100;
        box((SIZE - width) / 2, middle - height / 2 - 1, width, height + 2, style.background);
        pausePanel(middle, width, height);
        center(middle - 7, "" + ((Main.COUNTDOWN - age + 59) / 60), style.background, 2);
    }

    // На экране итогов меняются только числа для показа. Счёт уже записан в SQLite.
    record Tally(int time, int gems, int traps) {
        static final int START = 12, STEP = 24, END = START + 3 * STEP;

        private static int count(int points, int age) {
            int progress = Math.clamp(age, 0, STEP);
            return (int) ((long) points * progress / STEP);
        }

        static Tally at(Game g, int age) {
            int elapsed = age - START;
            return new Tally(count(g.survivalPoints(), elapsed),
                    count(g.gemPoints(), elapsed - STEP),
                    count(g.trapPoints(), elapsed - 2 * STEP));
        }

        int total() { return time + gems + traps; }
    }

    // Верхняя и нижняя ленты разъезжаются и продолжают бежать навстречу друг другу.
    private void resultBorder(int y, int age, int direction) {
        int offset = age / 3 * direction;
        box(12, y, 168, 6, style.panel);
        for (int x = 12; x < 180; x++) {
            int distance = Math.abs(x - 96);
            boolean shine = Math.floorMod(distance - age, 104) < 7;
            for (int row = 0; row < 5; row++) {
                if (Math.floorMod(x + direction * row - offset, 10) >= 5) continue;
                int color = shine ? WHITE : row < 4 ? style.main : style.shadow;
                box(x, y + row, 1, 1, color);
            }
        }
        for (int x : new int[]{8, 182}) box(x, y, 2, 6, style.main);
    }

    private void lossTitle(Game g, int age) {
        paint(MARKS, 0, 0, 6, 6, style.main, 2);
        paint(MARKS, 1, 0, 168, 6, style.main, 2);
        center(5, name(theme) + say(" / ВОЛНА ", " / WAVE ") + two(g.wave()), WHITE, 1);
        String label = say("ПОРАЖЕНИЕ", "YOU LOSE");
        int x = (SIZE - (label.length() * 6 - 1) * 3) / 2 - 1;
        int open = Math.min(20, age * 2);
        // Светлый кант и объёмное основание повторяют начертание логотипа.
        text(x + 3, 32, label, style.panel, 3);
        for (int i = 2; i > 0; i--) text(x + i, 29 + i, label, style.shadow, 3);
        text(x, 27, label, WHITE, 3);
        text(x, 28, label, style.main, 3);
        if (open < 20) {
            box(8, 18, 176, 21 - open, style.background);
            box(8, 39 + open, 176, 21 - open, style.background);
        }
        resultBorder(37 - open, age, 1);
        resultBorder(39 + open, age, -1);
    }

    private void scoreRow(int y, String title, String amount, int points, int color, int age) {
        boolean active = age >= 0 && age < Tally.STEP;
        text(32, y, title, active ? color : WHITE, 1);
        text(117 - amount.length() * 6, y, amount, style.muted, 1);
        String value = "+" + points;
        text(174 - value.length() * 6, y, value, age < 0 ? style.panel : color, 1);
        if (active) box(32, y + 8, 142 * age / Tally.STEP, 1, tint(color, 65));
    }

    private void clockIcon(int x, int y, int color) {
        ring(x, y, color);
        box(x, y - 2, 1, 3, color);
        box(x, y, 2, 1, color);
    }

    private void scoreBreakdown(Game g, int age) {
        Tally tally = Tally.at(g, age);
        String total = String.valueOf(tally.total());
        int padding = String.valueOf(g.score()).length() - total.length();
        String label = say("ОЧКИ ", "SCORE ") + " ".repeat(Math.max(0, padding)) + total;
        int color = age >= Tally.END && age < Tally.END + 6 ? WHITE : style.main;
        center(72, label, color, label.length() <= 14 ? 2 : 1);
        int elapsed = age - Tally.START;
        clockIcon(22, 98, WHITE);
        item(22, 110, 0);
        paint(TRAP_ICON, 0, 0, 18, 118, style.secondary);
        scoreRow(94, say("ВРЕМЯ", "TIME"), time(g.ticks), tally.time(), WHITE, elapsed);
        scoreRow(106, itemNames(), "" + g.gems, tally.gems(), style.item, elapsed - Tally.STEP);
        scoreRow(118, say("ПОЙМАНО", "TRAPPED"), "" + g.catches, tally.traps(), style.secondary, elapsed - 2 * Tally.STEP);
    }

    private void personalBests(Database.Stats stats, boolean newScore, boolean newTime, int age) {
        boolean record = newScore || newTime;
        String label = say("РЕКОРДЫ КАРТЫ", "MAP RECORDS");
        if (newScore && newTime) label = say("ДВА НОВЫХ РЕКОРДА!", "TWO NEW RECORDS!");
        else if (newScore) label = say("НОВЫЙ РЕКОРД ОЧКОВ!", "NEW HIGH SCORE!");
        else if (newTime) label = say("НОВЫЙ РЕКОРД ВРЕМЕНИ!", "NEW BEST TIME!");
        int color = record ? style.main : style.muted;
        int line = (SIZE - label.length() * 6) / 2 - 22;
        box(16, 136, line, 1, color);
        box(176 - line, 136, line, 1, color);
        center(133, label, record && age >= Tally.END && age < Tally.END + 9 ? WHITE : color, 1);
        String best = "" + stats.bestScore(), longest = time(stats.longest());
        int left = (SIZE - (best.length() + longest.length()) * 6 - 46) / 2;
        item(left + 4, 150, 0);
        text(left + 13, 146, best, newScore ? style.main : style.muted, 1);
        int next = left + 33 + best.length() * 6;
        clockIcon(next + 4, 150, newTime ? style.secondary : style.muted);
        text(next + 13, 146, longest, newTime ? style.secondary : style.muted, 1);
    }

    static int resultButton(int x, int y) {
        if (y < 159 || y >= 190) return -1;
        if (x >= 16 && x < 93) return 0;
        if (x >= 99 && x < 176) return 1;
        return -1;
    }

    private void resultButtons(int selected) {
        for (int i = 0; i < 2; i++) {
            int left = i == 0 ? 16 : 99;
            boolean picked = selected == i;
            int ink = picked ? style.background : WHITE;
            box(left, 160, 77, 16, picked ? style.main : style.panel);
            String label = i == 0 ? say("ЕЩЁ РАЗ", "RETRY") : say("В МЕНЮ", "MENU");
            text(left + 39 - label.length() * 3, 164, label, ink, 1);
            if (picked) {
                text(left + 6, 164, ">", ink, 1);
                text(left + 66, 164, "<", ink, 1);
            }
            String key = i == 0 ? "R" : "ESC";
            if (picked) key += " / ENTER";
            text(left + 39 - key.length() * 3, 181, key, picked ? style.main : style.muted, 1);
        }
    }

    public void result(Game g, Database.Stats stats, boolean newScore, boolean newTime, int age,
            int selected) {
        scenery();
        lossTitle(g, age);
        scoreBreakdown(g, age);
        personalBests(stats, newScore, newTime, age);
        resultButtons(selected);
    }

    /** Кнопка окна выхода под курсором: 0 — НЕТ, 1 — ДА, -1 — мимо. */
    static int quitButton(int x, int y) {
        if (y < QUIT_BUTTONS || y >= QUIT_BUTTONS + 14) return -1;
        if (x >= 36 && x < 90) return 0;
        if (x >= 102 && x < 156) return 1;
        return -1;
    }

    // Окно «Выйти из игры?» в стиле паузы: плашка карты раскрывается за 6 кадров.
    public void quit(int age, int choice, boolean saved) {
        int dim = Math.min(70, (age + 1) * 12);
        shade(0, 0, SIZE, SIZE, style.background, dim);
        if (margins() != null) background.shade(0, 0, background.width, background.height, style.background, dim);
        int t = Math.max(0, 6 - age);
        pausePanel(96, 148, 92 - 80 * t / 6);
        if (t > 0) return;
        center(57, say("ВЫЙТИ", "QUIT"), style.background, 2);
        center(74, say("ИЗ ИГРЫ?", "THE GAME?"), style.background, 2);
        box(52, 93, 88, 1, style.background);
        center(99, saved ? say("ПРОГРЕСС СОХРАНЁН", "PROGRESS SAVED") : say("ОШИБКА ЗАПИСИ", "SAVE ERROR"), saved ? style.background : WINE, 1);
        String[] labels = { say("НЕТ", "NO"), say("ДА", "YES") };
        for (int i = 0; i < 2; i++) {
            int left = i == 0 ? 36 : 102, y = QUIT_BUTTONS;
            boolean picked = i == choice;
            if (picked) {
                box(left, y, 54, 14, style.background);
                text(left + 4 + clock / 20 % 2, y + 3, ">", style.main, 1);
                text(left + 45 - clock / 20 % 2, y + 3, "<", style.main, 1);
            } else {
                box(left, y, 54, 1, style.background);
                box(left, y + 13, 54, 1, style.background);
            }
            text(left + 27 - labels[i].length() * 3, y + 3, labels[i], picked ? style.main : style.background, 1);
        }
    }

    /** Короткая подсказка сверху, например как выйти из полного экрана. */
    public void toast(String label) {
        int width = label.length() * 6 + 9;
        shade((SIZE - width) / 2, 0, width, 11, style.background, 85);
        box((SIZE - width) / 2, 10, width, 1, style.main);
        center(2, label, style.main, 1);
    }
}
