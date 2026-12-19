package ui;

import javafx.scene.image.*;
import java.io.*;
import java.util.*;

/** Игровая сетка 192 × 192. У фона меню сетка может быть шире и выше. */
public class Pixels {
    public static final int SIZE = 192;
    protected static final int BLACK = 0x000000, WHITE = 0xffffff, YELLOW = 0xfbff00,
            OLIVE = 0xb9bd00, BLUE = 0x5566ff, ICE = 0x79c6ff, RED = 0xff2020,
            DARK = 0x272736, GRAY = 0xaaaac1, WINE = 0x620c1b;
    final int width, height;
    private final int[] pixels;
    private final WritableImage image;

    public Pixels() { this(SIZE, SIZE); }

    Pixels(int width, int height) {
        this.width = width;
        this.height = height;
        pixels = new int[width * height];
        image = new WritableImage(width, height);
    }

    /** Под кнопками и за краями меню должен быть один и тот же кадр фона. */
    protected void copyCenter(Pixels source) {
        int x = (source.width - width) / 2, y = (source.height - height) / 2;
        for (int j = 0; j < height; j++)
            System.arraycopy(source.pixels, (y + j) * source.width + x, pixels, j * width, width);
    }

    /** Картинка из resources/textures. Её можно разрезать на одинаковые кадры. */
    protected static final class Sheet {
        final int frameWidth, frameHeight, width;
        final int[] argb;

        Sheet(String name, int frameWidth, int frameHeight) {
            try (InputStream in = Pixels.class.getResourceAsStream("/textures/" + name + ".png")) {
                if (in == null) throw new IllegalStateException("Нет текстуры " + name + ".png");
                Image png = new Image(in);
                width = (int) png.getWidth();
                int height = (int) png.getHeight();
                argb = new int[width * height];
                png.getPixelReader().getPixels(0, 0, width, height, PixelFormat.getIntArgbInstance(), argb, 0,
                        width);
            } catch (IOException ex) {
                throw new UncheckedIOException(ex);
            }
            this.frameWidth = frameWidth;
            this.frameHeight = frameHeight;
        }

        Sheet(int width, int height, int[] argb) {
            this.frameWidth = this.width = width;
            this.frameHeight = height;
            this.argb = argb;
        }

        // Одноцветные участки меняют палитру, прозрачные пиксели остаются прозрачными.
        Sheet recolor(java.util.function.IntUnaryOperator palette) {
            int[] copy = argb.clone();
            for (int i = 0; i < copy.length; i++)
                if (copy[i] >>> 24 != 0) copy[i] = 0xff000000 | palette.applyAsInt(copy[i] & 0xffffff);
            return new Sheet(width, copy.length / width, copy);
        }
    }

    // Буквы шрифта идут в font.png в том же порядке, что в этой строке.
    static final String LETTERS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789:.-/!?+<>АБВГДЕЁЖЗИЙКЛМНОПРСТУФХЦЧШЩЪЫЬЭЮЯ";
    private static final Sheet FONT = new Sheet("font", 6, 7);

    protected void box(int x, int y, int w, int h, int color) {
        int left = Math.max(0, x), right = Math.min(width, x + w);
        if (left >= right) return;
        for (int j = Math.max(y, 0); j < Math.min(y + h, height); j++)
            Arrays.fill(pixels, j * width + left, j * width + right, 0xff000000 | color);
    }

    // Полупрозрачный слой сохраняет видимость следа и опасностей под ним.
    protected void shade(int x, int y, int w, int h, int color, int percent) {
        for (int j = Math.max(0, y); j < Math.min(height, y + h); j++) {
            for (int i = Math.max(0, x); i < Math.min(width, x + w); i++) {
                int old = pixels[j * width + i];
                int r = ((old >> 16 & 255) * (100 - percent) + (color >> 16 & 255) * percent) / 100;
                int g = ((old >> 8 & 255) * (100 - percent) + (color >> 8 & 255) * percent) / 100;
                int b = ((old & 255) * (100 - percent) + (color & 255) * percent) / 100;
                pixels[j * width + i] = 0xff000000 | r << 16 | g << 8 | b;
            }
        }
    }

