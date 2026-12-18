package ui;

import javafx.scene.image.*;
import java.util.*;

/** Рисуем на сетке 192 × 192, затем увеличиваем картинку без размытия. */
public class Pixels {
    public static final int SIZE = 192;
    protected static final int BLACK=0x000000, WHITE=0xffffff, YELLOW=0xfbff00,
        OLIVE=0xb9bd00, BLUE=0x5566ff, ICE=0x79c6ff, RED=0xff2020,
        DARK=0x272736, GRAY=0xaaaac1, WINE=0x620c1b;
    private final int[] pixels = new int[SIZE * SIZE];
    private final WritableImage image = new WritableImage(SIZE, SIZE);
    private static final Map<Character, int[]> FONT = new HashMap<>();

    // Каждая строка буквы хранится пятью битами. Например, 31 = 11111.
    static {
        String letters = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789:.-/!?+<>";
        int[][] rows = {
            {14,17,17,31,17,17,17},{30,17,17,30,17,17,30},{15,16,16,16,16,16,15},
            {30,17,17,17,17,17,30},{31,16,16,30,16,16,31},{31,16,16,30,16,16,16},
            {15,16,16,23,17,17,15},{17,17,17,31,17,17,17},{31,4,4,4,4,4,31},
            {7,2,2,2,2,18,12},{17,18,20,24,20,18,17},{16,16,16,16,16,16,31},
            {17,27,21,21,17,17,17},{17,25,25,21,19,19,17},{14,17,17,17,17,17,14},
            {30,17,17,30,16,16,16},{14,17,17,17,21,18,13},{30,17,17,30,20,18,17},
            {15,16,16,14,1,1,30},{31,4,4,4,4,4,4},{17,17,17,17,17,17,14},
            {17,17,17,17,17,10,4},{17,17,17,21,21,27,17},{17,17,10,4,10,17,17},
            {17,17,10,4,4,4,4},{31,1,2,4,8,16,31},
            {14,17,19,21,25,17,14},{4,12,4,4,4,4,14},{30,1,1,14,16,16,31},
            {30,1,1,14,1,1,30},{2,6,10,18,31,2,2},{31,16,16,30,1,1,30},
            {14,16,16,30,17,17,14},{31,1,2,4,8,8,8},{14,17,17,14,17,17,14},
            {14,17,17,15,1,1,14},{0,4,4,0,4,4,0},{0,0,0,0,0,6,6},
            {0,0,0,31,0,0,0},{1,1,2,4,8,16,16},{4,4,4,4,4,0,4},
            {14,17,1,6,4,0,4},{0,4,4,31,4,4,0},{2,4,8,16,8,4,2},{8,4,2,1,2,4,8}
        };
        for (int i=0; i<letters.length(); i++) FONT.put(letters.charAt(i), rows[i]);
        // Русские подсказки рисуем тем же пиксельным шрифтом, что и логотип.
        String russian="АБВГДЕЁЖЗИЙКЛМНОПРСТУФХЦЧШЩЪЫЬЭЮЯ";
        int[][] lettersRu={
            {14,17,17,31,17,17,17},{31,16,16,30,17,17,30},{30,17,17,30,17,17,30},
            {31,16,16,16,16,16,16},{6,10,10,10,10,31,17},{31,16,16,30,16,16,31},
            {10,0,31,16,30,16,31},{21,21,21,14,21,21,21},{30,1,1,14,1,1,30},
            {17,17,19,21,25,17,17},{10,4,17,19,21,25,17},{17,18,20,24,20,18,17},
            {7,9,9,9,9,9,17},{17,27,21,21,17,17,17},{17,17,17,31,17,17,17},
            {14,17,17,17,17,17,14},{31,17,17,17,17,17,17},{30,17,17,30,16,16,16},
            {14,17,16,16,16,17,14},{31,4,4,4,4,4,4},{17,17,17,15,1,1,14},
            {4,14,21,21,21,14,4},{17,17,10,4,10,17,17},{18,18,18,18,18,31,1},
            {17,17,17,15,1,1,1},{21,21,21,21,21,21,31},{21,21,21,21,21,31,1},
            {24,8,8,14,9,9,14},{17,17,17,29,21,21,29},{16,16,16,30,17,17,30},
            {14,17,1,7,1,17,14},{18,21,21,29,21,21,18},{15,17,17,15,5,9,17}
        };
        for (int i=0;i<russian.length();i++) FONT.put(russian.charAt(i),lettersRu[i]);
    }

    protected void box(int x, int y, int w, int h, int color) {
        int left = Math.max(0,x), right = Math.min(SIZE,x+w);
        if (left >= right) return;
        for (int j=Math.max(y,0); j<Math.min(y+h,SIZE); j++)
            Arrays.fill(pixels,j*SIZE+left,j*SIZE+right,0xff000000 | color);
    }

    // Полупрозрачный слой сохраняет видимость следа и опасностей под ним.
    protected void shade(int x,int y,int w,int h,int color,int percent) {
        for (int j=Math.max(0,y);j<Math.min(SIZE,y+h);j++) {
            for (int i=Math.max(0,x);i<Math.min(SIZE,x+w);i++) {
                int old=pixels[j*SIZE+i];
                int r=((old>>16&255)*(100-percent)+(color>>16&255)*percent)/100;
                int g=((old>>8&255)*(100-percent)+(color>>8&255)*percent)/100;
                int b=((old&255)*(100-percent)+(color&255)*percent)/100;
                pixels[j*SIZE+i]=0xff000000 | r<<16 | g<<8 | b;
            }
        }
    }

    protected void sprite(int x, int y, int color, int... rows) {
        for (int j=0; j<rows.length; j++) for (int i=0; i<8; i++)
            if ((rows[j] & (128 >> i)) != 0) box(x+i,y+j,1,1,color);
    }

    protected void text(int x, int y, String label, int color, int scale) {
        for (int i=0; i<label.length(); i++) {
            int[] glyph = FONT.get(label.charAt(i));
            if (glyph == null) continue;
            for (int j=0; j<7; j++) for (int k=0; k<5; k++)
                if ((glyph[j] & (16 >> k)) != 0) box(x+(i*6+k)*scale,y+j*scale,scale,scale,color);
        }
    }

    protected void center(int y, String label, int color, int scale) {
        text((SIZE-(label.length()*6-1)*scale)/2,y,label,color,scale);
    }

    protected int tint(int rgb, int percent) {
        int r = (rgb >> 16) * percent / 100;
        int g = (rgb >> 8 & 255) * percent / 100;
        return (r << 16) + (g << 8) + (rgb & 255) * percent / 100;
    }

    public WritableImage image() {
        image.getPixelWriter().setPixels(0,0,SIZE,SIZE,PixelFormat.getIntArgbPreInstance(),pixels,0,SIZE);
        return image;
    }
}
