package io.github.unibluee.samsungkeyboardtweak.xposed;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

public final class FlagIndex {
    private static final Pattern COMBINING_MARKS = Pattern.compile("\\p{InCombiningDiacriticalMarks}+");

    private static final class Entry {
        final String flag;
        final List<String> tokens = new ArrayList<>();

        Entry(String flag) {
            this.flag = flag;
        }
    }

    private static volatile boolean initialized = false;
    private static final List<Entry> ENTRIES = new ArrayList<>();
    private static final Map<String, Entry> FLAG_TO_ENTRY = new HashMap<>();
    // Full-name exact map (used for live typing prediction — safe, no 1-char or ambiguous 2-char Latin)
    private static final Map<String, List<String>> PRED_MAP = new HashMap<>();
    // All-token exact map (used for Emoji Search — includes ISO-2 codes & Pinyin initials)
    private static final Map<String, List<String>> SEARCH_MAP = new HashMap<>();

    private static final Set<String> SMILEY_PLACEHOLDERS = new HashSet<>(Arrays.asList(
            "😀", "😃", "😄", "😁", "🙂", "😊", "☺", "☺️", "😉", "😌", "😀\uFE0F", "☺\uFE0F"
    ));

    private static final Locale[] SUPPORTED_LOCALES = new Locale[]{
            Locale.ENGLISH,
            Locale.SIMPLIFIED_CHINESE,
            Locale.TRADITIONAL_CHINESE,
            new Locale("zh", "HK"),
            new Locale("es"),
            new Locale("ja"),
            new Locale("ko"),
            new Locale("fr"),
            new Locale("de"),
            new Locale("ru"),
            new Locale("pt"),
            new Locale("it"),
            new Locale("ar"),
            new Locale("vi"),
            new Locale("th"),
            new Locale("id"),
            new Locale("tr"),
            new Locale("pl"),
            new Locale("nl"),
            new Locale("uk"),
            new Locale("fa"),
            new Locale("hi"),
            new Locale("ms"),
            new Locale("sv")
    };

    private FlagIndex() {
    }

    private static void ensureInitialized() {
        if (initialized) {
            return;
        }
        synchronized (FlagIndex.class) {
            if (initialized) {
                return;
            }
            buildIndex();
            initialized = true;
        }
    }

