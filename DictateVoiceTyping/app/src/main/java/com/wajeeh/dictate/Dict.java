package com.wajeeh.dictate;

import android.content.Context;
import android.os.Environment;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStreamWriter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * The dictionaries built into the APK (assets/dictionaries, read only) and the word correction.
 * Words the person adds, edits or deletes are kept as a small list of changes in the app's private storage.
 * Works like the Lua extension: "spoken word=typed word", several spoken spellings with |,
 * lines starting with # are comments, English / Urdu / Hindi on both sides of the = sign.
 */
final class Dict {
    private Dict() {}

    /** Documents folder of the app: only for the logs and the settings backup, never for dictionaries. */
    static final String DEFAULT_DIR = "/storage/emulated/0/Documents/Dictate Voice Typing/";
    static final String APP_FOLDER = "Dictate Voice Typing";
    private static final String ASSET_DIR = "dictionaries/";

    private static HashMap<String, String> dict = new HashMap<>();
    private static HashMap<String, String> dictNS = new HashMap<>();
    // the emoji file: read together with the dictionary of every language
    private static HashMap<String, String> emo = new HashMap<>();
    private static HashMap<String, String> emoNS = new HashMap<>();
    // the pure Urdu file: read together with the Urdu + English dictionary (Urdu + English mode only)
    private static HashMap<String, String> pur = new HashMap<>();
    private static HashMap<String, String> purNS = new HashMap<>();
    private static final int K_DICT = 0, K_EMOJI = 1, K_PURE = 2;
    private static int maxKeyWords = 4;
    private static final String DEVA = "\u0915\u0916\u0917\u091C\u0921\u0922\u092B\u092F";   // letters without the dot, for 0958..095F
    private static String loadedStamp = null;

