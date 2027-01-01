package com.wajeeh.dictate;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;

/** Checks of a typed text for the AI typing logs. Plain Java, no Android classes. */
final class LogCheck {
    private LogCheck() { }

    /** Words of every alphabet, in the order first seen: "Arabic" = Urdu / Arabic / Persian, "Latin" = English or Roman. */
    static LinkedHashMap<String, Integer> scripts(String text) {
        LinkedHashMap<String, Integer> out = new LinkedHashMap<>();
        if (text == null) return out;
        String last = null;
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            i += Character.charCount(cp);
            if (Character.isLetter(cp)) {
                String s = Character.UnicodeScript.of(cp).name();
                s = s.charAt(0) + s.substring(1).toLowerCase(java.util.Locale.ROOT);
                if (!s.equals(last)) out.put(s, out.containsKey(s) ? out.get(s) + 1 : 1);
                last = s;
            } else if (Character.getType(cp) != Character.NON_SPACING_MARK
                    && Character.getType(cp) != Character.COMBINING_SPACING_MARK
                    && cp != 0x200C && cp != 0x200D && cp != '\'') {
                last = null;
            }
        }
        return out;
    }

    static String describe(Map<String, Integer> m) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Integer> e : m.entrySet())
            sb.append(sb.length() == 0 ? "" : "، ").append(e.getKey()).append(" = ").append(e.getValue());
        return sb.length() == 0 ? "کوئی حرف نہیں" : sb.toString();
    }

    /** The alphabet expected for a language code of the app, or "" when it is not known. */
    static String scriptFor(String code) {
        if (code == null) return "";
        switch (code) {
            case "ur": case "ar": case "fa": case "pa_shah": case "sd": return "Arabic";
            case "hi": case "mr": return "Devanagari";
            case "en": case "roman_ur": return "Latin";
            case "zh": return "Han";
            case "bn": return "Bengali";
            case "pa_gur": return "Gurmukhi";
            case "ru": case "uk": return "Cyrillic";
            default: return "";
        }
    }

    static ArrayList<String> emojis(String text, String symbolChars) {
        ArrayList<String> out = new ArrayList<>();
        if (text == null) return out;
        StringBuilder cur = new StringBuilder();
        boolean join = false;
        for (int i = 0; i < text.length(); ) {
            int cp = text.codePointAt(i);
            i += Character.charCount(cp);
            boolean part = cur.length() > 0 && (cp == 0xFE0F || cp == 0x200D || cp >= 0x1F3FB && cp <= 0x1F3FF);
            boolean base = symbolChars.indexOf(cp) < 0 && (cp >= 0x1F000 && cp <= 0x1FAFF
                    || cp >= 0x2600 && cp <= 0x27BF || cp == 0x2B50 || cp == 0x2B55);
            if (part) {
                cur.appendCodePoint(cp);
                join = cp == 0x200D;
                continue;
            }
            if (cur.length() > 0 && !(join && base)) {
                out.add(cur.toString());
                cur.setLength(0);
            }
            join = false;
            if (base) cur.appendCodePoint(cp);
        }
        if (cur.length() > 0) out.add(cur.toString());
        return out;
    }

    static ArrayList<String> symbols(String text, String symbolChars) {
        ArrayList<String> out = new ArrayList<>();
        for (int i = 0; text != null && i < text.length(); i++)
            if (symbolChars.indexOf(text.charAt(i)) >= 0) out.add(String.valueOf(text.charAt(i)));
        return out;
    }

    /** The words that differ between two texts, as "old → new" groups. */
    static String changes(String before, String after) {
        String[] a = before.trim().split("\\s+"), b = after.trim().split("\\s+");
        int n = a.length, m = b.length;
        if ((long) n * m > 250000L) return "متن بہت لمبا ہے، لفظ بہ لفظ موازنہ نہیں کیا گیا";
        int[][] t = new int[n + 1][m + 1];
        for (int i = n - 1; i >= 0; i--)
            for (int j = m - 1; j >= 0; j--)
                t[i][j] = a[i].equals(b[j]) ? t[i + 1][j + 1] + 1 : Math.max(t[i + 1][j], t[i][j + 1]);
        StringBuilder out = new StringBuilder(), old = new StringBuilder(), neu = new StringBuilder();
        int i = 0, j = 0;
        while (i < n || j < m) {
            if (i < n && j < m && a[i].equals(b[j])) {
                flush(out, old, neu);
                i++;
                j++;
            } else if (i < n && (j >= m || t[i + 1][j] >= t[i][j + 1])) {
                old.append(old.length() == 0 ? "" : " ").append(a[i++]);
            } else {
                neu.append(neu.length() == 0 ? "" : " ").append(b[j++]);
            }
        }
        flush(out, old, neu);
        return out.toString();
    }

    private static void flush(StringBuilder out, StringBuilder old, StringBuilder neu) {
        if (old.length() == 0 && neu.length() == 0) return;
        out.append(out.length() == 0 ? "" : " ؛ ").append('«').append(old).append("» → «").append(neu).append('»');
        old.setLength(0);
        neu.setLength(0);
    }

    /** API keys must never reach a log. */
    static String mask(String s) {
        if (s == null) return "";
        return s.replaceAll("(AIza|AQ\\.|gsk_|sk-or-|sk-)[A-Za-z0-9_.\\-]{8,}", "$1***")
                .replaceAll("(?i)(bearer |key=|api[_ -]?key[:= ]+)[A-Za-z0-9_.\\-]{16,}", "$1***");
    }
}