    private static void buildIndex() {
        // 1. Auto-index ALL 249 ISO-3166 countries & territories across 24+ languages via Android ICU CLDR!
        //    Includes Falkland Islands (福克兰群岛 / 福克蘭群島 / Islas Malvinas), Svalbard, Gibraltar, etc.
        Locale defLocale = Locale.getDefault();
        String[] isoCountries = Locale.getISOCountries();
        for (String iso2 : isoCountries) {
            if (iso2 == null || iso2.length() != 2) {
                continue;
            }
            String flag = isoToFlag(iso2);
            // Add ISO-2 code to search-only index (never triggers live typing false positives)
            addToken(flag, iso2, false);

            Locale region = new Locale("", iso2);
            if (defLocale != null) {
                addRegionDisplayName(flag, region.getDisplayCountry(defLocale));
            }
            for (Locale lang : SUPPORTED_LOCALES) {
                addRegionDisplayName(flag, region.getDisplayCountry(lang));
            }
        }

        // 2. Curated common aliases, short forms, Pinyin, and Pinyin initials (search-only for short Latin)
        addAliases("CN", new String[]{"中国", "中國", "中华人民共和国", "中華人民共和國", "zhongguo", "prc"}, new String[]{"zg"});
        addAliases("TW", new String[]{"台湾", "台灣", "臺灣", "中华民国", "中華民國", "taiwan", "formosa"}, new String[]{"tw", "roc"});
        addAliases("HK", new String[]{"香港", "中国香港", "中國香港", "xianggang", "hongkong"}, new String[]{"xg"});
        addAliases("MO", new String[]{"澳门", "澳門", "中国澳门", "中國澳門", "aomen", "macau", "macao"}, new String[]{"am"});
        addAliases("JP", new String[]{"日本", "riben"}, new String[]{"rb"});
        addAliases("KR", new String[]{"韩国", "韓國", "南韩", "南韓", "hanguo", "korea", "corea"}, new String[]{"hg"});
        addAliases("KP", new String[]{"朝鲜", "朝鮮", "北韩", "北韓", "chaoxian", "beihan", "dprk"}, new String[]{"cx", "bh"});
        addAliases("US", new String[]{"美国", "美國", "美利坚", "美利堅", "meiguo", "usa", "america", "eeuu", "ee.uu."}, new String[]{"mg"});
        addAliases("GB", new String[]{"英国", "英國", "大英", "不列颠", "不列顛", "yingguo", "britain", "great britain", "reino unido"}, new String[]{"yg", "uk"});
        addAliases("FR", new String[]{"法国", "法國", "faguo"}, new String[]{"fg"});
        addAliases("RU", new String[]{"俄罗斯", "俄羅斯", "俄国", "俄國", "eluosi", "eguo"}, new String[]{"els"});
        addAliases("DE", new String[]{"德国", "德國", "deguo"}, new String[]{"dg"});
        addAliases("IT", new String[]{"意大利", "義大利", "yidali"}, new String[]{"ydl"});
        addAliases("ES", new String[]{"西班牙", "xibanya"}, new String[]{"xby"});
        addAliases("PT", new String[]{"葡萄牙", "putaoya"}, new String[]{"pty"});
        addAliases("NL", new String[]{"荷兰", "荷蘭", "helan", "holland", "holanda"}, new String[]{"hl"});
        addAliases("BE", new String[]{"比利时", "比利時", "bilishi"}, new String[]{"bls"});
        addAliases("CH", new String[]{"瑞士", "ruishi"}, new String[]{"rs"});
        addAliases("SE", new String[]{"瑞典", "ruidian"}, new String[]{"rd"});
        addAliases("NO", new String[]{"挪威", "nuowei"}, new String[]{"nw"});
        addAliases("FI", new String[]{"芬兰", "芬蘭", "fenlan"}, new String[]{"fl"});
        addAliases("DK", new String[]{"丹麦", "丹麥", "danmai"}, new String[]{"dm"});
        addAliases("IE", new String[]{"爱尔兰", "愛爾蘭", "aierlan"}, new String[]{"ael"});
        addAliases("PL", new String[]{"波兰", "波蘭", "bolan"}, new String[]{"bl"});
        addAliases("UA", new String[]{"乌克兰", "烏克蘭", "wukelan"}, new String[]{"wkl"});
        addAliases("GR", new String[]{"希腊", "希臘", "xila"}, new String[]{"xl"});
        addAliases("TR", new String[]{"土耳其", "tuerqi", "turkiye"}, new String[]{"teq"});
        addAliases("IL", new String[]{"以色列", "yiselie"}, new String[]{"ysl"});
        addAliases("PS", new String[]{"巴勒斯坦", "balesitan"}, new String[]{"blst"});
        addAliases("SA", new String[]{"沙特", "沙特阿拉伯", "沙烏地阿拉伯", "shate", "saudi"}, new String[]{"st", "stalb"});
        addAliases("AE", new String[]{"阿联酋", "阿聯酋", "迪拜", "杜拜", "alianqiu", "uae", "dubai", "emiratos arabes"}, new String[]{"alq"});
        addAliases("CA", new String[]{"加拿大", "jianada"}, new String[]{"jnd"});
        addAliases("MX", new String[]{"墨西哥", "moxige", "mejico"}, new String[]{"mxg"});
        addAliases("BR", new String[]{"巴西", "baxi"}, new String[]{"bx"});
        addAliases("AR", new String[]{"阿根廷", "agenting"}, new String[]{"agt"});
        addAliases("AU", new String[]{"澳大利亚", "澳大利亞", "澳洲", "aodaliya", "aozhou"}, new String[]{"adly", "az"});
        addAliases("NZ", new String[]{"新西兰", "紐西蘭", "纽西兰", "xinxilan", "niuxilan"}, new String[]{"xxl", "nxl"});
        addAliases("SG", new String[]{"新加坡", "星加坡", "狮城", "獅城", "xinjiapo"}, new String[]{"xjp"});
        addAliases("MY", new String[]{"马来西亚", "馬來西亞", "大马", "大馬", "malaixiya"}, new String[]{"mlxy"});
        addAliases("TH", new String[]{"泰国", "泰國", "taiguo"}, new String[]{"tg"});
        addAliases("VN", new String[]{"越南", "yuenan", "viet nam"}, new String[]{"yn"});
        addAliases("PH", new String[]{"菲律宾", "菲律賓", "feilvbin"}, new String[]{"flb"});
        addAliases("ID", new String[]{"印尼", "印度尼西亚", "印度尼西亞", "yinni"}, new String[]{"ydnxy"});
        addAliases("IN", new String[]{"印度", "yindu"}, new String[]{"yd"});
        addAliases("PK", new String[]{"巴基斯坦", "bajisitan"}, new String[]{"bjst"});
        addAliases("FK", new String[]{"福克兰群岛", "福克蘭群島", "福克兰", "福克蘭", "马尔维纳斯群岛", "馬爾維納斯群島", "马尔维纳斯", "马岛", "馬島", "falkland", "falklands", "falkland islands", "malvinas", "islas malvinas", "fukelan"}, new String[]{"fk", "fkl", "fklqd"});
        addAliases("EU", new String[]{"欧盟", "歐盟", "欧洲联盟", "歐洲聯盟", "oumeng", "european union", "union europea"}, new String[]{"eu", "om", "ue"});
        addAliases("UN", new String[]{"联合国", "聯合國", "lianheguo", "united nations", "naciones unidas", "onu"}, new String[]{"un", "lhg"});
        addAliases("XK", new String[]{"科索沃", "kesuowo", "kosovo"}, new String[]{"xk", "ksw"});

        // Special subdivision & non-country flags
        addRaw("🏴\uDB40\uDC67\uDB40\uDC62\uDB40\uDC65\uDB40\uDC6E\uDB40\uDC67\uDB40\uDC7F",
                new String[]{"英格兰", "英格蘭", "yinggelan", "england", "inglaterra", "angleterre", "イングランド", "잉글랜드"},
                new String[]{"ygl"});
        addRaw("🏴\uDB40\uDC67\uDB40\uDC62\uDB40\uDC73\uDB40\uDC63\uDB40\uDC74\uDB40\uDC7F",
                new String[]{"苏格兰", "蘇格蘭", "sugelan", "scotland", "escocia", "ecosse", "schottland", "スコットランド", "스코틀랜드"},
                new String[]{"sgl"});
        addRaw("🏴\uDB40\uDC67\uDB40\uDC62\uDB40\uDC77\uDB40\uDC6C\uDB40\uDC73\uDB40\uDC7F",
                new String[]{"威尔士", "威爾斯", "weiershi", "wales", "gales", "ウェールズ", "웨일스"},
                new String[]{"wes"});
        addRaw("🏳️‍🌈", new String[]{"彩虹旗", "caihongqi", "rainbow flag", "bandera arcoiris", "pride"}, new String[]{"chq"});
        addRaw("🏳️‍⚧️", new String[]{"跨性别旗", "跨性別旗", "kuaxingbieqi", "transgender flag", "bandera trans"}, new String[]{"kxbq"});
        addRaw("🏴‍☠️", new String[]{"海盗旗", "海盜旗", "haidaoqi", "pirate flag", "bandera pirata"}, new String[]{"hdq"});
        addRaw("🏁", new String[]{"格子旗", "方格旗", "geziqi", "checkered flag", "bandera a cuadros"}, new String[]{"gzq"});
        addRaw("🚩", new String[]{"三角旗", "红旗", "紅旗", "sanjiaoqi", "hongqi", "triangular flag", "red flag"}, new String[]{});
        addRaw("🎌", new String[]{"交叉旗", "jiaochaqi", "crossed flags"}, new String[]{});
        addRaw("🏳️", new String[]{"白旗", "baiqi", "white flag", "bandera blanca"}, new String[]{});
        addRaw("🏴", new String[]{"黑旗", "heiqi", "black flag", "bandera negra"}, new String[]{});
    }

