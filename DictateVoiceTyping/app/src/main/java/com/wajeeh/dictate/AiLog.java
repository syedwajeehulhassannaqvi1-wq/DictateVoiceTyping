package com.wajeeh.dictate;

import android.content.Context;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The logs of voice / AI typing. One line per action: time | #recording | FEATURE | STATUS | details.
 * Kept in the app's private storage only. Logging must never break typing, so every method swallows its own errors.
 */
final class AiLog {
    private AiLog() { }

    static final String[] FEATURES = {"SESSION", "KEYBOARD", "SPEECH", "AI", "MIXED", "TRANSLATE", "EMOJI", "SYMBOL",
            "CORRECTION", "OUTPUT", "TIME", "USER", "SETTINGS", "VOICE", "BACKUP"};
    static final String OK = "OK", FAIL = "FAIL", WARN = "WARN", INFO = "INFO";
    private static final long MAX = 1024L * 1024L;          // then the older half of the history is replaced
    /** The readable copy of the logs, in the app's folder inside Documents. */
    static final String TXT_NAME = "AI_Typing_Logs.txt";
    private static final ExecutorService WRITER = Executors.newSingleThreadExecutor();
    private static final ThreadLocal<Session> THREAD = new ThreadLocal<>();

    private static volatile Session last;
    private static volatile String source = "";
    private static volatile boolean secret;
    private static int counter;

    static boolean enabled(Context c) { return Cfg.p(c).getBoolean("log_on", true); }
    static void setEnabled(Context c, boolean b) { Cfg.p(c).edit().putBoolean("log_on", b).apply(); }
    static boolean saveText(Context c) { return Cfg.p(c).getBoolean("log_text", true); }
    static void setSaveText(Context c, boolean b) { Cfg.p(c).edit().putBoolean("log_text", b).apply(); }

    /** Said by the screen that is about to start a recording: which keyboard it is. secretField = a password box. */
    static void from(String where, boolean secretField) {
        source = where;
        secret = secretField;
    }

    static final class Session {
        private final File dir, txtFile;
        private final boolean on, text;
        final String id;
        final long started = System.currentTimeMillis();
        volatile long stopped, sent;
        // the settings as they were when the recording started
        boolean ai, translate, translateFailed, emoji, symbol, mixed, fromAiText;
        String target = "", spoken = "", kbRule = "";

        private Session(Context c, String id) {
            dir = c.getApplicationContext().getFilesDir();
            txtFile = txtFile(c);
            on = enabled(c);
            text = saveText(c) && !secret;
            this.id = id;
        }

        /** Spoken or typed words, or "hidden" for a password box or when the person does not want words in the log. */
        String txt(String s) {
            if (!text) return "‹متن محفوظ نہیں کیا گیا، " + (s == null ? 0 : s.length()) + " حروف›";
            if (s == null) return "«»";
            return "«" + (s.length() > 1500 ? s.substring(0, 1500) + "…" : s) + "»";
        }

        /** An error or a server answer: may hold spoken words only rarely, keys are always removed. */
        void add(String feature, String status, String message) {
            if (!on) return;
            write(dir, txtFile, "#" + id, feature, status, message);
        }

        void error(String feature, String what, Throwable e) {
            add(feature, FAIL, what + ": " + e.getClass().getSimpleName() + ": " + e.getMessage());
        }
    }

    /** A line that does not belong to one recording: a changed setting, a voice feature, a backup. */
    static void event(Context c, String feature, String status, String message) {
        if (enabled(c)) write(c.getApplicationContext().getFilesDir(), txtFile(c), "#-", feature, status, message);
    }

    static Session start(Context c) {
        int n;
        synchronized (AiLog.class) {
            if (counter == 0) counter = (int) (System.currentTimeMillis() / 1000L % 1000000L);
            n = ++counter;
        }
        Session s = new Session(c, String.valueOf(n));
        last = s;
        return s;
    }

    static String sourceName() { return source.isEmpty() ? "نامعلوم" : source; }

    static Session last() { return last; }

    /** Binds a recording to the working thread, so that AiClient can log without passing it everywhere. */
    static void bind(Session s) { THREAD.set(s); }

