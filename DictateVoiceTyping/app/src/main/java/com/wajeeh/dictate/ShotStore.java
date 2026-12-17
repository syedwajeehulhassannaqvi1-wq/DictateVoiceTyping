package com.wajeeh.dictate;

import android.content.ContentResolver;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Size;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Recent screenshots of the Dictate keyboard. Own code, official Android APIs only (MediaStore, ContentResolver, the system photo picker).
 *
 *  - The list: the screenshots that appeared in the last hour (MediaStore, the person's own permission to read pictures), plus the pictures
 *    the person picked by hand with the system photo picker. No screen recording, no background watching, nothing is sent anywhere.
 *  - Nothing is copied until a picture is SENT: then one temporary copy goes to the app's private cache (cache/shots) and is handed to the
 *    chat through ShotProvider. The expiry time is part of the file name, so every copy is deleted when its hour is over, by the alarm
 *    (ClipExpiryReceiver), by the keyboard, and on every read of the list.
 *  - The original screenshot in the Gallery is never touched or deleted. Only the temporary copies of this app are.
 */
final class ShotStore {

    static final long LIFE_MS = 60L * 60L * 1000L;     // one hour
    private static final int MAX_LIST = 60;
    private static final Pattern NAME = Pattern.compile("^(shot|pick)_([A-Za-z0-9]+)_(\\d{10,15})\\.(png|jpg|webp|gif)$");

    /** Two helper threads: thumbnails and copies never run on the keyboard's main thread. */
    static final ExecutorService IO = Executors.newFixedThreadPool(2);

    static final class Entry {
        final String key;           // unique: "m<id>" (MediaStore) or "p<file name>" (picked, already in the cache)
        final Uri src;              // MediaStore picture, or null
        final File cached;          // a picked picture that is already a temporary copy, or null
        final long addedAt;         // when the screenshot appeared / when the picture was picked
        final String mime;

        Entry(String key, Uri src, File cached, long addedAt, String mime) {
            this.key = key;
            this.src = src;
            this.cached = cached;
            this.addedAt = addedAt;
            this.mime = mime == null ? "image/png" : mime;
        }

        long expiresAt() { return addedAt + LIFE_MS; }
    }

    private ShotStore() { }

    static File dir(Context c) {
        File d = new File(c.getApplicationContext().getCacheDir(), "shots");
        if (!d.exists()) d.mkdirs();
        return d;
    }

    // ================== permission ==================
    /** True when the app may read the pictures list (the person allowed it, or the phone already gives this app all files access). */
    static boolean hasAccess(Context c) {
        int sdk = Build.VERSION.SDK_INT;
        if (sdk >= 30) {
            try { if (Environment.isExternalStorageManager()) return true; } catch (Throwable t) { }
        }
        String perm = sdk >= 33 ? "android.permission.READ_MEDIA_IMAGES" : "android.permission.READ_EXTERNAL_STORAGE";
        return c.checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED;
    }

    // ================== the list ==================
    /** Newest first. Pictures older than one hour are not in it. */
    static List<Entry> recent(Context c) {
        purgeExpired(c);
        long now = System.currentTimeMillis();
        ArrayList<Entry> out = new ArrayList<>();

        // pictures picked by hand (their temporary copies)
        File[] files = dir(c).listFiles();
        if (files != null) {
            for (File f : files) {
                Matcher m = NAME.matcher(f.getName());
                if (!m.matches() || !"pick".equals(m.group(1))) continue;
                long exp = Long.parseLong(m.group(3));
                if (exp <= now) continue;
                out.add(new Entry("p" + f.getName(), null, f, exp - LIFE_MS, mimeOf(m.group(4))));
            }
        }

        // screenshots of the last hour
        if (hasAccess(c)) {
            Cursor cur = null;
            try {
                long nowSec = now / 1000;
                String col = "LOWER(" + MediaStore.MediaColumns.DATA + ")";
                String sel = MediaStore.MediaColumns.DATE_ADDED + ">=? AND (" + col + " LIKE ? OR " + col + " LIKE ? OR "
                        + col + " LIKE ? OR " + col + " LIKE ?)";
                String[] args = {String.valueOf(nowSec - LIFE_MS / 1000), "%screenshot%", "%screen_shot%", "%screencap%", "%screen shot%"};
                cur = c.getContentResolver().query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                        new String[]{MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DATE_ADDED, MediaStore.MediaColumns.MIME_TYPE},
                        sel, args, MediaStore.MediaColumns.DATE_ADDED + " DESC");
                if (cur != null) {
                    while (cur.moveToNext() && out.size() < MAX_LIST) {
                        long id = cur.getLong(0);
                        long added = cur.getLong(1) * 1000L;
                        String mime = cur.getString(2);
                        if (added + LIFE_MS <= now) continue;
                        if (mime != null && !mime.startsWith("image/")) continue;
                        Uri u = Uri.withAppendedPath(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, String.valueOf(id));
                        out.add(new Entry("m" + id, u, null, added, mime));
                    }
                }
            } catch (Throwable t) {
                // no access after all, or the list could not be read: only the picked pictures are shown
            } finally {
                try { if (cur != null) cur.close(); } catch (Throwable ignored) { }
            }
        }
        Collections.sort(out, new Comparator<Entry>() {
            @Override public int compare(Entry a, Entry b) {
                return a.addedAt < b.addedAt ? 1 : (a.addedAt == b.addedAt ? 0 : -1);
            }
        });
        return out;
    }

    // ================== temporary copies ==================
    /** The temporary copy of a picture, made now if it is not there yet. Null when it could not be made. Call off the main thread. */
    static File stage(Context c, Entry e) {
        try {
            if (e.cached != null) return e.cached.isFile() && e.expiresAt() > System.currentTimeMillis() ? e.cached : null;
            if (e.expiresAt() <= System.currentTimeMillis()) return null;
            String ext = extOf(e.mime);
            String id = e.key.substring(1);
            File out = new File(dir(c), "shot_" + id + "_" + e.expiresAt() + "." + ext);
            if (out.isFile() && out.length() > 0) return out;
            copy(c, e.src, out);
            ClipExpiryReceiver.schedule(c);
            return out;
        } catch (Throwable t) {
            return null;
        }
    }

    /** Copies a picture that the person picked with the photo picker into the cache. Call off the main thread. */
    static File addPicked(Context c, Uri uri) {
        try {
            String mime = c.getContentResolver().getType(uri);
            if (mime != null && !mime.startsWith("image/")) return null;
            String ext = extOf(mime);
            long exp = System.currentTimeMillis() + LIFE_MS;
            String rnd = Long.toString(Math.abs(new java.security.SecureRandom().nextLong()), 36);
            File out = new File(dir(c), "pick_" + rnd + "_" + exp + "." + ext);
            copy(c, uri, out);
            ClipExpiryReceiver.schedule(c);
            return out;
        } catch (Throwable t) {
            return null;
        }
    }

    private static void copy(Context c, Uri from, File to) throws Exception {
        File tmp = new File(to.getParentFile(), to.getName() + ".tmp");
        InputStream in = c.getContentResolver().openInputStream(from);
        if (in == null) throw new java.io.IOException("cannot open");
        try {
            FileOutputStream out = new FileOutputStream(tmp);
            try {
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                out.flush();
            } finally {
                out.close();
            }
        } finally {
            in.close();
        }
        if (!tmp.renameTo(to)) {
            to.delete();
            if (!tmp.renameTo(to)) throw new java.io.IOException("rename failed");
        }
    }

    /** Deletes every temporary picture file whose hour is over (and any file that is not one of ours). */
    static int purgeExpired(Context c) {
        int n = 0;
        try {
            long now = System.currentTimeMillis();
            File[] files = dir(c).listFiles();
            if (files == null) return 0;
            for (File f : files) {
                Matcher m = NAME.matcher(f.getName());
                boolean keep = m.matches() && Long.parseLong(m.group(3)) > now;
                if (!keep && f.delete()) n++;
            }
        } catch (Throwable t) { }
        return n;
    }

    /** The time when the next temporary file ends, or 0 when there is none. */
    static long nextCacheExpiry(Context c) {
        long best = 0;
        try {
            File[] files = dir(c).listFiles();
            if (files == null) return 0;
            for (File f : files) {
                Matcher m = NAME.matcher(f.getName());
                if (!m.matches()) continue;
                long exp = Long.parseLong(m.group(3));
                if (best == 0 || exp < best) best = exp;
            }
        } catch (Throwable t) { }
        return best;
    }

    /** The expiry time written in the name of a temporary file, or 0 when the name is not one of ours. */
    static long expiryOfName(String name) {
        if (name == null) return 0;
        Matcher m = NAME.matcher(name);
        return m.matches() ? Long.parseLong(m.group(3)) : 0;
    }

    static boolean validName(String name) { return name != null && NAME.matcher(name).matches(); }

    static String mimeOfName(String name) {
        Matcher m = NAME.matcher(name == null ? "" : name);
        return m.matches() ? mimeOf(m.group(4)) : "application/octet-stream";
    }

    private static String extOf(String mime) {
        if (mime == null) return "png";
        if (mime.equals("image/jpeg") || mime.equals("image/jpg")) return "jpg";
        if (mime.equals("image/webp")) return "webp";
        if (mime.equals("image/gif")) return "gif";
        return "png";
    }

    private static String mimeOf(String ext) {
        if ("jpg".equals(ext)) return "image/jpeg";
        if ("webp".equals(ext)) return "image/webp";
        if ("gif".equals(ext)) return "image/gif";
        return "image/png";
    }

    // ================== thumbnails (small, in memory only) ==================
    static Bitmap thumb(Context c, Entry e, int px) {
        try {
            if (e.src == null) return sampleFile(e.cached, px);
            if (Build.VERSION.SDK_INT >= 29) {
                try { return c.getContentResolver().loadThumbnail(e.src, new Size(px, px), null); } catch (Throwable t) { }
            }
            return sampleUri(c.getContentResolver(), e.src, px);
        } catch (Throwable t) {
            return null;
        }
    }

    private static int sampleSize(int w, int h, int px) {
        int s = 1;
        while (w / (s * 2) >= px && h / (s * 2) >= px) s *= 2;
        return s;
    }

    private static Bitmap sampleFile(File f, int px) {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getAbsolutePath(), o);
        o.inSampleSize = sampleSize(o.outWidth, o.outHeight, px);
        o.inJustDecodeBounds = false;
        return BitmapFactory.decodeFile(f.getAbsolutePath(), o);
    }

    private static Bitmap sampleUri(ContentResolver cr, Uri u, int px) throws Exception {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        InputStream in = cr.openInputStream(u);
        if (in == null) return null;
        try { BitmapFactory.decodeStream(in, null, o); } finally { in.close(); }
        o.inSampleSize = sampleSize(o.outWidth, o.outHeight, px);
        o.inJustDecodeBounds = false;
        in = cr.openInputStream(u);
        if (in == null) return null;
        try { return BitmapFactory.decodeStream(in, null, o); } finally { in.close(); }
    }
}
