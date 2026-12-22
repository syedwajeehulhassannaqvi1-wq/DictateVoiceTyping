package com.wajeeh.dictate;

/** Mixed language rules of AI typing only. Uses no TXT dictionary. Plain Java, no Android classes. */
final class MixedText {
    static final String[] CODES = {"", "en", "ur", "ar", "hi"};
    static final String[] NAMES = {"Automatic", "English", "Urdu", "Arabic", "Hindi"};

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
        if (main.equals("ur")) s += " Example. Right: مجھے آج Office جانا ہے۔ Wrong: مجھے آج آفس جانا ہے۔ Wrong: Mujhe aaj Office jana hai.";
        if (main.equals("hi")) s += " Example. Right: मुझे आज Office जाना है। Wrong: मुझे आज ऑफिस जाना है।";
        if (main.equals("ar")) s += " Example. Right: عندي Meeting اليوم. Wrong: عندي ميتنج اليوم.";
        return s;
    }
}
