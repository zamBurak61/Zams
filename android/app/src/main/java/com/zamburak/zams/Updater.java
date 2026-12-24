package com.zamburak.zams;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.View;
import android.widget.RemoteViews;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;

/** Renders every placed widget and refreshes data from the server. */
final class Updater {
    private Updater() {}

    static final String ACTION_REFRESH = "com.zamburak.zams.REFRESH";
    static final String ACTION_TOGGLE = "com.zamburak.zams.TOGGLE";
    static final String ACTION_TICK = "com.zamburak.zams.TICK";

    static int kindOf(Class<?> c) {
        if (c == DayWidget.class) return Render.DAY;
        if (c == WeekWidget.class) return Render.WEEK;
        return Render.LIST;
    }

    static final Class<?>[] PROVIDERS = {ListWidget.class, DayWidget.class, WeekWidget.class};

    static int kindOfWidget(Context ctx, int id) {
        try {
            String cls = AppWidgetManager.getInstance(ctx).getAppWidgetInfo(id).provider.getClassName();
            if (cls.endsWith(".DayWidget")) return Render.DAY;
            if (cls.endsWith(".WeekWidget")) return Render.WEEK;
        } catch (Exception ignored) { }
        return Render.LIST;
    }

    static void renderAll(Context ctx) {
        AppWidgetManager m = AppWidgetManager.getInstance(ctx);
        Data data = Data.parse(Store.data(ctx));
        for (Class<?> cls : PROVIDERS) {
            int[] ids = m.getAppWidgetIds(new ComponentName(ctx, cls));
            for (int id : ids) render(ctx, m, id, kindOf(cls), data);
            if (cls == ListWidget.class && ids.length > 0) m.notifyAppWidgetViewDataChanged(ids, R.id.list);
        }
    }

