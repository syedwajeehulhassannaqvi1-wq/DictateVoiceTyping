package com.wajeeh.dictate;

import org.json.JSONArray;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;

/**
 * Translation WITHOUT any AI model or API key: the text is sent to the plain Google Translate web service.
 * Used when the Translation check box is ON and the AI check box is OFF. Needs internet.
 * Must NOT be called on the main thread.
 */
final class Translator {

    private Translator() { }

    /** Language code of the app (see Cfg.LANG_CODES) to the code the translate service knows, or null when it is not supported. */
    static String serviceCode(String code) {
        if (code == null) return null;
        switch (code) {
            case "ur": return "ur";
            case "hi": return "hi";
            case "fa": return "fa";
            case "zh": return "zh-CN";
            case "ar": return "ar";
            case "mr": return "mr";
            case "pa_gur": return "pa";
            case "bn": return "bn";
            case "en": return "en";
            case "uk": return "uk";
            case "ru": return "ru";
            case "sd": return "sd";
            default: return null;      // pa_shah (Shahmukhi) and Roman Urdu are not offered by the service
        }
    }

    /** Translates the text into the language `targetCode` (a code of Cfg.LANG_CODES). Throws an Exception with a readable message. */
    static String translate(String text, String targetCode) throws Exception {
        String tl = serviceCode(targetCode);
        if (tl == null) {
            throw new Exception("this language can only be typed with AI turned on");
        }
        // a long text goes in pieces (the service takes the text in the address, which has a length limit)
        StringBuilder all = new StringBuilder();
        for (String piece : split(text, 700)) {
            String part;
            try {
                part = one(piece, tl);
            } catch (Exception first) {
                part = one(piece, tl);          // one more try: a mobile connection often drops once
            }
            if (all.length() > 0) all.append(' ');
            all.append(part);
        }
        String out = all.toString().trim();
        if (out.isEmpty()) throw new Exception("the translation came back empty");
        return out;
    }

    /** Cuts a text into pieces of at most max letters, at the end of a sentence if possible, else at a space. */
    static java.util.ArrayList<String> split(String text, int max) {
        java.util.ArrayList<String> out = new java.util.ArrayList<>();
        String rest = text == null ? "" : text.trim();
        while (rest.length() > max) {
            int cut = -1;
            for (int i = max; i > max / 2; i--) {
                if (".!?\u06D4\u061F\u0964\n".indexOf(rest.charAt(i - 1)) >= 0) { cut = i; break; }
            }
            if (cut < 0) {
                for (int i = max; i > max / 2; i--) if (rest.charAt(i - 1) == ' ') { cut = i; break; }
            }
            if (cut < 0) cut = max;
            if (Character.isHighSurrogate(rest.charAt(cut - 1))) cut--;
            out.add(rest.substring(0, cut).trim());
            rest = rest.substring(cut).trim();
        }
        if (!rest.isEmpty()) out.add(rest);
        return out;
    }

    private static String one(String text, String tl) throws Exception {
        String url = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=" + tl
                + "&dt=t&q=" + URLEncoder.encode(text, "UTF-8");
        HttpURLConnection con = null;
        try {
            con = (HttpURLConnection) new URL(url).openConnection();
            con.setConnectTimeout(12000);
            con.setReadTimeout(20000);
            con.setRequestProperty("User-Agent", "Mozilla/5.0");
            int code = con.getResponseCode();
            InputStream in = code >= 400 ? con.getErrorStream() : con.getInputStream();
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            if (in != null) {
                byte[] buf = new byte[4096];
                int n;
                while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
                in.close();
            }
            if (code != 200) throw new Exception("translation service error " + code);
            JSONArray root = new JSONArray(bo.toString("UTF-8"));
            JSONArray parts = root.getJSONArray(0);
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < parts.length(); i++) {
                JSONArray p = parts.optJSONArray(i);
                if (p != null && !p.isNull(0)) sb.append(p.getString(0));
            }
            String out = sb.toString().trim();
            if (out.isEmpty()) throw new Exception("the translation came back empty");
            return out;
        } catch (java.io.IOException e) {
            throw new Exception("no internet connection (" + e.getMessage() + ")");
        } finally {
            if (con != null) con.disconnect();
        }
    }
}
