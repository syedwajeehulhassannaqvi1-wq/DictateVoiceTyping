package com.wajeeh.dictate;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;

/**
 * A backup of all the settings and API keys in one file inside the dictionary folder
 * (Documents/Dictate Voice Typing), which stays on the phone when the app is removed.
 * A new install restores it by itself.
 */
final class Backup {

    static final String FILE = "DictateVoiceTyping_settings_backup.json";

    private Backup() { }

    static File file(Context c) {
        return new File(Dict.dir(c), FILE);
    }

    static boolean exists(Context c) {
        try { return file(c).isFile(); } catch (Exception e) { return false; }
    }

    private static boolean skip(String k) {
        return k.startsWith("gstat_") || k.equals("or_audio_cache") || k.equals("or_audio_cache_time")
                || k.equals("settings_saved") || k.startsWith("backup_");     // the folder choice belongs to this phone
    }

    /** Writes the backup. Returns the file. */
    static File save(Context c) throws Exception {
        File f = file(c);
        String text = json(c);
        write(f, text);
        // a folder that already held a backup is not overwritten until the person restores or presses Save
        if (tree(c) != null && !Cfg.p(c).getBoolean("backup_hold", false)) writeTree(c, text);
        return f;
    }

    static android.net.Uri tree(Context c) {
        String s = Cfg.p(c).getString("backup_tree", "");
        return s.isEmpty() ? null : android.net.Uri.parse(s);
    }

