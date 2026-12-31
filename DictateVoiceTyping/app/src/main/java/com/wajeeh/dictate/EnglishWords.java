package com.wajeeh.dictate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The second guard of "English words in English letters" (AI typing only): when the AI still writes a well known English
 * word in Urdu, Hindi or Arabic letters, it is put back into English on the phone, without any request.
 * Only words that mean nothing else in that language are listed (car, bus and call are left to the AI). Own lists.
 * Plain Java, no Android classes.
 */
final class EnglishWords {
    private EnglishWords() { }

    private static final String[] URDU = {
            "سافٹ ویئر", "software",
            "سافٹویئر", "software",
            "ہارڈ ویئر", "hardware",
            "ڈیٹا", "data",
            "انٹرویو", "interview",
            "اسائنمنٹ", "assignment",
            "بلوٹوتھ", "Bluetooth",
            "چارجر", "charger",
            "ریچارج", "recharge",
            "بیلنس", "balance",
            "سبسکرائب", "subscribe",
            "کمنٹ", "comment",
            "کمنٹس", "comments",
            "پروفائل", "profile",
            "نوٹیفکیشن", "notification",
            "نوٹیفیکیشن", "notification",
            "اسکرین شاٹ", "screenshot",
            "سکرین شاٹ", "screenshot",
            "ڈیڈ لائن", "deadline",
            "اپلوڈ", "upload",
            "اپ لوڈ", "upload",
            "لاگ ان", "login",
            "لاگ آؤٹ", "logout",
            "ویب سائٹ", "website",
            "براؤزر", "browser",
            "پرنٹر", "printer",
            "کینسل", "cancel",
            "زیرو", "zero",
            "ہنڈرڈ", "hundred",
            "تھاؤزنڈ", "thousand",
            "اسکرین ریڈر", "screen reader",
            "ٹاک بیک", "TalkBack",
            "این وی ڈی اے", "NVDA",
            "بیٹری", "battery",
            "انسٹال", "install",
            "وائی فائی", "WiFi",
            "کی بورڈ", "keyboard",
            "اوکے", "OK",
            "سوری", "sorry",
            "ونڈوز", "Windows",
            "اینڈرائیڈ", "Android",
            "جی میل", "Gmail",
            "گوگل", "Google",
            "ٹیلی گرام", "Telegram",
            "انسٹاگرام", "Instagram",
            "فیس بک", "Facebook",
            "یوٹیوب", "YouTube",
            "ٹی ٹی ایس", "TTS",
            "او ٹی پی", "OTP",
            "آفس", "office",
            "میٹنگ", "meeting",
            "میٹنگز", "meetings",
            "میسج", "message",
            "میسیج", "message",
            "میسجز", "messages",
            "پلیز", "please",
            "موبائل", "mobile",
            "فون", "phone",
            "کمپیوٹر", "computer",
            "لیپ ٹاپ", "laptop",
            "لیپٹاپ", "laptop",
            "انٹرنیٹ", "internet",
            "ویڈیو", "video",
            "ویڈیوز", "videos",
            "آڈیو", "audio",
            "ایپ", "app",
            "ایپس", "apps",
            "اپڈیٹ", "update",
            "اپ ڈیٹ", "update",
            "سیٹنگ", "setting",
            "سیٹنگز", "settings",
            "کیبورڈ", "keyboard",
            "فولڈر", "folder",
            "فائل", "file",
            "ٹائپنگ", "typing",
            "بٹن", "button",
            "ڈاؤنلوڈ", "download",
            "ڈاؤن لوڈ", "download",
            "اسکرین", "screen",
            "سکرین", "screen",
            "واٹس ایپ", "WhatsApp",
            "واٹسایپ", "WhatsApp",
            "واٹساپ", "WhatsApp",
            "اسکول", "school",
            "سکول", "school",
            "ڈاکٹر", "doctor",
            "ٹیچر", "teacher",
            "کلاس", "class",
            "آن لائن", "online",
            "آنلائن", "online",
            "پاس ورڈ", "password",
            "پاسورڈ", "password",
            "ای میل", "email",
            "ٹکٹ", "ticket",
            "بینک", "bank",
            "اکاؤنٹ", "account",
            "لنک", "link",
            "گروپ", "group",
            "ٹائم", "time",
            "پرابلم", "problem",
            "اوکے", "OK",
            "تھینک یو", "thank you",
            "سسٹم", "system",
            "فیچر", "feature",
            "فیچرز", "features",
            "پروجیکٹ", "project",
            "ورژن", "version",
            "ایڈریس", "address",
            "گوگل", "Google",
            "یوٹیوب", "YouTube",
            "فیس بک", "Facebook",
            "چیک باکس", "check box",
            "چیک", "check",
            "لاگز", "logs",
            "فائلز", "files",
            "ایڈیٹنگ", "editing",
            "ایڈیٹر", "editor",
            "ایڈٹ", "edit",
            "امیج", "image",
            "ریکارڈنگ", "recording",
            "ریکارڈ", "record",
            "آپشن", "option",
            "اپشن", "option",
            "ڈیلیٹ", "delete",
            "بگ", "bug",
            "فکس", "fix",
            "ڈاکیومنٹس", "documents",
            "ٹیکسٹ", "text",
            "پلیئر", "player",
            "پلئیر", "player",
            "اڈیو", "audio",
            "ویڈو", "video",
            "سائز", "size",
            "شیئر", "share",
            "نیویگیشن", "navigation"
    };
    private static final String[] HINDI = {
            "सॉफ्टवेयर", "software",
            "हार्डवेयर", "hardware",
            "डेटा", "data",
            "इंटरव्यू", "interview",
            "असाइनमेंट", "assignment",
            "ब्लूटूथ", "Bluetooth",
            "चार्जर", "charger",
            "रिचार्ज", "recharge",
            "बैलेंस", "balance",
            "सब्सक्राइब", "subscribe",
            "कमेंट", "comment",
            "प्रोफाइल", "profile",
            "नोटिफिकेशन", "notification",
            "स्क्रीनशॉट", "screenshot",
            "डेडलाइन", "deadline",
            "अपलोड", "upload",
            "लॉगिन", "login",
            "लॉगआउट", "logout",
            "वेबसाइट", "website",
            "ब्राउज़र", "browser",
            "प्रिंटर", "printer",
            "सर्वर", "server",
            "कैंसल", "cancel",
            "जीरो", "zero",
            "हंड्रेड", "hundred",
            "थाउज़ेंड", "thousand",
            "टॉकबैक", "TalkBack",
            "एनवीडीए", "NVDA",
            "बैटरी", "battery",
            "इंस्टॉल", "install",
            "कीबोर्ड", "keyboard",
            "पासवर्ड", "password",
            "विंडोज", "Windows",
            "ऑफिस", "office",
            "आफिस", "office",
            "मीटिंग", "meeting",
            "मैसेज", "message",
            "मेसेज", "message",
            "प्लीज", "please",
            "मोबाइल", "mobile",
            "फोन", "phone",
            "कंप्यूटर", "computer",
            "कम्प्यूटर", "computer",
            "लैपटॉप", "laptop",
            "इंटरनेट", "internet",
            "वीडियो", "video",
            "ऑडियो", "audio",
            "ऐप", "app",
            "एप", "app",
            "अपडेट", "update",
            "सेटिंग", "setting",
            "सेटिंग्स", "settings",
            "कीबोर्ड", "keyboard",
            "फोल्डर", "folder",
            "फाइल", "file",
            "टाइपिंग", "typing",
            "बटन", "button",
            "डाउनलोड", "download",
            "स्क्रीन", "screen",
            "व्हाट्सएप", "WhatsApp",
            "व्हाट्सऐप", "WhatsApp",
            "स्कूल", "school",
            "डॉक्टर", "doctor",
            "टीचर", "teacher",
            "क्लास", "class",
            "ऑनलाइन", "online",
            "पासवर्ड", "password",
            "ईमेल", "email",
            "टिकट", "ticket",
            "बैंक", "bank",
            "अकाउंट", "account",
            "लिंक", "link",
            "ग्रुप", "group",
            "टाइम", "time",
            "प्रॉब्लम", "problem",
            "ओके", "OK",
            "थैंक यू", "thank you",
            "सिस्टम", "system",
            "फीचर", "feature",
            "प्रोजेक्ट", "project",
            "वर्जन", "version",
            "गूगल", "Google",
            "यूट्यूब", "YouTube",
            "फेसबुक", "Facebook",
            "चेक", "check",
            "रिकॉर्डिंग", "recording",
            "रिकॉर्ड", "record",
            "ऑप्शन", "option",
            "डिलीट", "delete",
            "एडिटिंग", "editing"
    };
    private static final String[] ARABIC = {
            "أوفيس", "office",
            "اوفيس", "office",
            "ميتنج", "meeting",
            "ميتينج", "meeting",
            "ميتنغ", "meeting",
            "موبايل", "mobile",
            "كمبيوتر", "computer",
            "لابتوب", "laptop",
            "إنترنت", "internet",
            "انترنت", "internet",
            "فيديو", "video",
            "أبديت", "update",
            "ابديت", "update",
            "مسج", "message",
            "إيميل", "email",
            "ايميل", "email",
            "باسورد", "password",
            "أونلاين", "online",
            "اونلاين", "online",
            "جروب", "group",
            "واتساب", "WhatsApp",
            "لينك", "link",
            "أوكي", "OK",
            "اوكي", "OK",
            "جوجل", "Google",
            "يوتيوب", "YouTube",
            "فيسبوك", "Facebook"
    };

