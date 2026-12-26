package com.example.timeguard;

import android.content.Context;

final class Theme {
    final String name;
    final boolean dark, grid;
    final int bg, card, text, muted, line, accent;

    private Theme(String name, boolean dark, boolean grid, int bg, int card,
                  int text, int muted, int line, int accent) {
        this.name = name; this.dark = dark; this.grid = grid;
        this.bg = bg; this.card = card; this.text = text;
        this.muted = muted; this.line = line; this.accent = accent;
    }

    static final Theme[] ALL = {
        new Theme("T-Filed Dark", true, false, 0xFF000000, 0xFF111111,
                0xFFF2F2F2, 0xFF8A8A8A, 0xFF2A2A2A, 0xFFD71921),
        new Theme("T-Filed Light", false, false, 0xFFE9E9E7, 0xFFFFFFFF,
                0xFF0B0B0B, 0xFF6E6E6E, 0xFFD0D0CD, 0xFFD71921),
        new Theme("Paper Light", false, true, 0xFFF3EEE2, 0xFFFBF7EC,
                0xFF2B2822, 0xFF7C7465, 0xFFD8CFBB, 0xFFC4512D),
        new Theme("Paper Dark", true, true, 0xFF1C1A17, 0xFF26231F,
                0xFFE9E1CF, 0xFF978E7D, 0xFF3A352E, 0xFFE07A4F),
    };

    static int index(Context c) {
        int i = Config.prefs(c).getInt("theme", 0);
        return i >= 0 && i < ALL.length ? i : 0;
    }

    static Theme get(Context c) { return ALL[index(c)]; }
}
