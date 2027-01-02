package com.wajeeh.dictate;

import java.util.Arrays;
import java.util.HashSet;

/** Small checks on typed text. Plain Java, no Android classes. */
final class TextGuard {
    private static final HashSet<String> ROMAN = new HashSet<>(Arrays.asList(("hai hain ke ki ka ko nahi nahin karna karke kar "
            + "mein bhi aur yeh ye woh wo kya tha thi raha rahi rahe chahiye hoga hogi kaise koi kuch liye hum aap").split(" ")));

    // words that are hardly ever English: even a very short Roman Urdu answer is found
    private static final HashSet<String> STRONG = new HashSet<>(Arrays.asList(("hai hain nahi nahin kya mein aap yeh kaise "
            + "theek acha accha haan bilkul shukriya assalam alaikum karo hoon").split(" ")));

    /** True when the text already ends with . ? ! or their Urdu / Hindi forms (emoji and quotes after them ignored). */
    static boolean endsSentence(String t) {
        int i = t == null ? 0 : t.length();
        while (i > 0) {
            int cp = t.codePointBefore(i);
            if (".?!\u06D4\u061F\u0964\u0965\u2026".indexOf(cp) >= 0) return true;
            int type = Character.getType(cp);
            boolean skip = Character.isWhitespace(cp) || type == Character.OTHER_SYMBOL || type == Character.MODIFIER_SYMBOL
                    || type == Character.NON_SPACING_MARK && cp >= 0xFE00 && cp <= 0xFE0F
                    || type == Character.FORMAT || type == Character.END_PUNCTUATION
                    || type == Character.FINAL_QUOTE_PUNCTUATION || cp == '"' || cp == '\'';
            if (!skip) return false;
            i -= Character.charCount(cp);
        }
        return false;
    }

    /** The text with its full stop: none is added when it already ends a sentence; a space always follows. */
    static String withEnd(String text, String punct) {
        if (text == null || text.isEmpty()) return "";
        if (text.endsWith("\n")) return text;
        return text + (endsSentence(text) || punct == null || punct.isEmpty() ? " " : punct);
    }

    /** Full stop for a translated text, by the language code of the app. */
    static String stopFor(String code) {
        if ("ur".equals(code)) return "\u06D4 ";
        if ("hi".equals(code) || "bn".equals(code)) return "\u0964 ";
        if ("zh".equals(code)) return "\u3002";
        return ". ";
    }

    /** True when Urdu (or a good part of it) came back in English letters. */
    static boolean looksRomanUrdu(String t) {
        int latin = 0, hits = 0, strong = 0;
        boolean arabicOrHindi = false;
        for (String w : t.toLowerCase(java.util.Locale.ROOT).split("[^\\p{L}]+")) {
            if (w.isEmpty()) continue;
            if (Character.UnicodeScript.of(w.codePointAt(0)) != Character.UnicodeScript.LATIN) {
                arabicOrHindi = true;
                continue;
            }
            if (STRONG.contains(w)) strong++;
            latin++;
            if (ROMAN.contains(w)) hits++;
        }
        return hits >= 3 && hits * 5 >= latin || !arabicOrHindi && strong >= 1 && strong * 4 >= latin;
    }
}
