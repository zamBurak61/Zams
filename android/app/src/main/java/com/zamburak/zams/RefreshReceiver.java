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
            Toast.makeText(ctx, "Zam's yenileniyor…", Toast.LENGTH_SHORT).show();
            Updater.refreshAsync(ctx, goAsync());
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
