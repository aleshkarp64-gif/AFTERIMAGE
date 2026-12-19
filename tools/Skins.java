import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import javax.imageio.ImageIO;

/** Исходные пиксельные рисунки. Запуск из v2 командой java tools/Skins.java.
 * Готовые PNG включены в игру. Пользовательские текстуры «Контура» не меняются. */
class Skins {
    static final Path OUT = Path.of("resources/textures");
    static final String[] NAMES = {"reef", "forge", "orbit"};
    static final String[][] ITEMS = {
        // Пузырёк с бликом, полупрозрачный на вид благодаря тёмной середине.
        {"..2333..", ".345112.", "34511112", "35111112", "31111112", "21111123", ".211123.", "..2333.."},
        // Искра с двумя языками огня.
        {"....3...", "...33...", ".3.343..", ".334433.", "23445432", "23455432", ".234432.", "..2222.."},
        // Четырёхлучевая звезда с маленькими боковыми лучами.
        {"...33...", ".2.44.2.", "..2442..", "33455433", "33455433", "..2442..", ".2.44.2.", "...33..."}
    };
    static final int[][] INKS = {
        {0x095669, 0x17acc6, 0x62faff, 0xb4ffef, 0xffffff},
        {0x982002, 0xff6310, 0xffac25, 0xffed72, 0xffffe3},
        {0x512b93, 0x9760df, 0xe49bff, 0xffd8ff, 0xffffff}
    };
    static final int[][] STEEL = {
        {0x123083, 0x215ddb, 0x3baaff, 0x94e7ff, 0xecffff},
        {0x841f04, 0xea4314, 0xff811d, 0xffd468, 0xfff4cf},
        {0x451583, 0x8e2aea, 0xd155ff, 0xf5a3ff, 0xffeeff}
    };
    static final int[] WARN = {0x763609, 0xd6701f, 0xff9c32, 0xffce78, 0xffebb8};

    static void items() throws IOException {
        BufferedImage sheet = new BufferedImage(24, 24, BufferedImage.TYPE_INT_ARGB);
        for (int theme = 0; theme < 3; theme++) for (int frame = 0; frame < 3; frame++) {
            for (int y = 0; y < 8; y++) for (int x = 0; x < 8; x++) {
                int ink = ITEMS[theme][y].charAt(x) - '1';
                if (ink < 0) continue;
                if (frame == 2 && (x + y == 5 || x + y == 6)) ink = Math.min(4, ink + 1);
                if (theme == 0 && frame == 2 && x == 5 && y == 5) ink = 3;
                if (theme == 1 && frame == 2 && x == 4 && y == 0) continue;
                sheet.setRGB(frame * 8 + x, theme * 8 + y, 0xff000000 | INKS[theme][ink]);
            }
        }
        ImageIO.write(sheet, "png", OUT.resolve("items.png").toFile());
    }

    // Рельеф вдоль 12 пикселей одной стены. 9 — полностью выдвинутый зубец.
    static final int[][] TEETH = {
        {1, 4, 7, 4, 2, 6, 9, 5, 2, 5, 7, 2},
        {1, 6, 8, 9, 8, 3, 3, 8, 9, 8, 6, 1},
        {2, 3, 4, 5, 7, 9, 9, 7, 5, 4, 3, 2}
    };

    static void spikes(int theme) throws IOException {
        BufferedImage sheet = new BufferedImage(420, 56, BufferedImage.TYPE_INT_ARGB);
        for (int state = 0; state < 3; state++) for (int len = 0; len < 10; len++) {
            int[] palette = state == 0 ? WARN : STEEL[theme];
            for (int i = 0; i < 12; i++) {
                int height = (TEETH[theme][i] * len + 8) / 9;
                for (int d = 0; d < height; d++) {
                    int ink = d == height - 1 ? (d >= 6 ? 4 : 3) : 1;
                    if (theme == 0 && (i == 2 || i == 6 || i == 10) && d < height - 1) ink = 2;
                    if (theme == 1 && d < height - 1) ink = (i + d / 2) % 4 == 0 ? 0 : 2;
                    if (theme == 2 && d < height - 1) ink = Math.abs(2 * i - 11) <= 1 ? 3 : d % 3 == 0 ? 0 : 1;
                    if (d == 0) ink = i % 3 == 0 ? 3 : 1;
                    if (state == 2) ink = Math.max(0, ink - 2);
                    int base = 14 * (state * 10 + len) + 1;
                    int rgb = 0xff000000 | palette[ink];
                    sheet.setRGB(base + d, 1 + i, rgb);
                    sheet.setRGB(base + 11 - d, 15 + i, rgb);
                    sheet.setRGB(base + i, 29 + d, rgb);
                    sheet.setRGB(base + i, 43 + 11 - d, rgb);
                }
            }
        }
        ImageIO.write(sheet, "png", OUT.resolve("spikes-" + NAMES[theme] + ".png").toFile());
    }

    public static void main(String[] args) throws IOException {
        items();
        for (int i = 0; i < 3; i++) spikes(i);
    }
}
