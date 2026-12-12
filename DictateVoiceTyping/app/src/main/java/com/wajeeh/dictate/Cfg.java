package com.wajeeh.dictate;

import android.content.Context;
import android.content.SharedPreferences;

/** All saved settings. */
final class Cfg {
    private Cfg() {}

    static final int SILENCE_MIN = 1, SILENCE_MAX = 30, SILENCE_DEFAULT = 5;

    static SharedPreferences p(Context c) {
        return c.getApplicationContext().getSharedPreferences("typing_plugin", 0);
    }

    static String getLang(Context c) {
        String v = p(c).getString("lang", "");
        if (Modes.byId(v) != null) return v;
        // names saved by older versions are moved to the new modes
        if (v.equals("roman_urdu")) { setLang(c, "english"); return "english"; }
        if (v.equals("urdu")) { setLang(c, "urdu_english"); return "urdu_english"; }
        if (v.equals("hindi")) { setLang(c, "hindi_english"); return "hindi_english"; }
        return Modes.ALL[0].id;
    }

    static void setLang(Context c, String id) {
        p(c).edit().putString("lang", id).apply();
    }

    static int silence(Context c) {
        int v = SILENCE_DEFAULT;
        try { v = Integer.parseInt(p(c).getString("silence", String.valueOf(SILENCE_DEFAULT))); } catch (Exception e) { }
        if (v < SILENCE_MIN) v = SILENCE_MIN;
        if (v > SILENCE_MAX) v = SILENCE_MAX;
        return v;
    }

    static void setSilence(Context c, int v) {
        p(c).edit().putString("silence", String.valueOf(v)).apply();
    }

    static String lastHeard(Context c) { return p(c).getString("last_heard", ""); }
    static void setLastHeard(Context c, String s) { p(c).edit().putString("last_heard", s).apply(); }

    // which TXT file a language uses (default = its standard file)
    static String fileName(Context c, Modes.Mode m) {
        String v = p(c).getString("dfile_" + m.id, "");
        return v.isEmpty() ? m.file : v;
    }
    static void setFileName(Context c, Modes.Mode m, String name) {
        p(c).edit().putString("dfile_" + m.id, name).apply();
    }

    // folder of the dictionary TXT files (default = Documents/Dictate Voice Typing)
    static String dictFolder(Context c) {
        String v = p(c).getString("dict_folder", "").trim();
        return v.isEmpty() ? Dict.DEFAULT_DIR : v;
    }
    static void setDictFolder(Context c, String v) {
        p(c).edit().putString("dict_folder", v == null ? "" : v.trim()).apply();
    }

    static String code(Context c, Modes.Mode m) {
        String v = p(c).getString("code_" + m.id, "").trim();
        return v.isEmpty() ? m.code : v;
    }
    static void setCode(Context c, Modes.Mode m, String v) {
        p(c).edit().putString("code_" + m.id, v == null ? "" : v.trim()).apply();
    }

    static String punct(Context c, Modes.Mode m) {
        return p(c).getString("punct_" + m.id, m.punct);
    }
    static void setPunct(Context c, Modes.Mode m, String v) {
        p(c).edit().putString("punct_" + m.id, v == null ? "" : v).apply();
    }

    static boolean showAlways(Context c) { return p(c).getBoolean("show_always", false); }
    static void setShowAlways(Context c, boolean b) { p(c).edit().putBoolean("show_always", b).apply(); }

    // emoji file used together with the dictionary of every language
    static boolean emojiOn(Context c) { return p(c).getBoolean("emoji_on", true); }
    static void setEmojiOn(Context c, boolean b) { p(c).edit().putBoolean("emoji_on", b).apply(); }

    // pure Urdu file used together with the Urdu + English dictionary
    static boolean pureUrduOn(Context c) { return p(c).getBoolean("pure_urdu_on", true); }
    static void setPureUrduOn(Context c, boolean b) { p(c).edit().putBoolean("pure_urdu_on", b).apply(); }

