package com.example.timeguard;

import android.graphics.Canvas;
import android.graphics.Paint;

/** Own 5x7 dot-matrix glyphs, so no font files are needed. */
final class Dots {
    private static final String CHARS = "0123456789:-+ TIMEGUARD";
    // Each row is 5 bits, left pixel is the highest bit.
    private static final int[][] ROWS = {
        {14,17,19,21,25,17,14}, {4,12,4,4,4,4,14}, {14,17,1,2,4,8,31},
        {31,2,4,2,1,17,14}, {2,6,10,18,31,2,2}, {31,16,30,1,1,17,14},
        {6,8,16,30,17,17,14}, {31,1,2,4,8,8,8}, {14,17,17,14,17,17,14},
        {14,17,17,15,1,2,12},
        {0,12,12,0,12,12,0}, {0,0,0,31,0,0,0}, {0,4,4,31,4,4,0}, {0,0,0,0,0,0,0},
        {31,4,4,4,4,4,4}, {14,4,4,4,4,4,14}, {17,27,21,21,17,17,17},
        {31,16,16,30,16,16,31}, {14,17,16,23,17,17,15}, {17,17,17,17,17,17,14},
        {14,17,17,31,17,17,17}, {30,17,17,30,20,18,17}, {28,18,17,17,17,18,28},
    };

    static float width(String s, float cell) {
        return s.isEmpty() ? 0 : (s.length() * 6 - 1) * cell;
    }

    /** reveal goes 0..1 and lights the dots up in a diagonal wave. */
    static void draw(Canvas c, Paint p, String s, float x, float y, float cell, float reveal) {
        float total = s.length() * 6 + 7;
        for (int i = 0; i < s.length(); i++) {
            int g = CHARS.indexOf(s.charAt(i));
            if (g < 0) continue;
            for (int row = 0; row < 7; row++) {
                for (int col = 0; col < 5; col++) {
                    if ((ROWS[g][row] & (16 >> col)) == 0) continue;
                    float at = (i * 6 + col + row) / total;
                    float k = Math.max(0, Math.min(1, (reveal - at) * 6));
                    if (k > 0) {
                        c.drawCircle(x + (i * 6 + col + .5f) * cell,
                                y + (row + .5f) * cell, cell * .42f * k, p);
                    }
                }
            }
        }
    }
}