    private static void addRegionDisplayName(String flag, String displayName) {
        if (displayName == null) {
            return;
        }
        String trimmed = displayName.trim();
        if (trimmed.length() < 2) {
            return;
        }
        addToken(flag, trimmed, true);
        // Handle parenthetical CLDR names like "Falkland Islands (Islas Malvinas)" or "中国香港特别行政区"
        int pOpen = trimmed.indexOf('(');
        int pClose = trimmed.indexOf(')');
        if (pOpen > 1 && pClose > pOpen + 1) {
            String before = trimmed.substring(0, pOpen).trim();
            String inside = trimmed.substring(pOpen + 1, pClose).trim();
            if (before.length() >= 2) {
                addToken(flag, before, true);
            }
            if (inside.length() >= 2) {
                addToken(flag, inside, true);
            }
        }
        int jpOpen = trimmed.indexOf('（');
        int jpClose = trimmed.indexOf('）');
        if (jpOpen > 1 && jpClose > jpOpen + 1) {
            String before = trimmed.substring(0, jpOpen).trim();
            String inside = trimmed.substring(jpOpen + 1, jpClose).trim();
            if (before.length() >= 2) {
                addToken(flag, before, true);
            }
            if (inside.length() >= 2) {
                addToken(flag, inside, true);
            }
        }
    }

