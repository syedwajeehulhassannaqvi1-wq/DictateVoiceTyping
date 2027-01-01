package com.wajeeh.dictate;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;

/**
 * The emoji list of the emoji panel. Own code. The data (the emoji, their categories and their English names) is the own TXT file of
 * this app, assets/emoji_data.txt, one emoji per line:   emoji - English name   (see the header of that file). The five skin tone
 * variants of some emoji are in assets/emoji_skin_tones.txt. The emoji panel, the emoji search and the names that the screen reader
 * speaks all read from these files and from nothing else. The names are English only (no Urdu, no Hindi, no Arabic).
 * The files are made from open Unicode emoji data (see tools/build_emoji_data.py and assets/emoji_data_LICENSE.txt). Nothing of
 * another keyboard or app is used.
 *
 * The list is read once, in the background. Every emoji of the file is kept: the list does not depend on the emoji font of the phone.
 */
final class EmojiData {

    /** The categories, in the order of the tabs after "Recent". Index 0 here is the first "## " category of the data file. */
    static final String[] GROUP_EN = {
        "Smileys and emotion", "People and body", "Animals and nature", "Food and drink", "Travel and places",
        "Activities", "Objects", "Symbols", "Flags"
    };
    static final String RECENT_EN = "Recent";

    private static final String[] DEFAULT_TONES = {"Light Skin Tone", "Medium-Light Skin Tone", "Medium Skin Tone",
        "Medium-Dark Skin Tone", "Dark Skin Tone"};

    /** One emoji with its English name, the words it is found by, and its five skin tone variants (or null). */
    static final class Item {
        final String emoji;
        final int group;
        final String name;
        String[] skins;
        String[] nameWords = new String[0];
        String[] tagWords = new String[0];
        String nameJoined = "";
        int index;
        Item(String emoji, int group, String name) { this.emoji = emoji; this.group = group; this.name = name; }
    }

    private static final String PREFS = "emoji_panel";
    private static final int MAX_RECENT = 60;

    private static volatile EmojiData inst;
    private static boolean loading;
    private static final ArrayList<Runnable> waiters = new ArrayList<>();
    private static Handler mainHandler;
    private static Handler main() {
        if (mainHandler == null) mainHandler = new Handler(Looper.getMainLooper());
        return mainHandler;
    }

    final ArrayList<Item> items = new ArrayList<>();
    final ArrayList<ArrayList<Item>> byGroup = new ArrayList<>();
    String[] toneNames = DEFAULT_TONES;
    private final HashMap<String, Item> byEmoji = new HashMap<>();          // base emoji and every skin variant
    private final HashMap<String, Integer> toneOf = new HashMap<>();        // skin variant emoji -> tone 0..4
    final ArrayList<String> common = new ArrayList<>();                     // the common emoji, in order

    static EmojiData get() { return inst; }

    static String groupName(int g) { return GROUP_EN[g]; }

    static String recentName() { return RECENT_EN; }

    /** Runs r on the main thread when the list is ready (at once if it is). The list is read in the background. */
    static void whenReady(final Context c, final Runnable r) {
        final Context app = c.getApplicationContext();
        synchronized (EmojiData.class) {
            if (inst != null) { main().post(r); return; }
            waiters.add(r);
            if (loading) return;
            loading = true;
        }
        new Thread(new Runnable() {
            @Override public void run() {
                EmojiData d = null;
                try { d = read(app); } catch (Throwable t) { d = null; }
                final EmojiData done = d;
                final ArrayList<Runnable> w;
                synchronized (EmojiData.class) {
                    if (done != null) inst = done;
                    loading = false;
                    w = new ArrayList<>(waiters);
                    waiters.clear();
                }
                for (final Runnable x : w) main().post(x);
            }
        }, "emoji-load").start();
    }

    // ---------------- reading ----------------
    private static EmojiData read(Context c) throws Exception {
        InputStream common = null, skins = null;
        try { common = c.getAssets().open("emoji_common.txt"); } catch (Exception e) { }
        try { skins = c.getAssets().open("emoji_skin_tones.txt"); } catch (Exception e) { }
        return parse(c.getAssets().open("emoji_data.txt"), common, skins);
    }

    /** A comment line of the data files. (An emoji line can start with "#": the keycap "#" is "#" + FE0F + 20E3.) */
    private static boolean comment(String line) {
        return line.startsWith("##") || line.startsWith("# ") || line.equals("#") || line.startsWith("#tones");
    }

    private static int groupOf(String header) {
        String h = header.trim();
        for (int i = 0; i < GROUP_EN.length; i++) if (GROUP_EN[i].equalsIgnoreCase(h)) return i;
        return -1;
    }

