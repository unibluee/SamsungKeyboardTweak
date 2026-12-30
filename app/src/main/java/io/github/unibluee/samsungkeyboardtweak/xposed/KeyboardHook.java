package io.github.unibluee.samsungkeyboardtweak.xposed;

import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;
import io.github.unibluee.samsungkeyboardtweak.Config;

public final class KeyboardHook implements IXposedHookLoadPackage {
    private static final String TAG = "SamsungKeyboardTweak";

    private static final String PREF_TRAD_KEY = "SETTINGS_DEFAULT_TRADITIONAL_CHINESE_INPUT";
    private static final String PREF_SWIPE_MODE = "settings_keyboard_swipe";
    private static final String PREF_SWIPE_CONT = "settings_keyboard_swipe_continuous_input";
    private static final String PREF_SWIPE_NONE = "settings_keyboard_swipe_none";
    private static final String PREF_TRANSLATION_MODE = "SETTINGS_TRANSLATION_MODE";
    private static final int MODE_SAMSUNG = 0;
    private static final int MODE_GOOGLE = 1;
    private static final int MODE_SOGOU = 2;

    private static final String BEE_ID_TRAD = "skt_trad_chinese";
    private static final String BEE_ID_SWIPE = "skt_swipe_input";

    private static final String LABEL_TRAD = "Simp./Trad.";
    private static final String LABEL_SWIPE = "Swipe Input";

    private volatile Context appContext;
    private volatile ClassLoader hostCl;

    private volatile boolean restoreFlags = Config.DEFAULT_ENABLED;
    private volatile boolean bypassTranslateRegion = Config.DEFAULT_ENABLED;
    private volatile boolean blankTranslateInput = Config.DEFAULT_ENABLED;
    private volatile boolean tradChineseShortcut = Config.DEFAULT_ENABLED;
    private volatile boolean expandToolbar9 = Config.DEFAULT_ENABLED;
    private volatile boolean unlimitedLanguages = Config.DEFAULT_ENABLED;
    private volatile boolean inTransSettingsCreate = false;
    private volatile long lastSettingsFetch = 0L;
    private volatile long lastHeartbeat = 0L;

    private WeakReference<Object> sogouWrapperRef = new WeakReference<>(null);
    private WeakReference<Object> beeWorldRef = new WeakReference<>(null);
    private volatile Handler mainHandler;

    private final Map<Object, String> beeInfoLabels =
            Collections.synchronizedMap(new WeakHashMap<>());
    private final Map<Object, SogouHeaderRefs> sogouHeaderMap =
            Collections.synchronizedMap(new WeakHashMap<>());
    private volatile CustomBeeState tradBeeState;
    private volatile CustomBeeState swipeBeeState;

    private static final class SogouHeaderRefs {
        final TextView sourceTv;
        final TextView targetTv;
        final ImageView swapBtn;
        final View swapFrame;

        SogouHeaderRefs(TextView sourceTv, TextView targetTv, ImageView swapBtn, View swapFrame) {
            this.sourceTv = sourceTv;
            this.targetTv = targetTv;
            this.swapBtn = swapBtn;
            this.swapFrame = swapFrame;
        }
    }

    private final class CustomBeeState {
        final String id;
        final String label;
        volatile boolean sleeping = false;
        volatile boolean isNew = false;
        volatile Object callback;
        volatile Object beeInfo;
        volatile boolean lastState = false;
        volatile boolean hasState = false;

        CustomBeeState(String id, String label) {
            this.id = id;
            this.label = label;
        }
    }

    private void postToMain(Runnable r) {
        Handler h = mainHandler;
        if (h == null) {
            Looper looper = Looper.getMainLooper();
            if (looper == null) {
                return;
            }
            h = new Handler(looper);
            mainHandler = h;
        }
        h.post(r);
    }

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (!Config.TARGET_PACKAGE.equals(lpparam.packageName)) {
            return;
        }
        hostCl = lpparam.classLoader;
        XposedBridge.log(TAG + ": loaded into " + lpparam.packageName);

