package com.wajeeh.dictate;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.Charset;
import java.security.KeyStore;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Clipboard history of the Dictate keyboard. Own code. Local only: nothing here ever leaves the phone (no server, no cloud, no network).
 *
 *  - Every item lives exactly one hour from ITS OWN copy time ({@link #LIFE_MS}). Editing an item or copying it again never moves that time.
 *  - The whole history is one file in the app's private folder, encrypted with AES-256-GCM. The key is made by the Android Keystore
 *    and never leaves it; encryption and decryption happen by themselves (no password, no extra step for the person).
 *  - Expired items are removed on every read and write, by a timer in the keyboard and by an alarm ({@link ClipExpiryReceiver}).
 *  - If the phone cannot encrypt (a broken Keystore), nothing is written to the disk: the items then stay only in memory.
 */
final class ClipStore {

    static final long LIFE_MS = 60L * 60L * 1000L;     // one hour
    static final int MAX_ITEMS = 300;
    static final int MAX_CHARS = 200000;               // a longer text is not saved (it is never cut)

    static final int ADDED = 0, DUPLICATE = 1, TOO_BIG = 2, EMPTY = 3, PAUSED = 4;

    private static final String ALIAS = "dictate_clip_history_key_v1";
    private static final String FILE = "clip_history.enc";
    private static final String PREFS = "clip_state";             // own prefs: not part of the settings backup file
    private static final Charset UTF8 = Charset.forName("UTF-8");

    static final class Item {
        final long id;
        final long copiedAt;            // never changes
        String text;
        boolean sensitive;              // shown masked until the person asks to see it

        Item(long id, long copiedAt, String text, boolean sensitive) {
            this.id = id;
            this.copiedAt = copiedAt;
            this.text = text;
            this.sensitive = sensitive;
        }

        long expiresAt() { return copiedAt + LIFE_MS; }
    }

    private static final Object LOCK = new Object();
    private static final ArrayList<Item> items = new ArrayList<>();
    private static boolean loaded = false;
    private static boolean memoryOnly = false;
    private static long lastId = 0;
    private static Runnable changeListener;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private ClipStore() { }

    /** One listener (the open clipboard panel); it is called on the main thread after every change. */
    static void setChangeListener(Runnable r) { changeListener = r; }

    private static void changed() {
        final Runnable r = changeListener;
        if (r == null) return;
        if (Looper.myLooper() == Looper.getMainLooper()) r.run();
        else MAIN.post(r);
    }

    // ================== settings ==================
    static boolean isPaused(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, 0).getBoolean("paused", false);
    }

    static void setPaused(Context c, boolean paused) {
        SharedPreferences.Editor e = c.getApplicationContext().getSharedPreferences(PREFS, 0).edit();
        e.putBoolean("paused", paused);
        e.apply();
    }

    /** True when the items are kept only in memory because the phone could not encrypt them. */
    static boolean isMemoryOnly() { synchronized (LOCK) { return memoryOnly; } }

    // ================== reading ==================
    /** The live items, newest first. Expired items are removed first. */
    static List<Item> list(Context c) {
        synchronized (LOCK) {
            ensureLoaded(c);
            if (purgeLocked(c, System.currentTimeMillis())) saveLocked(c);
            ArrayList<Item> out = new ArrayList<>(items.size());
            for (Item it : items) out.add(copyOf(it));
            Collections.sort(out, new Comparator<Item>() {
                @Override public int compare(Item a, Item b) {
                    if (a.copiedAt != b.copiedAt) return a.copiedAt < b.copiedAt ? 1 : -1;
                    return a.id < b.id ? 1 : (a.id == b.id ? 0 : -1);
                }
            });
            return out;
        }
    }

    static Item get(Context c, long id) {
        synchronized (LOCK) {
            ensureLoaded(c);
            if (purgeLocked(c, System.currentTimeMillis())) saveLocked(c);
            for (Item it : items) if (it.id == id) return copyOf(it);
            return null;
        }
    }

    /** The time when the next item ends, or 0 when there is none. */
    static long nextExpiry(Context c) {
        synchronized (LOCK) {
            ensureLoaded(c);
            long best = 0;
            for (Item it : items) if (best == 0 || it.expiresAt() < best) best = it.expiresAt();
            return best;
        }
    }

    private static Item copyOf(Item it) { return new Item(it.id, it.copiedAt, it.text, it.sensitive); }

    // ================== changing ==================
    /** Saves a new copied text. An identical text that is still in the history is not added again and keeps its time. */
    static int add(Context c, String text, boolean sensitive) {
        if (text == null || text.length() == 0) return EMPTY;
        if (text.length() > MAX_CHARS) return TOO_BIG;
        int result;
        synchronized (LOCK) {
            ensureLoaded(c);
            long now = System.currentTimeMillis();
            boolean dirty = purgeLocked(c, now);
            boolean same = false;
            for (Item it : items) {
                if (it.text.equals(text)) {
                    same = true;
                    if (sensitive && !it.sensitive) { it.sensitive = true; dirty = true; }
                    break;
                }
            }
            if (same) {
                result = DUPLICATE;
            } else {
                long id = Math.max(lastId + 1, now);
                lastId = id;
                items.add(new Item(id, now, text, sensitive));
                while (items.size() > MAX_ITEMS) {          // the oldest goes first
                    int oldest = 0;
                    for (int i = 1; i < items.size(); i++) if (items.get(i).copiedAt < items.get(oldest).copiedAt) oldest = i;
                    items.remove(oldest);
                }
                dirty = true;
                result = ADDED;
            }
            if (dirty) saveLocked(c);
        }
        if (result == ADDED) ClipExpiryReceiver.schedule(c);
        changed();
        return result;
    }

    /** Replaces the text of an item. Its id and its copy time (so its one hour) stay as they were. False: the item is gone. */
    static boolean update(Context c, long id, String newText) {
        boolean ok = false;
        synchronized (LOCK) {
            ensureLoaded(c);
            boolean dirty = purgeLocked(c, System.currentTimeMillis());
            for (Item it : items) {
                if (it.id == id) {
                    it.text = newText;
                    ok = true;
                    dirty = true;
                    break;
                }
            }
            if (dirty) saveLocked(c);
        }
        ClipExpiryReceiver.schedule(c);
        changed();
        return ok;
    }

    static void setSensitive(Context c, long id, boolean sensitive) {
        synchronized (LOCK) {
            ensureLoaded(c);
            boolean dirty = purgeLocked(c, System.currentTimeMillis());
            for (Item it : items) {
                if (it.id == id && it.sensitive != sensitive) {
                    it.sensitive = sensitive;
                    dirty = true;
                    break;
                }
            }
            if (dirty) saveLocked(c);
        }
        changed();
    }

    static void delete(Context c, long id) {
        synchronized (LOCK) {
            ensureLoaded(c);
            boolean dirty = purgeLocked(c, System.currentTimeMillis());
            for (Iterator<Item> i = items.iterator(); i.hasNext(); ) {
                if (i.next().id == id) {
                    i.remove();
                    dirty = true;
                }
            }
            if (dirty) saveLocked(c);
        }
        ClipExpiryReceiver.schedule(c);
        changed();
    }

    static int deleteMany(Context c, Set<Long> ids) {
        int n = 0;
        synchronized (LOCK) {
            ensureLoaded(c);
            boolean dirty = purgeLocked(c, System.currentTimeMillis());
            for (Iterator<Item> i = items.iterator(); i.hasNext(); ) {
                if (ids.contains(i.next().id)) {
                    i.remove();
                    n++;
                    dirty = true;
                }
            }
            if (dirty) saveLocked(c);
        }
        ClipExpiryReceiver.schedule(c);
        changed();
        return n;
    }

    static void clearAll(Context c) {
        synchronized (LOCK) {
            ensureLoaded(c);
            items.clear();
            saveLocked(c);
        }
        ClipExpiryReceiver.schedule(c);
        changed();
    }

    /** Removes every item whose hour is over. Returns how many were removed. */
    static int purgeExpired(Context c) {
        int before, after;
        synchronized (LOCK) {
            ensureLoaded(c);
            before = items.size();
            if (purgeLocked(c, System.currentTimeMillis())) saveLocked(c);
            after = items.size();
        }
        if (before != after) changed();
        return before - after;
    }

    private static boolean purgeLocked(Context c, long now) {
        boolean any = false;
        for (Iterator<Item> i = items.iterator(); i.hasNext(); ) {
            if (i.next().expiresAt() <= now) {
                i.remove();
                any = true;
            }
        }
        return any;
    }

    // ================== disk (encrypted) ==================
    private static File file(Context c) { return new File(c.getApplicationContext().getFilesDir(), FILE); }

    private static void ensureLoaded(Context c) {
        if (loaded) return;
        loaded = true;
        items.clear();
        File f = file(c);
        if (!f.isFile()) return;
        try {
            byte[] all = readAll(f);
            String json = new String(decrypt(all), UTF8);
            JSONObject o = new JSONObject(json);
            lastId = o.optLong("seq", 0);
            JSONArray a = o.optJSONArray("items");
            if (a != null) {
                for (int i = 0; i < a.length(); i++) {
                    JSONObject j = a.getJSONObject(i);
                    String t = j.optString("t", "");
                    if (t.length() == 0) continue;
                    long id = j.optLong("i", 0);
                    items.add(new Item(id, j.optLong("c", 0), t, j.optInt("s", 0) == 1));
                    if (id > lastId) lastId = id;
                }
            }
        } catch (Throwable t) {
            // unreadable (the key is gone, the file is damaged): the history was only for one hour, so it is dropped
            items.clear();
            try { f.delete(); } catch (Throwable ignored) { }
        }
    }

    private static void saveLocked(Context c) {
        try {
            File f = file(c);
            if (items.isEmpty()) {
                if (f.exists()) f.delete();
                memoryOnly = false;
                return;
            }
            JSONArray a = new JSONArray();
            for (Item it : items) {
                JSONObject j = new JSONObject();
                j.put("i", it.id);
                j.put("c", it.copiedAt);
                j.put("t", it.text);
                j.put("s", it.sensitive ? 1 : 0);
                a.put(j);
            }
            JSONObject o = new JSONObject();
            o.put("v", 1);
            o.put("seq", lastId);
            o.put("items", a);
            byte[] enc = encrypt(o.toString().getBytes(UTF8));
            File tmp = new File(f.getParentFile(), FILE + ".tmp");
            FileOutputStream out = new FileOutputStream(tmp);
            try {
                out.write(enc);
                out.flush();
            } finally {
                out.close();
            }
            if (!tmp.renameTo(f)) {
                f.delete();
                if (!tmp.renameTo(f)) throw new java.io.IOException("rename failed");
            }
            memoryOnly = false;
        } catch (Throwable t) {
            // no encryption possible: nothing is written in the clear. The items stay in memory only.
            memoryOnly = true;
            try { File f = file(c); if (f.exists()) f.delete(); } catch (Throwable ignored) { }
        }
    }

    private static byte[] readAll(File f) throws java.io.IOException {
        FileInputStream in = new FileInputStream(f);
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

    // ================== encryption: AES-256-GCM, key in the Android Keystore ==================
    private static SecretKey key() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        java.security.Key k = ks.getKey(ALIAS, null);
        if (k instanceof SecretKey) return (SecretKey) k;
        KeyGenerator g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        g.init(new KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build());
        return g.generateKey();
    }

    /** File layout: [1 byte version][12 bytes IV][cipher text + tag]. */
    private static byte[] encrypt(byte[] plain) throws Exception {
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, key());
        byte[] iv = c.getIV();
        byte[] ct = c.doFinal(plain);
        byte[] out = new byte[1 + iv.length + ct.length];
        out[0] = (byte) iv.length;
        System.arraycopy(iv, 0, out, 1, iv.length);
        System.arraycopy(ct, 0, out, 1 + iv.length, ct.length);
        return out;
    }

    private static byte[] decrypt(byte[] all) throws Exception {
        int ivLen = all[0] & 0xFF;
        if (ivLen < 8 || ivLen > 32 || all.length < 1 + ivLen + 16) throw new java.io.IOException("bad file");
        byte[] iv = new byte[ivLen];
        System.arraycopy(all, 1, iv, 0, ivLen);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, iv));
        return c.doFinal(all, 1 + ivLen, all.length - 1 - ivLen);
    }

    // ================== what counts as sensitive ==================
    /**
     * Shown masked (the text itself is saved and works as always): a copy that the source app marked sensitive (Android 13+), a one time
     * code (4 to 8 digits), or a password-like word (one word, 8 to 64 characters, at least three kinds of characters).
     * The person can also mark or unmark any item by hand.
     */
    static boolean looksSensitive(String t) {
        if (t == null) return false;
        String s = t.trim();
        int n = s.length();
        if (n >= 4 && n <= 8) {
            boolean digits = true;
            for (int i = 0; i < n; i++) if (!Character.isDigit(s.charAt(i))) { digits = false; break; }
            if (digits) return true;
        }
        if (n < 8 || n > 64) return false;
        boolean lower = false, upper = false, digit = false, symbol = false;
        for (int i = 0; i < n; i++) {
            char ch = s.charAt(i);
            if (Character.isWhitespace(ch)) return false;
            if (Character.isLowerCase(ch)) lower = true;
            else if (Character.isUpperCase(ch)) upper = true;
            else if (Character.isDigit(ch)) digit = true;
            else symbol = true;
        }
        String low = s.toLowerCase();
        if (low.startsWith("http://") || low.startsWith("https://") || low.startsWith("www.")) return false;
        int kinds = (lower ? 1 : 0) + (upper ? 1 : 0) + (digit ? 1 : 0) + (symbol ? 1 : 0);
        return kinds >= 3;
    }
}
