package com.zamburak.zams;

import android.appwidget.AppWidgetManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Paint;
import android.util.TypedValue;
import android.view.View;
import android.widget.RemoteViews;
import android.widget.RemoteViewsService;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** Supplies the rows of the "Bugünün işleri" widget. Each row can be ticked or opened. */
public class ListService extends RemoteViewsService {
    @Override
    public RemoteViewsFactory onGetViewFactory(Intent intent) {
        return new Factory(getApplicationContext(), intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0));
    }

    static final class Factory implements RemoteViewsFactory {
        private final Context ctx;
        private final int widgetId;
        private Data data = new Data();
        private Opts o = new Opts();
        private Pal pal = new Pal(false);
        private final List<Data.Todo> rows = new ArrayList<>();
        private LocalDate today = LocalDate.now();
        private LocalDateTime now = LocalDateTime.now();

        Factory(Context ctx, int widgetId) { this.ctx = ctx; this.widgetId = widgetId; }

        @Override public void onCreate() { }

        @Override
        public void onDataSetChanged() {
            data = Data.parse(Store.data(ctx));
            o = Store.opts(ctx, widgetId);
            pal = new Pal(o.dark(ctx));
            now = LocalDateTime.now();
            today = now.toLocalDate();
            rows.clear();
            if (!Store.loggedIn(ctx)) return;
            for (Data.Todo t : data.todayTodos(today, now)) if (o.allows(data, t.cat)) rows.add(t);
        }

        @Override public void onDestroy() { rows.clear(); }
        @Override public int getCount() { return rows.size(); }

        @Override
        public RemoteViews getViewAt(int position) {
            RemoteViews rv = new RemoteViews(ctx.getPackageName(), R.layout.widget_list_row);
            if (position < 0 || position >= rows.size()) return rv;
            Data.Todo t = rows.get(position);
            String st = Data.state(t, now);
            int cc = pal.cat(data, t.cat);

            if (t.done) {
                rv.setImageViewResource(R.id.ring, R.drawable.ic_dot);
                rv.setInt(R.id.ring, "setColorFilter", cc);
                rv.setViewVisibility(R.id.tick, View.VISIBLE);
                rv.setInt(R.id.tick, "setColorFilter", pal.bg);
            } else {
                rv.setImageViewResource(R.id.ring, R.drawable.ic_ring);
                rv.setInt(R.id.ring, "setColorFilter", "missed".equals(st) ? pal.warn : cc);
                rv.setViewVisibility(R.id.tick, View.GONE);
            }
            rv.setContentDescription(R.id.check, t.done ? "Yapılmadı olarak işaretle" : "Yapıldı olarak işaretle");

            rv.setTextViewText(R.id.title, (t.prepId != null ? "↳ " : "") + t.title);
            rv.setTextColor(R.id.title, t.done ? pal.muted : pal.ink);
            rv.setInt(R.id.title, "setPaintFlags", Paint.ANTI_ALIAS_FLAG | (t.done ? Paint.STRIKE_THRU_TEXT_FLAG : 0));
            rv.setTextViewTextSize(R.id.title, TypedValue.COMPLEX_UNIT_SP, 14 * o.scale);

            String[] sub = sub(data, t, st, today);
            rv.setTextViewText(R.id.sub, sub[0]);
            rv.setTextColor(R.id.sub, sub[1] != null ? pal.warn : pal.muted);
            rv.setTextViewTextSize(R.id.sub, TypedValue.COMPLEX_UNIT_SP, 12 * o.scale);

            Intent tick = new Intent().putExtra(WidgetActionActivity.EXTRA_OP, WidgetActionActivity.OP_TOGGLE).putExtra(WidgetActionActivity.EXTRA_ID, t.id);
            rv.setOnClickFillInIntent(R.id.check, tick);
            Intent open = new Intent().putExtra(WidgetActionActivity.EXTRA_OP, WidgetActionActivity.OP_OPEN);
            rv.setOnClickFillInIntent(R.id.texts, open);
            return rv;
        }

        /** {text, warn-or-null} */
        static String[] sub(Data data, Data.Todo t, String st, LocalDate today) {
            String td = today.toString();
            String s;
            String warn = null;
            if (t.done) s = "yapıldı";
            else if ("missed".equals(st)) { s = "kaçtı · " + Data.dayLabel(t.schedDate, today) + " " + t.schedStart; warn = "1"; }
            else if (t.schedDate != null) s = t.schedStart + "–" + Data.fromMin(Data.toMin(t.schedStart) + (t.dur > 0 ? t.dur : 60)) + (td.equals(t.schedDate) ? "" : " · " + Data.dayLabel(t.schedDate, today));
            else if (t.due != null && t.due.compareTo(td) < 0) { s = "gecikti · son: " + Data.dayLabel(t.due, today); warn = "1"; }
            else s = "gün içinde";
            String mt = data.mainTitle(t);
            if (mt != null) s += " · " + mt + " için";
            return new String[]{s, warn};
        }

        @Override public RemoteViews getLoadingView() { return null; }
        @Override public int getViewTypeCount() { return 1; }
        @Override public long getItemId(int position) { return position < rows.size() ? rows.get(position).id.hashCode() : position; }
        @Override public boolean hasStableIds() { return true; }
    }
}
