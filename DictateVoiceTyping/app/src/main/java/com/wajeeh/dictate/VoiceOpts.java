package com.wajeeh.dictate;

import android.content.Context;
import android.content.SharedPreferences;
import android.view.inputmethod.InputConnection;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Voice Typing Settings: the saved switches, the text formatting and the spoken commands. */
final class VoiceOpts {
    static SharedPreferences p(Context c) { return Cfg.p(c); }
    static boolean on(Context c, String k) { return p(c).getBoolean("vo_" + k, false); }

    static String aiRules(Context c) {
        StringBuilder s = new StringBuilder();
        if (on(c, "keep_english")) s.append(" Common English words such as mobile, internet and computer are always written in English letters.");
        if (on(c, "spelling")) s.append(" Correct spelling mistakes and put commas where the sentence needs them, without changing the words meant.");
        if (on(c, "capitals")) s.append(" In English letters, start names of people, cities and countries with capital letters.");
        if (on(c, "punct")) s.append(" Add full stops, commas, question marks and other punctuation according to meaning and intonation.");
        if (on(c, "lists")) s.append(" When the speaker says number one, number two and so on, write a numbered list, one item per line.");
        int e = p(c).getInt("vo_english", 0);
        if (e == 1) s.append(" Use British English spelling.");
        if (e == 2) s.append(" Use American English spelling.");
        if (on(c, "commands")) s.append(" When the whole speech is only an editing command such as new line, new paragraph, delete word, delete last sentence, select all, undo or stop dictation, write those words; do not carry it out yourself.");
        return s.toString();
    }

    static String format(Context c, String text, String lang) {
        if (on(c, "keep_english") && Cfg.aiTargetCode(c).isEmpty()) text = step(c, "انگریزی الفاظ انگریزی حروف", text, EnglishWords.fix(text, lang, null));
        if (on(c, "lists")) text = step(c, "بولی گئی فہرست", text, lists(text));
        int e = p(c).getInt("vo_english", 0);
        if (e != 0) text = step(c, e == 1 ? "British spelling" : "American spelling", text, spelling(text, e == 1));
        if (on(c, "phone")) text = step(c, "فون نمبر کی فارمیٹنگ", text, phones(text, p(c).getInt("vo_phone_style", 0)));
        return text;
    }

    private static String step(Context c, String name, String before, String after) {
        boolean changed = !before.equals(after);
        AiLog.event(c, "VOICE", changed ? AiLog.OK : AiLog.INFO, name + (changed ? ": متن میں لاگو ہوا" : ": آن ہے، اس بار بدلنے والی کوئی چیز نہیں تھی"));
        return after;
    }

    /** At the start of a recording: which voice options are on. */
    static void logState(Context c) {
        StringBuilder s = new StringBuilder("Voice Typing Settings:");
        for (String k : new String[]{"keep_english", "spelling", "capitals", "punct", "phone", "lists", "commands", "sound", "live", "alts"})
            s.append(' ').append(k).append('=').append(on(c, k) ? "آن" : "آف").append(',');
        s.append(" stop_silence=").append(p(c).getBoolean("vo_stop_silence", true) ? Cfg.silence(c) + " سیکنڈ" : "آف");
        AiLog.event(c, "SETTINGS", AiLog.INFO, s.toString());
        if (on(c, "spelling") || on(c, "capitals") || on(c, "punct"))
            AiLog.event(c, "VOICE", AiLog.INFO, Cfg.geminiOn(c) ? "spelling / capitals / punctuation کی ہدایت AI کو بھیجی جائے گی (نتیجہ متن میں دیکھیں)"
                    : "spelling / capitals / punctuation آن ہیں مگر AI typing بند ہے، اس لیے لاگو نہیں ہوں گی");
    }

    private static final String[] SPELL = ("colour,color colours,colors favourite,favorite centre,center metre,meter "
            + "theatre,theater organise,organize organised,organized realise,realize neighbour,neighbor honour,honor "
            + "behaviour,behavior travelling,traveling cancelled,canceled labour,labor flavour,flavor").split(" ");

    private static String spelling(String t, boolean british) {
        for (String pair : SPELL) {
            String[] w = pair.split(",");
            String from = w[british ? 1 : 0], to = w[british ? 0 : 1];
            t = t.replaceAll("\\b" + from + "\\b", to).replaceAll("\\b" + cap(from) + "\\b", cap(to));
        }
        return t;
    }

    private static String cap(String s) { return Character.toUpperCase(s.charAt(0)) + s.substring(1); }

    /** Only 11 digit numbers that start with 0. Digits and their order never change, only spaces. */
    private static String phones(String t, int style) {
        int[][] groups = {{4, 7}, {2, 2, 2, 2, 2, 1}, {1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1}, {1, 3, 7}, {1, 2, 2, 2, 2, 2}};
        int[] g = groups[Math.max(0, Math.min(style, groups.length - 1))];
        Matcher m = Pattern.compile("(?<![\\d+.,/])0(?:[ -]?\\d){10}(?![ -]?\\d)").matcher(t);
        StringBuffer out = new StringBuffer();
        while (m.find()) {
            String d = m.group().replaceAll("\\D", "");
            StringBuilder n = new StringBuilder();
            int at = 0;
            for (int len : g) {
                if (at > 0) n.append(' ');
                n.append(d, at, at + len);
                at += len;
            }
            m.appendReplacement(out, n.toString());
        }
        m.appendTail(out);
        return out.toString();
    }