    private static void addAliases(String iso2, String[] predAndSearch, String[] searchOnly) {
        addRaw(isoToFlag(iso2), predAndSearch, searchOnly);
    }

    private static void addRaw(String flag, String[] predAndSearch, String[] searchOnly) {
        if (flag == null || flag.isEmpty()) {
            return;
        }
        for (String k : predAndSearch) {
            addToken(flag, k, true);
        }
        for (String k : searchOnly) {
            addToken(flag, k, false);
        }
    }

    private static void addToken(String flag, String raw, boolean allowPrediction) {
        String k = normalize(raw);
        if (k.isEmpty()) {
            return;
        }
        Entry entry = FLAG_TO_ENTRY.get(flag);
        if (entry == null) {
            entry = new Entry(flag);
            FLAG_TO_ENTRY.put(flag, entry);
            ENTRIES.add(entry);
        }
        if (!entry.tokens.contains(k)) {
            entry.tokens.add(k);
        }

        addToMap(SEARCH_MAP, k, flag);
        if (allowPrediction && isSafePredictionKey(k)) {
            addToMap(PRED_MAP, k, flag);
        }
    }

    private static boolean isSafePredictionKey(String k) {
        if (k.length() < 2) {
            return false;
        }
        // Check if purely ASCII/Latin — require at least 3 chars to avoid 2-letter word collisions
        // (e.g. "in", "is", "no", "to", "do", "la", "es", "de", "be", "me", "so", "it", "at", "us", "my", "am")
        boolean allAscii = true;
        for (int i = 0; i < k.length(); i++) {
            if (k.charAt(i) > 127) {
                allAscii = false;
                break;
            }
        }
        return !allAscii || k.length() >= 3;
    }

    private static void addToMap(Map<String, List<String>> map, String key, String flag) {
        List<String> list = map.get(key);
        if (list == null) {
            list = new ArrayList<>(2);
            map.put(key, list);
        }
        if (!list.contains(flag)) {
            list.add(flag);
        }
    }