    // В начале паузы смещаем полосы в разные стороны. Затем остаётся тёмная чересстрочная картинка.
    protected void scanlines(int darkness, int shift) {
        for (int y = 0; y < height; y++) {
            int dx = switch (y / 4 % 6) {
                case 1 -> shift;
                case 3 -> -shift;
                case 5 -> shift / 2;
                default -> 0;
            };
            if (dx != 0) {
                int start = y * width;
                System.arraycopy(pixels, start + Math.max(0, -dx), pixels, start + Math.max(0, dx),
                        width - Math.abs(dx));
                box(dx > 0 ? 0 : width + dx, y, Math.abs(dx), 1, BLACK);
            }
            shade(0, y, width, 1, BLACK, y % 2 == 0 ? darkness * 48 / 100 : darkness);
        }
    }

    /** Кадр (column, row) из картинки. Прозрачные пиксели пропускаются. */
    protected void draw(Sheet sheet, int column, int row, int x, int y) {
        copy(sheet, column, row, x, y, -1, 1);
    }

    /** Кадр, увеличенный в scale раз: пиксель картинки становится квадратом scale × scale. */
    protected void draw(Sheet sheet, int column, int row, int x, int y, int scale) {
        copy(sheet, column, row, x, y, -1, scale);
    }

    /** Тот же кадр одним цветом. Так перекрашиваются буквы, кольца и сердца. */
    protected void paint(Sheet sheet, int column, int row, int x, int y, int color) {
        copy(sheet, column, row, x, y, color, 1);
    }

    protected void paint(Sheet sheet, int column, int row, int x, int y, int color, int scale) {
        copy(sheet, column, row, x, y, color, scale);
    }

    /** Заполнение первого кадра снизу, по одной строке. */
    protected void paintBottom(Sheet sheet, int x, int y, int color, int rows) {
        for (int j = Math.max(0, sheet.frameHeight - rows); j < sheet.frameHeight; j++) {
            for (int i = 0; i < sheet.frameWidth; i++) {
                if (sheet.argb[j * sheet.width + i] >>> 24 != 0) box(x + i, y + j, 1, 1, color);
            }
        }
    }

    private void copy(Sheet sheet, int column, int row, int x, int y, int color, int scale) {
        int left = column * sheet.frameWidth, top = row * sheet.frameHeight;
        region(sheet, left, top, sheet.frameWidth, sheet.frameHeight, x, y, color, scale);
    }

    protected void region(Sheet sheet, int left, int top, int w, int h, int x, int y, int color, int scale) {
        for (int j = 0; j < h; j++) {
            for (int i = 0; i < w; i++) {
                int c = sheet.argb[(top + j) * sheet.width + left + i];
                if (c >>> 24 != 0) box(x + i * scale, y + j * scale, scale, scale, color < 0 ? c : color);
            }
        }
    }

    protected void text(int x, int y, String label, int color, int scale) {
        for (int i = 0; i < label.length(); i++) {
            int glyph = LETTERS.indexOf(label.charAt(i));
            if (glyph >= 0) copy(FONT, glyph, 0, x + i * 6 * scale, y, color, scale);
        }
    }

    protected void center(int y, String label, int color, int scale) {
        text((width - (label.length() * 6 - 1) * scale) / 2, y, label, color, scale);
    }

    protected int tint(int rgb, int percent) {
        int r = (rgb >> 16) * percent / 100;
        int g = (rgb >> 8 & 255) * percent / 100;
        return (r << 16) + (g << 8) + (rgb & 255) * percent / 100;
    }

    /** Прозрачный холст для сборки картинки из плиток. */
    protected void clear() { Arrays.fill(pixels, 0); }

    /** Запоминает прямоугольник холста как новую картинку. */
    protected Sheet capture(int x, int y, int w, int h) {
        int[] copy = new int[w * h];
        for (int j = 0; j < h; j++) System.arraycopy(pixels, (y + j) * width + x, copy, j * w, w);
        return new Sheet(w, h, copy);
    }

    // Уменьшаем настоящее поле втрое. Выбираем светлый пиксель, чтобы не пропали тонкие края.
    protected void miniature(Pixels source, int left, int top) {
        for (int y = 0; y < 60; y++) for (int x = 0; x < 60; x++) {
            int color = BLACK, best = 0;
            for (int dy = 0; dy < 3; dy++) for (int dx = 0; dx < 3; dx++) {
                int c = source.pixels[(6 + y * 3 + dy) * source.width + 6 + x * 3 + dx];
                int light = (c >> 16 & 255) + (c >> 8 & 255) + (c & 255);
                if (light > best) {
                    best = light;
                    color = c;
                }
            }
            box(left + x, top + y, 1, 1, color);
        }
    }

    public WritableImage image() {
        image.getPixelWriter().setPixels(0, 0, width, height, PixelFormat.getIntArgbPreInstance(), pixels, 0, width);
        return image;
    }
}
