package com.zamburak.zams;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Arrays;
import java.util.HashSet;

/** Small persistent store: login session, cached planner data, last error. */
final class Store {
    private Store() {}

    private static SharedPreferences p(Context ctx) {
        return ctx.getApplicationContext().getSharedPreferences("zams", Context.MODE_PRIVATE);
    }

    static synchronized void saveSession(Context ctx, JSONObject r, String email) {
        long exp = System.currentTimeMillis() + r.optLong("expires_in", 3600) * 1000L;
        SharedPreferences.Editor e = p(ctx).edit()
                .putString("access", r.optString("access_token", null))
                .putString("refresh", r.optString("refresh_token", null))
                .putLong("exp", exp)
                .remove("err");
        if (email != null) e.putString("email", email);
        JSONObject user = r.optJSONObject("user");
        if (user != null && user.optString("id", "").length() > 0) e.putString("uid", user.optString("id"));
        e.apply();
    }

    static synchronized String access(Context ctx) { return p(ctx).getString("access", null); }
    static synchronized String refresh(Context ctx) { return p(ctx).getString("refresh", null); }
    static synchronized long expiresAt(Context ctx) { return p(ctx).getLong("exp", 0); }
    static synchronized String email(Context ctx) { return p(ctx).getString("email", ""); }
    static synchronized String uid(Context ctx) { return p(ctx).getString("uid", null); }
    static synchronized void setUid(Context ctx, String uid) { p(ctx).edit().putString("uid", uid).apply(); }
    static synchronized boolean loggedIn(Context ctx) { return p(ctx).getString("refresh", null) != null; }

    static synchronized void logout(Context ctx, boolean keepData) {
        SharedPreferences.Editor e = p(ctx).edit().remove("access").remove("refresh").remove("exp");
        if (!keepData) e.remove("data").remove("fetchedAt").remove("err").remove("uid");
        e.apply();
    }

    static synchronized void saveData(Context ctx, String json) {
        p(ctx).edit().putString("data", json).putLong("fetchedAt", System.currentTimeMillis()).remove("err").apply();
    }

    static synchronized String data(Context ctx) { return p(ctx).getString("data", null); }
    static synchronized long fetchedAt(Context ctx) { return p(ctx).getLong("fetchedAt", 0); }

    static synchronized void setError(Context ctx, String msg) { p(ctx).edit().putString("err", msg).apply(); }
    static synchronized String error(Context ctx) { return p(ctx).getString("err", null); }

    // ---------- per-widget settings
    static synchronized Opts opts(Context ctx, int id) {
        SharedPreferences sp = p(ctx);
        Opts o = new Opts();
        o.theme = sp.getInt("w" + id + "_theme", Opts.THEME_AUTO);
        o.opacity = sp.getInt("w" + id + "_opacity", 100);
        o.scale = sp.getFloat("w" + id + "_scale", 1f);
        String cats = sp.getString("w" + id + "_cats", null);
        o.cats = cats == null ? null : new HashSet<>(Arrays.asList(cats.isEmpty() ? new String[0] : cats.split(",")));
        return o;
    }

    static synchronized boolean hasOpts(Context ctx, int id) { return p(ctx).contains("w" + id + "_theme"); }

    static synchronized void saveOpts(Context ctx, int id, Opts o) {
        SharedPreferences.Editor e = p(ctx).edit()
                .putInt("w" + id + "_theme", o.theme)
                .putInt("w" + id + "_opacity", o.opacity)
                .putFloat("w" + id + "_scale", o.scale);
        if (o.cats == null) e.remove("w" + id + "_cats"); else e.putString("w" + id + "_cats", String.join(",", o.cats));
        e.apply();
    }

    static synchronized void deleteOpts(Context ctx, int id) {
        p(ctx).edit().remove("w" + id + "_theme").remove("w" + id + "_opacity").remove("w" + id + "_scale").remove("w" + id + "_cats").apply();
    }

    // ---------- ticking a task from the widget
    /** Flips a todo's done state in the cached data. Returns {newData, oldData} as JSON strings, or null. */
    static synchronized String[] toggleTodo(Context ctx, String id) {
        String json = data(ctx);
        if (json == null) return null;
        try {
            JSONArray arr = new JSONArray(json);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject row = arr.getJSONObject(i);
                if (!"todos".equals(row.optString("coll")) || !id.equals(row.optString("id"))) continue;
                JSONObject d = row.optJSONObject("data");
                if (d == null) return null;
                String old = d.toString();
                if (d.optBoolean("done", false)) { d.put("done", false); d.remove("doneAt"); }
                else { d.put("done", true); d.put("doneAt", System.currentTimeMillis()); }
                p(ctx).edit().putString("data", arr.toString()).apply();
                return new String[]{d.toString(), old};
            }
        } catch (Exception ignored) { }
        return null;
    }

    static synchronized void restoreTodo(Context ctx, String id, String oldData) {
        String json = data(ctx);
        if (json == null) return;
        try {
            JSONArray arr = new JSONArray(json);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject row = arr.getJSONObject(i);
                if ("todos".equals(row.optString("coll")) && id.equals(row.optString("id"))) {
                    row.put("data", new JSONObject(oldData));
                    p(ctx).edit().putString("data", arr.toString()).apply();
                    return;
                }
            }
        } catch (Exception ignored) { }
    }
}
