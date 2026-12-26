package com.wajeeh.dictate;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.security.MessageDigest;
import java.util.Locale;
import java.util.Map;

/**
 * What every AI key has used. The numbers are counted on this phone for every request that is sent with a key (requests, answers,
 * limit-finished answers, errors, seconds of audio, tokens). What is LEFT is shown only where the AI company really tells it:
 *  - OpenRouter: used money, the key's limit and what is left of it, the free-model requests of today (asked live).
 *  - Groq: the requests left today and the tokens left this minute (read from the answer of the last request).
 *  - Gemini: Google does not tell what is left. The report counts it from a daily limit that the person writes in Settings.
 */
final class Usage {

    private Usage() { }

    static final String[] NAMES = {"Gemini", "Groq", "OpenRouter"};
    private static final int SLOTS = 7;
    private static final String[] FIELDS = {"req", "ok", "lim", "err", "aud", "tin", "tout", "cost"};

    private static String k(int prov, int slot, String f) { return "u_" + prov + "_" + slot + "_" + f; }

    /** Short fingerprint of a key, so that a new key in the same place starts with empty counters. */
    static String fingerprint(String key) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            byte[] d = md.digest(key.trim().getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 6; i++) sb.append(String.format(Locale.US, "%02x", d[i] & 0xff));
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

    static String mask(String key) {
        String t = key == null ? "" : key.trim();
        if (t.length() <= 4) return "...";
        return "..." + t.substring(t.length() - 4);
    }

    private static String today() {
        return new java.text.SimpleDateFormat("yyyyMMdd", Locale.US).format(new java.util.Date());
    }

    private static void dayCheck(SharedPreferences sp) {
        String day = today();
        if (day.equals(sp.getString("u_day", ""))) return;
        SharedPreferences.Editor e = sp.edit();
        for (int p = 0; p < 3; p++) for (int s = 0; s < SLOTS; s++) for (String f : FIELDS) e.remove(k(p, s, "d_" + f));
        e.putString("u_day", day);
        e.apply();
    }

    /** Counts one request that got an answer. code = the HTTP code. Costs are in dollars (OpenRouter only). */
    static synchronized void record(Context c, int prov, int slot, String key, int code, long audioMs, int tokIn, int tokOut, double costUsd) {
        try {
            if (slot < 0 || slot >= SLOTS || key == null || key.trim().isEmpty()) return;
            SharedPreferences sp = Cfg.p(c);
            dayCheck(sp);
            SharedPreferences.Editor e = sp.edit();
            String fp = fingerprint(key);
            if (!fp.equals(sp.getString(k(prov, slot, "fp"), ""))) {
                for (String f : FIELDS) e.remove(k(prov, slot, "d_" + f)).remove(k(prov, slot, "t_" + f));
                e.putString(k(prov, slot, "fp"), fp);
                e.apply();
                e = sp.edit();
            }
            String kind = code == 200 ? "ok" : code == 429 ? "lim" : "err";
            for (String pre : new String[]{"d_", "t_"}) {
                add(sp, e, k(prov, slot, pre + "req"), 1);
                add(sp, e, k(prov, slot, pre + kind), 1);
                add(sp, e, k(prov, slot, pre + "aud"), Math.max(0, audioMs));
                add(sp, e, k(prov, slot, pre + "tin"), Math.max(0, tokIn));
                add(sp, e, k(prov, slot, pre + "tout"), Math.max(0, tokOut));
                add(sp, e, k(prov, slot, pre + "cost"), Math.round(Math.max(0.0, costUsd) * 1000000.0));
            }
            e.putLong(k(prov, slot, "time"), System.currentTimeMillis());
            e.putInt(k(prov, slot, "code"), code);
            e.apply();
        } catch (Exception ignored) { }
    }

    private static void add(SharedPreferences sp, SharedPreferences.Editor e, String key, long v) {
        if (v == 0) return;
        e.putLong(key, sp.getLong(key, 0L) + v);
    }

    /** What Groq says in the headers of an answer: the requests left today, the tokens left this minute. */
    static synchronized void saveGroqHeaders(Context c, Map<String, String> h) {
        try {
            if (h == null || !h.containsKey("x-ratelimit-remaining-requests")) return;
            SharedPreferences.Editor e = Cfg.p(c).edit();
            e.putString("ug_lr", h.get("x-ratelimit-limit-requests") == null ? "" : h.get("x-ratelimit-limit-requests"));
            e.putString("ug_rr", h.get("x-ratelimit-remaining-requests"));
            e.putString("ug_lt", h.get("x-ratelimit-limit-tokens") == null ? "" : h.get("x-ratelimit-limit-tokens"));
            e.putString("ug_rt", h.get("x-ratelimit-remaining-tokens") == null ? "" : h.get("x-ratelimit-remaining-tokens"));
            e.putString("ug_rsr", h.get("x-ratelimit-reset-requests") == null ? "" : h.get("x-ratelimit-reset-requests"));
            e.putLong("ug_time", System.currentTimeMillis());
            e.apply();
        } catch (Exception ignored) { }
    }

