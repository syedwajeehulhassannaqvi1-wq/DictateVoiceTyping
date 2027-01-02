package com.wajeeh.dictate;

import java.util.HashMap;

/**
 * Russian, Ukrainian, Bengali, Persian, Marathi, Punjabi Gurmukhi, Sindhi and Punjabi Shahmukhi keyboards. Data only, written for
 * this app. Plain Java, no Android classes. The older keyboards (English, Urdu, Hindi, Arabic) are not described here.
 *
 * Row words are written as in DictateIME: "a|b" is shown a and types b, "~x" is a combining mark shown on a dotted
 * circle, "^x" a mark shown on a tatweel line. The alternatives of a key are words of the same kind: one alternative is
 * typed directly by a long press, several open a list.
 */
final class NewKeyboards {
    private NewKeyboards() { }

    static final class Def {
        final String id, tag, name, comma, period;
        final boolean capitals;
        final String[] rows, shifted;
        /** Extra first row of the first symbols page (the digits or punctuation of the language). */
        final String symbolRow;
        final HashMap<String, String[]> alts = new HashMap<>();

        Def(String id, String tag, String name, boolean capitals, String[] rows, String[] shifted,
            String comma, String period, String symbolRow) {
            this.id = id; this.tag = tag; this.name = name; this.capitals = capitals;
            this.rows = rows; this.shifted = shifted; this.comma = comma; this.period = period; this.symbolRow = symbolRow;
        }

        Def alt(String key, String list) { alts.put(key, list.split(" ")); return this; }
    }

    private static String[] r(String a, String b, String c) { return new String[]{a, b, c}; }

    static final Def[] ALL = {russian(), ukrainian(), bengali(), persian(), marathi(), gurmukhi(), sindhi(), shahmukhi()};

    static boolean isNew(String id) {
        for (Def d : ALL) if (d.id.equals(id)) return true;
        return false;
    }

    /** The full stop typed after dictation on one of these keyboards. */
    static String voiceStop(String id) {
        if (id.equals("bn") || id.equals("pa_gur")) return "\u0964 ";
        if (id.equals("pa_shah")) return "\u06D4 ";
        return ". ";
    }

    private static Def russian() {
        return new Def("ru", "Рус", "Russian", true,
                r("й ц у к е н г ш щ з х", "ф ы в а п р о л д ж э", "я ч с м и т ь б ю"), null, ",", ".",
                "« » — № ₽ „ “ … § ’")
                .alt("е", "ё").alt("ь", "ъ")
                .alt(",", "; : — – -").alt(".", "? ! … « » \" ( )");
    }

    private static Def ukrainian() {
        return new Def("uk", "Укр", "Ukrainian", true,
                r("й ц у к е н г ш щ з х ї", "ф і в а п р о л д ж є", "я ч с м и т ь б ю ’"), null, ",", ".",
                "« » — № ₴ „ “ … § ’")
                .alt("г", "ґ").alt("і", "ї").alt("е", "є").alt("ь", "’").alt("’", "ʼ '")
                .alt(",", "; : — – -").alt(".", "? ! … « » \" ( )");
    }

