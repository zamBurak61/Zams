package com.zamburak.zams;

import android.graphics.Color;

/** The app's colors, matching the Zam's web app in light and dark. */
final class Pal {
    private static final String[] CL = {"#2F5BEA", "#D2601A", "#1E8757", "#8740CF", "#C6344A", "#127B89", "#9E7908", "#5B6878", "#C93A9A", "#8A5A35", "#5E8E12", "#2A2F37"};
    private static final String[] CD = {"#7C9BFF", "#F29A5C", "#5CC795", "#B98AF0", "#F07A8B", "#4FC2D0", "#E2BB4A", "#9AA7B6", "#F28AD4", "#C4A086", "#AAD65E", "#E4E8ED"};

    final boolean dark;
    final int bg, ink, muted, line, accent, warn, danger;

    Pal(boolean dark) {
        this.dark = dark;
        bg = Color.parseColor(dark ? "#161D26" : "#FFFFFF");
        ink = Color.parseColor(dark ? "#E5EAF0" : "#16202B");
        muted = Color.parseColor(dark ? "#94A1AF" : "#5D6A78");
        line = Color.parseColor(dark ? "#28323E" : "#E3E8EE");
        accent = Color.parseColor(dark ? "#7F98FF" : "#2747C9");
        warn = Color.parseColor(dark ? "#F0A060" : "#B4541A");
        danger = Color.parseColor(dark ? "#F27689" : "#B42339");
    }

    int cat(Data data, String catId) {
        String tok = data.colorOf(catId);
        int i = 7;
        if (tok != null && tok.length() >= 2 && tok.charAt(0) == 'c') {
            try {
                int n = Integer.parseInt(tok.substring(1)) - 1;
                if (n >= 0 && n < CL.length) i = n;
            } catch (NumberFormatException ignored) { }
        }
        return Color.parseColor(dark ? CD[i] : CL[i]);
    }

    static int withAlpha(int color, int percent) {
        return Color.argb(Math.round(255 * Math.max(0, Math.min(100, percent)) / 100f), Color.red(color), Color.green(color), Color.blue(color));
    }
}