    static boolean speakResult(Context c) { return p(c).getBoolean("speak_result", true); }
    static void setSpeakResult(Context c, boolean b) { p(c).edit().putBoolean("speak_result", b).apply(); }

    static boolean addPunct(Context c) { return p(c).getBoolean("add_punct", true); }
    static void setAddPunct(Context c, boolean b) { p(c).edit().putBoolean("add_punct", b).apply(); }

    // button position (dp)
    static int kbGap(Context c) { return p(c).getInt("kb_gap", 8); }
    static void setKbGap(Context c, int v) { p(c).edit().putInt("kb_gap", v).apply(); }
    static int bottomOffset(Context c) { return p(c).getInt("bottom_offset", 130); }
    static void setBottomOffset(Context c, int v) { p(c).edit().putInt("bottom_offset", v).apply(); }

    // ===== a symbol at the start / end of every typed word (chosen in Settings) =====
    /** {symbol, name shown in the combo box} */
    static final String[][] SYMBOLS = {
        {"*", "*  star"}, {"\"", "\"  double quote"}, {"'", "'  single quote"},
        {"(", "(  round bracket open"}, {")", ")  round bracket close"},
        {"[", "[  square bracket open"}, {"]", "]  square bracket close"},
        {"{", "{  curly bracket open"}, {"}", "}  curly bracket close"},
        {"<", "<  less than"}, {">", ">  greater than"},
        {"~", "~  tilde"}, {"_", "_  underscore"}, {"-", "-  dash"}, {"=", "=  equal"},
        {"+", "+  plus"}, {"#", "#  hash"}, {"@", "@  at"}, {"|", "|  bar"}, {"/", "/  slash"},
        {"\u00AB", "\u00AB  left double angle"}, {"\u00BB", "\u00BB  right double angle"},
        {"\u201C", "\u201C  curly quote open"}, {"\u201D", "\u201D  curly quote close"},
        {"\u2018", "\u2018  curly single quote open"}, {"\u2019", "\u2019  curly single quote close"},
        {"\u300C", "\u300C  corner bracket open"}, {"\u300D", "\u300D  corner bracket close"},
        {"\u3010", "\u3010  thick bracket open"}, {"\u3011", "\u3011  thick bracket close"},
        {"\u2605", "\u2605  black star"}, {"\u2606", "\u2606  white star"},
        {"\u2665", "\u2665  heart"}, {"\u2726", "\u2726  four point star"},
        {"\u2714", "\u2714  check mark"}, {"\u2022", "\u2022  bullet"}
    };

    static boolean wrapStartOn(Context c) { return p(c).getBoolean("wrap_start_on", false); }
    static void setWrapStartOn(Context c, boolean b) { p(c).edit().putBoolean("wrap_start_on", b).apply(); }
    static boolean wrapEndOn(Context c) { return p(c).getBoolean("wrap_end_on", false); }
    static void setWrapEndOn(Context c, boolean b) { p(c).edit().putBoolean("wrap_end_on", b).apply(); }
    static String wrapStart(Context c) { return p(c).getString("wrap_start", "*"); }
    static void setWrapStart(Context c, String v) { p(c).edit().putString("wrap_start", v == null ? "*" : v).apply(); }
    static String wrapEnd(Context c) { return p(c).getString("wrap_end", "*"); }
    static void setWrapEnd(Context c, String v) { p(c).edit().putString("wrap_end", v == null ? "*" : v).apply(); }

    static int symbolIndex(String sym) {
        for (int i = 0; i < SYMBOLS.length; i++) if (SYMBOLS[i][0].equals(sym)) return i;
        return 0;
    }

    /** Puts the chosen symbols at the start and / or the end of every word. Spaces stay between the words. */
    static String decorate(Context c, String text) {
        if (text == null || text.isEmpty()) return text;
        boolean st = wrapStartOn(c), en = wrapEndOn(c);
        if (!st && !en) return text;
        String a = st ? wrapStart(c) : "";
        String z = en ? wrapEnd(c) : "";
        boolean withEmoji = wrapEmojiOn(c);
        String[] words = text.trim().split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < words.length; i++) {
            if (words[i].isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            if (!withEmoji && isEmojiToken(words[i])) sb.append(words[i]);
            else sb.append(a).append(words[i]).append(z);
        }
        return sb.toString();
    }