    static synchronized void reset(Context c) {
        SharedPreferences.Editor e = Cfg.p(c).edit();
        for (int p = 0; p < 3; p++) for (int s = 0; s < SLOTS; s++) {
            for (String f : FIELDS) e.remove(k(p, s, "d_" + f)).remove(k(p, s, "t_" + f));
            e.remove(k(p, s, "time")).remove(k(p, s, "code")).remove(k(p, s, "fp"));
        }
        e.remove("ug_lr").remove("ug_rr").remove("ug_lt").remove("ug_rt").remove("ug_rsr").remove("ug_time");
        e.apply();
    }

    // ---------------- reading numbers out of answers ----------------

    /** {tokens in, tokens out} from a Gemini answer (usageMetadata) or an OpenAI style answer (usage). */
    static int[] tokens(String json) {
        int[] r = {0, 0};
        try {
            JSONObject o = new JSONObject(json);
            JSONObject um = o.optJSONObject("usageMetadata");
            if (um != null) {
                int in = um.optInt("promptTokenCount", 0);
                int total = um.optInt("totalTokenCount", 0);
                int cand = um.optInt("candidatesTokenCount", 0) + um.optInt("thoughtsTokenCount", 0);
                r[0] = in;
                r[1] = total > in ? total - in : cand;
                return r;
            }
            JSONObject u = o.optJSONObject("usage");
            if (u != null) {
                r[0] = u.optInt("prompt_tokens", 0);
                r[1] = u.optInt("completion_tokens", 0);
            }
        } catch (Exception ignored) { }
        return r;
    }

    /** The cost in dollars that OpenRouter writes in usage.cost of an answer, or 0. */
    static double cost(String json) {
        try {
            JSONObject u = new JSONObject(json).optJSONObject("usage");
            if (u != null && !u.isNull("cost")) return u.optDouble("cost", 0.0);
        } catch (Exception ignored) { }
        return 0.0;
    }

    static long audioMs(byte[] wav) {
        if (wav == null || wav.length <= 44) return 0;
        return (wav.length - 44) / 32L;        // 16 kHz, 16 bit, mono: 32 bytes for one millisecond
    }

    // ---------------- the report ----------------

    private static String fmtInt(long v) { return String.format(Locale.US, "%,d", v); }

    private static String fmtAudio(long ms) {
        long s = ms / 1000;
        if (s < 60) return s + " s";
        return (s / 60) + " min " + (s % 60) + " s";
    }

    private static String counters(SharedPreferences sp, int p, int s, String pre) {
        long req = sp.getLong(k(p, s, pre + "req"), 0), ok = sp.getLong(k(p, s, pre + "ok"), 0);
        long lim = sp.getLong(k(p, s, pre + "lim"), 0), err = sp.getLong(k(p, s, pre + "err"), 0);
        long aud = sp.getLong(k(p, s, pre + "aud"), 0);
        long tin = sp.getLong(k(p, s, pre + "tin"), 0), tout = sp.getLong(k(p, s, pre + "tout"), 0);
        long cost = sp.getLong(k(p, s, pre + "cost"), 0);
        StringBuilder b = new StringBuilder();
        b.append(fmtInt(req)).append(" requests (").append(fmtInt(ok)).append(" answered, ")
                .append(fmtInt(lim)).append(" limit finished, ").append(fmtInt(err)).append(" errors), audio ")
                .append(fmtAudio(aud));
        if (tin + tout > 0) b.append(", tokens ").append(fmtInt(tin)).append(" in / ").append(fmtInt(tout)).append(" out");
        if (cost > 0) b.append(String.format(Locale.US, ", cost counted from the answers $%.4f", cost / 1000000.0));
        return b.toString();
    }

    private static void section(StringBuilder sb, SharedPreferences sp, Context c, int p, int slot, String key, String title, boolean inUse) {
        sb.append(title).append(" (").append(mask(key)).append(")").append(inUse ? "   <- in use now" : "").append("\n");
        boolean mine = fingerprint(key).equals(sp.getString(k(p, slot, "fp"), ""));
        if (!mine) {
            sb.append("  Used on this phone: nothing counted yet for this key.\n");
        } else {
            sb.append("  Today: ").append(counters(sp, p, slot, "d_")).append("\n");
            sb.append("  Since counting began: ").append(counters(sp, p, slot, "t_")).append("\n");
            long t = sp.getLong(k(p, slot, "time"), 0L);
            if (t > 0) {
                int code = sp.getInt(k(p, slot, "code"), 0);
                sb.append("  Last request: ").append(code == 200 ? "answered" : code == 429 ? "limit finished (429)" : "error " + code)
                        .append(" at ").append(new java.text.SimpleDateFormat("dd MMM HH:mm", Locale.US).format(new java.util.Date(t))).append("\n");
            }
        }
    }

