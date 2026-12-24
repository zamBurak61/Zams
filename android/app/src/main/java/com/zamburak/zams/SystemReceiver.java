package com.zamburak.zams;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** After a restart, an app update or a clock change: redraw and re-arm the timers. */
public class SystemReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context ctx, Intent intent) {
        Updater.renderAll(ctx);
        Scheduler.ensure(ctx);
    }
}
