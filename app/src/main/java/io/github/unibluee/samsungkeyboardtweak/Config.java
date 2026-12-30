package io.github.unibluee.samsungkeyboardtweak;

import android.net.Uri;

public final class Config {
    public static final String TARGET_PACKAGE = "com.samsung.android.honeyboard";
    public static final String AUTHORITY = "io.github.unibluee.samsungkeyboardtweak.settings";
    public static final Uri CONTENT_URI = Uri.parse("content://" + AUTHORITY);
    public static final String PREFS = "settings";

    public static final String KEY_RESTORE_FLAGS = "restore_flags";
    public static final String KEY_BYPASS_TRANSLATE_REGION = "bypass_translate_region";
    public static final String KEY_BLANK_TRANSLATE_INPUT = "blank_translate_input";
    public static final String KEY_TRAD_CHINESE_SHORTCUT = "trad_chinese_shortcut";
    public static final String KEY_EXPAND_TOOLBAR_9 = "expand_toolbar_9";
    public static final String KEY_UNLIMITED_LANGUAGES = "unlimited_languages";
    public static final String KEY_HOOK_SEEN = "honeyboard_hook_seen";

    public static final boolean DEFAULT_ENABLED = true;

    private Config() {
    }
}
