package com.zamburak.zams;

import android.content.Context;
import android.content.res.Configuration;

import java.util.Set;

/** Per-widget settings chosen on the widget's settings screen. */
final class Opts {
    static final int THEME_AUTO = 0, THEME_LIGHT = 1, THEME_DARK = 2;

    int theme = THEME_AUTO;
    int opacity = 100;          // background opacity in percent
    float scale = 1f;           // text size multiplier
    Set<String> cats = null;    // null = every category

    boolean dark(Context ctx) {
        if (theme == THEME_LIGHT) return false;
        if (theme == THEME_DARK) return true;
        return (ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    boolean allows(Data d, String cat) {
        return cats == null || cats.contains(d.effCat(cat));
    }
}
