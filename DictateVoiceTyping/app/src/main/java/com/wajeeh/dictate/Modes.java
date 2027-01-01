package com.wajeeh.dictate;

/** The three typing languages. Each one has its own dictionary in assets/dictionaries. */
final class Modes {
    private Modes() {}

    static final class Mode {
        final String id;
        final String label;
        final String code;      // default speech recognition language
        final String punct;     // text added after what you said
        final String file;      // dictionary file name in assets/dictionaries

        Mode(String id, String label, String code, String punct, String file) {
            this.id = id;
            this.label = label;
            this.code = code;
            this.punct = punct;
            this.file = file;
        }
    }

    // Same three modes, language codes, full stops and dictionary file names as the Lua plugin
    static final Mode[] ALL = {
        new Mode("english", "English", "en-US", "। ", "English_Typing_Dictionary.txt"),
        new Mode("urdu_english", "Urdu + English", "ur-PK", "۔ ", "Urdu_English_Typing_Dictionary.txt"),
        new Mode("hindi_english", "Hindi + English", "hi-IN", "। ", "Hindi_English_Typing_Dictionary.txt"),
    };

    /** The emoji dictionary. It is NOT a typing language: it is read together with the dictionary of every language. */
    static final Mode EMOJI = new Mode("emoji", "Emoji file (all languages)", "", "", "Emoji_Dictionary.txt");

    /** The pure Urdu dictionary. It is read together with the Urdu + English dictionary (and the emoji file) ONLY in the Urdu + English mode. */
    static final Mode URDU_PURE = new Mode("urdu_pure", "Pure Urdu file (used in Urdu + English)", "", "", "Urdu_Typing_Dictionary.txt");

    /** The three languages, the emoji file and the pure Urdu file (used by the add word and the search screens). */
    static final Mode[] ANY = { ALL[0], ALL[1], ALL[2], EMOJI, URDU_PURE };

    static Mode byId(String id) {
        for (Mode m : ALL) if (m.id.equals(id)) return m;
        return null;
    }

    static int indexOf(String id) {
        for (int i = 0; i < ALL.length; i++) if (ALL[i].id.equals(id)) return i;
        return 0;
    }

    static java.util.List<String> labelsAny() {
        java.util.ArrayList<String> l = new java.util.ArrayList<>();
        for (Mode m : ANY) l.add(m.label);
        return l;
    }

    static java.util.List<String> labels() {
        java.util.ArrayList<String> l = new java.util.ArrayList<>();
        for (Mode m : ALL) l.add(m.label);
        return l;
    }
}