    // the loaded words are dropped from RAM after this much time without use, and read again when needed
    static long idleMs = 10_000;
    private static final ScheduledExecutorService idle = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "dict-release");
        t.setDaemon(true);
        return t;
    });
    private static ScheduledFuture<?> pending;
    private static Context lastContext;
    private static Modes.Mode lastMode;
    private static String lastWarning;

    // ================== Folder for logs and backup ==================
    /** The app's own folder, used when the Documents folder can not be used. */
    static File appDir(Context c) {
        File base = c.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS);
        if (base == null) base = c.getFilesDir();
        File d = new File(base, APP_FOLDER);
        d.mkdirs();
        return d;
    }

    /** Documents/Dictate Voice Typing when Android allows it without any storage permission, otherwise the app's own folder. */
    static File dir(Context c) {
        try {
            File d = new File(DEFAULT_DIR);
            if ((d.isDirectory() || d.mkdirs()) && d.canWrite()) return d;
        } catch (Exception e) { }
        return appDir(c);
    }

    /** A file that can really be written (a file left by an earlier installation may be locked by Android). */
    static File outFile(Context c, String name) {
        File f = new File(dir(c), name);
        if (f.exists()) {
            try {
                new FileOutputStream(f, true).close();
            } catch (Exception e) {
                return new File(appDir(c), name);
            }
        }
        return f;
    }

    static boolean usingMainFolder(Context c) {
        return dir(c).getAbsolutePath().equals(new File(DEFAULT_DIR).getAbsolutePath());
    }

    private static boolean hasText(String s) {
        return s != null && !trim(s).isEmpty();
    }

    static boolean writeFile(File f, String text, boolean append) {
        try {
            File p = f.getParentFile();
            if (p != null) p.mkdirs();
            FileOutputStream fos = new FileOutputStream(f, append);
            OutputStreamWriter w = new OutputStreamWriter(fos, "UTF-8");
            w.write(text);
            w.flush();
            w.close();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    // ================== The built in dictionaries ==================
    /** The text of a dictionary inside the APK, or null when it can not be read. */
    private static String readAsset(Context c, Modes.Mode m) {
        try (InputStream in = c.getAssets().open(ASSET_DIR + m.file)) {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bo.write(buf, 0, n);
            return new String(bo.toByteArray(), "UTF-8");
        } catch (Exception e) {
            return null;
        }
    }

    private static String changesKey(Modes.Mode m) {
        return "edit_" + m.file;
    }

    /**
     * The person's changes, one per line: "old line TAB new line". An empty old line adds a word,
     * an empty new line deletes one.
     */
    private static String changes(Context c, Modes.Mode m) {
        return Cfg.p(c).getString(changesKey(m), "");
    }

    /** Words that an older version kept in app storage ("spoken TAB typed"). */
    private static String oldWords(Context c, Modes.Mode m) {
        return Cfg.p(c).getString("dict_" + m.file, "");
    }

    /** The lines in use: the APK dictionary with the person's changes. Null when the APK file can not be read. */
    private static List<String> lines(Context c, Modes.Mode m) {
        String data = readAsset(c, m);
        if (!hasText(data)) return null;
        List<String> out = splitLines(data);
        for (String w : oldWords(c, m).split("\n")) {
            if (w.indexOf('\t') > 0) out.add(w.replace('\t', '='));
        }
        for (String ch : changes(c, m).split("\n")) {
            int t = ch.indexOf('\t');
            if (t < 0) continue;
            String old = ch.substring(0, t), now = ch.substring(t + 1);
            if (old.isEmpty()) {
                out.add(now);
                continue;
            }
            for (int i = 0; i < out.size(); i++) {
                if (normLine(out.get(i)).equals(old)) {
                    if (now.isEmpty()) out.remove(i);
                    else out.set(i, now);
                    break;
                }
            }
        }
        return out;
    }

    // ================== Text cleaning ==================
    private static boolean isSpace(char ch) {
        return ch == ' ' || (ch >= '\t' && ch <= '\r');
    }

    static String trim(String s) {
        if (s == null) return "";
        int a = 0, b = s.length();
        while (a < b && isSpace(s.charAt(a))) a++;
        while (b > a && isSpace(s.charAt(b - 1))) b--;
        return s.substring(a, b);
    }

    /** Light normalize (used for the typed output): same Arabic/Urdu letter variants. */
    static String normalize(String s) {
        if (s == null) return "";
        return s.replace('\u064A', '\u06CC').replace('\u0649', '\u06CC').replace('\u0643', '\u06A9');
    }

    /** Invisible / odd spaces become normal spaces or nothing. */
    static String cleanInvisible(String s) {
        return cleanInvisible(s, false);
    }

    /** keepJoiner = true keeps the zero width joiner (U+200D) that joins parts of one emoji (family, flags, skin colours). */
    static String cleanInvisible(String s, boolean keepJoiner) {
        if (s == null) return "";
        int n = s.length(), i = 0;
        while (i < n && !special(s.charAt(i))) i++;
        if (i == n) return s;                                   // almost every line: nothing to change
        StringBuilder sb = new StringBuilder(n).append(s, 0, i);
        for (; i < n; i++) {
            char ch = s.charAt(i);
            if (ch == '\uFEFF') continue;
            if (keepJoiner && ch == '\u200D') sb.append(ch);
            else if ((ch >= '\u200B' && ch <= '\u200F') || (ch >= '\u202A' && ch <= '\u202E') || ch == '\u2060') continue;
            else if (special(ch)) sb.append(' ');
            else sb.append(ch);
        }
        return sb.toString();
    }

    /** A character that cleanInvisible removes or turns into a normal space. */
    private static boolean special(char ch) {
        if (ch == '\t') return true;
        if (ch < '\u00A0') return false;
        return ch == '\u00A0' || (ch >= '\u2000' && ch <= '\u200F') || (ch >= '\u202A' && ch <= '\u202F')
                || ch == '\u2060' || ch == '\u3000' || ch == '\uFEFF';
    }

    /** Strong normalize, used ONLY to compare words. */
    static String matchKey(String s) {
        s = cleanInvisible(s);
        boolean arabic = false, deva = false;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch >= '\u0600' && ch <= '\u06FF') arabic = true;
            if (ch >= '\u0900' && ch <= '\u097F') deva = true;
        }
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (arabic) {
                if ((ch >= '\u064B' && ch <= '\u065F') || ch == '\u0670' || ch == '\u0640'
                        || ch == '\u060C' || ch == '\u061F' || ch == '\u061B' || ch == '\u06D4') continue;
                switch (ch) {
                    case '\u064A': case '\u0649': case '\u06D0': ch = '\u06CC'; break;
                    case '\u0643': ch = '\u06A9'; break;
                    case '\u0647': case '\u06C3': case '\u06C0': case '\u0629': case '\u06BE': ch = '\u06C1'; break;
                    case '\u06D3': ch = '\u06D2'; break;
                    case '\u0623': case '\u0625': case '\u0671': ch = '\u0627'; break;
                    default:
                }
            }
            if (deva) {
                if (ch == '\u093C' || ch == '\u0964' || ch == '\u0965') continue;
                if (ch == '\u0901') ch = '\u0902';
                else if (ch >= '\u0958' && ch <= '\u095F') ch = DEVA.charAt(ch - '\u0958');
            }
            if (ch == '.' || ch == ',' || ch == '!' || ch == '?' || ch == ';' || ch == ':' || ch == '"') continue;
            sb.append(ch);
        }
        s = sb.toString().toLowerCase();
        sb.setLength(0);
        boolean gap = false;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (isSpace(ch)) {
                gap = sb.length() > 0;
                continue;
            }
            if (gap) sb.append(' ');
            gap = false;
            sb.append(ch);
        }
        return sb.toString();
    }

    /** k is a match key: words are separated by exactly one space. */
    private static int countWords(String k) {
        if (k.isEmpty()) return 0;
        int n = 1;
        for (int i = 0; i < k.length(); i++) if (k.charAt(i) == ' ') n++;
        return n;
    }

    private static boolean hasNonAscii(String s) {
        for (int i = 0; i < s.length(); i++) if (s.charAt(i) > 127) return true;
        return false;
    }

    private static void addEntry(int kind, String k, String v) {
        HashMap<String, String> d = kind == K_EMOJI ? emo : (kind == K_PURE ? pur : dict);
        HashMap<String, String> dns = kind == K_EMOJI ? emoNS : (kind == K_PURE ? purNS : dictNS);
        d.put(k, v);
        int n = countWords(k);
        if (n > maxKeyWords) maxKeyWords = n;
        if (hasNonAscii(k)) {
            String ns = k.replace(" ", "");
            if (!ns.isEmpty()) dns.put(ns, v);
        }
    }

    // ================== Loading ==================
    /** Reads dictionary text. Returns how many lines could not be understood. */
    private static int firstBadLine;

    private static int parseLines(List<String> data, int kind) {
        boolean emoji = kind == K_EMOJI;
        int skipped = 0;
        int number = 0;
        firstBadLine = 0;
        for (String line : data) {
            number++;
            line = trim(cleanInvisible(line.replace('\uFF1D', '='), emoji));
            if (line.isEmpty() || line.startsWith("#")) continue;
            int eq = line.indexOf('=');
            boolean good = false;
            if (eq >= 0) {
                String k = line.substring(0, eq);
                String v = trim(cleanInvisible(line.substring(eq + 1), emoji));
                v = unescape(v);
                if (!v.isEmpty()) {
                    for (String part : k.indexOf('|') < 0 ? new String[]{k} : k.split("\\|")) {
                        String mk = matchKey(part);
                        if (!mk.isEmpty()) {
                            addEntry(kind, mk, v);
                            good = true;
                        }
                    }
                }
            }
            if (!good && skipped++ == 0) firstBadLine = number;
        }
        return skipped;
    }

    /** "\\n" in a dictionary line means a new line, "\\\\" one backslash. */
    private static String unescape(String v) {
        if (v.equals("\\n")) return "\n";
        if (v.equals("\\n\\n")) return "\n\n";
        if (v.equals("\\\\")) return "\\";
        return v;
    }

    private static String stampFor(Context c, Modes.Mode m) {
        return m.id + "|" + changes(c, m).hashCode() + "|" + oldWords(c, m).hashCode();
    }

    private static void loadOne(Context c, Modes.Mode m, int kind, StringBuilder warn) {
        String label = kind == K_EMOJI ? "emoji" : (kind == K_PURE ? "pure Urdu" : "dictionary");
        List<String> l = lines(c, m);
        if (l == null) {
            warn.append("The built in ").append(label).append(" file could not be read. Please install the app again. ");
            return;
        }
        int skipped = parseLines(l, kind);
        if (skipped > 0) {
            warn.append(skipped).append(" lines in the ").append(label).append(" file")
                .append(" could not be read (first one: line ").append(firstBadLine).append("). Each line must be like: spoken word equals typed word. ");
        }
    }

    /**
     * Makes sure the dictionary of this language AND the emoji file are loaded (reloads after a word was changed).
     * The emoji file is the same for all three languages. Returns a message to read out, or null.
     */
    static synchronized String ensure(Context c, Modes.Mode m) {
        lastContext = c.getApplicationContext();
        lastMode = m;
        releaseLater();
        boolean emojiOn = Cfg.emojiOn(c);
        // the pure Urdu file is read only when the typing language is Urdu + English
        boolean pureOn = m.id.equals("urdu_english") && Cfg.pureUrduOn(c);
        String stamp = stampFor(c, m) + "##" + (emojiOn ? stampFor(c, Modes.EMOJI) : "emoji-off")
                + "##" + (pureOn ? stampFor(c, Modes.URDU_PURE) : "pure-off");
        if (stamp.equals(loadedStamp)) return null;
        empty();
        maxKeyWords = 4;
        StringBuilder warn = new StringBuilder();

        loadOne(c, m, K_DICT, warn);
        if (pureOn) loadOne(c, Modes.URDU_PURE, K_PURE, warn);
        if (emojiOn) loadOne(c, Modes.EMOJI, K_EMOJI, warn);

        loadedStamp = stamp;
        // say the same problem only once, not after every reload
        String w = warn.length() == 0 ? null : warn.toString();
        if (w == null || w.equals(lastWarning)) return null;
        lastWarning = w;
        return w;
    }

    private static void empty() {
        dict = new HashMap<>();
        dictNS = new HashMap<>();
        emo = new HashMap<>();
        emoNS = new HashMap<>();
        pur = new HashMap<>();
        purNS = new HashMap<>();
    }

    private static void releaseLater() {
        if (pending != null) pending.cancel(false);
        pending = idle.schedule(Dict::release, idleMs, TimeUnit.MILLISECONDS);
    }

    static synchronized void release() {
        empty();
        loadedStamp = null;
    }

    static synchronized void invalidate() {
        loadedStamp = null;
    }

    private static String join(List<String> l, String sep) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < l.size(); i++) {
            if (i > 0) sb.append(sep);
            sb.append(l.get(i));
        }
        return sb.toString();
    }

    private static String joinRange(String[] a, int from, int to, String sep) {
        StringBuilder sb = new StringBuilder();
        for (int i = from; i < to; i++) {
            if (i > from) sb.append(sep);
            sb.append(a[i]);
        }
        return sb.toString();
    }

    // ================== Correction ==================
    /** Replaces spoken spellings with the words of the loaded dictionary. */
    static String apply(String text) {
        return apply(text, null);
    }

    /**
     * lang = the language the phone listened for. The correction dictionaries are made for English, Urdu, Hindi and
     * Punjabi speech; for any other language (Arabic, Persian ...) only the emoji file is used and no letter is changed.
     */
    static synchronized String apply(String text, String lang) {
        // the words may have been released after a long pause: read them again first
        if (lastContext != null) ensure(lastContext, lastMode);
        boolean words = usesWords(lang);
        if (text == null) return "";
        StringBuilder all = new StringBuilder();
        String[] rows = text.split("\n", -1);
        for (int r = 0; r < rows.length; r++) {
            if (r > 0) all.append('\n');
            all.append(applyRow(rows[r], words));
        }
        return all.toString();
    }

    static boolean usesWords(String lang) {
        if (lang == null || lang.isEmpty()) return true;
        String b = lang.split("[-_]")[0].toLowerCase(java.util.Locale.ROOT);
        return b.equals("en") || b.equals("ur") || b.equals("hi") || b.equals("pa");
    }

    private static final String EDGE = ".,!?;:\"\u060C\u061F\u061B\u06D4\u0964";
    private static final String BREAK = ".,!?;:\u060C\u061F\u061B\u06D4\u0964";

    private static String lead(String t) {
        int a = 0;
        while (a < t.length() && EDGE.indexOf(t.charAt(a)) >= 0) a++;
        return t.substring(0, a);
    }

    private static String tail(String t) {
        int b = t.length();
        while (b > 0 && EDGE.indexOf(t.charAt(b - 1)) >= 0) b--;
        return t.substring(b);
    }

    /** The replacement with the punctuation the speech engine had put around the spoken words. */
    private static String keepPunct(String first, String rep, String last) {
        if (first.equals(lead(first))) return rep;          // the token is punctuation only
        String a = lead(first), z = tail(last);
        if (rep.startsWith(a)) a = "";
        if (!z.isEmpty() && !rep.isEmpty() && BREAK.indexOf(rep.charAt(rep.length() - 1)) >= 0) z = "";
        return a + rep + z;
    }

    /** True when a comma or a sentence end lies between the tokens from..to: they are not one spoken word. */
    private static boolean broken(String[] tokens, int from, int to) {
        for (int i = from; i < to - 1; i++) {
            String t = tokens[i];
            if (!t.isEmpty() && BREAK.indexOf(t.charAt(t.length() - 1)) >= 0) return true;
        }
        return false;
    }

    private static String applyRow(String text, boolean words) {
        text = trim(words ? normalize(cleanInvisible(text)) : text);
        if (text.isEmpty()) return "";
        String[] tokens = text.split("\\s+");
        String[] keys = new String[tokens.length];
        for (int i = 0; i < tokens.length; i++) keys[i] = matchKey(tokens[i]);
        ArrayList<String> out = new ArrayList<>();
        int i = 0, n = tokens.length;
        while (i < n) {
            boolean matched = false;
            int top = Math.min(maxKeyWords, n - i);
            for (int len = top; len >= 1; len--) {
                String key = joinRange(keys, i, i + len, " ");
                if (key.trim().isEmpty() || (len > 1 && (broken(tokens, i, i + len)
                        || keys[i].isEmpty() || keys[i + len - 1].isEmpty()))) continue;
                String rep = words ? dict.get(key) : null;
                if (words && rep == null && len > 1) {
                    // the speech engine may split an Urdu word in pieces: compare without spaces
                    rep = dictNS.get(joinRange(keys, i, i + len, ""));
                }
                if (words && rep == null) {
                    // pure Urdu file (Urdu + English mode only)
                    rep = pur.get(key);
                    if (rep == null && len > 1) rep = purNS.get(joinRange(keys, i, i + len, ""));
                }
                if (rep == null) {
                    // same words are also looked up in the emoji file (all three languages)
                    rep = emo.get(key);
                    if (rep == null && len > 1) rep = emoNS.get(joinRange(keys, i, i + len, ""));
                }
                if (rep != null) {
                    out.add(keepPunct(tokens[i], rep, tokens[i + len - 1]));
                    i += len;
                    matched = true;
                    break;
                }
            }
            if (!matched) {
                out.add(tokens[i]);
                i++;
            }
        }
        return join(out, " ").replaceAll(" *\n *", "\n");
    }

    // ================== Add a word ==================
    private static String oneLine(String s) {
        return s.replace('\r', ' ').replace('\n', ' ').replace('\t', ' ');
    }

    static final int MAX_ADDED = 200, MAX_DELETED = 50;

    /** Words the person added (added = true) or APK words he deleted, counted over all dictionaries. */
    private static int count(Context c, boolean added) {
        int n = 0;
        for (Modes.Mode m : Modes.ANY) {
            for (String s : changes(c, m).split("\\n")) {
                int t = s.indexOf('\t');
                if (t >= 0 && (added ? t == 0 : t > 0 && t == s.length() - 1)) n++;
            }
            if (added) for (String s : oldWords(c, m).split("\\n")) if (s.indexOf('\t') > 0) n++;
        }
        return n;
    }

    static boolean addLimitReached(Context c) {
        return count(c, true) >= MAX_ADDED;
    }

    /** Adds "spoken=typed" to the person's changes of this dictionary. Returns true when it is saved. */
    static boolean saveCustomWord(Context c, Modes.Mode m, String k, String v) {
        if (addLimitReached(c)) return false;
        k = oneLine(normalize(trim(cleanInvisible(k))));
        v = oneLine(trim(cleanInvisible(v, m == Modes.EMOJI)));
        boolean ok = Cfg.p(c).edit().putString(changesKey(m), changes(c, m) + "\t" + k + "=" + v + "\n").commit();
        invalidate();
        return ok;
    }

    // ================== Search, edit and delete ==================
    static String normLine(String line) {
        return trim(cleanInvisible(line, true)).replace("\uFF1D", "=");
    }

    private static List<String> splitLines(String data) {
        data = data == null ? "" : data.replace("\r\n", "\n").replace("\r", "\n");
        return new ArrayList<>(Arrays.asList(data.split("\n", -1)));
    }

    /** Every word line (not comments) of the dictionary that contains the search text. */
    static List<String> search(Context c, String query, Modes.Mode m) {
        ArrayList<String> results = new ArrayList<>();
        String q = trim(cleanInvisible(query));
        if (q.isEmpty()) return results;
        List<String> all = lines(c, m);
        if (all == null) return results;
        String ql = q.toLowerCase();
        String qk = matchKey(q);
        for (String line : all) {
            String t = normLine(line);
            if (!t.isEmpty() && !t.startsWith("#") && t.contains("=")) {
                boolean hit = t.toLowerCase().contains(ql);
                if (!hit && !qk.isEmpty()) hit = matchKey(t).contains(qk);
                if (hit) {
                    results.add(t);
                    if (results.size() >= 300) break;
                }
            }
        }
        return results;
    }

    static boolean isValidWordLine(String t) {
        if (t.isEmpty() || t.startsWith("#")) return false;
        int eq = t.indexOf('=');
        if (eq < 0) return false;
        return !trim(t.substring(0, eq)).isEmpty() && !trim(t.substring(eq + 1)).isEmpty();
    }

    static final class Result {
        final boolean ok;
        final String info;
        Result(boolean ok, String info) { this.ok = ok; this.info = info; }
    }

    /**
     * Puts one edit (now = new line) or delete (now = empty) into the saved lists. A word the person added himself is
     * really removed or rewritten in storage; only a word of the APK dictionary needs a remembered change.
     */
    private static void change(List<String> saved, List<String> old, String line, String now) {
        for (int i = saved.size() - 1; i >= 0; i--) {
            String s = saved.get(i);
            int t = s.indexOf('\t');
            if (t < 0 || !normLine(s.substring(t + 1)).equals(line)) continue;
            if (t == 0 && now.isEmpty()) saved.remove(i);                  // added word: gone from storage
            else saved.set(i, s.substring(0, t + 1) + now);                // added or already edited word
            return;
        }
        for (int i = old.size() - 1; i >= 0; i--) {
            if (!normLine(old.get(i).replace('\t', '=')).equals(line)) continue;
            old.remove(i);                                                  // added by an older version
            if (!now.isEmpty()) saved.add("\t" + now);
            return;
        }
        saved.add(line + "\t" + now);                                      // a word of the APK dictionary
    }

    private static String stored(List<String> l) {
        StringBuilder sb = new StringBuilder();
        for (String s : l) if (s.indexOf('\t') >= 0) sb.append(s).append('\n');
        return sb.toString();
    }

    /** Changes many lines at once. changes: {oldLine, newLine or null to delete}. The APK file itself never changes. */
    static Result applyLineChanges(Context c, Modes.Mode m, List<String[]> list) {
        if (list == null || list.isEmpty()) return new Result(false, "nothing to change");
        List<String> all = lines(c, m);
        if (all == null) return new Result(false, "could not read the dictionary file");
        HashMap<String, Integer> count = new HashMap<>();
        for (String line : all) {
            String t = normLine(line);
            Integer n = count.get(t);
            count.put(t, n == null ? 1 : n + 1);
        }
        ArrayList<String> saved = new ArrayList<>(Arrays.asList(changes(c, m).split("\n")));
        ArrayList<String> old = new ArrayList<>(Arrays.asList(oldWords(c, m).split("\n")));
        int changed = 0;
        for (String[] ch : list) {
            Integer n = count.get(ch[0]);
            if (n == null || n == 0) continue;
            count.put(ch[0], n - 1);
            change(saved, old, ch[0], ch[1] == null ? "" : oneLine(ch[1]));
            changed++;
        }
        if (changed == 0) return new Result(false, "line not found in the file");
        int deletedNow = 0;
        for (String s : saved) {
            int t = s.indexOf('\t');
            if (t > 0 && t == s.length() - 1) deletedNow++;
        }
        for (String s : changes(c, m).split("\n")) {
            int t = s.indexOf('\t');
            if (t > 0 && t == s.length() - 1) deletedNow--;
        }
        if (deletedNow > 0 && count(c, false) + deletedNow > MAX_DELETED) {
            return new Result(false, "only " + MAX_DELETED + " dictionary words can be deleted, nothing was changed");
        }
        if (!Cfg.p(c).edit().putString(changesKey(m), stored(saved)).putString("dict_" + m.file, stored(old)).commit()) {
            return new Result(false, "could not save the change");
        }
        invalidate();
        return new Result(true, String.valueOf(changed));
    }

    static Result deleteLine(Context c, Modes.Mode m, String target) {
        ArrayList<String[]> l = new ArrayList<>();
        l.add(new String[]{target, null});
        return applyLineChanges(c, m, l);
    }
}