    // ===== emoji and the symbol typed when the recording is stopped =====
    /** false (default): emoji get no symbol at the start / end. true: emoji get the symbols like every other word. */
    static boolean wrapEmojiOn(Context c) { return p(c).getBoolean("wrap_emoji_on", false); }
    static void setWrapEmojiOn(Context c, boolean b) { p(c).edit().putBoolean("wrap_emoji_on", b).apply(); }

    /** Symbols for the "stop" combo box: usual end marks first, then all the other symbols. */
    static final String[][] STOP_SYMBOLS = buildStopSymbols();

    private static String[][] buildStopSymbols() {
        String[][] extra = {
            {".", ".  full stop"}, {"!", "!  exclamation mark"}, {"?", "?  question mark"},
            {",", ",  comma"}, {";", ";  semicolon"}, {":", ":  colon"},
            {"\u06D4", "\u06D4  Urdu full stop"}, {"\u060C", "\u060C  Urdu comma"},
            {"\u061F", "\u061F  Urdu question mark"}, {"\u0964", "\u0964  Hindi full stop"},
            {"\u2026", "\u2026  three dots"}
        };
        String[][] all = new String[extra.length + SYMBOLS.length][];
        System.arraycopy(extra, 0, all, 0, extra.length);
        System.arraycopy(SYMBOLS, 0, all, extra.length, SYMBOLS.length);
        return all;
    }

    static boolean stopSymOn(Context c) { return p(c).getBoolean("stop_sym_on", false); }
    static void setStopSymOn(Context c, boolean b) { p(c).edit().putBoolean("stop_sym_on", b).apply(); }
    static String stopSym(Context c) { return p(c).getString("stop_sym", "."); }
    static void setStopSym(Context c, String v) { p(c).edit().putString("stop_sym", v == null ? "." : v).apply(); }

    static int stopSymbolIndex(String sym) {
        for (int i = 0; i < STOP_SYMBOLS.length; i++) if (STOP_SYMBOLS[i][0].equals(sym)) return i;
        return 0;
    }

    /** The symbol typed at the very end when the recording stops (and a space after it), or an empty text when it is off. */
    static String stopSuffix(Context c) {
        return stopSymOn(c) ? stopSym(c) + " " : "";
    }

    /** True when the word is only an emoji (or several emoji together, with their joiners and skin colours). */
    static boolean isEmojiToken(String w) {
        boolean emoji = false;
        int i = 0;
        while (i < w.length()) {
            int cp = w.codePointAt(i);
            i += Character.charCount(cp);
            if (cp == 0x20E3) return true;                       // keycap
            if (cp == 0xFE0F || cp == 0xFE0E || cp == 0x200D) continue;   // joiners
            if (cp >= 0xE0020 && cp <= 0xE007F) continue;        // flag tags
            if ((cp >= 0x1F000 && cp <= 0x1FAFF) || (cp >= 0x2600 && cp <= 0x27BF)
                    || (cp >= 0x2B00 && cp <= 0x2BFF) || (cp >= 0x2300 && cp <= 0x23FF)
                    || (cp >= 0x2190 && cp <= 0x21FF) || (cp >= 0x25A0 && cp <= 0x25FF)
                    || (cp >= 0x2900 && cp <= 0x297F)
                    || cp == 0xA9 || cp == 0xAE || cp == 0x203C || cp == 0x2049 || cp == 0x2122
                    || cp == 0x2139 || cp == 0x3030 || cp == 0x303D || cp == 0x3297 || cp == 0x3299) {
                emoji = true;
                continue;
            }
            if (Character.isLetterOrDigit(cp)) return false;     // a real word
        }
        return emoji;
    }
}