    /** Remembers the chosen folder. true: it already holds a backup, which is kept for restoring. */
    static boolean setTree(Context c, android.net.Uri t) throws Exception {
        c.getContentResolver().takePersistableUriPermission(t, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                | android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        boolean has = find(c, t, FILE) != null;
        Cfg.p(c).edit().putString("backup_tree", t.toString()).putBoolean("backup_hold", has).commit();
        return has;
    }

    static void release(Context c) { Cfg.p(c).edit().putBoolean("backup_hold", false).commit(); }

    static String where(Context c) {
        android.net.Uri t = tree(c);
        if (t == null) return file(c).getParent();
        return android.provider.DocumentsContract.getTreeDocumentId(t).replace("primary:", "Phone storage/");
    }

    private static android.net.Uri find(Context c, android.net.Uri t, String name) throws Exception {
        android.net.Uri kids = android.provider.DocumentsContract.buildChildDocumentsUriUsingTree(t,
                android.provider.DocumentsContract.getTreeDocumentId(t));
        android.database.Cursor q = c.getContentResolver().query(kids, new String[]{
                android.provider.DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME}, null, null, null);
        if (q == null) throw new Exception("the backup folder cannot be opened, choose it again");
        try {
            while (q.moveToNext()) {
                if (name.equals(q.getString(1))) return android.provider.DocumentsContract.buildDocumentUriUsingTree(t, q.getString(0));
            }
        } finally {
            q.close();
        }
        return null;
    }

    private static android.net.Uri create(Context c, android.net.Uri t, String name, String text) throws Exception {
        android.net.Uri folder = android.provider.DocumentsContract.buildDocumentUriUsingTree(t,
                android.provider.DocumentsContract.getTreeDocumentId(t));
        android.net.Uri doc = android.provider.DocumentsContract.createDocument(c.getContentResolver(), folder, "application/json", name);
        if (doc == null) throw new Exception("could not write in the backup folder");
        java.io.OutputStream os = c.getContentResolver().openOutputStream(doc, "wt");
        try { os.write(text.getBytes("UTF-8")); } finally { os.close(); }
        return doc;
    }

    /** The new file is written first, then the old one is removed and the new one takes its name. */
    private static void writeTree(Context c, String text) throws Exception {
        android.net.Uri t = tree(c);
        String tmp = "DictateVoiceTyping_new_backup.json";
        android.net.Uri left = find(c, t, tmp);
        if (left != null) android.provider.DocumentsContract.deleteDocument(c.getContentResolver(), left);
        android.net.Uri fresh = create(c, t, tmp, text);
        android.net.Uri old = find(c, t, FILE);
        if (old != null) android.provider.DocumentsContract.deleteDocument(c.getContentResolver(), old);
        try { android.provider.DocumentsContract.renameDocument(c.getContentResolver(), fresh, FILE); }
        catch (Exception e) { }
        if (find(c, t, FILE) == null) {                     // a folder app that cannot rename
            create(c, t, FILE, text);
            if (find(c, t, tmp) != null) android.provider.DocumentsContract.deleteDocument(c.getContentResolver(), fresh);
        }
    }

    static File undoFile(Context c) { return new File(Dict.dir(c), "DictateVoiceTyping_before_restore.json"); }

    private static void write(File f, String text) throws Exception {
        File parent = f.getParentFile();
        if (parent != null) parent.mkdirs();
        File tmp = new File(f.getPath() + ".tmp");          // a half written file never replaces a good backup
        FileOutputStream os = new FileOutputStream(tmp, false);
        try { os.write(text.getBytes("UTF-8")); } finally { os.close(); }
        if (!tmp.renameTo(f)) throw new Exception("could not write " + f.getName());
    }

    static String read(java.io.InputStream is) throws Exception {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        try {
            byte[] buf = new byte[8192];
            int n;
            while ((n = is.read(buf)) > 0) {
                bo.write(buf, 0, n);
                if (bo.size() > 4_000_000) throw new Exception("this is not a settings backup file");
            }
        } finally {
            is.close();
        }
        return bo.toString("UTF-8");
    }

    static String json(Context c) throws Exception {
        JSONObject vals = new JSONObject();
        for (Map.Entry<String, ?> e : Cfg.p(c).getAll().entrySet()) {
            String k = e.getKey();
            Object v = e.getValue();
            if (skip(k) || v == null) continue;
            JSONObject o = new JSONObject();
            if (v instanceof Boolean) { o.put("t", "b"); o.put("v", ((Boolean) v).booleanValue()); }
            else if (v instanceof Integer) { o.put("t", "i"); o.put("v", ((Integer) v).intValue()); }
            else if (v instanceof Long) { o.put("t", "l"); o.put("v", ((Long) v).longValue()); }
            else if (v instanceof Float) { o.put("t", "f"); o.put("v", ((Float) v).doubleValue()); }
            else if (v instanceof String) { o.put("t", "s"); o.put("v", (String) v); }
            else if (v instanceof Set) {
                JSONArray a = new JSONArray();
                for (Object x : (Set<?>) v) a.put(String.valueOf(x));
                o.put("t", "set");
                o.put("v", a);
            } else continue;
            vals.put(k, o);
        }
        JSONObject root = new JSONObject();
        root.put("app", "DictateVoiceTyping");
        root.put("format", 1);
        root.put("values", vals);
        return root.toString(1);
    }

    /** Reads the backup and puts every setting back. Returns how many settings were restored. */
    static int restore(Context c) throws Exception {
        android.net.Uri t = tree(c);
        if (t == null) return restore(c, file(c));
        android.net.Uri doc = find(c, t, FILE);
        if (doc == null) doc = find(c, t, "DictateVoiceTyping_new_backup.json");
        if (doc == null) throw new Exception("No backup file in the chosen folder " + where(c));
        int n = apply(c, read(c.getContentResolver().openInputStream(doc)));
        release(c);
        return n;
    }

    static int restore(Context c, File f) throws Exception {
        if (!f.isFile()) throw new Exception("No backup file found in " + f.getParent());
        return apply(c, read(new FileInputStream(f)));
    }

    /** Puts the settings of this backup text back. Nothing changes if the text is damaged. */
    static int apply(Context c, String text) throws Exception {
        JSONObject root = new JSONObject(text);
        if (!"DictateVoiceTyping".equals(root.optString("app"))) throw new Exception("this is not a backup of this app");
        JSONObject vals = root.getJSONObject("values");
        String before = json(c);
        SharedPreferences.Editor ed = Cfg.p(c).edit();
        int count = 0;
        Iterator<String> it = vals.keys();
        while (it.hasNext()) {
            String k = it.next();
            JSONObject o = vals.getJSONObject(k);
            String t = o.optString("t", "");
            if (t.equals("b")) ed.putBoolean(k, o.getBoolean("v"));
            else if (t.equals("i")) ed.putInt(k, o.getInt("v"));
            else if (t.equals("l")) ed.putLong(k, o.getLong("v"));
            else if (t.equals("f")) ed.putFloat(k, (float) o.getDouble("v"));
            else if (t.equals("s")) ed.putString(k, o.getString("v"));
            else if (t.equals("set")) {
                JSONArray a = o.getJSONArray("v");
                Set<String> s = new HashSet<>();
                for (int i = 0; i < a.length(); i++) s.add(a.getString(i));
                ed.putStringSet(k, s);
            } else continue;
            count++;
        }
        ed.putBoolean("settings_saved", true);
        if (!ed.commit()) throw new Exception("the settings could not be saved");
        try { write(undoFile(c), before); } catch (Exception e) { }
        AiLog.event(c, "BACKUP", AiLog.OK, count + " سیٹنگز بیک اپ سے واپس آئیں");
        Dict.invalidate();
        return count;
    }

    /** A new install (nothing saved yet) takes the backup by itself when the dictionary folder has one. */
    static boolean autoRestoreIfFresh(Context c) {
        try {
            if (Cfg.p(c).getBoolean("settings_saved", false)) return false;
            if (!Dict.usingMainFolder(c)) return false;
            if (!exists(c)) return false;
            restore(c);
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}