    public static String normalize(String s) {
        if (s == null) {
            return "";
        }
        String trimmed = s.trim().toLowerCase(Locale.ROOT);
        if (trimmed.isEmpty()) {
            return "";
        }
        String nfd = Normalizer.normalize(trimmed, Normalizer.Form.NFD);
        return COMBINING_MARKS.matcher(nfd).replaceAll("");
    }

    public static String normalizeEmoji(String s) {
        if (s == null) {
            return "";
        }
        return s.replace("\uFE0F", "").trim();
    }

    private static String isoToFlag(String iso2) {
        if (iso2 == null || iso2.length() != 2) {
            return "";
        }
        int c1 = 0x1F1E6 + (Character.toUpperCase(iso2.charAt(0)) - 'A');
        int c2 = 0x1F1E6 + (Character.toUpperCase(iso2.charAt(1)) - 'A');
        return new String(Character.toChars(c1)) + new String(Character.toChars(c2));
    }

    public static boolean isSmileyPlaceholder(String s) {
        return s != null && SMILEY_PLACEHOLDERS.contains(s.trim());
    }

    private static String stripFlagSuffix(String key) {
        if (key.endsWith("国旗") || key.endsWith("國旗")) {
            return key.substring(0, key.length() - 2).trim();
        }
        if (key.endsWith(" flag")) {
            return key.substring(0, key.length() - 5).trim();
        }
        if (key.startsWith("bandera de ")) {
            return key.substring(11).trim();
        }
        if (key.startsWith("bandera ")) {
            return key.substring(8).trim();
        }
        return key;
    }

    /** Safe exact match for live keyboard candidate prediction (no 1-char or 2-letter Latin false positives). */
    public static List<String> matchForPrediction(String text) {
        ensureInitialized();
        String key = normalize(text);
        if (!isSafePredictionKey(key)) {
            return null;
        }
        List<String> direct = PRED_MAP.get(key);
        if (direct != null) {
            return direct;
        }
        String stripped = stripFlagSuffix(key);
        if (!stripped.equals(key) && isSafePredictionKey(stripped)) {
            return PRED_MAP.get(stripped);
        }
        return null;
    }

    /** Full multilingual Emoji Search across all 249 territories x 24+ languages + ISO-2 + Pinyin initials. */
    public static List<String> search(String query, int limit) {
        ensureInitialized();
        List<String> out = new ArrayList<>();
        String q = normalize(query);
        if (q.isEmpty()) {
            return out;
        }
        String stripped = stripFlagSuffix(q);
        if (!stripped.isEmpty()) {
            q = stripped;
        }

        LinkedHashSet<String> seen = new LinkedHashSet<>();

        // 1. Exact matches first
        List<String> exact = SEARCH_MAP.get(q);
        if (exact != null) {
            seen.addAll(exact);
        }

        // 2. Prefix matches (CJK >= 1 char, Latin >= 2 chars)
        boolean isCjk = q.charAt(0) > 127;
        if (isCjk || q.length() >= 2) {
            for (Entry e : ENTRIES) {
                if (seen.size() >= limit) {
                    break;
                }
                for (String tok : e.tokens) {
                    if (tok.startsWith(q)) {
                        seen.add(e.flag);
                        break;
                    }
                }
            }
        }

        // 3. Substring matches (CJK >= 2 chars, Latin >= 3 chars)
        if (seen.size() < limit && ((isCjk && q.length() >= 2) || q.length() >= 3)) {
            for (Entry e : ENTRIES) {
                if (seen.size() >= limit) {
                    break;
                }
                for (String tok : e.tokens) {
                    if (tok.contains(q)) {
                        seen.add(e.flag);
                        break;
                    }
                }
            }
        }

        int count = 0;
        for (String f : seen) {
            if (count++ >= limit) {
                break;
            }
            out.add(f);
        }
        return out;
    }
}