    private static PendingIntent openIntent(Context ctx, int req) {
        Intent i = Store.loggedIn(ctx) ? openApp(ctx) : new Intent(ctx, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return PendingIntent.getActivity(ctx, req, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static PendingIntent refreshIntent(Context ctx) {
        Intent r = new Intent(ctx, RefreshReceiver.class).setAction(ACTION_REFRESH);
        return PendingIntent.getBroadcast(ctx, 0, r, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static String status(Context ctx) {
        if (!Store.loggedIn(ctx)) return "Zam's Widget uygulamasını açıp Zam's hesabınla giriş yap.";
        if (Store.data(ctx) == null) return Store.error(ctx) != null ? Store.error(ctx) : "Yükleniyor…";
        return null;
    }

    static void render(Context ctx, AppWidgetManager m, int id, int kind, Data data) {
        if (data == null) data = Data.parse(Store.data(ctx));
        Opts o = Store.opts(ctx, id);
        if (kind == Render.LIST) { renderList(ctx, m, id, o); return; }

        Bundle op = m.getAppWidgetOptions(id);
        boolean land = ctx.getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        int minW = op.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0);
        int maxW = op.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0);
        int minH = op.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0);
        int maxH = op.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0);
        float w = land ? (maxW > 0 ? maxW : minW) : (minW > 0 ? minW : maxW);
        float h = land ? (minH > 0 ? minH : maxH) : (maxH > 0 ? maxH : minH);
        if (w <= 0) w = kind == Render.WEEK ? 320 : 250;
        if (h <= 0) h = 250;

        Bitmap bmp = Render.draw(kind, data, status(ctx), ctx.getResources().getDisplayMetrics().density, w, h, o, o.dark(ctx), Store.fetchedAt(ctx), Store.error(ctx));
        RemoteViews rv = new RemoteViews(ctx.getPackageName(), R.layout.widget_image);
        rv.setImageViewBitmap(R.id.img, bmp);
        rv.setOnClickPendingIntent(R.id.img, openIntent(ctx, 100 + kind));
        rv.setOnClickPendingIntent(R.id.refresh, refreshIntent(ctx));
        m.updateAppWidget(id, rv);
    }

    private static void renderList(Context ctx, AppWidgetManager m, int id, Opts o) {
        Pal pal = new Pal(o.dark(ctx));
        RemoteViews rv = new RemoteViews(ctx.getPackageName(), R.layout.widget_list);
        rv.setInt(R.id.bg, "setColorFilter", pal.bg);
        rv.setInt(R.id.bg, "setImageAlpha", Math.round(255 * o.opacity / 100f));

        LocalDate today = LocalDate.now();
        String sub = Data.DSHORT[today.getDayOfWeek().getValue() - 1] + " " + today.getDayOfMonth() + " " + Data.MSHORT[today.getMonthValue() - 1];
        String err = Store.error(ctx);
        long at = Store.fetchedAt(ctx);
        if (err != null) sub += " · güncellenemedi";
        else if (at > 0) { LocalTime t = Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalTime(); sub += String.format(" · %02d:%02d", t.getHour(), t.getMinute()); }
        rv.setTextViewText(R.id.h_sub, sub);
        rv.setTextColor(R.id.h_title, pal.ink);
        rv.setTextColor(R.id.h_sub, err != null ? pal.warn : pal.muted);
        rv.setTextViewTextSize(R.id.h_title, TypedValue.COMPLEX_UNIT_SP, 15 * o.scale);
        rv.setTextViewTextSize(R.id.h_sub, TypedValue.COMPLEX_UNIT_SP, 11.5f * o.scale);

        String st = status(ctx);
        rv.setTextViewText(R.id.empty, st != null ? st : "Bugüne düşen iş yok.");
        rv.setTextColor(R.id.empty, pal.muted);
        rv.setTextViewTextSize(R.id.empty, TypedValue.COMPLEX_UNIT_SP, 13 * o.scale);

        Intent svc = new Intent(ctx, ListService.class).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id);
        svc.setData(Uri.parse(svc.toUri(Intent.URI_INTENT_SCHEME)));
        rv.setRemoteAdapter(R.id.list, svc);
        rv.setEmptyView(R.id.list, R.id.empty);

        Intent tmpl = new Intent(ctx, WidgetActionActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | (android.os.Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
        rv.setPendingIntentTemplate(R.id.list, PendingIntent.getActivity(ctx, 300 + id, tmpl, flags));

        rv.setOnClickPendingIntent(R.id.h_title, openIntent(ctx, 110));
        rv.setOnClickPendingIntent(R.id.h_sub, openIntent(ctx, 111));
        rv.setOnClickPendingIntent(R.id.empty, openIntent(ctx, 112));
        rv.setOnClickPendingIntent(R.id.refresh, refreshIntent(ctx));
        rv.setViewVisibility(R.id.empty, View.VISIBLE);
        m.updateAppWidget(id, rv);
    }

    /** Opens the installed Zam's web app directly when possible, otherwise the browser. */
    static Intent openApp(Context ctx) {
        Intent view = new Intent(Intent.ACTION_VIEW, Uri.parse(Api.APP_URL));
        view.addCategory(Intent.CATEGORY_BROWSABLE);
        view.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            List<ResolveInfo> list = ctx.getPackageManager().queryIntentActivities(view, PackageManager.MATCH_ALL);
            for (ResolveInfo ri : list) {
                String pkg = ri.activityInfo != null ? ri.activityInfo.packageName : "";
                if (pkg.startsWith("org.chromium.webapk")) { view.setPackage(pkg); break; }
            }
        } catch (Exception ignored) { }
        return view;
    }

    /** Swaps the ↻ icon on every widget for a spinner (0), a green tick (1) or back to ↻ (2), without redrawing. */
    static void refreshState(Context ctx, int state) {
        AppWidgetManager m = AppWidgetManager.getInstance(ctx);
        for (Class<?> cls : PROVIDERS) {
            int[] ids = m.getAppWidgetIds(new ComponentName(ctx, cls));
            if (ids.length == 0) continue;
            RemoteViews rv = new RemoteViews(ctx.getPackageName(), cls == ListWidget.class ? R.layout.widget_list : R.layout.widget_image);
            rv.setViewVisibility(R.id.refresh, state == 2 ? View.VISIBLE : View.GONE);
            rv.setViewVisibility(R.id.refreshing, state == 0 ? View.VISIBLE : View.GONE);
            rv.setViewVisibility(R.id.refreshed, state == 1 ? View.VISIBLE : View.GONE);
            try { m.partiallyUpdateAppWidget(ids, rv); } catch (Exception ignored) { }
        }
    }

    /** Blocking: fetch from the server, then redraw. */
    static void refresh(Context ctx) {
        if (Store.loggedIn(ctx)) {
            try {
                Api.fetch(ctx);
            } catch (Exception e) {
                Store.setError(ctx, Api.message(e));
            }
        }
        renderAll(ctx);
        Scheduler.scheduleTick(ctx);
    }

    static void refreshAsync(Context ctx, BroadcastReceiver.PendingResult pr) {
        final Context app = ctx.getApplicationContext();
        new Thread(() -> {
            try { refresh(app); } finally { if (pr != null) pr.finish(); }
        }).start();
    }
}
