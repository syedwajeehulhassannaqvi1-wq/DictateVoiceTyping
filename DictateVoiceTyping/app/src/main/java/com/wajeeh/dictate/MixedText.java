package com.wajeeh.dictate;

/** Mixed language rules of AI typing only. Uses no TXT dictionary. Plain Java, no Android classes. */
final class MixedText {
    static final String[] CODES = {"", "en", "ur", "ar", "hi", "fa", "pa_shah", "pa_gur", "mr", "bn", "zh", "ru", "uk"};   // add at the end only
    static final String[] NAMES = {"Automatic", "English", "Urdu", "Arabic", "Hindi", "Persian", "Punjabi (Shahmukhi)",
            "Punjabi (Gurmukhi)", "Marathi", "Bengali", "Chinese", "Russian", "Ukrainian"};

    /** The strict rule of the chosen keyboard: "en", "ur", "hi" or "ar" (see Cfg.kbRule). */
    static final String CHECK = " WORD BY WORD CHECK, for every language: a word said in English (also number words such as zero or hundred, app names and technical terms) is written in English letters or, for numbers, as digits, never spelled in another alphabet. This holds for the first word, the last word and very short recordings too. Words of the other language are never turned into English or into Roman letters unless the chosen keyboard is English."
            + " An English word stays in English letters also between words of the other language and before its postpositions "
            + "or helping verbs. Each word is decided by itself: one English word never changes the words next to it. English "
            + "abbreviations are written in capital letters. Rules about writing style, tone, emoji or symbols never change the "
            + "language or alphabet of a word.";

    static String keyboardRule(String kb) {
        return keyboardRule(kb, "");
    }

    /** other: the code chosen as "the other language I mix in" ("" = automatic). */
    static String keyboardRule(String kb, String other) {
        String third = third(kb, other);
        String s = keyboardRuleBase(kb);
        if (!third.isEmpty())
            s += " THIRD LANGUAGE: besides the keyboard language and English the speaker also mixes in " + nameOf(third)
                    + ". Write every " + nameOf(third) + " word with its correct spelling in " + KeyLang.script(third)
                    + " script, never translated and never turned into English letters. This is the only exception to the "
                    + "script rule above, and only for words that really are " + nameOf(third) + ".";
        return s + CHECK;
    }

    /**
     * The chosen other language when it adds something to the keyboard rule, else "". English is always part of the rule, the
     * English keyboard types English letters only, and spoken Urdu and Hindi can not be told apart.
     */
    static String third(String kb, String other) {
        if (other.isEmpty() || other.equals("en") || other.equals(kb) || kb.equals("en")) return "";
        if ((kb.equals("ur") && other.equals("hi")) || (kb.equals("hi") && other.equals("ur"))) return "";
        return nameOf(other).isEmpty() ? "" : other;
    }

    static String nameOf(String code) {
        for (int i = 1; i < CODES.length; i++) if (CODES[i].equals(code)) return NAMES[i];
        return "";
    }

    /** Mixed language recognition and strict English both unchecked: everything in the alphabet of the keyboard. */
    static String singleScriptRule(String kb) {
        return " STRICT SINGLE SCRIPT RULE (it overrides any other rule about language or script). Mixed language typing is "
                + "switched off. Write EVERY word in " + KeyLang.script(kb) + " script as " + KeyLang.name(kb) + " text. A word "
                + "that was said in English or another language is also written in " + KeyLang.script(kb) + " letters, spelled "
                + "the way it sounds. Never translate it.";
    }