    private static final String MARK = "(?i)(?:[ \\t]*[,،])?[ \\t]*(?<![\\p{L}\\p{M}])(?:number|نمبر|नंबर)\\s+"
            + "(?:(one|1|ون|ایک|वन|एक)|(two|2|ٹو|دو|टू|दो)|(three|3|تھری|تین|थ्री|तीन)|(four|4|فور|چار|फोर|चार)|(five|5|فائیو|پانچ|फाइव|पांच))"
            + "(?![\\p{L}\\p{M}\\d])[,.:،۔-]?\\s*";

    /** A list is made only when both number one and number two were said. */
    private static String lists(String t) {
        Matcher m = Pattern.compile(MARK).matcher(t);
        StringBuffer out = new StringBuffer();
        int next = 1;
        while (m.find()) {
            int n = 0;
            for (int i = 1; i <= 5; i++) if (m.group(i) != null) n = i;
            if (n != next) continue;
            m.appendReplacement(out, (next == 1 && m.start() == 0 ? "" : "\n") + n + ". ");
            next++;
        }
        m.appendTail(out);
        return next > 2 ? out.toString() : t;
    }

    private static String last = "";

    static void typed(String s) { last = s; }

    private static boolean is(String said, String... names) {
        for (String n : names) if (said.equals(n)) return true;
        return false;
    }

    /** True when the whole utterance is one of the spoken commands (so it must not be translated or changed). */
    static boolean isCommand(Context c, String raw) {
        if (!on(c, "commands") || raw == null) return false;
        return is(plain(raw), "stop dictation", "اسٹاپ ڈکٹیشن", "स्टॉप डिक्टेशन",
                "new line", "نیو لائن", "نئی لائن", "न्यू लाइन",
                "new paragraph", "نیو پیراگراف", "نیا پیراگراف", "न्यू पैराग्राफ",
                "select all", "سلیکٹ آل", "सेलेक्ट ऑल", "delete word", "ڈیلیٹ ورڈ", "डिलीट वर्ड",
                "delete last sentence", "ڈیلیٹ لاسٹ سینٹنس", "डिलीट लास्ट सेंटेंस", "undo", "انڈو", "अनडू");
    }

    private static String plain(String raw) {
        return raw.toLowerCase(java.util.Locale.ROOT).replaceAll("[.,!?۔،؟।]", "").trim().replaceAll("\\s+", " ");
    }

    /** Runs a command only when it is the whole utterance. true: nothing else is to be typed. */
    static boolean command(Context c, String raw, InputConnection ic) {
        if (!on(c, "commands") || raw == null) return false;
        String s = plain(raw);
        if (is(s, "stop dictation", "اسٹاپ ڈکٹیشن", "स्टॉप डिक्टेशन")) {
            AiLog.event(c, "VOICE", AiLog.OK, "وائس کمانڈ: stop dictation");
            return true;
        }
        if (ic == null) return false;
        CharSequence cs = ic.getTextBeforeCursor(2000, 0);
        String before = cs == null ? "" : cs.toString();
        if (is(s, "new line", "نیو لائن", "نئی لائن", "न्यू लाइन")) ic.commitText("\n", 1);
        else if (is(s, "new paragraph", "نیو پیراگراف", "نیا پیراگراف", "न्यू पैराग्राफ")) ic.commitText("\n\n", 1);
        else if (is(s, "select all", "سلیکٹ آل", "सेलेक्ट ऑल")) ic.performContextMenuAction(android.R.id.selectAll);
        else if (is(s, "delete word", "ڈیلیٹ ورڈ", "डिलीट वर्ड")) {
            Matcher m = Pattern.compile("\\S+\\s*$").matcher(before);
            if (m.find()) ic.deleteSurroundingText(before.length() - m.start(), 0);
        } else if (is(s, "delete last sentence", "ڈیلیٹ لاسٹ سینٹنس", "डिलीट लास्ट सेंटेंस")) {
            Matcher m = Pattern.compile("[^.!?۔؟।\\n]+[.!?۔؟।]*\\s*$").matcher(before);
            if (m.find()) ic.deleteSurroundingText(before.length() - m.start(), 0);
        } else if (is(s, "undo", "انڈو", "अनडू")) {
            if (!last.isEmpty() && before.endsWith(last)) {
                ic.deleteSurroundingText(last.length(), 0);
                last = "";
            }
        } else return false;
        AiLog.event(c, "VOICE", AiLog.OK, "وائس کمانڈ ایپ کو بھیجی گئی: " + s);
        return true;
    }

    static void sentenceSound(Context c) {
        if (!on(c, "sound")) return;
        final android.media.ToneGenerator t;
        try { t = new android.media.ToneGenerator(android.media.AudioManager.STREAM_MUSIC, 60); }
        catch (RuntimeException e) {
            AiLog.event(c, "VOICE", AiLog.FAIL, "آواز نہیں چل سکی: " + e.getMessage());
            return;
        }
        AiLog.event(c, "VOICE", AiLog.OK, "جملے کے بعد کی آواز چلائی گئی");
        t.startTone(android.media.ToneGenerator.TONE_PROP_ACK, 150);
        new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(t::release, 400);
    }
}