    private static Def bengali() {
        return new Def("bn", "বাং", "Bengali", false,
                r("~ৌ ~ৈ ~া ~ী ~ূ ব হ গ দ জ ড",
                  "~ো ~ে ~্ ~ি ~ু প র ক ত চ ট",
                  "~ং ম ন ল স য য় ~় ৎ"),
                r("ঔ ঐ আ ঈ ঊ ভ ঙ ঘ ধ ঝ ঢ",
                  "ও এ অ ই উ ফ ড় খ থ ছ ঠ",
                  "~ঁ ণ শ ষ ঞ ঢ় ঋ ~ৃ ~ঃ"), ",", "।",
                "১ ২ ৩ ৪ ৫ ৬ ৭ ৮ ৯ ০")
                .alt("ং", "~ঁ ~ঃ ঽ").alt("্", "্\u200D|্\u200D ্\u200C|্\u200C ঽ ্য|্য ্র|্র র্|র্")
                .alt("ৌ", "~ৗ").alt("ৃ", "~ৄ").alt("ূ", "~ৃ ~ৄ").alt("ঋ", "ঌ ~ৃ ~ৄ")
                .alt("ক", "ক্ষ").alt("ড", "ড়").alt("ঢ", "ঢ়").alt("য", "য়").alt("ত", "ৎ ত্র")
                .alt("ল", "ঌ").alt("জ", "জ্ঞ").alt("শ", "শ্র")
                .alt("অ", "আ").alt("ই", "ঈ").alt("উ", "ঊ").alt("এ", "ঐ").alt("ও", "ঔ")
                .alt(",", "; : - ’ ‘").alt("।", "॥ . ? ! ৳");
    }

    private static Def persian() {
        return new Def("fa", "فا", "Persian", false,
                r("ض ص ث ق ف غ ع ه خ ح ج چ",
                  "ش س ی ب ل ا ت ن م ک گ",
                  "ظ ط ژ ز ر ذ د پ و نیم|\u200C"),
                r("^\u064E ^\u064F ^\u0650 ^\u064B ^\u064C ^\u064D ^\u0651 ^\u0652 ^\u0653 ^\u0654 ^\u0670 ـ",
                  "آ أ إ ئ ؤ ة ء ۀ ي ك ﷼",
                  "! ؟ ؛ « » : ( ) - ZWJ|\u200D"), "،", ".",
                "۱ ۲ ۳ ۴ ۵ ۶ ۷ ۸ ۹ ۰")
                .alt("ا", "آ أ إ ء").alt("و", "ؤ").alt("ی", "ئ ي").alt("ه", "ۀ ة ه\u0654")
                .alt("ت", "ة").alt("ک", "ك")
                .alt("ف", "^\u064E ^\u064B").alt("ق", "^\u064F ^\u064C").alt("غ", "^\u0650 ^\u064D")
                .alt("ع", "^\u0651 ^\u0652")
                .alt("\u200C", "\u200D|\u200D ـ")
                .alt("،", "؛ : \" ' - ـ").alt(".", "؟ ! … « » ( ) ٫ ٬ ٪");
    }

    private static Def marathi() {
        return new Def("mr", "मरा", "Marathi", false,
                r("~ौ ~ै ~ा ~ी ~ू ब ह ग द ज ड",
                  "~ो ~े ~् ~ि ~ु प र क त च ट",
                  "~ं म न व ल स य ळ ~़"),
                r("औ ऐ आ ई ऊ भ ङ घ ध झ ढ",
                  "ओ ए अ इ उ फ ऱ ख थ छ ठ",
                  "ऍ ~ँ ण श ष ञ ऋ ~ृ ~ः"), ",", "।",
                "१ २ ३ ४ ५ ६ ७ ८ ९ ०")
                .alt("ं", "~ँ ~ः ऽ").alt("्", "्\u200D|्\u200D ्\u200C|्\u200C ऽ र्\u200D|र्\u200D ्र|्र")
                .alt("ा", "~ॉ ~ॅ").alt("े", "~ॅ ~ॆ").alt("ो", "~ॉ ~ॊ")
                .alt("ू", "~ृ ~ॄ").alt("ृ", "~ॄ ~ॢ ~ॣ").alt("ि", "~ॢ ~ॣ")
                .alt("अ", "अं अः ॲ ऑ ऍ").alt("आ", "ऑ ॲ").alt("ए", "ऍ ऎ").alt("ओ", "ऑ ऒ")
                .alt("ऋ", "ॠ ऌ ॡ").alt("इ", "ऌ ॡ")
                .alt("क", "क्ष क़").alt("ज", "ज्ञ ज़").alt("र", "ऱ र्\u200D|र्\u200D ऋ ॠ").alt("न", "ऩ")
                .alt("ळ", "ऴ").alt("ल", "ळ ऌ ॡ").alt("ड", "ड़").alt("ढ", "ढ़").alt("फ", "फ़")
                .alt("ख", "ख़").alt("ग", "ग़").alt("त", "त्र").alt("श", "श्र")
                .alt(",", "; : - ’ ‘").alt("।", "॥ . ? ! ॰ ₹ ॐ");
    }

