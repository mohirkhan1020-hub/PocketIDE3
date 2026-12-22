package com.pocketide.app.util;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import androidx.appcompat.app.AlertDialog;
import com.pocketide.app.ui.playstore.PlayStoreActivity;

public class KeystoreGuard {
    private static final String PREF = "pocketide_playstore_keys";

    public static boolean isKeystoreDownloaded(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE);
        boolean downloaded = sp.getBoolean("ks_downloaded", false);
        String alias = sp.getString("alias", "");
        String pass = sp.getString("store_pass", "");
        return downloaded && !alias.isEmpty() && !pass.isEmpty();
    }

    public static void markKeystoreDownloaded(Context ctx, boolean done) {
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .edit().putBoolean("ks_downloaded", done).apply();
    }

    public static boolean checkOrPrompt(Context ctx) {
        if (isKeystoreDownloaded(ctx)) return true;
        new AlertDialog.Builder(ctx)
                .setTitle("🔒 Keystore Required Before Build")
                .setMessage("You must configure and DOWNLOAD your Keystore backup first so you never lose signing access for future app updates.")
                .setPositiveButton("Setup & Download Keystore", (d, w) ->
                        ctx.startActivity(new Intent(ctx, PlayStoreActivity.class)))
                .setNegativeButton("Cancel", null)
                .show();
        return false;
    }
}