    /**
     * Reads the data file (emoji_data.txt: "emoji - English name" per line, "## Category" lines), the common list (may be null) and
     * the skin tone file (may be null). Every emoji of the file is kept.
     */
    static EmojiData parse(InputStream in, InputStream commonIn, InputStream skinsIn) throws Exception {
        EmojiData d = new EmojiData();
        for (int i = 0; i < GROUP_EN.length; i++) d.byGroup.add(new ArrayList<Item>());
        int group = 0;
        BufferedReader br = new BufferedReader(new InputStreamReader(in, "UTF-8"));
        try {
            String line;
            while ((line = br.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) continue;
                if (line.startsWith("## ")) {
                    int g = groupOf(line.substring(3));
                    if (g >= 0) group = g;
                    continue;
                }
                if (comment(line)) continue;
                int cut = line.indexOf(" - ");
                if (cut <= 0) continue;
                String emoji = line.substring(0, cut).trim();
                String name = line.substring(cut + 3).trim();
                String keys = "";
                int bar = name.indexOf(" | ");
                if (bar >= 0) { keys = name.substring(bar + 3); name = name.substring(0, bar).trim(); }
                if (emoji.isEmpty() || name.isEmpty() || d.byEmoji.containsKey(emoji)) continue;
                Item it = new Item(emoji, group, name);
                it.index = d.items.size();
                String nm = norm(name);
                it.nameJoined = nm;
                it.nameWords = words(nm).toArray(new String[0]);
                LinkedHashSet<String> tw = new LinkedHashSet<>();
                for (String w : words(norm(keys))) if (!java.util.Arrays.asList(it.nameWords).contains(w)) tw.add(w);
                it.tagWords = tw.toArray(new String[0]);
                d.items.add(it);
                d.byGroup.get(group).add(it);
                d.byEmoji.put(emoji, it);
                d.byEmoji.put(strip(emoji), it);
            }
        } finally { br.close(); }
        if (d.items.isEmpty()) throw new Exception("no emoji");

        // the skin tone variants (own file, assets/emoji_skin_tones.txt); a problem here never stops the emoji list
        if (skinsIn != null) try {
            BufferedReader sb = new BufferedReader(new InputStreamReader(skinsIn, "UTF-8"));
            try {
                String line;
                while ((line = sb.readLine()) != null) {
                    line = line.trim();
                    if (line.startsWith("#tones")) {
                        String[] t = line.substring(6).trim().split("\\|", -1);
                        if (t.length == 5) d.toneNames = t;
                        continue;
                    }
                    if (line.isEmpty() || comment(line)) continue;
                    String[] f = line.split("\\s+");
                    if (f.length != 6) continue;
                    Item it = d.byEmoji.get(f[0]);
                    if (it == null) it = d.byEmoji.get(strip(f[0]));
                    if (it == null || it.skins != null) continue;
                    String[] s = new String[5];
                    System.arraycopy(f, 1, s, 0, 5);
                    it.skins = s;
                    for (int k = 0; k < 5; k++) { d.byEmoji.put(s[k], it); d.toneOf.put(s[k], k); }
                }
            } finally { sb.close(); }
        } catch (Exception e) { }

        // the common emoji (own list, assets/emoji_common.txt)
        if (commonIn != null) try {
            BufferedReader cb = new BufferedReader(new InputStreamReader(commonIn, "UTF-8"));
            try {
                String line;
                while ((line = cb.readLine()) != null) {
                    if (line.startsWith("#")) continue;
                    for (String e : line.trim().split("\\s+")) {
                        if (e.isEmpty()) continue;
                        Item it = d.byEmoji.get(e);
                        if (it == null) it = d.byEmoji.get(strip(e));
                        if (it != null && !d.common.contains(it.emoji)) d.common.add(it.emoji);
                    }
                }
            } finally { cb.close(); }
        } catch (Exception e) { }
        return d;
    }

    // ---------------- names ----------------
    /** The item of an emoji (also of a skin tone variant), or null. */
    Item find(String emoji) {
        Item it = byEmoji.get(emoji);
        return it != null ? it : byEmoji.get(strip(emoji));
    }

    /** The spoken (English) name of an emoji; skin tone variants say their tone. */
    String nameOf(String emoji) {
        Item it = find(emoji);
        if (it == null) return emoji;
        Integer t = toneOf.get(emoji);
        if (t != null) return it.name + ": " + toneNames[t];
        return it.name;
    }

