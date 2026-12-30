package io.github.unibluee.samsungkeyboardtweak;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Binder;
import android.os.Bundle;
import android.os.SystemClock;

public final class SettingsProvider extends ContentProvider {
    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Bundle call(String method, String arg, Bundle extras) {
        if (getContext() == null) {
            return null;
        }
        if ("heartbeat".equals(method)) {
            try {
                int targetUid = getContext().getPackageManager()
                        .getPackageUid(Config.TARGET_PACKAGE, 0);
                if (Binder.getCallingUid() == targetUid) {
                    getContext().getSharedPreferences(Config.PREFS, 0).edit()
                            .putLong(Config.KEY_HOOK_SEEN, SystemClock.elapsedRealtime())
                            .apply();
                }
            } catch (Throwable ignored) {
            }
            return Bundle.EMPTY;
        }
        if (!"get".equals(method)) {
            return null;
        }
        SharedPreferences prefs = getContext().getSharedPreferences(Config.PREFS, 0);
        Bundle result = new Bundle();
        result.putBoolean(Config.KEY_RESTORE_FLAGS,
                prefs.getBoolean(Config.KEY_RESTORE_FLAGS, Config.DEFAULT_ENABLED));
        result.putBoolean(Config.KEY_BYPASS_TRANSLATE_REGION,
                prefs.getBoolean(Config.KEY_BYPASS_TRANSLATE_REGION, Config.DEFAULT_ENABLED));
        result.putBoolean(Config.KEY_BLANK_TRANSLATE_INPUT,
                prefs.getBoolean(Config.KEY_BLANK_TRANSLATE_INPUT, Config.DEFAULT_ENABLED));
        result.putBoolean(Config.KEY_TRAD_CHINESE_SHORTCUT,
                prefs.getBoolean(Config.KEY_TRAD_CHINESE_SHORTCUT, Config.DEFAULT_ENABLED));
        result.putBoolean(Config.KEY_EXPAND_TOOLBAR_9,
                prefs.getBoolean(Config.KEY_EXPAND_TOOLBAR_9, Config.DEFAULT_ENABLED));
        result.putBoolean(Config.KEY_UNLIMITED_LANGUAGES,
                prefs.getBoolean(Config.KEY_UNLIMITED_LANGUAGES, Config.DEFAULT_ENABLED));
        return result;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection,
                        String[] selectionArgs, String sortOrder) {
        return null;
    }

    @Override
    public String getType(Uri uri) {
        return null;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection,
                      String[] selectionArgs) {
        return 0;
    }
}