        hookApplicationContext(lpparam.classLoader);
        hookFlagEmojis(lpparam.classLoader);
        hookTranslateRegionAndInput(lpparam.classLoader);
        hookUnlimitedLanguages(lpparam.classLoader);
        hookSogouAndNativeToolbar(lpparam.classLoader);
    }

    private void hookApplicationContext(ClassLoader cl) {
        try {
            XposedHelpers.findAndHookMethod(Application.class, "onCreate", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    appContext = ((Application) param.thisObject).getApplicationContext();
                    refreshSettings(true);
                    applyStaticFeatureFlags(cl);
                    sendHeartbeat();
                }
            });
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hookApplicationContext err: " + t);
        }
    }

    private void refreshSettings(boolean force) {
        Context ctx = appContext;
        if (ctx == null) {
            return;
        }
        long now = SystemClock.elapsedRealtime();
        if (!force && now - lastSettingsFetch < 1500L) {
            return;
        }
        lastSettingsFetch = now;
        try {
            Bundle b = ctx.getContentResolver().call(Config.CONTENT_URI, "get", null, null);
            if (b != null) {
                restoreFlags = b.getBoolean(Config.KEY_RESTORE_FLAGS, Config.DEFAULT_ENABLED);
                bypassTranslateRegion = b.getBoolean(
                        Config.KEY_BYPASS_TRANSLATE_REGION, Config.DEFAULT_ENABLED);
                blankTranslateInput = b.getBoolean(
                        Config.KEY_BLANK_TRANSLATE_INPUT, Config.DEFAULT_ENABLED);
                tradChineseShortcut = b.getBoolean(
                        Config.KEY_TRAD_CHINESE_SHORTCUT, Config.DEFAULT_ENABLED);
                expandToolbar9 = b.getBoolean(
                        Config.KEY_EXPAND_TOOLBAR_9, Config.DEFAULT_ENABLED);
                unlimitedLanguages = b.getBoolean(
                        Config.KEY_UNLIMITED_LANGUAGES, Config.DEFAULT_ENABLED);
            }
        } catch (Throwable ignored) {
        }
        if (now - lastHeartbeat > 60000L) {
            sendHeartbeat();
        }
    }

    private void sendHeartbeat() {
        Context ctx = appContext;
        if (ctx == null) {
            return;
        }
        lastHeartbeat = SystemClock.elapsedRealtime();
        try {
            ctx.getContentResolver().call(Config.CONTENT_URI, "heartbeat", null, null);
        } catch (Throwable ignored) {
        }
    }

    private void applyStaticFeatureFlags(ClassLoader cl) {
        try {
            Class<?> qjD = XposedHelpers.findClass("qj.d", cl);
            if (restoreFlags) {
                XposedHelpers.setStaticBooleanField(qjD, "i2", false);
                XposedHelpers.setStaticBooleanField(qjD, "j2", false);
            }
            if (bypassTranslateRegion) {
                boolean isSogou = getTranslationMode(appContext) == MODE_SOGOU;
                XposedHelpers.setStaticBooleanField(qjD, "E2", !isSogou);
                XposedHelpers.setStaticBooleanField(qjD, "G2", !isSogou);
                XposedHelpers.setStaticBooleanField(qjD, "F2", isSogou);
                if (appContext != null) {
                    try {
                        SharedPreferences sp = getHoneyboardPrefs(appContext);
                        if (!sp.getBoolean("sogou_pp_agreement_accepted", false)) {
                            sp.edit()
                                    .putBoolean("sogou_pp_agreement_accepted", true)
                                    .putBoolean("sogou_pp_dialog_executed", true)
                                    .apply();
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": applyStaticFeatureFlags err: " + t);
        }
    }

    // 1. Restore all flag emojis + universal multi-language emoji suggestion & search
    private void hookFlagEmojis(ClassLoader cl) {
        // Bypass China flag filtering in gz.o0.h
        try {
            XposedHelpers.findAndHookMethod("gz.o0", cl, "h", List.class, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    refreshSettings(false);
                    if (restoreFlags) {
                        param.setResult(null);
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hook gz.o0.h err: " + t);
        }

        // Unlock Suggest Emojis for Chinese & all languages (previously restricted to EN/ES in q00.a.r)
        try {
            XposedHelpers.findAndHookMethod("q00.a", cl, "r", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    refreshSettings(false);
                    if (!restoreFlags) {
                        return;
                    }
                    try {
                        Class<?> qjD = XposedHelpers.findClass("qj.d", cl);
                        if (!XposedHelpers.getStaticBooleanField(qjD, "Z0")) {
                            return;
                        }
                        Object uzA = XposedHelpers.callMethod(param.thisObject, "d");
                        if (uzA != null) {
                            Object vzJ = XposedHelpers.callMethod(uzA, "f");
                            if (vzJ != null) {
                                boolean blocked1 = (Boolean) XposedHelpers.callMethod(vzJ, "h");
                                boolean blocked2 = (Boolean) XposedHelpers.callMethod(vzJ, "d");
                                if (blocked1 || blocked2) {
                                    param.setResult(Boolean.FALSE);
                                    return;
                                }
                            }
                        }
                        Object cko = XposedHelpers.callMethod(param.thisObject, "j");
                        boolean userEnabled = cko != null
                                && (Boolean) XposedHelpers.callMethod(cko, "Z0");
                        param.setResult(Boolean.valueOf(userEnabled));
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hook q00.a.r err: " + t);
        }

        // Force-override candidate list across ALL languages (including Chinese Sogou special path & Spanish)
        try {
            XposedHelpers.findAndHookMethod("gz.u1", cl, "h", List.class, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    refreshSettings(false);
                    if (!restoreFlags) {
                        return;
                    }
                    try {
                        @SuppressWarnings("unchecked")
                        List<Object> candidateList = (List<Object>) param.args[0];
                        if (candidateList == null || candidateList.isEmpty()) {
                            return;
                        }
                        Object gzO0 = XposedHelpers.getObjectField(param.thisObject, "o");
                        injectFlagCandidates(gzO0, candidateList, cl);
                    } catch (Throwable t) {
                        XposedBridge.log(TAG + ": gz.u1.h inject err: " + t);
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hook gz.u1.h err: " + t);
        }

        // Restore 9th Flags category tab
        try {
            XposedHelpers.findAndHookMethod("rc0.a", cl, "b", boolean.class, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    refreshSettings(false);
                    if (restoreFlags) {
                        try {
                            Class<?> qjD = XposedHelpers.findClass("qj.d", cl);
                            XposedHelpers.setStaticBooleanField(qjD, "j2", false);
                        } catch (Throwable ignored) {
                        }
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hook rc0.a.b err: " + t);
        }

        try {
            Class<?> areaCls = XposedHelpers.findClass(
                    "com.samsung.android.honeyboard.textboard.friends.emoticon.view.EmoticonCategoryScrollArea",
                    cl);
            XposedBridge.hookAllConstructors(areaCls, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    refreshSettings(false);
                    if (restoreFlags) {
                        try {
                            Class<?> qjD = XposedHelpers.findClass("qj.d", cl);
                            XposedHelpers.setStaticBooleanField(qjD, "j2", false);
                        } catch (Throwable ignored) {
                        }
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hook EmoticonCategoryScrollArea err: " + t);
        }

        // Rebuilt Emoji Search index across ALL languages (CN/TW/EN/ES/Pinyin/Initials)
        try {
            Class<?> ic0B = XposedHelpers.findClass("ic0.b", cl);
            XposedBridge.hookAllMethods(ic0B, "q", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    refreshSettings(false);
                    if (restoreFlags) {
                        try {
                            Class<?> qjD = XposedHelpers.findClass("qj.d", cl);
                            XposedHelpers.setStaticBooleanField(qjD, "i2", false);
                        } catch (Throwable ignored) {
                        }
                    }
                }

                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!restoreFlags) {
                        return;
                    }
                    try {
                        if (param.args == null || param.args.length == 0
                                || !(param.args[0] instanceof String)) {
                            return;
                        }
                        String query = (String) param.args[0];
                        List<String> matched = FlagIndex.search(query, 24);
                        if (matched.isEmpty()) {
                            return;
                        }
                        Object res = param.getResult();
                        List<String> merged = new ArrayList<>();
                        Set<String> seenNorm = new LinkedHashSet<>();
                        for (String f : matched) {
                            if (seenNorm.add(FlagIndex.normalizeEmoji(f))) {
                                merged.add(f);
                            }
                        }
                        if (res instanceof List) {
                            for (Object item : (List<?>) res) {
                                if (item instanceof String) {
                                    String s = (String) item;
                                    if (seenNorm.add(FlagIndex.normalizeEmoji(s))) {
                                        merged.add(s);
                                    }
                                }
                            }
                        }
                        // Also update ic0.b.d field to stay consistent
                        try {
                            @SuppressWarnings("unchecked")
                            List<String> dList = (List<String>) XposedHelpers.getObjectField(param.thisObject, "d");
                            if (dList != null) {
                                dList.clear();
                                dList.addAll(merged);
                            }
                        } catch (Throwable ignored) {
                        }
                        param.setResult(merged);
                    } catch (Throwable t) {
                        XposedBridge.log(TAG + ": ic0.b.q inject err: " + t);
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hook ic0.b.q err: " + t);
        }
    }

    private void injectFlagCandidates(Object gzO0, List<Object> candidateList, ClassLoader cl) {
        LinkedHashSet<String> matchedFlags = new LinkedHashSet<>();

        // 1. Check strBestCandidate from o50.f.s4().e()
        if (gzO0 != null) {
            try {
                Object o50f = XposedHelpers.callMethod(gzO0, "e");
                if (o50f != null) {
                    Object r50a = XposedHelpers.callMethod(o50f, "s4");
                    if (r50a != null) {
                        Object best = XposedHelpers.callMethod(r50a, "e");
                        if (best instanceof String) {
                            List<String> m = FlagIndex.matchForPrediction((String) best);
                            if (m != null) {
                                matchedFlags.addAll(m);
                            }
                        }
                    }
                }
            } catch (Throwable ignored) {
            }
        }

        // 2. Collect ALL existing candidate texts (normalized, regardless of type) for 100% dedup,
        //    and check only top 2 text candidates to prevent overly sensitive false triggers.
        int checked = 0;
        Set<String> existingNorm = new LinkedHashSet<>();
        for (Object item : candidateList) {
            if (item == null) {
                continue;
            }
            CharSequence textCs = null;
            int type = 0;
            try {
                textCs = (CharSequence) XposedHelpers.getObjectField(item, "b");
                type = XposedHelpers.getIntField(item, "f");
            } catch (Throwable ignored) {
            }
            if (textCs == null) {
                continue;
            }
            String text = textCs.toString();
            existingNorm.add(FlagIndex.normalizeEmoji(text));
            if (type == 2) {
                continue;
            }
            if (checked < 2) {
                checked++;
                List<String> m = FlagIndex.matchForPrediction(text);
                if (m != null) {
                    matchedFlags.addAll(m);
                }
            }
        }

        if (matchedFlags.isEmpty()) {
            return;
        }

        // 3. Remove ANY censored smiley-face placeholder regardless of candidate type
        int firstSmileyPos = -1;
        int pos = 0;
        Iterator<Object> it = candidateList.iterator();
        while (it.hasNext()) {
            Object item = it.next();
            if (item != null) {
                try {
                    CharSequence cs = (CharSequence) XposedHelpers.getObjectField(item, "b");
                    if (cs != null && FlagIndex.isSmileyPlaceholder(cs.toString())) {
                        if (firstSmileyPos < 0) {
                            firstSmileyPos = pos;
                        }
                        it.remove();
                        continue;
                    }
                } catch (Throwable ignored) {
                }
            }
            pos++;
        }

        // 4. Insert matched real flag(s) (strictly deduped by normalized emoji!)
        Class<?> fnBA = XposedHelpers.findClass("fn.b$a", cl);
        int insertAt = firstSmileyPos >= 0
                ? Math.min(firstSmileyPos, candidateList.size())
                : Math.min(2, candidateList.size());
        int added = 0;
        for (String flag : matchedFlags) {
            if (added >= 2) {
                break;
            }
            String normFlag = FlagIndex.normalizeEmoji(flag);
            if (!existingNorm.add(normFlag)) {
                continue;
            }
            try {
                Object builder = XposedHelpers.newInstance(fnBA, candidateList.size() + added, flag, false);
                XposedHelpers.callMethod(builder, "C", 2);
                XposedHelpers.callMethod(builder, "M", true);
                XposedHelpers.callMethod(builder, "L", true);
                Object fnB = XposedHelpers.callMethod(builder, "a");
                candidateList.add(insertAt + added, fnB);
                added++;
            } catch (Throwable t) {
                XposedBridge.log(TAG + ": build fn.b err: " + t);
            }
        }
    }

    // 2. Allow choosing any translation provider (Samsung On-Device / Google / Sogou),
    //    bypass ALL region restrictions for all 3 providers, & 3. Blank translation input box
    private void hookTranslateRegionAndInput(ClassLoader cl) {
        // Bypass Mainland China CN carrier block for ALL 3 providers
        try {
            XposedHelpers.findAndHookMethod("ta0.c", cl, "C", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    refreshSettings(false);
                    if (bypassTranslateRegion) {
                        param.setResult(Boolean.FALSE);
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hook ta0.c.C err: " + t);
        }

        // Route provider selection: 0 = Samsung On-Device, 1 = Google Translate, 2 = Sogou Translate
        try {
            XposedHelpers.findAndHookMethod("qj.d", cl, "p0", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    refreshSettings(false);
                    if (bypassTranslateRegion) {
                        if (inTransSettingsCreate) {
                            param.setResult(Boolean.TRUE);
                            return;
                        }
                        boolean isSogou = getTranslationMode(appContext) == MODE_SOGOU;
                        param.setResult(Boolean.valueOf(!isSogou));
                    }
                }
            });
            XposedHelpers.findAndHookMethod("qj.d", cl, "u0", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    refreshSettings(false);
                    if (bypassTranslateRegion) {
                        if (inTransSettingsCreate) {
                            param.setResult(Boolean.FALSE);
                            return;
                        }
                        boolean isSogou = getTranslationMode(appContext) == MODE_SOGOU;
                        param.setResult(Boolean.valueOf(isSogou));
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hook qj.d.p0/u0 err: " + t);
        }

        // Control Samsung On-Device (Galaxy AI) engine routing in cl0.d.n()
        try {
            XposedHelpers.findAndHookMethod("cl0.d", cl, "n", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    refreshSettings(false);
                    if (bypassTranslateRegion) {
                        boolean isSamsung = getTranslationMode(appContext) == MODE_SAMSUNG;
                        param.setResult(Boolean.valueOf(isSamsung));
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hook cl0.d.n err: " + t);
        }

        // Bypass broken Sogou Privacy Policy dialog (crashes with MissingFormatArgumentException '%2$s' on non-CN locales)
        try {
            XposedHelpers.findAndHookMethod("hj.c", cl, "p", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    refreshSettings(false);
                    if (bypassTranslateRegion) {
                        param.setResult(Boolean.FALSE);
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hook hj.c.p err: " + t);
        }

        try {
            XposedHelpers.findAndHookMethod("ta0.c", cl, "isPpAccepted", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    refreshSettings(false);
                    if (bypassTranslateRegion) {
                        param.setResult(Boolean.TRUE);
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hook ta0.c.isPpAccepted err: " + t);
        }

        // Add native Sogou RadioButtonPreference (value=2) right into Samsung's native
        // WritingAssistTranslationSettingsFragment alongside Samsung (0) & Google (1)!
        hookNativeTranslateProviderRadioGroup(cl);

        // Unify Sogou Translate header UI with Samsung/Google 3-column layout (Source v ⇄ Target v)
        // while preserving Sogou's fixed language-pair selection, and eliminate toggle flicker
        hookSogouTranslateUnifiedUi(cl);

        try {
            XposedHelpers.findAndHookMethod("ta0.c", cl, "prepareToExecute", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    refreshSettings(false);
                    if (!blankTranslateInput) {
                        return;
                    }
                    try {
                        Object q = XposedHelpers.getObjectField(param.thisObject, "q");
                        if (q != null) {
                            XposedHelpers.callMethod(q, "d", (Object) null);
                            XposedHelpers.callMethod(q, "e", "");
                        }
                        param.setResult(null);
                    } catch (Throwable t) {
                        XposedBridge.log(TAG + ": prepareToExecute hook err: " + t);
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hook ta0.c.prepareToExecute err: " + t);
        }
    }

    private int getTranslationMode(Context ctx) {
        if (ctx == null) {
            return MODE_SAMSUNG;
        }
        try {
            int mode = getHoneyboardPrefs(ctx).getInt(PREF_TRANSLATION_MODE, MODE_SAMSUNG);
            if (mode == MODE_SAMSUNG || mode == MODE_GOOGLE || mode == MODE_SOGOU) {
                return mode;
            }
        } catch (Throwable ignored) {
        }
        return MODE_SAMSUNG;
    }

    private void hookNativeTranslateProviderRadioGroup(ClassLoader cl) {
        try {
            Class<?> fragCls = XposedHelpers.findClass(
                    "com.samsung.android.honeyboard.settings.aiwriter.translation.WritingAssistTranslationSettingsFragment",
                    cl);
            // Skip broken Sogou PP dialog when selecting Sogou in WritingAssistTranslationSettingsFragment
            XposedBridge.hookAllMethods(fragCls, "I0", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    refreshSettings(false);
                    if (bypassTranslateRegion) {
                        param.setResult(Boolean.FALSE);
                    }
                }
            });
            XposedBridge.hookAllMethods(fragCls, "onCreatePreferences", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    refreshSettings(false);
                    if (bypassTranslateRegion) {
                        inTransSettingsCreate = true;
                    }
                }

                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    inTransSettingsCreate = false;
                    if (!bypassTranslateRegion) {
                        return;
                    }
                    try {
                        Object frag = param.thisObject;
                        Object h1 = XposedHelpers.getObjectField(frag, "g");
                        if (h1 == null) {
                            return;
                        }
                        Object group = XposedHelpers.getObjectField(h1, "d");
                        if (group == null) {
                            return;
                        }
                        if (XposedHelpers.callMethod(h1, "b", Integer.valueOf(MODE_SOGOU)) != null) {
                            return;
                        }
                        Object googlePref = XposedHelpers.callMethod(h1, "b", Integer.valueOf(MODE_GOOGLE));
                        Context ctx = (Context) XposedHelpers.callMethod(frag, "requireContext");
                        if (ctx == null) {
                            return;
                        }
                        Object callback = googlePref != null
                                ? XposedHelpers.getObjectField(googlePref, "z0")
                                : null;

                        Class<?> rbpCls = XposedHelpers.findClass(
                                "com.samsung.android.honeyboard.settings.common.RadioButtonPreference", cl);
                        Object sogouPref = XposedHelpers.newInstance(
                                rbpCls, ctx, callback, Integer.valueOf(MODE_SOGOU));

                        Class<?> n60O = XposedHelpers.findClass("n60.o", cl);
                        int titleRes = XposedHelpers.getStaticIntField(n60O, "z4");
                        int summaryRes = XposedHelpers.getStaticIntField(n60O, "A4");
                        XposedHelpers.callMethod(sogouPref, "p1", titleRes);
                        XposedHelpers.callMethod(sogouPref, "m1", summaryRes);

                        // Add Sogou RadioButtonPreference into Samsung's native RadioButtonPreferenceGroup
                        XposedHelpers.callMethod(group, "y1", sogouPref);

                        // Sync checked state to current SETTINGS_TRANSLATION_MODE (0, 1, or 2)
                        int currentMode = getTranslationMode(ctx);
                        XposedHelpers.callMethod(group, "Z1", Integer.valueOf(currentMode));
                    } catch (Throwable t) {
                        XposedBridge.log(TAG + ": add Sogou RadioButtonPreference err: " + t);
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hook WritingAssistTranslationSettingsFragment err: " + t);
        }
    }

    private void hookSogouTranslateUnifiedUi(ClassLoader cl) {
        // 1. Transform SogouRealtimeTranslationViewBinding (al0.c.a) and SogouTranslationViewBinding (al0.d.a)
        //    to match Samsung/Google's 3-column header (Source v ⇄ Target v) and bind synchronously (no 1-frame flash)
        for (String binderHelper : new String[]{"al0.c", "al0.d"}) {
            try {
                Class<?> helperCls = XposedHelpers.findClass(binderHelper, cl);
                XposedBridge.hookAllMethods(helperCls, "a", new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        refreshSettings(false);
                        if (!bypassTranslateRegion) {
                            return;
                        }
                        if (param.args == null || param.args.length < 3) {
                            return;
                        }
                        Object res = param.getResult();
                        if (!(param.args[0] instanceof Context) || !(res instanceof View)) {
                            return;
                        }
                        Context ctx = (Context) param.args[0];
                        Object vm = param.args[2];
                        View root = (View) res;
                        if (vm == null) {
                            return;
                        }
                        try {
                            // Execute pending DataBinding immediately before first draw to prevent 1-frame blank flicker
                            Class<?> dbuCls = XposedHelpers.findClass(
                                    "androidx.databinding.DataBindingUtil", cl);
                            Object binding = XposedHelpers.callStaticMethod(dbuCls, "getBinding", root);
                            if (binding != null) {
                                XposedHelpers.callMethod(binding, "executePendingBindings");
                            }
                        } catch (Throwable ignored) {
                        }
                        try {
                            applyUnifiedSogouHeader(ctx, root, vm);
                        } catch (Throwable t) {
                            XposedBridge.log(TAG + ": applyUnifiedSogouHeader err: " + t);
                        }
                    }
                });
            } catch (Throwable t) {
                XposedBridge.log(TAG + ": hook " + binderHelper + ".a err: " + t);
            }
        }

        // 2. Keep unified header synced whenever Sogou translation mode changes
        try {
            XposedHelpers.findAndHookMethod(
                    "com.samsung.android.honeyboard.textboard.translate.viewmodel.SogouTranslationViewModel",
                    cl, "updateCurrentMode", int.class, new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            SogouHeaderRefs refs = sogouHeaderMap.get(param.thisObject);
                            if (refs == null) {
                                return;
                            }
                            try {
                                Context ctx = (Context) XposedHelpers.callMethod(param.thisObject, "getContext");
                                if (ctx != null) {
                                    updateSogouHeaderText(ctx, param.thisObject, refs);
                                }
                            } catch (Throwable ignored) {
                            }
                        }
                    });
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hook SogouTranslationViewModel.updateCurrentMode err: " + t);
        }

        // 3. Eliminate millisecond open/close flicker in xk0.e (disable LayoutTransition & hide before removeAllViews)
        try {
            Class<?> xk0E = XposedHelpers.findClass("xk0.e", cl);
            XposedBridge.hookAllMethods(xk0E, "D0", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        Object vh = XposedHelpers.getObjectField(param.thisObject, "v");
                        if (vh instanceof ViewGroup) {
                            ((ViewGroup) vh).setLayoutTransition(null);
                        }
                    } catch (Throwable ignored) {
                    }
                }
            });
            XposedBridge.hookAllMethods(xk0E, "A0", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    try {
                        if (param.args != null && param.args.length > 0 && param.args[0] instanceof String) {
                            if (!((String) param.args[0]).isEmpty()) {
                                return;
                            }
                        }
                        Object f = XposedHelpers.getObjectField(param.thisObject, "f");
                        if (f != null && (Boolean) XposedHelpers.callMethod(f, "b")) {
                            Object vh = XposedHelpers.getObjectField(param.thisObject, "v");
                            if (vh instanceof ViewGroup) {
                                ViewGroup vg = (ViewGroup) vh;
                                vg.setLayoutTransition(null);
                                vg.setVisibility(View.GONE);
                            }
                        }
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hook xk0.e flicker fix err: " + t);
        }
    }

    private void applyUnifiedSogouHeader(Context ctx, View root, final Object vm) {
        String pkg = ctx.getPackageName();
        int selectContainerId = ctx.getResources().getIdentifier("select_language_container", "id", pkg);
        int sogouLayoutId = ctx.getResources().getIdentifier("sogou_translation_layout", "id", pkg);
        int curModeId = ctx.getResources().getIdentifier("current_translate_mode", "id", pkg);
        if (selectContainerId == 0 || sogouLayoutId == 0 || curModeId == 0) {
            return;
        }
        View containerView = root.findViewById(selectContainerId);
        View origLayoutView = root.findViewById(sogouLayoutId);
        View origTvView = root.findViewById(curModeId);
        if (!(containerView instanceof LinearLayout)
                || !(origLayoutView instanceof ViewGroup)
                || !(origTvView instanceof TextView)) {
            return;
        }

        LinearLayout container = (LinearLayout) containerView;
        ViewGroup origLayout = (ViewGroup) origLayoutView;
        TextView origTv = (TextView) origTvView;

        // Extract themed dropdown arrow drawable & tint from the original Sogou arrow ImageView
        Drawable arrowDrawable = null;
        ColorStateList arrowTint = null;
        for (int i = 0; i < origLayout.getChildCount(); i++) {
            View child = origLayout.getChildAt(i);
            if (child instanceof ImageView) {
                ImageView iv = (ImageView) child;
                arrowDrawable = iv.getDrawable();
                arrowTint = iv.getImageTintList();
                break;
            }
        }
        if (arrowDrawable == null) {
            int ddId = ctx.getResources().getIdentifier("ic_realtime_translation_dropdown", "drawable", pkg);
            if (ddId != 0) {
                arrowDrawable = ctx.getDrawable(ddId);
            }
        }

        // Hide original single-dropdown RelativeLayout (keep in tree so DataBinding never NPEs)
        origLayout.setVisibility(View.GONE);

        View existing = container.findViewWithTag("skt_sogou_unified_header");
        if (existing != null) {
            container.removeView(existing);
        }

        float density = ctx.getResources().getDisplayMetrics().density;
        int dp10 = Math.round(10f * density);
        int dp12 = Math.round(12f * density);
        int dp18 = Math.round(18f * density);

        LinearLayout unifiedRow = new LinearLayout(ctx);
        unifiedRow.setTag("skt_sogou_unified_header");
        unifiedRow.setOrientation(LinearLayout.HORIZONTAL);
        unifiedRow.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        View.OnClickListener pairPickerClick = v -> {
            try {
                XposedHelpers.callMethod(vm, "onClickTranslateMode", v);
            } catch (Throwable t) {
                XposedBridge.log(TAG + ": sogou onClickTranslateMode err: " + t);
            }
        };

        // Left: Source Language (weight 138, matching realtime_translation_view.xml)
        RelativeLayout leftWrap = new RelativeLayout(ctx);
        leftWrap.setGravity(Gravity.CENTER);
        leftWrap.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 138f));
        TextView sourceTv = createStyledSogouLangTextView(ctx, origTv, dp18);
        int sourceTvId = View.generateViewId();
        sourceTv.setId(sourceTvId);
        sourceTv.setOnClickListener(pairPickerClick);
        leftWrap.setOnClickListener(pairPickerClick);
        leftWrap.addView(sourceTv);
        leftWrap.addView(createSogouDropdownArrow(ctx, arrowDrawable, arrowTint, dp10, sourceTvId));

        // Center: Swap Button (weight 36, matching realtime_translation_view.xml)
        FrameLayout swapFrame = new FrameLayout(ctx);
        swapFrame.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 36f));
        ImageView swapBtn = new ImageView(ctx);
        FrameLayout.LayoutParams swapLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT);
        swapLp.gravity = Gravity.CENTER;
        swapLp.topMargin = dp12;
        swapLp.bottomMargin = dp12;
        swapBtn.setLayoutParams(swapLp);
        swapBtn.setSoundEffectsEnabled(false);

        int swapDrawableId = ctx.getResources().getIdentifier("ic_translation_change", "drawable", pkg);
        if (swapDrawableId != 0) {
            Drawable swapDr = ctx.getDrawable(swapDrawableId);
            if (swapDr != null) {
                swapBtn.setImageDrawable(swapDr.mutate());
            }
        }
        int swapTintAttr = ctx.getResources().getIdentifier("tsl_switch_btn_tint_color", "attr", pkg);
        ColorStateList swapTint = null;
        if (swapTintAttr != 0) {
            TypedValue tv = new TypedValue();
            if (ctx.getTheme().resolveAttribute(swapTintAttr, tv, true)) {
                if (tv.resourceId != 0) {
                    try {
                        swapTint = ctx.getColorStateList(tv.resourceId);
                    } catch (Throwable ignored) {
                    }
                } else {
                    swapTint = ColorStateList.valueOf(tv.data);
                }
            }
        }
        if (swapTint == null) {
            swapTint = origTv.getTextColors();
        }
        swapBtn.setImageTintList(swapTint);

        int swapDescId = ctx.getResources().getIdentifier(
                "accessibility_description_language_switch_button", "string", pkg);
        if (swapDescId != 0) {
            String desc = ctx.getString(swapDescId);
            swapBtn.setContentDescription(desc);
            swapBtn.setTooltipText(desc);
        }

        View.OnClickListener swapClick = v -> {
            try {
                Object engine = XposedHelpers.getObjectField(vm, "sogouEngine");
                List<?> modes = (List<?>) XposedHelpers.getObjectField(vm, "modeList");
                if (engine == null || modes == null) {
                    return;
                }
                int curIdx = (Integer) XposedHelpers.callMethod(engine, "c");
                if (curIdx <= 0) {
                    return;
                }
                int reversedIdx = (curIdx % 2 == 1) ? (curIdx + 1) : (curIdx - 1);
                if (reversedIdx >= 1 && reversedIdx < modes.size()) {
                    XposedHelpers.callMethod(vm, "playTouchFeedback");
                    XposedHelpers.callStaticMethod(vm.getClass(), "F", vm, Integer.valueOf(reversedIdx));
                }
            } catch (Throwable t) {
                XposedBridge.log(TAG + ": sogou swap pair err: " + t);
            }
        };
        swapBtn.setOnClickListener(swapClick);
        swapFrame.setOnClickListener(swapClick);
        swapFrame.addView(swapBtn);

        // Right: Target Language (weight 138, matching realtime_translation_view.xml)
        RelativeLayout rightWrap = new RelativeLayout(ctx);
        rightWrap.setGravity(Gravity.CENTER);
        rightWrap.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 138f));
        TextView targetTv = createStyledSogouLangTextView(ctx, origTv, dp18);
        int targetTvId = View.generateViewId();
        targetTv.setId(targetTvId);
        targetTv.setOnClickListener(pairPickerClick);
        rightWrap.setOnClickListener(pairPickerClick);
        rightWrap.addView(targetTv);
        rightWrap.addView(createSogouDropdownArrow(ctx, arrowDrawable, arrowTint, dp10, targetTvId));

        unifiedRow.addView(leftWrap);
        unifiedRow.addView(swapFrame);
        unifiedRow.addView(rightWrap);
        container.addView(unifiedRow);

        SogouHeaderRefs refs = new SogouHeaderRefs(sourceTv, targetTv, swapBtn, swapFrame);
        sogouHeaderMap.put(vm, refs);
        updateSogouHeaderText(ctx, vm, refs);
    }

    private TextView createStyledSogouLangTextView(Context ctx, TextView template, int paddingEndPx) {
        TextView tv = new TextView(ctx);
        tv.setLayoutParams(new RelativeLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
        tv.setGravity(Gravity.CENTER);
        tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        tv.setPaddingRelative(0, 0, paddingEndPx, 0);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, template.getTextSize());
        tv.setTextColor(template.getTextColors());
        tv.setTypeface(template.getTypeface());
        tv.setSoundEffectsEnabled(false);
        return tv;
    }

    private ImageView createSogouDropdownArrow(
            Context ctx, Drawable arrowDrawable, ColorStateList arrowTint, int sizePx, int alignEndId) {
        ImageView arrow = new ImageView(ctx);
        RelativeLayout.LayoutParams lp = new RelativeLayout.LayoutParams(sizePx, sizePx);
        lp.addRule(RelativeLayout.CENTER_VERTICAL);
        lp.addRule(RelativeLayout.ALIGN_END, alignEndId);
        arrow.setLayoutParams(lp);
        arrow.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        if (arrowDrawable != null && arrowDrawable.getConstantState() != null) {
            arrow.setImageDrawable(arrowDrawable.getConstantState().newDrawable(ctx.getResources()).mutate());
        } else if (arrowDrawable != null) {
            arrow.setImageDrawable(arrowDrawable);
        }
        if (arrowTint != null) {
            arrow.setImageTintList(arrowTint);
        }
        return arrow;
    }

    private void updateSogouHeaderText(Context ctx, Object vm, SogouHeaderRefs refs) {
        try {
            Object engine = XposedHelpers.getObjectField(vm, "sogouEngine");
            int modeIdx = engine != null ? (Integer) XposedHelpers.callMethod(engine, "c") : 0;
            String modeStr = (String) XposedHelpers.callMethod(vm, "getCurrentMode");
            if (modeStr == null) {
                modeStr = "";
            }
            Locale uiLocale = ctx.getResources().getConfiguration().getLocales().get(0);
            if (uiLocale == null) {
                uiLocale = Locale.getDefault();
            }

            String[] parts = modeStr.split("\\s*-\\s*");
            if (modeIdx > 0 && parts.length == 2) {
                refs.sourceTv.setText(formatSogouLangLabel(parts[0].trim(), uiLocale));
                refs.targetTv.setText(formatSogouLangLabel(parts[1].trim(), uiLocale));
                refs.swapBtn.setAlpha(1.0f);
                refs.swapBtn.setEnabled(true);
                refs.swapFrame.setClickable(true);
            } else {
                String autoLabel = modeStr.isEmpty() ? "Auto" : modeStr;
                refs.sourceTv.setText(autoLabel);
                refs.targetTv.setText(autoLabel);
                refs.swapBtn.setAlpha(0.35f);
                refs.swapBtn.setEnabled(false);
                refs.swapFrame.setClickable(false);
            }
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": updateSogouHeaderText err: " + t);
        }
    }

    private String formatSogouLangLabel(String raw, Locale uiLocale) {
        if (raw == null || raw.isEmpty()) {
            return "";
        }
        // Only expand 2-letter ASCII codes (e.g., "JA" -> "Japanese", "CN" -> "Chinese");
        // leave already-localized strings (e.g., "中文", "日语") untouched.
        if (raw.length() == 2
                && raw.charAt(0) >= 'A' && raw.charAt(0) <= 'Z'
                && raw.charAt(1) >= 'A' && raw.charAt(1) <= 'Z') {
            String tag = "CN".equals(raw) ? "zh" : raw.toLowerCase(Locale.ROOT);
            String name = Locale.forLanguageTag(tag).getDisplayLanguage(uiLocale);
            if (name != null && !name.isEmpty() && !name.equalsIgnoreCase(tag)) {
                return Character.toUpperCase(name.charAt(0)) + name.substring(1);
            }
        }
        return raw;
    }

    // 4. Remove 4-language maximum limit (UI toggle + backend SelectedLanguage manager + reorder)
    private void hookUnlimitedLanguages(ClassLoader cl) {
        try {
            XposedHelpers.findAndHookMethod("q70.k$c", cl, "O", boolean.class, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    refreshSettings(false);
                    if (!unlimitedLanguages) {
                        return;
                    }
                    boolean turningOn = (Boolean) param.args[0];
                    if (!turningOn) {
                        return;
                    }
                    try {
                        Object outerK = XposedHelpers.getObjectField(param.thisObject, "c");
                        Object vm = XposedHelpers.callStaticMethod(
                                XposedHelpers.findClass("q70.k", cl), "y", outerK);
                        List<?> list = (List<?>) XposedHelpers.callMethod(vm, "v");
                        param.setResult(list != null && !list.isEmpty());
                    } catch (Throwable t) {
                        XposedBridge.log(TAG + ": hook q70.k$c.O err: " + t);
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hook unlimitedLanguages q70.k$c.O err: " + t);
        }

        // Backend SelectedLanguage cap: ki.d.G(Language) and ki.m.G(Language) check size() < 4
        XC_MethodHook backendCapHook = new XC_MethodHook() {
            @Override
            protected void beforeHookedMethod(MethodHookParam param) {
                refreshSettings(false);
                if (!unlimitedLanguages) {
                    return;
                }
                Object lang = (param.args != null && param.args.length > 0) ? param.args[0] : null;
                param.setResult(Boolean.valueOf(lang != null));
            }
        };
        try {
            Class<?> kiD = XposedHelpers.findClass("ki.d", cl);
            XposedBridge.hookAllMethods(kiD, "G", backendCapHook);
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hook ki.d.G err: " + t);
        }
        try {
            Class<?> kiM = XposedHelpers.findClass("ki.m", cl);
            XposedBridge.hookAllMethods(kiM, "G", backendCapHook);
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hook ki.m.G err: " + t);
        }

        // Backend language list reorder cap: ki.b.x(int, int) checks to < 4
        try {
            XposedHelpers.findAndHookMethod("ki.b", cl, "x", int.class, int.class, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    refreshSettings(false);
                    if (!unlimitedLanguages) {
                        return;
                    }
                    try {
                        @SuppressWarnings("unchecked")
                        List<Object> list = (List<Object>) XposedHelpers.callMethod(param.thisObject, "j");
                        int from = (Integer) param.args[0];
                        int to = (Integer) param.args[1];
                        if (list != null && list.size() > 1
                                && from >= 0 && from < list.size()
                                && to >= 0 && to < list.size()) {
                            Collections.swap(list, from, to);
                        }
                        param.setResult(null);
                    } catch (Throwable t) {
                        XposedBridge.log(TAG + ": hook ki.b.x err: " + t);
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hook ki.b.x err: " + t);
        }
    }

    // 5. Native BeeWorld Toolbar Buttons: Simp./Trad., Swipe Input, Voice Input
    private void hookSogouAndNativeToolbar(ClassLoader cl) {
        try {
            XposedHelpers.findAndHookMethod("e40.g", cl, "P0", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    sogouWrapperRef = new WeakReference<>(param.thisObject);
                    postToMain(() -> syncAllBeeIcons());
                }
            });
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hook e40.g.P0 err: " + t);
        }

        // Hook all label getters on xe.j (BeeInfo) so our 3 custom buttons display proper labels underneath
        try {
            Class<?> beeInfoCls = XposedHelpers.findClass("xe.j", cl);
            XC_MethodHook labelHook = new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    if (param.thisObject != null) {
                        String lbl = beeInfoLabels.get(param.thisObject);
                        if (lbl != null) {
                            param.setResult(lbl);
                        }
                    }
                }
            };
            XposedBridge.hookAllMethods(beeInfoCls, "m", labelHook);
            XposedBridge.hookAllMethods(beeInfoCls, "n", labelHook);
            XposedBridge.hookAllMethods(beeInfoCls, "o", labelHook);
            XposedBridge.hookAllMethods(beeInfoCls, "u", labelHook);
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hook xe.j label methods err: " + t);
        }

        // Register custom bees inside BeeWorld.Y0(List) BEFORE sorting/placement so saved order
        // is restored 100% natively without scrambling primaryBeeItems!
        try {
            Class<?> beeWorldCls = XposedHelpers.findClass(
                    "com.samsung.android.honeyboard.beehive.viewmodel.BeeWorld", cl);
            XposedHelpers.findAndHookMethod(beeWorldCls, "Y0", List.class, new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    beeWorldRef = new WeakReference<>(param.thisObject);
                    refreshSettings(false);
                    if (!tradChineseShortcut || appContext == null) {
                        return;
                    }
                    try {
                        @SuppressWarnings("unchecked")
                        List<Object> origBees = (List<Object>) param.args[0];
                        if (origBees == null) {
                            return;
                        }
                        if (tradBeeState == null) {
                            tradBeeState = new CustomBeeState(BEE_ID_TRAD, LABEL_TRAD);
                        }
                        if (swipeBeeState == null) {
                            swipeBeeState = new CustomBeeState(BEE_ID_SWIPE, LABEL_SWIPE);
                        }
                        boolean hasTrad = false;
                        boolean hasSwipe = false;
                        for (Object b : origBees) {
                            if (b == null) continue;
                            Object idObj = XposedHelpers.callMethod(b, "getBeeId");
                            if (BEE_ID_TRAD.equals(idObj)) hasTrad = true;
                            else if (BEE_ID_SWIPE.equals(idObj)) hasSwipe = true;
                        }
                        List<Object> augmented = new ArrayList<>(origBees.size() + 2);
                        augmented.addAll(origBees);
                        if (!hasTrad) {
                            augmented.add(createCustomBeeProxy(appContext, cl, tradBeeState));
                        }
                        if (!hasSwipe) {
                            augmented.add(createCustomBeeProxy(appContext, cl, swipeBeeState));
                        }
                        param.args[0] = augmented;
                    } catch (Throwable t) {
                        XposedBridge.log(TAG + ": BeeWorld.Y0 before inject err: " + t);
                    }
                }

                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    refreshSettings(false);
                    if (!tradChineseShortcut || appContext == null) {
                        return;
                    }
                    try {
                        Object bw = param.thisObject;
                        boolean addedAny = false;
                        if (tradBeeState != null && XposedHelpers.callMethod(bw, "F", BEE_ID_TRAD) == null) {
                            Object proxy = createCustomBeeProxy(appContext, cl, tradBeeState);
                            if (Boolean.TRUE.equals(XposedHelpers.callMethod(bw, "p", proxy))) {
                                addedAny = true;
                            }
                        }
                        if (swipeBeeState != null && XposedHelpers.callMethod(bw, "F", BEE_ID_SWIPE) == null) {
                            Object proxy = createCustomBeeProxy(appContext, cl, swipeBeeState);
                            if (Boolean.TRUE.equals(XposedHelpers.callMethod(bw, "p", proxy))) {
                                addedAny = true;
                            }
                        }
                        if (addedAny) {
                            XposedHelpers.callMethod(bw, "R0", "skt_init", Boolean.FALSE);
                        }
                    } catch (Throwable t) {
                        XposedBridge.log(TAG + ": BeeWorld.Y0 after fallback err: " + t);
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hook BeeWorld.Y0 err: " + t);
        }

        // Persist toolbar order immediately after any drag-and-drop reorder in e0.f(...)
        try {
            Class<?> e0Cls = XposedHelpers.findClass(
                    "com.samsung.android.honeyboard.beehive.viewmodel.e0", cl);
            XposedBridge.hookAllMethods(e0Cls, "f", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    if (!Boolean.TRUE.equals(param.getResult())) {
                        return;
                    }
                    try {
                        Object bw = beeWorldRef.get();
                        if (bw != null) {
                            XposedHelpers.setBooleanField(bw, "r", true);
                            XposedHelpers.callMethod(bw, "R0", "skt_reorder", Boolean.FALSE);
                        }
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hook e0.f persist err: " + t);
        }

        // Expand primary toolbar capacity from 7 up to 9 buttons & scale proportionally when > 7
        hookToolbarCapacityAndScaling(cl);
    }

    private void hookToolbarCapacityAndScaling(ClassLoader cl) {
        // Primary toolbar max button count: lm.c.i() / lm.d.i() return hardcoded 7 -> raise to 9 when enabled!
        XC_MethodHook maxPrimaryHook = new XC_MethodHook() {
            @Override
            protected void afterHookedMethod(MethodHookParam param) {
                refreshSettings(false);
                if (!expandToolbar9) {
                    return;
                }
                Object res = param.getResult();
                if (res instanceof Integer) {
                    int cap = (Integer) res;
                    if (cap >= 5 && cap < 9) {
                        param.setResult(9);
                    }
                }
            }
        };
        for (String clsName : new String[]{"lm.c", "lm.d", "lm.g", "qm.c", "qm.d"}) {
            try {
                XposedHelpers.findAndHookMethod(clsName, cl, "i", maxPrimaryHook);
            } catch (Throwable ignored) {
            }
        }

        // Guard e0.d() (isPrimaryFull) and e0.k() (removeAtLast expel) so dragging 8th/9th button never bumps out existing ones
        try {
            Class<?> e0Cls = XposedHelpers.findClass(
                    "com.samsung.android.honeyboard.beehive.viewmodel.e0", cl);
            XposedHelpers.findAndHookMethod(e0Cls, "d", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    refreshSettings(false);
                    if (!expandToolbar9) {
                        return;
                    }
                    try {
                        List<?> primaryList = (List<?>) XposedHelpers.getObjectField(param.thisObject, "c");
                        if (primaryList != null) {
                            param.setResult(Boolean.valueOf(primaryList.size() >= 9));
                        }
                    } catch (Throwable ignored) {
                    }
                }
            });
            XposedHelpers.findAndHookMethod(e0Cls, "k", new XC_MethodHook() {
                @Override
                protected void beforeHookedMethod(MethodHookParam param) {
                    refreshSettings(false);
                    if (!expandToolbar9) {
                        return;
                    }
                    try {
                        List<?> primaryList = (List<?>) XposedHelpers.getObjectField(param.thisObject, "c");
                        if (primaryList != null && primaryList.size() <= 9) {
                            param.setResult(Boolean.FALSE);
                        }
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hook e0.d/k err: " + t);
        }

        try {
            Class<?> containerCls = XposedHelpers.findClass(
                    "com.samsung.android.honeyboard.beehive.view.BeeHivePrimaryContainer", cl);
            XposedBridge.hookAllConstructors(containerCls, new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        final ViewGroup vg = (ViewGroup) param.thisObject;
                        vg.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                            @Override
                            public void onLayoutChange(View v, int left, int top, int right, int bottom,
                                                       int oldLeft, int oldTop, int oldRight, int oldBottom) {
                                applyProportionalToolbarScaling(vg);
                            }
                        });
                        vg.setOnHierarchyChangeListener(new ViewGroup.OnHierarchyChangeListener() {
                            @Override
                            public void onChildViewAdded(View parent, View child) {
                                vg.post(() -> applyProportionalToolbarScaling(vg));
                            }

                            @Override
                            public void onChildViewRemoved(View parent, View child) {
                                vg.post(() -> applyProportionalToolbarScaling(vg));
                            }
                        });
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": hook BeeHivePrimaryContainer scaling err: " + t);
        }
    }

    private void applyProportionalToolbarScaling(ViewGroup vg) {
        int count = vg.getChildCount();
        List<View> visible = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            View child = vg.getChildAt(i);
            if (child != null && child.getVisibility() == View.VISIBLE) {
                visible.add(child);
            }
        }
        int n = visible.size();
        if (n <= 7) {
            for (View v : visible) {
                if (v.getScaleX() != 1f) {
                    v.setScaleX(1f);
                    v.setScaleY(1f);
                }
            }
            return;
        }
        float scale = 7.0f / (float) n;
        int totalW = vg.getWidth();
        int slotW = totalW > 0 ? totalW / n : 0;
        for (int i = 0; i < n; i++) {
            View v = visible.get(i);
            v.setScaleX(scale);
            v.setScaleY(scale);
            if (slotW > 0 && v.getWidth() > slotW) {
                int centerX = slotW * i + slotW / 2;
                int half = v.getWidth() / 2;
                v.setLeft(centerX - half);
                v.setRight(centerX + half);
            }
        }
    }

    private void registerCustomBeesInWorld(Object beeWorld, ClassLoader cl) {
        try {
            refreshSettings(false);
            if (!tradChineseShortcut) {
                return;
            }
            Context ctx = appContext;
            if (ctx == null) {
                return;
            }

            if (tradBeeState == null) {
                tradBeeState = new CustomBeeState(BEE_ID_TRAD, LABEL_TRAD);
            }
            if (swipeBeeState == null) {
                swipeBeeState = new CustomBeeState(BEE_ID_SWIPE, LABEL_SWIPE);
            }

            registerSingleBee(beeWorld, ctx, cl, tradBeeState);
            registerSingleBee(beeWorld, ctx, cl, swipeBeeState);
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": registerCustomBeesInWorld err: " + t);
        }
    }

    private void registerSingleBee(Object beeWorld, Context ctx, ClassLoader cl, CustomBeeState state) {
        try {
            Object existing = XposedHelpers.callMethod(beeWorld, "F", state.id);
            if (existing != null) {
                return;
            }
            Object beeProxy = createCustomBeeProxy(ctx, cl, state);
            Boolean added = (Boolean) XposedHelpers.callMethod(beeWorld, "p", beeProxy);
            XposedBridge.log(TAG + ": registered native BeeItem '" + state.id + "' -> " + added);
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": registerSingleBee " + state.id + " err: " + t);
        }
    }

    private Object createCustomBeeProxy(final Context ctx, final ClassLoader cl, final CustomBeeState state)
            throws Throwable {
        Class<?> beeIface = XposedHelpers.findClass("xe.b", cl);
        boolean currentVal = readToggleState(ctx, state.id);
        state.beeInfo = buildBeeInfo(ctx, cl, state.id, state.label, currentVal);
        state.lastState = currentVal;
        state.hasState = true;

        InvocationHandler handler = new InvocationHandler() {
            @Override
            public Object invoke(Object proxy, Method method, Object[] args) {
                String name = method.getName();
                switch (name) {
                    case "getBeeId":
                        return state.id;
                    case "getBeeInfo":
                        return state.beeInfo;
                    case "getBeeVisibility":
                        refreshSettings(false);
                        return tradChineseShortcut ? View.VISIBLE : View.GONE;
                    case "getBeeFlags":
                        return 1;
                    case "getPinBeePriority":
                    case "getSearchSuggestionType":
                        return 0;
                    case "isSelected":
                        return Boolean.valueOf(BEE_ID_SWIPE.equals(state.id) && state.lastState);
                    case "isPpAccepted":
                    case "isBeeSkipFinish":
                    case "isSearchable":
                    case "needLabel":
                        return Boolean.TRUE;
                    case "isSleep":
                        return Boolean.valueOf(state.sleeping);
                    case "setSleep":
                        if (args != null && args.length > 0 && args[0] instanceof Boolean) {
                            state.sleeping = (Boolean) args[0];
                        }
                        return null;
                    case "isNew":
                        return Boolean.valueOf(state.isNew);
                    case "setNew":
                        if (args != null && args.length > 0 && args[0] instanceof Boolean) {
                            state.isNew = (Boolean) args[0];
                        }
                        return null;
                    case "isFixedBee":
                    case "isDead":
                    case "isPinBee":
                    case "isTailBee":
                    case "isStealthBee":
                    case "isSystem":
                    case "isPrivilege":
                    case "isAsyncBadgeBee":
                    case "isExistingPrivacyPolicy":
                    case "isExpressibleOnly":
                    case "isExternalServiceExecuting":
                    case "isSearchSuggestAvailable":
                    case "isSearchableOnly":
                    case "isUsingExpandView":
                    case "isUsingNetwork":
                    case "needKeepContextMenu":
                    case "needRefreshVisibility":
                        return Boolean.FALSE;
                    case "setCallback":
                        if (args != null && args.length > 0) {
                            state.callback = args[0];
                        }
                        return null;
                    case "getCallback":
                        return state.callback;
                    case "execute":
                        handleCustomBeeClick(ctx, state);
                        return null;
                    case "toString":
                        return "CustomBee(" + state.id + ")";
                    case "hashCode":
                        return state.id.hashCode();
                    case "equals":
                        return args != null && args.length > 0 && args[0] == proxy;
                    default:
                        Class<?> rt = method.getReturnType();
                        if (rt == boolean.class) return Boolean.FALSE;
                        if (rt == int.class) return 0;
                        return null;
                }
            }
        };
        return Proxy.newProxyInstance(cl, new Class<?>[]{beeIface}, handler);
    }

    private Object buildBeeInfo(Context ctx, ClassLoader cl, String id, String label, boolean enabled)
            throws Throwable {
        Class<?> builderCls = XposedHelpers.findClass("xe.j$a", cl);
        Bitmap bmp;
        if (BEE_ID_TRAD.equals(id)) {
            bmp = renderTradIconBitmap(enabled);
        } else {
            bmp = renderSwipeIconBitmap(enabled);
        }
        Icon icon = Icon.createWithBitmap(bmp);
        Object builder = XposedHelpers.newInstance(
                builderCls, ctx, icon, android.R.string.ok, ctx.getResources(), label);
        try {
            XposedHelpers.callMethod(builder, "s", label);
        } catch (Throwable ignored) {
        }
        Object info = XposedHelpers.callMethod(builder, "a");
        beeInfoLabels.put(info, label);
        return info;
    }

    private Bitmap renderTradIconBitmap(boolean isTrad) {
        int size = 96;
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setColor(Color.WHITE);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        paint.setTextSize(54f);
        Paint.FontMetrics fm = paint.getFontMetrics();
        float y = size / 2f - (fm.ascent + fm.descent) / 2f;
        canvas.drawText(isTrad ? "繁" : "简", size / 2f, y, paint);
        return bmp;
    }

    private Bitmap renderSwipeIconBitmap(boolean enabled) {
        int size = 96;
        Bitmap bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        stroke.setColor(Color.WHITE);
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeWidth(7.5f);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);

        // Smooth S-curve swipe gesture trail
        Path path = new Path();
        path.moveTo(20f, 68f);
        path.cubicTo(30f, 24f, 52f, 24f, 50f, 52f);
        path.cubicTo(48f, 74f, 68f, 72f, 76f, 34f);
        canvas.drawPath(path, stroke);

        // Filled dot when ON, hollow ring when OFF
        Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
        dot.setColor(Color.WHITE);
        dot.setStyle(enabled ? Paint.Style.FILL : Paint.Style.STROKE);
        dot.setStrokeWidth(5.5f);
        canvas.drawCircle(76f, 32f, 7.5f, dot);
        return bmp;
    }

    private boolean readToggleState(Context ctx, String id) {
        if (BEE_ID_TRAD.equals(id)) {
            return isTradChineseEnabled(ctx);
        }
        return isSwipeInputEnabled(ctx);
    }

    private void syncAllBeeIcons() {
        Context ctx = appContext;
        if (ctx == null || hostCl == null) {
            return;
        }
        syncBeeIfChanged(ctx, tradBeeState);
        syncBeeIfChanged(ctx, swipeBeeState);
    }

    private void syncBeeIfChanged(Context ctx, CustomBeeState state) {
        if (state == null) {
            return;
        }
        boolean current = readToggleState(ctx, state.id);
        if (state.hasState && current == state.lastState) {
            return;
        }
        updateBeeIconNow(ctx, state, current);
    }

    private void updateBeeIconNow(Context ctx, CustomBeeState state, boolean newVal) {
        try {
            state.lastState = newVal;
            state.hasState = true;
            state.beeInfo = buildBeeInfo(ctx, hostCl, state.id, state.label, newVal);

            // Use official Lxe/b$a;.b() callback to refresh ONLY beeInfo, visibility, and selected
            // without triggering full DataBinding notifyChange() or hiding the item.
            Object cb = state.callback;
            if (cb != null) {
                XposedHelpers.callMethod(cb, "b");
            }
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": updateBeeIconNow " + state.id + " err: " + t);
        }
    }

    private void handleCustomBeeClick(Context ctx, CustomBeeState state) {
        if (BEE_ID_TRAD.equals(state.id)) {
            toggleTradChinese(ctx, state);
        } else if (BEE_ID_SWIPE.equals(state.id)) {
            toggleSwipeInput(ctx, state);
        }
    }

    private SharedPreferences getHoneyboardPrefs(Context ctx) {
        return ctx.getSharedPreferences(ctx.getPackageName() + "_preferences", Context.MODE_PRIVATE);
    }

    private void writeHoneyboardPref(Context ctx, String key, Object value) {
        boolean wroteViaCkN = false;
        try {
            Class<?> ckN = XposedHelpers.findClass("ck.n", hostCl);
            Object instance = XposedHelpers.callStaticMethod(ckN, "d");
            XposedHelpers.callMethod(instance, "y", key, value);
            wroteViaCkN = true;
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": ck.n.y(" + key + ") fallback: " + t);
        }
        if (!wroteViaCkN) {
            try {
                SharedPreferences.Editor ed = getHoneyboardPrefs(ctx).edit();
                if (value instanceof Boolean) {
                    ed.putBoolean(key, (Boolean) value);
                } else if (value instanceof Integer) {
                    ed.putInt(key, (Integer) value);
                } else if (value instanceof String) {
                    ed.putString(key, (String) value);
                }
                ed.apply();
            } catch (Throwable ignored) {
            }
        }
    }

    private boolean isTradChineseEnabled(Context ctx) {
        try {
            Object sogou = sogouWrapperRef.get();
            if (sogou != null) {
                Object q50b = XposedHelpers.callMethod(sogou, "O");
                Object cko = XposedHelpers.callMethod(q50b, "n");
                return (Boolean) XposedHelpers.callMethod(cko, "N0");
            }
        } catch (Throwable ignored) {
        }
        try {
            return getHoneyboardPrefs(ctx).getBoolean(PREF_TRAD_KEY, false);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private void toggleTradChinese(Context ctx, CustomBeeState state) {
        boolean next = !isTradChineseEnabled(ctx);
        writeHoneyboardPref(ctx, PREF_TRAD_KEY, Boolean.valueOf(next));

        try {
            Object sogou = sogouWrapperRef.get();
            if (sogou != null) {
                Object baseImpl = XposedHelpers.getObjectField(sogou, "y");
                if (baseImpl != null) {
                    Class<?> paramEnum = XposedHelpers.findClass(
                            "com.sohu.inputmethod.sdk.base.BaseCommons$d", hostCl);
                    Object tradParam = XposedHelpers.getStaticObjectField(paramEnum, "b");
                    XposedHelpers.callMethod(baseImpl, "setCoreParameter",
                            tradParam, new Object[]{Boolean.valueOf(next)});
                }
                XposedHelpers.callMethod(sogou, "P0");
            }
        } catch (Throwable t) {
            XposedBridge.log(TAG + ": live Sogou update err: " + t);
        }

        updateBeeIconNow(ctx, state, next);
    }

    private boolean isSwipeInputEnabled(Context ctx) {
        try {
            SharedPreferences sp = getHoneyboardPrefs(ctx);
            String mode = sp.getString(PREF_SWIPE_MODE, PREF_SWIPE_CONT);
            return PREF_SWIPE_CONT.equals(mode) || sp.getBoolean(PREF_SWIPE_CONT, false);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private void toggleSwipeInput(Context ctx, CustomBeeState state) {
        boolean next = !isSwipeInputEnabled(ctx);
        writeHoneyboardPref(ctx, PREF_SWIPE_MODE, next ? PREF_SWIPE_CONT : PREF_SWIPE_NONE);
        writeHoneyboardPref(ctx, PREF_SWIPE_CONT, Boolean.valueOf(next));
        writeHoneyboardPref(ctx, PREF_SWIPE_NONE, Boolean.valueOf(!next));
        updateBeeIconNow(ctx, state, next);
    }
}