    /** The lines about one OpenRouter key, from the answer of GET /api/v1/key. */
    static String openRouterText(String json) throws Exception {
        StringBuilder sb = new StringBuilder();
        JSONObject d = new JSONObject(json).getJSONObject("data");
        sb.append("  OpenRouter says (just now):\n");
        sb.append(String.format(Locale.US, "    used by this key: $%.4f in total, $%.4f today, $%.4f this month\n",
                d.optDouble("usage", 0), d.optDouble("usage_daily", 0), d.optDouble("usage_monthly", 0)));
        if (d.isNull("limit")) {
            sb.append("    spending limit of this key: none (the credit of the account is used)\n");
        } else {
            double lim = d.optDouble("limit", 0);
            double left = d.isNull("limit_remaining") ? Math.max(0, lim - d.optDouble("usage", 0)) : d.optDouble("limit_remaining", 0);
            sb.append(String.format(Locale.US, "    spending limit of this key: $%.2f, left: $%.4f\n", lim, left));
        }
        sb.append("    free tier key: ").append(d.optBoolean("is_free_tier", false) ? "yes" : "no").append("\n");
        JSONObject fm = d.optJSONObject("free_model_daily_requests");
        if (fm != null) {
            sb.append("    free-model requests today: ").append(fm.optInt("used", 0)).append(" used, ")
                    .append(fm.optInt("remaining", 0)).append(" left of ").append(fm.optInt("limit", 0)).append("\n");
        }
        sb.append("    (the credit balance of the whole account is not shown here: OpenRouter gives it only to a management key)\n");
        return sb.toString();
    }

    /** The whole report. Asks OpenRouter live, so call it away from the main thread. */
    static String report(Context c) {
        SharedPreferences sp = Cfg.p(c);
        dayCheck(sp);
        StringBuilder sb = new StringBuilder();

        // ---- Gemini ----
        sb.append("=== Gemini ===\n");
        java.util.ArrayList<Integer> slots = Cfg.geminiKeySlots(c);
        if (slots.isEmpty()) {
            sb.append("No Gemini API key is saved.\n");
        } else {
            int cur = slots.get(Math.max(0, Cfg.geminiKeyIndex(c)) % slots.size());
            int limit = Cfg.geminiDailyLimit(c);
            for (int slot : slots) {
                String key = Cfg.geminiKey(c, slot);
                section(sb, sp, c, 0, slot, key, "Key " + (slot + 1), slot == cur);
                if (limit > 0) {
                    boolean mine = fingerprint(key).equals(sp.getString(k(0, slot, "fp"), ""));
                    long used = mine ? sp.getLong(k(0, slot, "d_req"), 0) : 0;
                    long left = Math.max(0, limit - used);
                    sb.append("  Left today: about ").append(fmtInt(left)).append(" of ").append(fmtInt(limit))
                            .append(" requests (counted from the daily limit you wrote in Settings)\n");
                }
                sb.append("\n");
            }
            if (limit <= 0) {
                sb.append("Google does not tell how much is left. Write the daily request limit of one key in Settings to see what is left here. ")
                        .append("An answer 429 means the limit of that key is finished.\n");
            }
        }

        // ---- Groq ----
        sb.append("\n=== Groq ===\n");
        String gk = Cfg.groqKey(c).trim();
        if (gk.isEmpty()) {
            sb.append("No Groq API key is saved.\n");
        } else {
            section(sb, sp, c, 1, 0, gk, "Key", false);
            String rr = sp.getString("ug_rr", "");
            if (!rr.isEmpty()) {
                sb.append("  Groq says (at ").append(new java.text.SimpleDateFormat("HH:mm", Locale.US).format(new java.util.Date(sp.getLong("ug_time", 0L))))
                        .append("): ").append(rr).append(" of ").append(sp.getString("ug_lr", "?")).append(" requests left today");
                String rsr = sp.getString("ug_rsr", "");
                if (!rsr.isEmpty()) sb.append(" (the day's count starts again in ").append(rsr).append(")");
                String rt = sp.getString("ug_rt", "");
                if (!rt.isEmpty()) sb.append("; ").append(rt).append(" of ").append(sp.getString("ug_lt", "?")).append(" tokens left this minute");
                sb.append(".\n");
            } else {
                sb.append("  Groq has not told yet what is left. Use the AI once, or press the test button.\n");
            }
            sb.append("  The audio seconds left per hour and per day are shown on your Groq limits page (console.groq.com, Settings, Limits).\n");
        }

        // ---- OpenRouter ----
        sb.append("\n=== OpenRouter ===\n");
        String ok = Cfg.orKey(c).trim();
        if (ok.isEmpty()) {
            sb.append("No OpenRouter API key is saved.\n");
        } else {
            section(sb, sp, c, 2, 0, ok, "Key", false);
            try {
                sb.append(openRouterText(AiClient.openRouterKeyJson(ok)));
            } catch (Exception e) {
                sb.append("  Could not ask OpenRouter now: ").append(e.getMessage() == null ? "unknown error" : e.getMessage()).append("\n");
            }
        }
        sb.append("\nThe counts of requests, audio and tokens are counted on this phone, from the day they began, for the requests made with this app. ")
                .append("The \"today\" numbers start again at midnight of the phone's clock.");
        return sb.toString();
    }
}
