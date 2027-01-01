package com.wajeeh.dictate;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * The sticker list of the sticker panel. Own code, own artwork (nothing of another keyboard, app or sticker pack is used).
 *
 * The list, the categories, the English names and the English search words are in ONE own TXT file of the app,
 * assets/sticker_data.txt. The pictures are assets/stickers/&lt;id&gt;.png (drawn by tools/build_stickers.py). Nothing here needs the
 * internet: the list, the pictures, the names and the search are all inside the APK.
 *
 * Line format of the TXT file:   id | Name | search words | fallback emoji | popular (1 or 0)
 * A line "## Category" starts a category (a tab of the panel). A line that starts with "# " is a comment. English only.
 */
final class StickerData {

    static final String RECENT_NAME = "Recent";
    private static final String PREFS = "sticker_panel";
    private static final int MAX_RECENT = 40;
    private static final int MAX_RESULTS = 80;

    /** One sticker. */
    static final class Item {
        final String id;
        final String name;
        final int category;
        final String emoji;
        final boolean popular;
        String[] nameWords = new String[0];
        String[] tagWords = new String[0];
        String nameJoined = "";
        int index;
        Item(String id, String name, int category, String emoji, boolean popular) {
            this.id = id; this.name = name; this.category = category; this.emoji = emoji; this.popular = popular;
        }
    }

    private static volatile StickerData inst;
    private static boolean loading;
    private static final ArrayList<Runnable> waiters = new ArrayList<>();
    private static Handler mainHandler;
    private static Handler main() {
        if (mainHandler == null) mainHandler = new Handler(Looper.getMainLooper());
        return mainHandler;
    }

    final ArrayList<String> categories = new ArrayList<>();
    final ArrayList<Item> items = new ArrayList<>();
    final ArrayList<ArrayList<Item>> byCategory = new ArrayList<>();
    private final HashMap<String, Item> byId = new HashMap<>();

    static StickerData get() { return inst; }

    /** Runs r on the main thread when the list is ready (at once if it is). The file is read once, in the background. */
    static void whenReady(final Context c, final Runnable r) {
        final Context app = c.getApplicationContext();
        synchronized (StickerData.class) {
            if (inst != null) { main().post(r); return; }
            waiters.add(r);
            if (loading) return;
            loading = true;
        }
        new Thread(new Runnable() {
            @Override public void run() {
                StickerData d = null;
                try { d = parse(app.getAssets().open("sticker_data.txt")); } catch (Throwable t) { d = null; }
                final StickerData done = d;
                final ArrayList<Runnable> w;
                synchronized (StickerData.class) {
                    if (done != null) inst = done;
                    loading = false;
                    w = new ArrayList<>(waiters);
                    waiters.clear();
                }
                for (final Runnable x : w) main().post(x);
            }
        }, "sticker-load").start();
    }

    static StickerData parse(InputStream in) throws Exception {
        StickerData d = new StickerData();
        int cat = -1;
        BufferedReader br = new BufferedReader(new InputStreamReader(in, "UTF-8"));
        try {
            String line;
            while ((line = br.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty()) continue;
                if (line.startsWith("## ")) {
                    d.categories.add(line.substring(3).trim());
                    d.byCategory.add(new ArrayList<Item>());
                    cat = d.categories.size() - 1;
                    continue;
                }
                if (line.startsWith("#")) continue;
                if (cat < 0) continue;
                String[] f = line.split("\\|");
                if (f.length < 2) continue;
                String id = f[0].trim();
                String name = f[1].trim();
                String words = f.length > 2 ? f[2].trim() : "";
                String emoji = f.length > 3 ? f[3].trim() : "";
                boolean pop = f.length > 4 && f[4].trim().equals("1");
                if (id.isEmpty() || name.isEmpty() || d.byId.containsKey(id)) continue;
                Item it = new Item(id, name, cat, emoji, pop);
                it.index = d.items.size();
                it.nameJoined = EmojiData.norm(name);
                it.nameWords = EmojiData.words(it.nameJoined).toArray(new String[0]);
                LinkedHashSet<String> tw = new LinkedHashSet<>();
                for (String w : EmojiData.words(EmojiData.norm(words))) tw.add(w);
                it.tagWords = tw.toArray(new String[0]);
                d.items.add(it);
                d.byCategory.get(cat).add(it);
                d.byId.put(id, it);
            }
        } finally { br.close(); }
        if (d.items.isEmpty()) throw new Exception("no stickers");
        return d;
    }