    // ---------------- recent ----------------
    static ArrayList<String> recent(Context c) {
        ArrayList<String> out = new ArrayList<>();
        String s = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("recent", "");
        if (s.isEmpty()) return out;
        for (String e : s.split("\n")) if (!e.isEmpty()) out.add(e);
        return out;
    }

    static void addRecent(Context c, String emoji) {
        ArrayList<String> r = recent(c);
        r.remove(emoji);
        r.add(0, emoji);
        while (r.size() > MAX_RECENT) r.remove(r.size() - 1);
        StringBuilder sb = new StringBuilder();
        for (String e : r) sb.append(e).append('\n');
        SharedPreferences.Editor ed = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit();
        ed.putString("recent", sb.toString());
        ed.apply();
    }

    /** What the Recent tab shows: the emoji that were used, newest first, then the common emoji that are not among them. */
    ArrayList<String> recentTab(Context c) {
        LinkedHashSet<String> out = new LinkedHashSet<>();
        for (String e : recent(c)) if (find(e) != null) out.add(e);
        for (String e : common) out.add(e);
        return new ArrayList<>(out);
    }

    // ---------------- search ----------------
    /** Lower case, no accents, no apostrophes (so "man's" and "mans" are the same word). English search only. */
    static String norm(String s) {
        if (s == null) return "";
        s = Normalizer.normalize(s.toLowerCase(Locale.ROOT), Normalizer.Form.NFD);
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (Character.getType(ch) == Character.NON_SPACING_MARK) continue;
            if (ch == '\'' || ch == '\u2019' || ch == '\u2018') continue;
            b.append(ch);
        }
        return b.toString();
    }

    static List<String> words(String normalized) {
        ArrayList<String> out = new ArrayList<>();
        StringBuilder w = new StringBuilder();
        for (int i = 0; i < normalized.length(); i++) {
            char ch = normalized.charAt(i);
            if (Character.isLetterOrDigit(ch)) w.append(ch);
            else if (w.length() > 0) { out.add(w.toString()); w.setLength(0); }
        }
        if (w.length() > 0) out.add(w.toString());
        return out;
    }

    static String strip(String e) { return e.replace("\uFE0F", "").replace("\uFE0E", ""); }

    /**
     * The emoji that match the words of the query (every word must match a word of the English name or one of the English keywords of the emoji), best first.
     * Only English is searched. A match in the name counts more than a match in a keyword, a whole word more than the start of a word; common emoji and the faces come a
     * little before the rest, and a short name before a long one, so that "smile" gives the smiling faces first.
     */
    ArrayList<Item> search(String query) {
        ArrayList<Item> out = new ArrayList<>();
        List<String> q = words(norm(query));
        if (q.isEmpty()) return out;
        String joinedQuery = norm(query).trim();
        final HashMap<Item, Integer> score = new HashMap<>();
        for (Item it : items) {
            int total = 0;
            boolean all = true;
            for (String t : q) {
                String stem = (t.length() >= 4 && (t.endsWith("e") || t.endsWith("s"))) ? t.substring(0, t.length() - 1) : null;
                int best = 0;
                for (String w : it.nameWords) {
                    int s = w.equals(t) ? 60 : w.startsWith(t) ? 55 : (stem != null && w.startsWith(stem)) ? 50
                            : (t.length() >= 2 && w.contains(t)) ? 10 : 0;
                    if (s > best) best = s;
                }
                if (best < 60) {                                          // the English keywords of the emoji count less than its name
                    for (String w : it.tagWords) {
                        int s = w.equals(t) ? 40 : w.startsWith(t) ? 25 : (stem != null && w.startsWith(stem)) ? 22
                                : (t.length() >= 2 && w.contains(t)) ? 10 : 0;
                        if (s > best) best = s;
                    }
                }
                if (best == 0) { all = false; break; }
                total += best;
            }
            if (!all) continue;
            if (it.nameJoined.startsWith(joinedQuery)) total += 10;
            int ci = common.indexOf(it.emoji);
            if (ci >= 0) total += 30 - ci * 35 / 100;                 // the more common an emoji is, the earlier it comes
            if (it.group == 0) total += 3;
            total -= 2 * it.name.split(" ").length;
            score.put(it, total);
            out.add(it);
        }
        java.util.Collections.sort(out, new java.util.Comparator<Item>() {
            @Override public int compare(Item a, Item b) {
                int d = score.get(b) - score.get(a);
                return d != 0 ? d : a.index - b.index;
            }
        });
        if (out.size() > 400) return new ArrayList<>(out.subList(0, 400));
        return out;
    }
}
