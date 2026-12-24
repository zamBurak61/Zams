package com.zamburak.zams;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

import org.json.JSONObject;

public class RefreshReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context ctx, Intent intent) {
        String a = intent.getAction();
        if (Updater.ACTION_REFRESH.equals(a)) {
            final Context app = ctx.getApplicationContext();
            Updater.refreshState(app, 0);           // spinner
            final PendingResult pr = goAsync();
            new Thread(() -> {
                try {
                    long t0 = System.currentTimeMillis();
                    Updater.refresh(app);            // redraws every widget, which brings ↻ back
                    String err = Store.loggedIn(app) ? Store.error(app) : "önce Zam's Widget uygulamasından giriş yap.";
                    if (err == null) Updater.refreshState(app, 0);
                    if (err == null) {
                        long wait = 700 - (System.currentTimeMillis() - t0);   // let the spinner be seen
                        if (wait > 0) Thread.sleep(wait);
                        Updater.refreshState(app, 1);    // green tick
                        Thread.sleep(1400);
                        Updater.refreshState(app, 2);
                    } else {
                        Updater.refreshState(app, 2);
                        final String msg = "Yenilenemedi: " + err;
                        new Handler(Looper.getMainLooper()).post(() -> Toast.makeText(app, msg, Toast.LENGTH_LONG).show());
                    }
                } catch (InterruptedException ignored) {
                    Updater.refreshState(app, 2);
                } finally {
                    pr.finish();
                }
            }).start();
        } else if (Updater.ACTION_TICK.equals(a)) {
            Updater.renderAll(ctx);
            Scheduler.scheduleTick(ctx);
        } else if (Updater.ACTION_TOGGLE.equals(a)) {
            final String id = intent.getStringExtra(WidgetActionActivity.EXTRA_ID);
            if (id == null) return;
            final Context app = ctx.getApplicationContext();
            final String[] res = Store.toggleTodo(app, id);
            if (res == null) return;
            Updater.renderAll(app);   // show the tick right away
            final PendingResult pr = goAsync();
            new Thread(() -> {
                try {
                    Api.saveTodo(app, id, new JSONObject(res[0]));
                } catch (Exception e) {
                    Store.restoreTodo(app, id, res[1]);
                    Updater.renderAll(app);
                    final String msg = "Kaydedilemedi: " + Api.message(e);
                    new Handler(Looper.getMainLooper()).post(() -> Toast.makeText(app, msg, Toast.LENGTH_LONG).show());
                } finally {
                    pr.finish();
                }
            }).start();
        }
    }
}