    static final String RULE = " FINAL STRICT RULE FOR ENGLISH WORDS (it overrides every other rule, prompt or keyboard setting "
            + "about script, for every language): every word that you recognise as an English word MUST be written in English "
            + "(Latin) letters with its correct English spelling. NEVER write an English word in Urdu, Arabic, Persian, Hindi, "
            + "Bengali, Gurmukhi, Cyrillic or Chinese letters, not even a very common one such as office, meeting, message, "
            + "mobile, phone, school, doctor, time or please, and also not names of apps and brands such as WhatsApp or Google. "
            + "The words of the other languages stay in their own script. Before you answer, read your text again word by word "
            + "and rewrite every English word that is not in English letters.";

    /** Puts the listed words back into English. lang: the language of the text. changed gets "old -> new" for the log. */
    static String fix(String text, String lang, List<String> changed) {
        if (text == null || text.isEmpty() || lang == null) return text;
        String[] list = lang.equals("ur") || lang.equals("pa_shah") || lang.equals("pa") ? URDU
                : lang.equals("hi") || lang.equals("mr") ? HINDI : lang.equals("ar") ? ARABIC : null;
        if (list == null) return text;
        // one code point letters with the dot (fa, za) are the same as the letter followed by the dot
        String original = text;
        if (list == HINDI) text = text.replace("\u095E", "\u092B\u093C").replace("\u095B", "\u091C\u093C");
        HashMap<String, String> map = new HashMap<>();
        ArrayList<String> keys = new ArrayList<>();
        for (int i = 0; i + 1 < list.length; i += 2) {
            // Hindi: words are compared without the dot under a letter, so it is removed from the list word too
            String word = list == HINDI ? list[i].replace("\u095E", "\u092B").replace("\u095B", "\u091C").replace("\u093C", "")
                    : list[i];
            map.put(word, list[i + 1]);
            keys.add(word);
        }
        keys.sort((a, b) -> b.length() - a.length());         // two word entries first
        StringBuilder any = new StringBuilder();
        for (String k : keys) {
            if (any.length() > 0) any.append('|');
            // Hindi: the dot under a letter may or may not be written
            String q = list == HINDI ? k.replaceAll("([कखगजडढफ])", "$1\u093C?") : k;
            any.append(q.replace(" ", "\\s+"));
        }
        // whole words only: no letter, vowel sign or joiner directly before or after
        Matcher m = Pattern.compile("(?<![\\p{L}\\p{M}\\u200C\\u200D])(?:" + any + ")(?![\\p{L}\\p{M}\\u200C\\u200D])")
                .matcher(text);
        StringBuffer out = new StringBuffer();
        while (m.find()) {
            String found = m.group().replaceAll("\\s+", " ");
            String english = map.get(list == HINDI ? found.replace("\u093C", "") : found);
            if (english == null) english = m.group();
            else if (changed != null) changed.add(found + " → " + english);
            m.appendReplacement(out, Matcher.quoteReplacement(english));
        }
        m.appendTail(out);
        String result = out.toString();
        return result.equals(text) ? original : result;
    }
}
