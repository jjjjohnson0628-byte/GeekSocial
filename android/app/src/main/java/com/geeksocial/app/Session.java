package com.geeksocial.app;

import android.content.Context;
import android.content.SharedPreferences;

public final class Session {
    private static final String PREFS = "geeksocial_session";

    private Session() {}

    public static void save(Context context, String username, String token) {
        prefs(context).edit().putString("username", username).putString("token", token).apply();
    }

    public static void clear(Context context) {
        prefs(context).edit().clear().apply();
    }

    public static String username(Context context) {
        return prefs(context).getString("username", null);
    }

    public static String token(Context context) {
        return prefs(context).getString("token", null);
    }

    public static boolean isLoggedIn(Context context) {
        return username(context) != null && token(context) != null;
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
