package com.wajeeh.dictate;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Favorites of the Clipboard panel. Own code. Local only: nothing leaves the phone.
 *
 * Everything is kept in ONE plain TXT file in the app's own private folder (Context.getFilesDir()/favorites.txt): no outside folder, no
 * other app, no permission. Nothing is ever deleted unless the person deletes it (no timer, no expiry). The file is read once and kept in
 * memory; every change (add, edit, delete) writes the whole file again at once, through a temporary file that is then renamed, so a
 * power cut can not leave half a file.
 *
 * File format (UTF-8, one line per favorite, a line that starts with # is a comment):
 *     id TAB savedAtMillis TAB sensitive(0 or 1) TAB text
 * In the text a backslash is written \\ , a line break \n , a carriage return \r and a tab \t, so a favorite of many lines is still ONE line
 * of the file and is read back exactly as it was saved. A line that cannot be read is skipped; the other lines are kept.
 * The file is not encrypted: it is a text file, as asked.
 */
final class FavStore {

    static final int MAX_ITEMS = 2000;
    static final int MAX_CHARS = 200000;

    static final int ADDED = 0, DUPLICATE = 1, TOO_BIG = 2, EMPTY = 3, FULL = 4, FAILED = 5;

    private static final String FILE = "favorites.txt";
    private static final String HEADER = "# Dictate Voice Typing favorites. One favorite per line: id, saved time, sensitive, text. Do not edit while the keyboard is open.";
    private static final Charset UTF8 = Charset.forName("UTF-8");

    static final class Fav {
        final long id;
        final long savedAt;
        String text;
        boolean sensitive;

        Fav(long id, long savedAt, String text, boolean sensitive) {
            this.id = id;
            this.savedAt = savedAt;
            this.text = text;
            this.sensitive = sensitive;
        }
    }

    private static final Object LOCK = new Object();
    private static final ArrayList<Fav> items = new ArrayList<>();
    private static boolean loaded = false;
    private static long lastId = 0;
    private static String query = "";
    private static Runnable changeListener;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private FavStore() { }

    static void setChangeListener(Runnable r) { changeListener = r; }

    private static void changed() {
        final Runnable r = changeListener;
        if (r == null) return;
        if (Looper.myLooper() == Looper.getMainLooper()) r.run();
        else MAIN.post(r);
    }

    /** The file of the favorites (inside the private folder of the app). */
    static File file(Context c) { return new File(c.getApplicationContext().getFilesDir(), FILE); }

    // ================== the search words ==================
    static String getQuery() { synchronized (LOCK) { return query; } }

    static void setQuery(String q) {
        synchronized (LOCK) { query = q == null ? "" : q.trim(); }
        changed();
    }

    // ================== reading ==================
    /** Every favorite, newest first. */
    static List<Fav> list(Context c) { return search(c, ""); }

    /** The favorites that contain every word of the search words (capital letters do not matter), newest first. */
    static List<Fav> search(Context c, String q) {
        synchronized (LOCK) {
            ensureLoaded(c);
            String[] words = q == null ? new String[0] : q.trim().toLowerCase(Locale.ROOT).split("\\s+");
            ArrayList<Fav> out = new ArrayList<>();
            for (int i = items.size() - 1; i >= 0; i--) {          // the list is kept oldest first: walk it backwards
                Fav f = items.get(i);
                if (matches(f.text, words)) out.add(copyOf(f));
            }
            return out;
        }
    }

    private static boolean matches(String text, String[] words) {
        String low = null;
        for (String w : words) {
            if (w.isEmpty()) continue;
            if (low == null) low = text.toLowerCase(Locale.ROOT);
            if (!low.contains(w)) return false;
        }
        return true;
    }

    static Fav get(Context c, long id) {
        synchronized (LOCK) {
            ensureLoaded(c);
            for (Fav f : items) if (f.id == id) return copyOf(f);
            return null;
        }
    }

    static int count(Context c) {
        synchronized (LOCK) {
            ensureLoaded(c);
            return items.size();
        }
    }

    /** True when this exact text is already a favorite. */
    static boolean contains(Context c, String text) {
        synchronized (LOCK) {
            ensureLoaded(c);
            for (Fav f : items) if (f.text.equals(text)) return true;
            return false;
        }
    }

    private static Fav copyOf(Fav f) { return new Fav(f.id, f.savedAt, f.text, f.sensitive); }

    // ================== changing ==================
    /** Adds a text. The same text twice is not added again. Returns ADDED, DUPLICATE, TOO_BIG, EMPTY, FULL or FAILED. */
    static int add(Context c, String text, boolean sensitive) {
        if (text == null || text.length() == 0) return EMPTY;
        if (text.length() > MAX_CHARS) return TOO_BIG;
        int result;
        synchronized (LOCK) {
            ensureLoaded(c);
            for (Fav f : items) if (f.text.equals(text)) return DUPLICATE;
            if (items.size() >= MAX_ITEMS) return FULL;
            long now = System.currentTimeMillis();
            long id = Math.max(now, lastId + 1);
            lastId = id;
            items.add(new Fav(id, now, text, sensitive));
            if (saveLocked(c)) {
                result = ADDED;
            } else {
                readLocked(c);                       // the file could not be written: the list goes back to what the file holds
                result = FAILED;
            }
        }
        changed();
        return result;
    }

    /** Changes the text of one favorite and writes the file. False when the favorite is not there or the file could not be written. */
    static boolean update(Context c, long id, String newText) {
        if (newText == null || newText.length() == 0 || newText.length() > MAX_CHARS) return false;
        boolean ok = false;
        synchronized (LOCK) {
            ensureLoaded(c);
            for (Fav f : items) {
                if (f.id == id) {
                    f.text = newText;
                    ok = true;
                    break;
                }
            }
            if (ok && !saveLocked(c)) {
                readLocked(c);
                ok = false;
            }
        }
        changed();
        return ok;
    }

    static void setSensitive(Context c, long id, boolean sensitive) {
        synchronized (LOCK) {
            ensureLoaded(c);
            for (Fav f : items) {
                if (f.id == id) {
                    f.sensitive = sensitive;
                    break;
                }
            }
            if (!saveLocked(c)) readLocked(c);
        }
        changed();
    }

    /** Deletes one favorite (only when the person asked for it). */
    static boolean delete(Context c, long id) {
        boolean ok = false;
        synchronized (LOCK) {
            ensureLoaded(c);
            for (int i = 0; i < items.size(); i++) {
                if (items.get(i).id == id) {
                    items.remove(i);
                    ok = true;
                    break;
                }
            }
            if (ok && !saveLocked(c)) {
                readLocked(c);
                ok = false;
            }
        }
        changed();
        return ok;
    }

    // ================== the file ==================
    private static void ensureLoaded(Context c) {
        if (!loaded) readLocked(c);
    }

    /** Reads the file again into memory (the caller holds LOCK). A missing file is an empty list. */
    private static void readLocked(Context c) {
        items.clear();
        loaded = true;
        File f = file(c);
        File tmp = new File(f.getPath() + ".tmp");
        if (!f.exists() && tmp.exists()) f = tmp;       // a write that was cut after the temporary file was complete
        if (!f.exists()) return;
        String all;
        try {
            all = new String(readAll(f), UTF8);
        } catch (Exception e) {
            return;
        }
        long maxId = lastId;
        for (String line : all.split("\n", -1)) {
            if (line.endsWith("\r")) line = line.substring(0, line.length() - 1);
            if (line.isEmpty() || line.charAt(0) == '#') continue;
            String[] p = line.split("\t", 4);
            if (p.length < 4) continue;
            try {
                long id = Long.parseLong(p[0].trim());
                long at = Long.parseLong(p[1].trim());
                boolean sens = p[2].trim().equals("1");
                String text = unescape(p[3]);
                if (text.isEmpty()) continue;
                items.add(new Fav(id, at, text, sens));
                if (id > maxId) maxId = id;
            } catch (Exception bad) {
                // this line is skipped, the others stay
            }
        }
        lastId = maxId;
    }

    /** Writes the whole file (the caller holds LOCK): temporary file first, then it replaces the real file. */
    private static boolean saveLocked(Context c) {
        File f = file(c);
        File tmp = new File(f.getPath() + ".tmp");
        try {
            StringBuilder sb = new StringBuilder();
            sb.append(HEADER).append('\n');
            for (Fav it : items) {
                sb.append(it.id).append('\t').append(it.savedAt).append('\t').append(it.sensitive ? '1' : '0').append('\t')
                        .append(escape(it.text)).append('\n');
            }
            FileOutputStream out = new FileOutputStream(tmp);
            try {
                out.write(sb.toString().getBytes(UTF8));
                out.flush();
                try { out.getFD().sync(); } catch (Exception e) { }
            } finally {
                out.close();
            }
            if (!tmp.renameTo(f)) {
                if (f.exists() && !f.delete()) return false;
                if (!tmp.renameTo(f)) return false;
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private static byte[] readAll(File f) throws Exception {
        InputStream in = new FileInputStream(f);
        try {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            return bo.toByteArray();
        } finally {
            in.close();
        }
    }

    static String escape(String s) {
        StringBuilder sb = new StringBuilder(s.length() + 8);
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            switch (ch) {
                case '\\': sb.append("\\\\"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                default: sb.append(ch);
            }
        }
        return sb.toString();
    }

    static String unescape(String s) {
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '\\' && i + 1 < s.length()) {
                char n = s.charAt(++i);
                switch (n) {
                    case 'n': sb.append('\n'); break;
                    case 'r': sb.append('\r'); break;
                    case 't': sb.append('\t'); break;
                    case '\\': sb.append('\\'); break;
                    default: sb.append(n);
                }
            } else {
                sb.append(ch);
            }
        }
        return sb.toString();
    }
}