    private static Def gurmukhi() {
        return new Def("pa_gur", "ਪੰ", "Punjabi Gurmukhi", false,
                r("~ੌ ~ੈ ~ਾ ~ੀ ~ੂ ਬ ਹ ਗ ਦ ਜ ਡ",
                  "~ੋ ~ੇ ~੍ ~ਿ ~ੁ ਪ ਰ ਕ ਤ ਚ ਟ",
                  "~ੰ ਮ ਨ ਵ ਲ ਸ ਯ ੜ ~਼"),
                r("ਔ ਐ ਆ ਈ ਊ ਭ ਙ ਘ ਧ ਝ ਢ",
                  "ਓ ਏ ਅ ਇ ਉ ਫ ~ੱ ਖ ਥ ਛ ਠ",
                  "~ਂ ਣ ਸ਼ ਞ ੳ ੲ ਖ਼ ਗ਼ ਜ਼"), ",", "।",
                "੧ ੨ ੩ ੪ ੫ ੬ ੭ ੮ ੯ ੦")
                .alt("ੰ", "~ਂ ~ੱ").alt("਼", "~ੑ ~ੵ").alt("੍", "~ੑ ~ੵ ੍ਹ|੍ਹ ੍ਰ|੍ਰ ੍ਵ|੍ਵ")
                .alt("ਸ", "ਸ਼").alt("ਖ", "ਖ਼").alt("ਗ", "ਗ਼").alt("ਜ", "ਜ਼").alt("ਫ", "ਫ਼").alt("ਲ", "ਲ਼")
                .alt("ਹ", "~ੑ ੍ਹ|੍ਹ").alt("ਯ", "~ੵ").alt("ਓ", "ੴ").alt("ੳ", "ੴ ਉ ਊ ਓ")
                .alt("ਅ", "ਆ ਐ ਔ").alt("ੲ", "ਇ ਈ ਏ")
                .alt(",", "; : - ’ ‘").alt("।", "॥ . ? ! ੴ ☬ ₹");
    }

    private static Def sindhi() {
        return new Def("sd", "سنڌي", "Sindhi", false,
                r("ق ص ي ر ت ٿ ع ء و پ ڇ چ",
                  "ا س د ف گ ه ج ک ل ڪ",
                  "ز خ ط ڙ ب ن م ڻ ۽ ۾"),
                r("ڱ ڃ ڀ ٻ ٽ ٺ ث ڦ ڌ ڍ ڊ ڏ",
                  "آ ش ڄ ڳ ھ جھ گھ ح غ ض ذ",
                  "ظ ^\u064E ^\u0650 ^\u064F ^\u0651 ^\u0652 ؟ ! ؛ :"), "،", ".",
                "۱ ۲ ۳ ۴ ۵ ۶ ۷ ۸ ۹ ۰")
                .alt("ا", "آ أ إ").alt("ب", "ٻ ڀ").alt("ت", "ٽ ٺ ث ة").alt("ٿ", "ٽ ٺ").alt("پ", "ڦ")
                .alt("ج", "ڄ جھ ڃ").alt("چ", "ڇ").alt("خ", "ح").alt("د", "ڌ ڏ ڊ ڍ ذ").alt("ر", "ڙ")
                .alt("ز", "ذ ض ظ").alt("س", "ش ص ث").alt("ص", "ض").alt("ط", "ظ").alt("ع", "غ")
                .alt("ف", "ڦ").alt("ک", "ڪ").alt("ڪ", "ک").alt("گ", "ڳ گھ ڱ").alt("ن", "ڻ ں")
                .alt("ه", "ھ ة").alt("و", "ؤ").alt("ي", "ئ ى").alt("ء", "ئ ؤ أ ^\u0654")
                .alt("ق", "^\u064E ^\u064B").alt("ل", "لا ^\u0670").alt("م", "۾").alt("۽", "&")
                .alt("،", "؛ : \" ' -").alt(".", "؟ ! … « » ( ) ۔");
    }