    static void t(String feature, String status, String message) {
        Session s = THREAD.get();
        if (s != null) s.add(feature, status, message);
    }

    static String tx(String words) {
        Session s = THREAD.get();
        return s == null ? "" : s.txt(words);
    }

    /** Documents/Dictate Voice Typing/AI_Typing_Logs.txt (the app's own folder while file access is not allowed). */
    static File txtFile(Context c) {
        try {
            return Dict.outFile(c, TXT_NAME);
        } catch (Exception e) {
            return new File(c.getFilesDir(), TXT_NAME);
        }
    }

    /** Makes the TXT file up to date with all saved lines. Returns it; throws when it can not be written. */
    static File saveTxt(Context c) throws Exception {
        final File dir = c.getFilesDir(), txt = txtFile(c);
        WRITER.submit(new java.util.concurrent.Callable<Void>() {
            @Override public Void call() throws Exception {
                copyHistory(dir, txt);
                return null;
            }
        }).get();
        return txt;
    }

    /** A fresh copy in the private cache, for "Share logs" (needs no file access permission). */
    static File shareFile(Context c) {
        return new File(c.getCacheDir(), TXT_NAME);
    }

    static File prepareShare(Context c) throws Exception {
        final File dir = c.getFilesDir(), out = shareFile(c);
        WRITER.submit(new java.util.concurrent.Callable<Void>() {
            @Override public Void call() throws Exception {
                copyHistory(dir, out);
                return null;
            }
        }).get();
        return out;
    }

    /** Writes the whole saved history into one TXT file. Runs on the writer thread only. */
    private static void copyHistory(File dir, File to) throws java.io.IOException {
        File parent = to.getParentFile();
        if (parent != null) parent.mkdirs();
        FileOutputStream os = new FileOutputStream(to, false);
        try {
            os.write(new byte[]{(byte) 0xEF, (byte) 0xBB, (byte) 0xBF});          // so that every viewer shows Urdu rightly
            byte[] buf = new byte[8192];
            for (String name : new String[]{"ai_typing.old.log", "ai_typing.log"}) {
                File f = new File(dir, name);
                if (!f.isFile()) continue;
                FileInputStream is = new FileInputStream(f);
                try {
                    int n;
                    while ((n = is.read(buf)) > 0) os.write(buf, 0, n);
                } finally {
                    is.close();
                }
            }
        } finally {
            os.close();
        }
    }

