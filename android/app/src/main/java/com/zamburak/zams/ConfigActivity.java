package com.zamburak.zams;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Settings for one widget: shown when it is added, and again from the widget's long-press menu. */
public class ConfigActivity extends Activity {

    private int widgetId = AppWidgetManager.INVALID_APPWIDGET_ID;
    private Opts o;
    private Data data;
    private LinearLayout root;
    private int ink, muted, surface, line, accentFill;

    private static final String[] THEMES = {"Telefona uy", "Açık", "Koyu"};
    private static final int[] OPACITY = {100, 85, 70, 50};
    private static final String[] OPACITY_L = {"Tam", "%85", "%70", "%50"};
    private static final float[] SCALE = {0.9f, 1f, 1.15f};
    private static final String[] SCALE_L = {"Küçük", "Normal", "Büyük"};

    private final List<CheckBox> catBoxes = new ArrayList<>();

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Bundle ex = getIntent() != null ? getIntent().getExtras() : null;
        if (ex != null) widgetId = ex.getInt(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID);
        setResult(RESULT_CANCELED, new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId));
        if (widgetId == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return; }

        boolean dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        ink = Color.parseColor(dark ? "#E5EAF0" : "#16202B");
        muted = Color.parseColor(dark ? "#94A1AF" : "#5D6A78");
        surface = Color.parseColor(dark ? "#161D26" : "#FFFFFF");
        line = Color.parseColor(dark ? "#28323E" : "#DCE2E9");
        accentFill = Color.parseColor("#2747C9");

        o = Store.opts(this, widgetId);
        data = Data.parse(Store.data(this));

        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(22), dp(36), dp(22), dp(28));
        sv.addView(root, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(sv);
        build();
    }

    private int dp(float v) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics()));
    }

    private TextView text(String s, float sp, boolean bold, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        t.setLineSpacing(0, 1.15f);
        return t;
    }

    private void add(View v, int topDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(topDp);
        root.addView(v, lp);
    }

    private GradientDrawable box(int fill, boolean border) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(10));
        if (border) g.setStroke(dp(1), line);
        return g;
    }

    private void style(Button b, boolean on) {
        b.setTextColor(on ? Color.WHITE : ink);
        b.setBackground(box(on ? accentFill : surface, !on));
    }

    /** A row of buttons where exactly one is selected. */
    private void segmented(String title, String[] labels, int selected, java.util.function.IntConsumer onPick) {
        add(text(title, 15, true, ink), 22);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        List<Button> btns = new ArrayList<>();
        for (int i = 0; i < labels.length; i++) {
            Button b = new Button(this);
            b.setText(labels[i]);
            b.setAllCaps(false);
            b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            b.setStateListAnimator(null);
            b.setMinHeight(dp(44));
            b.setMinimumHeight(dp(44));
            b.setPadding(dp(4), 0, dp(4), 0);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(44), 1f);
            if (i > 0) lp.leftMargin = dp(8);
            row.addView(b, lp);
            btns.add(b);
            final int idx = i;
            b.setOnClickListener(v -> {
                for (int j = 0; j < btns.size(); j++) style(btns.get(j), j == idx);
                onPick.accept(idx);
            });
            style(b, i == selected);
        }
        add(row, 8);
    }

    private static int indexOf(int[] arr, int v) { for (int i = 0; i < arr.length; i++) if (arr[i] == v) return i; return 0; }
    private static int indexOf(float[] arr, float v) { for (int i = 0; i < arr.length; i++) if (Math.abs(arr[i] - v) < 0.01f) return i; return 1; }

    private void build() {
        int kind = Updater.kindOfWidget(this, widgetId);
        String name = kind == Render.DAY ? "Bugün · takvim" : kind == Render.WEEK ? "Hafta" : "Bugünün işleri";
        add(text("Widget ayarları", 26, true, ink), 0);
        add(text(name, 15, false, muted), 4);
        if (!Store.loggedIn(this)) {
            add(text("Henüz giriş yapmadın. Ayarları kaydedebilirsin, ama widget'ın programını göstermesi için Zam's Widget uygulamasını açıp giriş yapman gerekiyor.", 14, false, Color.parseColor("#B4541A")), 12);
        }

        segmented("Tema", THEMES, o.theme, i -> o.theme = i);
        segmented("Arka plan", OPACITY_L, indexOf(OPACITY, o.opacity), i -> o.opacity = OPACITY[i]);
        segmented("Yazı boyutu", SCALE_L, indexOf(SCALE, o.scale), i -> o.scale = SCALE[i]);

        add(text("Gösterilecek kategoriler", 15, true, ink), 22);
        if (data.cats.isEmpty()) {
            add(text("Kategoriler, giriş yapıp veriler yüklendikten sonra burada seçilebilir. Şimdilik hepsi gösterilecek.", 14, false, muted), 6);
        } else {
            for (Data.Cat c : data.cats) {
                CheckBox cb = new CheckBox(this);
                cb.setText(c.name);
                cb.setTextColor(ink);
                cb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
                cb.setTag(c.id);
                cb.setChecked(o.cats == null || o.cats.contains(c.id));
                cb.setMinHeight(dp(44));
                catBoxes.add(cb);
                add(cb, 2);
            }
        }

        Button save = new Button(this);
        save.setText("Kaydet");
        save.setAllCaps(false);
        save.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        save.setStateListAnimator(null);
        save.setMinHeight(dp(50));
        style(save, true);
        add(save, 28);
        TextView err = text("", 14, false, Color.parseColor("#B42339"));
        err.setGravity(Gravity.CENTER_HORIZONTAL);
        add(err, 8);
        save.setOnClickListener(v -> {
            if (!catBoxes.isEmpty()) {
                Set<String> sel = new HashSet<>();
                for (CheckBox cb : catBoxes) if (cb.isChecked()) sel.add((String) cb.getTag());
                if (sel.isEmpty()) { err.setText("En az bir kategori seç."); return; }
                o.cats = sel.size() == catBoxes.size() ? null : sel;
            }
            Store.saveOpts(this, widgetId, o);
            AppWidgetManager m = AppWidgetManager.getInstance(this);
            Updater.render(this, m, widgetId, kind, data);
            if (kind == Render.LIST) m.notifyAppWidgetViewDataChanged(new int[]{widgetId}, R.id.list);
            Scheduler.ensure(this);
            setResult(RESULT_OK, new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId));
            finish();
        });
    }
}