    /** Four rows of letters, in the places of this app's Urdu keyboard. */
    private static Def shahmukhi() {
        return new Def("pa_shah", "پنجابی", "Punjabi Pakistan", false,
                new String[]{"ٹ ث ح خ ڈ ذ ڑ ژ ص ض",
                        "ق و ع ر ت ے ء ی ہ پ",
                        "ا س د ف گ ھ ج ک ل ں",
                        "ز ش چ ط ظ غ ب ن م ݨ"},
                new String[]{"^\u064E ^\u064F ^\u0650 ^\u064B ^\u064C ^\u064D ^\u0651 ^\u0652 ^\u0670 ^\u0654",
                        "آ أ إ ؤ ئ ۓ ۃ ۂ ي ى",
                        "! ؟ ، ؛ : \" ' ( ) -",
                        "۔ . , / @ ࣇ % * _"}, "،", "۔",
                "۱ ۲ ۳ ۴ ۵ ۶ ۷ ۸ ۹ ۰")
                .alt("ا", "آ أ إ").alt("و", "ؤ").alt("ی", "ئ ي ى").alt("ے", "ۓ").alt("ہ", "ۃ ۂ")
                .alt("ء", "ئ ؤ أ ^\u0654").alt("ن", "ݨ ں").alt("ل", "ࣇ لا").alt("ر", "ڑ").alt("ت", "ٹ ۃ")
                .alt("د", "ڈ").alt("ک", "ك").alt("ھ", "ہ")
                .alt("،", "؛ : \" ' -").alt("۔", "؟ ! . … « » ( )");
    }

