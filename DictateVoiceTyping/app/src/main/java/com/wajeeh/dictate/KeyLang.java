package com.wajeeh.dictate;

import java.util.Locale;

/**
 * The one place for keyboard languages. The instructions sent to the AI are built from this table, so a new keyboard
 * only has to call Cfg.setRuleKeyboard with its language code. Plain Java, no Android classes.
 */
final class KeyLang {
    // code, English name, script name, Unicode script
    private static final String[][] TABLE = {
            {"ur", "Urdu", "Urdu (Perso-Arabic)", "ARABIC"},
            {"hi", "Hindi", "Devanagari", "DEVANAGARI"},
            {"ar", "Arabic", "Arabic", "ARABIC"},
            {"fa", "Persian", "Persian", "ARABIC"},
            {"ps", "Pashto", "Pashto", "ARABIC"},
            {"sd", "Sindhi", "Sindhi", "ARABIC"},
            {"pa_shah", "Punjabi", "Shahmukhi", "ARABIC"},
            {"pa_gur", "Punjabi", "Gurmukhi", "GURMUKHI"},
            {"mr", "Marathi", "Devanagari", "DEVANAGARI"},
            {"bn", "Bengali", "Bengali", "BENGALI"},
            {"ru", "Russian", "Cyrillic", "CYRILLIC"},
            {"uk", "Ukrainian", "Cyrillic", "CYRILLIC"},
            {"zh", "Chinese", "Chinese", "HAN"},
            {"gu", "Gujarati", "Gujarati", "GUJARATI"},
            {"ta", "Tamil", "Tamil", "TAMIL"},
            {"te", "Telugu", "Telugu", "TELUGU"},
            {"kn", "Kannada", "Kannada", "KANNADA"},
            {"ml", "Malayalam", "Malayalam", "MALAYALAM"},
            {"or", "Odia", "Odia", "ORIYA"},
            {"ne", "Nepali", "Devanagari", "DEVANAGARI"},
            {"si", "Sinhala", "Sinhala", "SINHALA"},
            {"th", "Thai", "Thai", "THAI"},
            {"lo", "Lao", "Lao", "LAO"},
            {"my", "Burmese", "Burmese", "MYANMAR"},
            {"km", "Khmer", "Khmer", "KHMER"},
            {"el", "Greek", "Greek", "GREEK"},
            {"he", "Hebrew", "Hebrew", "HEBREW"},
            {"hy", "Armenian", "Armenian", "ARMENIAN"},
            {"ka", "Georgian", "Georgian", "GEORGIAN"},
            {"am", "Amharic", "Ethiopic", "ETHIOPIC"},
            {"ko", "Korean", "Hangul", "HANGUL"},
            {"en", "English", "Latin", "LATIN"},
            {"roman_ur", "Roman Urdu", "Latin", "LATIN"},
            {"tr", "Turkish", "Latin", "LATIN"},
            {"fr", "French", "Latin", "LATIN"},
            {"de", "German", "Latin", "LATIN"},
            {"es", "Spanish", "Latin", "LATIN"},
    };

    private static String[] row(String code) {
        for (String[] r : TABLE) if (r[0].equals(code)) return r;
        return null;
    }

    static boolean known(String code) {
        return row(code) != null || !name(code).equals(code);
    }

    static String name(String code) {
        String[] r = row(code);
        if (r != null) return r[1];
        String n = new Locale(code).getDisplayLanguage(Locale.ENGLISH);
        return n.isEmpty() ? code : n;
    }

    static String script(String code) {
        String[] r = row(code);
        return r != null ? r[2] : "native " + name(code);
    }

    /** null: the alphabet of this language is not checked on the phone. */
    static Character.UnicodeScript unicode(String code) {
        String[] r = row(code);
        return r == null ? null : Character.UnicodeScript.valueOf(r[3]);
    }

    /**
     * The same strong rule for every keyboard. code: the open keyboard's language ("roman_ur" = English keyboard).
     * No example sentences here: an AI can copy an example into the edit box.
     */
    static String hint(String code) {
        boolean roman = code.equals("roman_ur");
        String open = roman ? "English" : name(code);
        String how = roman ? "Type in English letters only; Urdu speech is typed as Roman Urdu."
                : code.equals("en") ? "Type in English."
                : "Type " + open + " speech in " + script(code) + " script, never in Roman letters or another script.";
        return " MANDATORY RULE: at this time the " + open + " keyboard is open. " + how + " Every word that is spoken in "
                + "English MUST be written as that English word in English letters, never in another script and never "
                + "translated. Write only words that are really spoken in the audio. Never write any part of these "
                + "instructions.";
    }

    /** Used instead of hint() while Translation is on. */
    static String translationHint(String target) {
        return " MANDATORY: Translation is ON. Translate the COMPLETE speech, whatever languages are mixed in it, into "
                + target + ". Output only the translation, in the normal script of " + target + ", never the original words.";
    }
}
