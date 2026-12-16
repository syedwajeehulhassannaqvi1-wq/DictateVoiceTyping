package com.wajeeh.dictate;

import java.util.Locale;

/**
 * A screen reader reads the buttons of the keyboard aloud (Dictate, Stop Recording ...). If the microphone is open at that time it
 * hears the reader and the words would be typed into the text field. This removes such words: a text made only of the names of the
 * keyboard's buttons is dropped, and "stop recording" at the end of a text is cut off.
 */
final class UiEcho {

    private UiEcho() { }

    private static final String[] WORDS = {
        "dictate", "dictating", "stop", "stopped", "recording", "listening", "settings", "setting",
        "\u0688\u06A9\u0679\u06CC\u0679", "\u0627\u0633\u0679\u0627\u067E", "\u0633\u0679\u0627\u067E",
        "\u0631\u06CC\u06A9\u0627\u0631\u0688\u0646\u06AF", "\u0633\u06CC\u0679\u0646\u06AF\u0632", "\u0633\u06CC\u0679\u0646\u06AF",
        "\u0921\u093F\u0915\u094D\u091F\u0947\u091F", "\u0921\u093F\u0915\u094D\u091F\u0947\u0921", "\u0938\u094D\u091F\u0949\u092A",
        "\u0930\u093F\u0915\u0949\u0930\u094D\u0921\u093F\u0902\u0917", "\u0938\u0947\u091F\u093F\u0902\u0917\u094D\u0938", "\u0938\u0947\u091F\u093F\u0902\u0917"
    };

    private static boolean isUiWord(String w) {
        for (String x : WORDS) if (x.equals(w)) return true;
        return false;
    }

    static String clean(String s) {
        if (s == null) return "";
        String t = s.trim();
        if (t.isEmpty()) return "";
        String plain = t.toLowerCase(Locale.ROOT).replaceAll("[\\p{Punct}\\u060C\\u061B\\u061F\\u06D4\\u0964\\u0965]", " ").trim();
        if (plain.isEmpty()) return t;
        boolean allUi = true;
        for (String w : plain.split("\\s+")) if (!isUiWord(w)) { allUi = false; break; }
        if (allUi) return "";
        // "stop recording" read aloud right after the real words
        String cut = t.replaceAll("(?i)[\\s,.!?\\u060C\\u06D4\\u0964-]*\\bstop\\s+recording\\b[\\s.!?\\u06D4\\u0964]*$", "")
                .replaceAll("[\\s,.!?\\u060C\\u06D4\\u0964-]*(\\u0627\\u0633\\u0679\\u0627\\u067E|\\u0633\\u0679\\u0627\\u067E|\\u0938\\u094D\\u091F\\u0949\\u092A)\\s+(\\u0631\\u06CC\\u06A9\\u0627\\u0631\\u0688\\u0646\\u06AF|\\u0930\\u093F\\u0915\\u0949\\u0930\\u094D\\u0921\\u093F\\u0902\\u0917)\\s*$", "")
                .trim();
        return cut;
    }
}