    private static void write(final File dir, final File txt, final String id, final String feature, final String status, String message) {
        try {
            final String line = new SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US).format(new Date()) + " | " + id + " | "
                    + feature + " | " + status + " | " + LogCheck.mask(message).replace('\n', ' ').replace('\r', ' ') + "\n";
            WRITER.execute(new Runnable() {
                @Override public void run() {
                    try {
                        File f = new File(dir, "ai_typing.log");
                        if (f.length() > MAX) {
                            File old = new File(dir, "ai_typing.old.log");
                            old.delete();
                            f.renameTo(old);
                        }
                        FileOutputStream os = new FileOutputStream(f, true);
                        try {
                            os.write(line.getBytes("UTF-8"));
                        } finally {
                            os.close();
                        }
                        // the TXT copy: rebuilt when it is missing or has grown too big, otherwise the line is added
                        if (!txt.isFile() || txt.length() > 3 * MAX) copyHistory(dir, txt);
                        else {
                            FileOutputStream to = new FileOutputStream(txt, true);
                            try {
                                to.write(line.getBytes("UTF-8"));
                            } finally {
                                to.close();
                            }
                        }
                    } catch (Exception e) { }
                }
            });
        } catch (Exception e) { }
    }

    /** All saved lines, oldest first. */
    static ArrayList<String> read(Context c) {
        waitForWriter();
        ArrayList<String> out = new ArrayList<>();
        for (String name : new String[]{"ai_typing.old.log", "ai_typing.log"}) {
            File f = new File(c.getFilesDir(), name);
            if (!f.isFile()) continue;
            try {
                BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(f), "UTF-8"));
                try {
                    String l;
                    while ((l = r.readLine()) != null) out.add(l);
                } finally {
                    r.close();
                }
            } catch (Exception e) { }
        }
        return out;
    }

    static void clear(final Context c) {
        final File txt = txtFile(c);
        WRITER.execute(new Runnable() {
            @Override public void run() {
                new File(c.getFilesDir(), "ai_typing.log").delete();
                new File(c.getFilesDir(), "ai_typing.old.log").delete();
                shareFile(c).delete();
                try { copyHistory(c.getFilesDir(), txt); } catch (Exception e) { }     // the TXT file stays, empty
            }
        });
        waitForWriter();
    }

    private static void waitForWriter() {
        try {
            WRITER.submit(new Runnable() { @Override public void run() { } }).get();
        } catch (Exception e) { }
    }

    // ================== settings at the start and checks of the result ==================

    /** Writes which keyboard, language and features this recording uses. */
    static void describeStart(Context c, Session s, Modes.Mode m, boolean aiUsed, String recLang) {
        try {
            s.ai = aiUsed;
            s.translate = Cfg.aiTranslate(c);
            s.emoji = Cfg.aiEmoji(c);
            s.symbol = Cfg.aiSymbols(c);
            s.mixed = Cfg.aiMixed(c);
            s.target = Cfg.aiTargetCode(c);
            s.kbRule = Cfg.kbRule(c);
            s.spoken = Cfg.aiSpokenCode(c);
            if (s.spoken.isEmpty()) s.spoken = Cfg.code(c, m);
            s.add("SESSION", INFO, "ریکارڈنگ شروع۔ طریقہ: " + (aiUsed ? "AI (" + Cfg.aiName(c) + ")" : "فون کی speech recognition (AI نہیں)")
                    + "۔ خاموشی کی حد: " + Cfg.silence(c) + " سیکنڈ");
            s.add("KEYBOARD", INFO, sourceName() + "۔ Typing mode: " + m.label + "۔ بولنے کی زبان: " + Cfg.spokenName(s.spoken)
                    + " (" + (aiUsed ? s.spoken : recLang) + ")"
                    + (s.kbRule.isEmpty() ? "" : "۔ Keyboard script rule: " + s.kbRule));
            s.add("MIXED", INFO, aiUsed ? "Mixed language کا اصول: " + (s.mixed || !s.kbRule.isEmpty() ? "آن" : "آف")
                    : "AI آف ہے، mixed typing فون کی recognition اور ڈکشنری پر منحصر ہے");
            s.add("TRANSLATE", INFO, s.translate ? "Translation آن، ہدف زبان: " + Cfg.writeName(s.target.isEmpty() ? Cfg.aiOutCode(c) : s.target)
                    : "Translation آف");
            s.add("EMOJI", !aiUsed && s.emoji ? WARN : INFO, "AI emoji: " + (s.emoji ? (aiUsed ? "آن" : "آن ہے مگر AI استعمال نہیں ہو رہا") : "آف"));
            s.add("SYMBOL", !aiUsed && s.symbol ? WARN : INFO, "AI symbols: " + (s.symbol ? (aiUsed ? "آن" : "آن ہے مگر AI استعمال نہیں ہو رہا") : "آف"));
            if (aiUsed) {
                s.add("CORRECTION", INFO, "AI کو دی گئی ہدایات: fix spelling/grammar = " + yes(Cfg.aiFix(c))
                        + "، style = " + Cfg.STYLE_NAMES[Cfg.aiStyle(c)] + "، numbers as digits = " + yes(Cfg.aiNumbers(c))
                        + "، own prompt = " + yes(!Cfg.aiCustomPrompt(c).isEmpty()) + "، own instruction = " + yes(!Cfg.aiInstr(c).isEmpty())
                        + "، remove noise = " + (Cfg.aiNoise(c) ? Cfg.NOISE_NAMES[Cfg.aiNoiseLevel(c)] : yes(false)));
            }
        } catch (Exception e) {
            s.error("SESSION", "لاگ میں settings لکھتے ہوئے خرابی", e);
        }
    }

    private static String yes(boolean b) { return b ? "ہاں" : "نہیں"; }

    /** Checks the text that was really typed and writes one verdict for every feature. */
    static void checkResult(Session s, String text) {
        if (s == null) return;
        try {
            java.util.Map<String, Integer> sc = LogCheck.scripts(text);
            boolean mixedText = sc.size() > 1;
            s.add("MIXED", INFO, "متن " + (mixedText ? "ایک سے زیادہ رسم الخط میں ہے" : "ایک ہی رسم الخط میں ہے")
                    + " (الفاظ: " + LogCheck.describe(sc) + ")");
            String want = LogCheck.scriptFor(s.translate || !s.target.isEmpty() ? s.target
                    : s.kbRule.equals("en") ? "roman_ur" : !s.kbRule.isEmpty() ? s.kbRule : shortCode(s.spoken));
            boolean urduGotHindi = want.equals("Arabic") && sc.containsKey("Devanagari");
            boolean hindiGotUrdu = want.equals("Devanagari") && sc.containsKey("Arabic");
            boolean romanGotOther = s.kbRule.equals("en") && !s.translate && sc.size() > (sc.containsKey("Latin") ? 1 : 0);
            if (urduGotHindi || hindiGotUrdu || romanGotOther)
                s.add("MIXED", FAIL, "غلط رسم الخط آیا۔ متوقع: " + want + (want.equals("Latin") ? "" : " اور English"));
            else if (mixedText && sc.containsKey("Latin"))
                s.add("MIXED", OK, "مکس ٹائپنگ میں ہر رسم الخط الگ رہا۔ کوئی انگریزی لفظ اردو/ہندی حروف میں تو نہیں، یہ ایپ خود نہیں پہچان سکتی");
            else
                s.add("MIXED", INFO, "صرف ایک رسم الخط ہے، اس لیے مکس ٹائپنگ کا فیصلہ نہیں ہو سکتا");

            if (s.translate) {
                if (s.translateFailed) s.add("TRANSLATE", FAIL, "ترجمہ ناکام ہوا، بولا گیا متن ہی ٹائپ ہوا");
                else if (!want.isEmpty() && !sc.isEmpty() && !sc.containsKey(want))
                    s.add("TRANSLATE", FAIL, "ترجمہ آن تھا مگر متن ہدف رسم الخط " + want + " میں نہیں");
                else s.add("TRANSLATE", OK, "متن ہدف رسم الخط میں ہے۔ معنی درست ہے یا نہیں، یہ ایپ نہیں جانچ سکتی");
            }

            ArrayList<String> em = LogCheck.emojis(text, Cfg.SYMBOL_CHARS);
            if (s.emoji && s.ai && s.fromAiText) {
                if (em.isEmpty()) s.add("EMOJI", FAIL, "AI emoji آن تھا مگر کوئی ایموجی ٹائپ نہیں ہوا");
                else s.add("EMOJI", OK, em.size() + " ایموجی شامل ہوئے: " + join(em));
            } else if (!em.isEmpty()) {
                s.add("EMOJI", INFO, "متن میں ایموجی ہیں (ڈکشنری، stop symbol یا AI سے): " + join(em));
            }
            ArrayList<String> sy = LogCheck.symbols(text, Cfg.SYMBOL_CHARS);
            if (s.symbol && s.ai && s.fromAiText) {
                if (sy.isEmpty()) s.add("SYMBOL", FAIL, "AI symbols آن تھا مگر کوئی سمبل ٹائپ نہیں ہوا");
                else s.add("SYMBOL", OK, sy.size() + " سمبل شامل ہوئے: " + join(sy));
            } else if (!sy.isEmpty()) {
                s.add("SYMBOL", INFO, "متن میں سمبل ہیں: " + join(sy));
            }
        } catch (Exception e) {
            s.error("SESSION", "نتیجہ جانچتے ہوئے خرابی", e);
        }
    }

    private static String shortCode(String lang) {
        if (lang == null) return "";
        if (lang.startsWith("pa_")) return lang;
        String x = lang.replace('_', '-');
        int i = x.indexOf('-');
        return (i > 0 ? x.substring(0, i) : x).toLowerCase(Locale.ROOT);
    }

    private static String join(ArrayList<String> l) {
        StringBuilder sb = new StringBuilder();
        for (String x : l) sb.append(sb.length() == 0 ? "" : " ").append(x);
        return sb.toString();
    }
}
