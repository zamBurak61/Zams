package com.zamburak.zams;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

/** Invisible hop for taps inside the list widget: tick a task, or open Zam's. */
public class WidgetActionActivity extends Activity {
    static final String EXTRA_OP = "op", EXTRA_ID = "id";
    static final String OP_TOGGLE = "toggle", OP_OPEN = "open";

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Intent in = getIntent();
        String op = in == null ? null : in.getStringExtra(EXTRA_OP);
        if (OP_TOGGLE.equals(op)) {
            String id = in.getStringExtra(EXTRA_ID);
            if (id != null) sendBroadcast(new Intent(this, RefreshReceiver.class).setAction(Updater.ACTION_TOGGLE).putExtra(EXTRA_ID, id));
        } else {
            try {
                startActivity(Store.loggedIn(this) ? Updater.openApp(this) : new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            } catch (Exception ignored) { }
        }
        finish();
        overridePendingTransition(0, 0);
    }
}
