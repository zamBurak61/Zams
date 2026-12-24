package com.zamburak.zams;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

/** Background refresh every 15 min, plus a redraw exactly when a class or task starts or ends. */
final class Scheduler {
    private Scheduler() {}

    private static final int JOB_ID = 61;

    static boolean anyWidgets(Context ctx) {
        AppWidgetManager m = AppWidgetManager.getInstance(ctx);
        for (Class<?> c : Updater.PROVIDERS) if (m.getAppWidgetIds(new ComponentName(ctx, c)).length > 0) return true;
        return false;
    }

    static void ensure(Context ctx) {
        ensureJob(ctx);
        scheduleTick(ctx);
    }

    static void ensureJob(Context ctx) {
        try {
            JobScheduler js = (JobScheduler) ctx.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            if (js == null) return;
            if (!anyWidgets(ctx) || !Store.loggedIn(ctx)) { js.cancel(JOB_ID); return; }
            if (js.getPendingJob(JOB_ID) != null) return;
            JobInfo job = new JobInfo.Builder(JOB_ID, new ComponentName(ctx, SyncJob.class))
                    .setPeriodic(15 * 60 * 1000L)
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPersisted(true)
                    .build();
            js.schedule(job);
        } catch (Exception ignored) { }
    }

    static void scheduleTick(Context ctx) {
        try {
            AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;
            PendingIntent pi = PendingIntent.getBroadcast(ctx, 7, new Intent(ctx, RefreshReceiver.class).setAction(Updater.ACTION_TICK),
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            if (!anyWidgets(ctx)) { am.cancel(pi); return; }

            LocalDateTime now = LocalDateTime.now();
            LocalDate today = now.toLocalDate();
            int nowM = now.getHour() * 60 + now.getMinute();
            int next = 24 * 60; // midnight: the day changes
            Data data = Data.parse(Store.data(ctx));
            List<Data.Item> items = data.itemsForDate(today, now);
            for (Data.Item it : items) {
                if (it.s > nowM) next = Math.min(next, it.s);
                if (it.e > nowM) next = Math.min(next, it.e);
            }
            // The "Sıradaki · 25 dk sonra" text and the now-line also move, so redraw at least every 15 minutes.
            next = Math.min(next, nowM + 15);
            long at = today.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() + next * 60_000L + 3_000L;
            if (at <= System.currentTimeMillis()) at = System.currentTimeMillis() + 60_000L;

            boolean exact = Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms();
            if (exact) am.setExact(AlarmManager.RTC, at, pi);
            else am.setWindow(AlarmManager.RTC, at, 60_000L, pi);
        } catch (Exception ignored) { }
    }
}