    Item find(String id) { return byId.get(id); }

    // ---------------- recent ----------------
    static ArrayList<String> recentIds(Context c) {
        ArrayList<String> out = new ArrayList<>();
        String s = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("recent", "");
        if (s.isEmpty()) return out;
        for (String e : s.split("\n")) if (!e.isEmpty()) out.add(e);
        return out;
    }

    static void addRecent(Context c, String id) {
        ArrayList<String> r = recentIds(c);
        r.remove(id);
        r.add(0, id);
        while (r.size() > MAX_RECENT) r.remove(r.size() - 1);
        StringBuilder sb = new StringBuilder();
        for (String e : r) sb.append(e).append('\n');
        SharedPreferences.Editor ed = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit();
        ed.putString("recent", sb.toString());
        ed.apply();
    }

    /** The Recent tab: the stickers that were used (newest first), then the popular ones, so it is full from the first start. */
    ArrayList<Item> recentTab(Context c) {
        LinkedHashSet<Item> out = new LinkedHashSet<>();
        for (String id : recentIds(c)) {
            Item it = byId.get(id);
            if (it != null) out.add(it);
        }
        for (Item it : items) if (it.popular) out.add(it);
        return new ArrayList<>(out);
    }

    // ---------------- search (English only) ----------------
    ArrayList<Item> search(String query) {
        ArrayList<Item> out = new ArrayList<>();
        List<String> q = EmojiData.words(EmojiData.norm(query));
        if (q.isEmpty()) return out;
        String joinedQuery = EmojiData.norm(query).trim();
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
                if (best < 60) {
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
            if (it.popular) total += 5;
            score.put(it, total);
            out.add(it);
        }
        Collections.sort(out, new Comparator<Item>() {
            @Override public int compare(Item a, Item b) {
                int d = score.get(b) - score.get(a);
                return d != 0 ? d : a.index - b.index;
            }
        });
        if (out.size() > MAX_RESULTS) return new ArrayList<>(out.subList(0, MAX_RESULTS));
        return out;
    }

    // ---------------- pictures ----------------
    private static final LruCache<String, Bitmap> cache = new LruCache<String, Bitmap>(8 * 1024 * 1024) {
        @Override protected int sizeOf(String key, Bitmap b) { return b.getByteCount(); }
    };

    /** A small picture of a sticker for the panel (decoded from the APK, kept in a small memory cache). */
    static Bitmap thumb(Context c, String id) {
        Bitmap b = cache.get(id);
        if (b != null) return b;
        InputStream in = null;
        try {
            in = c.getAssets().open("stickers/" + id + ".png");
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inSampleSize = 2;
            b = BitmapFactory.decodeStream(in, null, o);
            if (b != null) cache.put(id, b);
        } catch (Throwable t) {
            b = null;
        } finally {
            try { if (in != null) in.close(); } catch (Exception e) { }
        }
        return b;
    }

    /** Copies the full picture of a sticker to the private cache folder (where StickerProvider serves it from). Null if it fails. */
    static File export(Context c, String id) {
        if (id == null || !id.matches("[a-z0-9_]+")) return null;
        File dir = new File(c.getCacheDir(), "stickers");
        if (!dir.exists() && !dir.mkdirs()) return null;
        File f = new File(dir, id + ".png");
        if (f.exists() && f.length() > 0) return f;
        InputStream in = null;
        OutputStream out = null;
        try {
            in = c.getAssets().open("stickers/" + id + ".png");
            File tmp = new File(dir, id + ".tmp");
            out = new FileOutputStream(tmp);
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            out.close();
            out = null;
            if (!tmp.renameTo(f)) return null;
            return f;
        } catch (Throwable t) {
            return null;
        } finally {
            try { if (in != null) in.close(); } catch (Exception e) { }
            try { if (out != null) out.close(); } catch (Exception e) { }
        }
    }
}