    // ---------------- spoken names (screen readers can be silent on marks and special signs) ----------------
    private static final HashMap<String, String> NAMES = new HashMap<>();
    private static void n(String k, String v) { NAMES.put(k, v); }
    static {
        // Devanagari, Bengali and Gurmukhi blocks share the same order of signs
        int[] off = {0x01, 0x02, 0x03, 0x3C, 0x3D, 0x3E, 0x3F, 0x40, 0x41, 0x42, 0x43, 0x44, 0x45, 0x46, 0x47, 0x48,
                0x49, 0x4A, 0x4B, 0x4C, 0x4D, 0x62, 0x63};
        String[] nm = {"chandrabindu", "anusvara", "visarga", "nukta", "avagraha", "aa sign", "i sign", "ii sign", "u sign",
                "uu sign", "vocalic r sign", "long vocalic r sign", "candra e sign", "short e sign", "e sign", "ai sign",
                "candra o sign", "short o sign", "o sign", "au sign", "halant", "vocalic l sign", "long vocalic l sign"};
        for (int base : new int[]{0x0900, 0x0980, 0x0A00})
            for (int i = 0; i < off.length; i++) n(String.valueOf((char) (base + off[i])), nm[i]);
        n("ৎ", "khanda ta"); n("ৗ", "au length mark");
        n("ਂ", "bindi"); n("ੰ", "tippi"); n("ੱ", "addak"); n("ੑ", "udaat"); n("ੵ", "yakash"); n("ੴ", "ek onkar");
        n("☬", "khanda sign"); n("॰", "abbreviation sign"); n("ॐ", "om"); n("৳", "taka");
        n("।", "danda"); n("॥", "double danda"); n("\u200C", "half space"); n("\u200D", "joiner");
        n("्\u200D", "halant with joiner"); n("्\u200C", "halant with non joiner"); n("র্", "reph");
        n("্\u200D", "halant with joiner"); n("্\u200C", "halant with non joiner"); n("র্\u200D", "eyelash ra");
        n("र्\u200D", "eyelash ra"); n("্য", "ya phala"); n("্র", "ra phala"); n("्र", "rakar");
        n("੍ਹ", "pairin haha"); n("੍ਰ", "pairin rara"); n("੍ਵ", "pairin vava");
        n("\u064E", "fatha"); n("\u064B", "fathatan"); n("\u064F", "damma"); n("\u064C", "dammatan");
        n("\u0650", "kasra"); n("\u064D", "kasratan"); n("\u0651", "shadda"); n("\u0652", "sukun");
        n("\u0653", "maddah above"); n("\u0654", "hamza above"); n("\u0670", "dagger alif"); n("ـ", "tatweel");
        n("ه\u0654", "he with hamza above"); n("ۀ", "he with yeh above"); n("ي", "Arabic yeh"); n("ی", "Persian yeh");
        n("ك", "Arabic kaf"); n("ک", "Persian kaf"); n("﷼", "rial");
        n("٫", "decimal separator"); n("٬", "thousands separator"); n("٪", "percent");
        n("’", "apostrophe"); n("ʼ", "letter apostrophe"); n("‘", "left single quote"); n("'", "single quote");
        n("…", "ellipsis"); n("—", "em dash"); n("–", "en dash");
        n("№", "number sign"); n("₽", "ruble"); n("₴", "hryvnia"); n("§", "section sign"); n("„", "low double quote");
        // letters that a screen reader voice often cannot say
        String[][] letters = {{"ٻ", "bbeh"}, {"ڀ", "bheh"}, {"ٿ", "theh"}, {"ٽ", "tteh"}, {"ٺ", "ttheh"}, {"ڄ", "jjeh"},
                {"ڃ", "nyeh"}, {"ڇ", "chheh"}, {"ڌ", "dheh dal"}, {"ڏ", "implosive dal"}, {"ڊ", "retroflex dal"},
                {"ڍ", "retroflex dhal"}, {"ڙ", "rreh"}, {"ڦ", "pheh"}, {"ڪ", "Sindhi kaf"}, {"ڳ", "implosive gaf"},
                {"ڱ", "ngeh"}, {"ڻ", "retroflex noon"}, {"۽", "Sindhi and"}, {"۾", "Sindhi in"}, {"ݨ", "retroflex noon"},
                {"ࣇ", "retroflex lam"}};
        for (String[] l : letters) n(l[0], l[1]);
        String[][] digits = {{"Bengali", "০"}, {"Persian", "۰"}, {"Devanagari", "०"}, {"Gurmukhi", "੦"}};
        for (String[] d : digits)
            for (int i = 0; i < 10; i++) n(String.valueOf((char) (d[1].charAt(0) + i)), d[0] + " digit " + i);
    }

    /** The English name of a mark or sign, or null when the screen reader can say the character itself. */
    static String name(String id, String typed) {
        // on the Sindhi keyboard these two are the ordinary letters, not the Arabic or Persian form of another one
        if (id.equals("sd") && typed.equals("ي")) return null;
        if (id.equals("sd") && typed.equals("ک")) return "kheh";
        // Punjabi Shahmukhi: these two are its ordinary yeh and kaf, not "Persian" letters
        if (id.equals("pa_shah") && (typed.equals("ی") || typed.equals("ک"))) return null;
        // Sindhi and Shahmukhi digits are not announced as Persian digits
        if ((id.equals("sd") || id.equals("pa_shah")) && typed.length() == 1
                && typed.charAt(0) >= '\u06F0' && typed.charAt(0) <= '\u06F9')
            return (id.equals("sd") ? "Sindhi digit " : "Urdu digit ") + (typed.charAt(0) - '\u06F0');
        return NAMES.get(typed);
    }
}