    private static String keyboardRuleBase(String kb) {
        if (kb.equals("hi")) return hindiOrArabic("Hindi", "Devanagari", "Spoken Hindi and spoken Urdu sound alike: always "
                + "treat that speech as Hindi. NEVER write Urdu or Arabic letters and never write Roman Hindi. ",
                "");
        if (kb.equals("ar")) return hindiOrArabic("Arabic", "Arabic", "Write the Arabic language, not Urdu or Persian. "
                + "NEVER write Arabic words in English letters and never write Devanagari letters. ",
                "");
        // any keyboard added later gets the same strict rule, built from KeyLang
        if (!kb.equals("ur") && !kb.equals("en"))
            return hindiOrArabic(KeyLang.name(kb), KeyLang.script(kb), "", "");
        String s = " STRICT KEYBOARD SCRIPT RULE (it overrides any other rule about language or script). The speaker speaks Urdu, "
                + "English, or both mixed in one sentence. Recognise the language of every word yourself from the sound and the context. "
                + "Spoken Urdu and spoken Hindi sound alike: always treat that speech as Urdu. NEVER write Hindi or any Devanagari "
                + "letter. Never translate: keep every word in the language in which it was said. ";
        if (kb.equals("ur"))
            return s + "The Urdu keyboard is chosen: write every Urdu word in Urdu (Perso-Arabic) script and every English word "
                    + "in its real English spelling with English letters. NEVER write Roman Urdu and never write an English word "
                    + "in Urdu letters. A sentence spoken fully in English is written fully in English.";
        return s + "The English keyboard is chosen: write every Urdu word in Roman Urdu (English letters, the way people type in "
                + "chat) and every English word in normal English spelling. Use ONLY English (Latin) letters, no Urdu or Arabic "
                + "letter at all.";
    }

    private static String hindiOrArabic(String lang, String script, String extra, String example) {
        return " STRICT KEYBOARD SCRIPT RULE (it overrides any other rule about language or script). The " + lang
                + " keyboard is chosen. The speaker speaks " + lang + ", English, or both mixed in one sentence. Recognise the "
                + "language of every word yourself from the sound and the context. " + extra + "Write every " + lang
                + " word in " + script + " script and every English word in its real English spelling with English letters, "
                + "never spelled in " + script + " letters. A sentence spoken fully in English is written fully in English. "
                + "Never translate: keep every word in the language in which it was said." + (example.isEmpty() ? "" : " Example: " + example);
    }

    /** The last instruction when Translation is on: the language of the combo box always wins. */
    static String translationRule(String targetName) {
        return " MANDATORY TRANSLATION RULE (it overrides every other rule, instruction or prompt about which language or script "
                + "to write in). The target language is " + targetName + ". It was chosen by the user and is final: it does not "
                + "depend on the keyboard, on the language spoken or on your own preference. Recognise every spoken language "
                + "yourself, also when several are mixed in one sentence, and translate the COMPLETE speech into the target "
                + "language, written in its own normal script. Speech that is already in the target language stays in it. Do not "
                + "leave words or sentences in another language; only names, brands, links and technical terms may stay as they "
                + "are. First understand the whole sentence, then say its meaning the way a native speaker of the target "
                + "language would write it: never word for word, and never just the source words spelled in the target alphabet. "
                + "Keep the meaning, tense, person, gender, politeness, negation, questions and every number exactly. Related "
                + "languages are different languages (Urdu and Hindi, Persian, Arabic and Urdu, Shahmukhi and Gurmukhi "
                + "Punjabi): use the vocabulary and grammar of the target only. Ordinary English words mixed into the speech "
                + "are translated too. Leave out hesitations, stutters and words the speaker took back. Give idioms and polite "
                + "expressions by their meaning, in correct grammar and natural flow. Write names of apps and brands in their "
                + "usual English spelling, and names of people and places as the target language normally writes them. "
                + "Output only the translation, never the original as well.";
    }

    /** The instruction added to the prompt. main: language of the keyboard / "I speak". other: "" = automatic. */
    static String rule(String main, String mainName, String other) {
        String s = " STRICT MIXED LANGUAGE RULE (obey always, check every word before you answer, get it right the first time): decide the language of EVERY word separately, from how it is spoken and the context."
                + " The main language is " + mainName + "; write its words in its own script, never in Latin letters."
                + " Write words of another language in that language's own script with its correct spelling."
                + " An English word or phrase inside the sentence is always written in English letters, never transliterated."
                + " The keyboard language does not mean every word is in that language. Do not translate any word."
                + " A sentence spoken fully in English is written fully in English.";
        for (int i = 1; i < CODES.length; i++)
            if (CODES[i].equals(other) && !other.equals(main))
                s += " The other language the speaker mixes in is most likely " + NAMES[i] + ".";
        return s + CHECK;
    }
}
