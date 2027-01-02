package com.wajeeh.dictate;

import android.content.Context;
import android.content.Intent;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;

import java.util.ArrayList;

/**
 * Listening, ported from the Lua plugin: stops by itself after the silence time (1 to 30 seconds),
 * and if the speech engine gives up early because nothing was said, listening starts again
 * until the silence time has passed. Must be used on the main thread.
 */
final class VoiceEngine {

    interface Callback {
        void onText(String withPunct, String raw);
        default void onPartial(String text) { }
        default void onAlternatives(java.util.List<String> heard) { }
        /** code 0 = nothing was said, otherwise the SpeechRecognizer error code */
        void onFail(int code);
        void onWarning(String warning);
    }

    private static final class S {
        volatile boolean done, gStop, cancelled;
        volatile boolean finishing;     // the microphone is closed, the AI answer is on its way
        volatile boolean orphan;        // its keyboard or screen is gone: the text goes to the Clipboard, nothing is typed
        boolean speech, stopping, ready, gemini, translate;
        String recLang, partial, punct;
        int busy;
        long last;
        SpeechRecognizer rec;
        Modes.Mode mode;
        Callback cb;
        long silenceMs;
        AiLog.Session log;
    }

    private final Context ctx;
    private final Handler h = new Handler(Looper.getMainLooper());
    private S cur;
    /** Layout of the keyboard that is open ("en", "ur", "hi", "ar"), null in the typing box. Used only without AI. */
    String keyboard;
    // language and full stop of the last dictation made without AI
    String plainLang = "", plainPunct = ". ";
    // dictations whose translation is still on its way (main thread only)
    private final java.util.ArrayList<S> translating = new java.util.ArrayList<>();

    VoiceEngine(Context c) {
        ctx = c;
    }

    private static long now() {
        return System.currentTimeMillis();
    }

    boolean isListening() {
        return cur != null && !cur.done;
    }

    void start(Modes.Mode m, Callback cb) {
        release();           // a translation of the sentence before may still arrive
        final S st = new S();
        st.log = AiLog.start(ctx);
        // without AI the keyboard that is open decides the language and its dictionary (language + English)
        boolean ai = Cfg.geminiOn(ctx) && Cfg.aiReady(ctx);
        boolean byKeyboard = !ai && keyboard != null && (!Cfg.aiTranslate(ctx) || Cfg.aiSpokenCode(ctx).isEmpty());
        if (byKeyboard) {
            String id = keyboard.equals("ur") ? "urdu_english" : keyboard.equals("hi") ? "hindi_english"
                    : keyboard.equals("en") ? "english" : null;
            if (id != null) m = Modes.byId(id);
        }
        String w = null;
        try { w = Dict.ensure(ctx, m); } catch (Exception e) { st.log.error("CORRECTION", "ڈکشنری لوڈ نہیں ہوئی", e); }
        if (w != null) { st.log.add("CORRECTION", AiLog.WARN, w); cb.onWarning(w); }
        st.mode = m;
        st.cb = cb;
        st.silenceMs = VoiceOpts.p(ctx).getBoolean("vo_stop_silence", true) ? Cfg.silence(ctx) * 1000L : 600000L;
        st.last = now();
        cur = st;
        if (Cfg.geminiOn(ctx)) {
            if (!Cfg.aiReady(ctx)) {
                st.log.add("AI", AiLog.FAIL, Cfg.aiName(ctx) + " منتخب ہے مگر API key محفوظ نہیں؛ فون کی recognition استعمال ہوگی");
                cb.onWarning(Cfg.aiName(ctx) + " is chosen but its API key is not saved, using the phone's speech recognition");
            } else st.gemini = true;
        }
        // Translation ON and AI OFF: the phone recognises the language I speak, then a plain translation service
        // (no AI model, no API key) turns the text into the language to type
        // the language I speak (chosen in Settings or by the keyboard language) decides what the phone listens for
        st.recLang = Cfg.code(ctx, m);
        String sl = Cfg.speechLocale(Cfg.aiSpokenCode(ctx));
        if (!st.gemini && !sl.isEmpty()) st.recLang = sl;
        if (byKeyboard) {
            st.recLang = keyboard.equals("en") || keyboard.equals("ur") || keyboard.equals("hi")
                    ? Cfg.code(ctx, m) : Cfg.speechLocale(keyboard);
            if (st.recLang.isEmpty()) st.recLang = Cfg.code(ctx, m);
        }
        if (!st.gemini && Cfg.aiTranslate(ctx)) st.translate = true;
        if (!st.gemini) {
            String base = baseOf(st.recLang);
            st.punct = base.equals("en") || base.equals("ar") ? ". " : Cfg.punct(ctx, m);
            if (byKeyboard && NewKeyboards.isNew(keyboard)) st.punct = NewKeyboards.voiceStop(keyboard);
            plainLang = base.equals("ar") ? "" : base;      // no word list for Arabic
            plainPunct = st.punct;
        }
        AiLog.describeStart(ctx, st.log, m, st.gemini, st.recLang);
        Cues.play(ctx, Cues.START);
        if (st.gemini) beginGemini(st);
        else begin(st);
        h.postDelayed(new Runnable() {
            @Override public void run() { tick(st, this); }
        }, 250);
    }

    /** The user pressed Stop Recording: the engine answers with the text so far. */
    void stop() {
        final S st = cur;
        if (st == null || st.done) return;
        st.stopping = true;
        st.log.stopped = now();
        st.log.add("SESSION", AiLog.INFO, "صارف نے Stop دبایا");
        stopEngine(st);
    }

    /** True while the text of the last recording is still being made: a new recording must wait. */
    boolean isFinishing() {
        return cur != null && !cur.done && (cur.stopping || cur.finishing);
    }

    /** The keyboard or the screen goes away: nothing more is typed there, but what was said is kept. */
    void cancel() {
        for (S s : translating) s.orphan = true;
        translating.clear();
        release();
    }

    private void release() {
        S st = cur;
        cur = null;
        if (st == null || st.done || st.orphan) return;
        if (st.gemini && (st.speech || st.finishing)) {
            st.orphan = true;
            st.stopping = true;
            st.gStop = true;        // the microphone closes, the recording still goes to the AI
            st.log.add("SESSION", AiLog.WARN, "کی بورڈ یا سکرین بند ہوئی؛ متن Clipboard میں محفوظ ہوگا");
            say("Recording closed. Its text will be saved in the keyboard Clipboard");
            return;
        }
        st.log.add("SESSION", AiLog.WARN, "ریکارڈنگ درمیان میں منسوخ ہوئی (کی بورڈ بند ہوا، ایپ بدلی یا نئی ریکارڈنگ شروع ہوئی)؛ کچھ ٹائپ نہیں ہوگا");
        if (!st.gemini && st.partial != null) keepText(st.partial);
        st.done = true;
        st.gStop = true;
        st.cancelled = true;
        destroy(st.rec);
        st.rec = null;
    }

    private void say(String msg) {
        android.widget.Toast.makeText(ctx, msg, android.widget.Toast.LENGTH_LONG).show();
    }

    /** Text that could not be typed is put in the Clipboard of this keyboard. Main thread. */
    void keepText(String text) {
        if (text == null || text.trim().isEmpty()) return;
        int r = ClipStore.add(ctx, text, ClipStore.looksSensitive(text));
        say(r == ClipStore.ADDED || r == ClipStore.DUPLICATE ? "Your dictated text is saved in the keyboard Clipboard"
                : "The dictated text could not be saved in the Clipboard");
    }

    private void destroy(final SpeechRecognizer r) {
        if (r == null) return;
        h.post(new Runnable() {
            @Override public void run() {
                try { r.destroy(); } catch (Exception e) { }
            }
        });
    }

    private void stopEngine(final S st) {
        if (st.gemini) {
            st.gStop = true;      // the recording thread ends, sends the sound to Gemini and answers
            return;
        }
        SpeechRecognizer r = st.rec;
        if (r != null) {
            try { r.stopListening(); } catch (Exception e) { }
            h.postDelayed(new Runnable() {
                @Override public void run() {
                    if (!st.done) {
                        st.log.add("SPEECH", AiLog.FAIL, "Stop کے 4 سیکنڈ بعد بھی speech engine نے جواب نہیں دیا");
                        st.done = true;
                        destroy(st.rec);
                        st.rec = null;
                        endWithoutResult(st, 0);
                    }
                }
            }, 4000);
        } else {
            st.done = true;
            fail(st, 0);
        }
    }

    private void fail(S st, int code) {
        if (cur == st) cur = null;
        if (st.orphan) {                // no keyboard to tell; a new recording must not be disturbed
            st.log.add("SESSION", AiLog.WARN, "بند ریکارڈنگ سے متن نہیں بنا: " + errorText(code));
            if (code == 90) say("The closed recording could not be typed. " + errorText(code));
            return;
        }
        st.log.add(code == 90 ? "AI" : "SPEECH", code == 0 ? AiLog.WARN : AiLog.FAIL, "ناکام (code " + code + "): " + errorText(code));
        st.log.add("TIME", AiLog.INFO, "کل وقت " + (now() - st.log.started) + " ms، کوئی متن ٹائپ نہیں ہوا");
        if (code != 0 && code != 91 && code != 6 && code != 7) Cues.play(ctx, Cues.ERROR);
        try { st.cb.onFail(code); } catch (Exception e) { }
    }

    // watches the silence time
    private void tick(final S st, Runnable self) {
        if (st.done) return;
        // AI typing: before the first words there is at least 5 seconds to start speaking, also with a short silence time
        long limit = st.gemini && !st.speech ? Math.max(st.silenceMs, 5000L) : st.silenceMs;
        if (!st.stopping && (now() - st.last) >= limit) {
            st.stopping = true;
            st.log.stopped = now();
            st.log.add("SESSION", AiLog.INFO, "خاموشی کی حد پوری ہوئی، ریکارڈنگ خود بند ہوئی");
            stopEngine(st);
            return;
        }
        h.postDelayed(self, 250);
    }

    // the engine ended without any text: listen again while the silence time is not over
    private void retryOrEnd(final S st) {
        destroy(st.rec);
        st.rec = null;
        if (st.done) return;
        if (st.speech || st.stopping || (now() - st.last) >= st.silenceMs) {
            st.done = true;
            endWithoutResult(st, 0);
            return;
        }
        st.log.add("SPEECH", AiLog.INFO, "کوئی لفظ نہیں ملا، speech engine دوبارہ سن رہا ہے");
        h.postDelayed(new Runnable() {
            @Override public void run() { begin(st); }
        }, 150);
    }

    private void begin(final S st) {
        if (st.done) return;
        if (st.stopping) {
            st.log.add("SPEECH", AiLog.WARN, "دوبارہ سننے سے پہلے ریکارڈنگ بند ہو گئی، کوئی متن نہیں ملا");
            st.done = true;
            return;
        }
        final SpeechRecognizer sr;
        try {
            sr = SpeechRecognizer.createSpeechRecognizer(ctx);
        } catch (Exception e) {
            st.log.error("SPEECH", "speech recognizer نہیں بنا", e);
            st.done = true;
            fail(st, 5);
            return;
        }
        st.rec = sr;
        st.partial = null;
        sr.setRecognitionListener(new RecognitionListener() {
            @Override public void onReadyForSpeech(Bundle params) {
                if (st.rec != sr) return;
                if (!st.ready) {
                    st.ready = true;
                    st.last = now();
                }
            }
            @Override public void onBeginningOfSpeech() {
                if (st.rec != sr) return;
                st.speech = true;
                st.last = now();
            }
            @Override public void onRmsChanged(float rms) {
                if (st.rec != sr || !st.speech) return;
                if (rms > 3) st.last = now();
            }
            @Override public void onBufferReceived(byte[] buffer) { }
            @Override public void onEndOfSpeech() { }
            @Override public void onPartialResults(Bundle partialResults) {
                if (st.done || st.rec != sr) return;
                ArrayList<String> r = partialResults.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if (r == null || r.isEmpty()) return;
                String t = UiEcho.clean(r.get(0));
                if (t.isEmpty()) return;
                st.partial = t;       // kept in case the engine ends without a final result
                if (st.translate || !VoiceOpts.on(ctx, "live")) return;
                st.last = now();
                st.cb.onPartial(t);
            }
            @Override public void onEvent(int eventType, Bundle params) { }
            @Override public void onResults(Bundle results) {
                if (st.done || st.rec != sr) return;
                ArrayList<String> r = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                // words that a screen reader read aloud (Dictate, Stop Recording ...) are not speech
                if (r != null && r.size() > 0 && !UiEcho.clean(r.get(0)).isEmpty()) {
                    handleResults(st, r);
                } else {
                    if (r != null && r.size() > 0) {
                        st.log.add("SPEECH", AiLog.INFO, "صرف screen reader کے الفاظ سنائی دیے، نظر انداز کیے گئے");
                        st.speech = false;      // that was not the person: keep listening
                        st.partial = null;
                    }
                    retryOrEnd(st);
                }
            }
            @Override public void onError(int err) {
                if (st.done || st.rec != sr) return;
                // 6 = no speech heard, 7 = nothing recognised
                st.log.add("SPEECH", AiLog.INFO, "speech engine error code " + err);
                if (err == SpeechRecognizer.ERROR_SPEECH_TIMEOUT || err == SpeechRecognizer.ERROR_NO_MATCH) {
                    retryOrEnd(st);
                } else if (err == SpeechRecognizer.ERROR_RECOGNIZER_BUSY && st.busy++ < 2 && !st.stopping) {
                    st.rec = null;
                    destroy(sr);
                    h.postDelayed(new Runnable() {
                        @Override public void run() { begin(st); }
                    }, 400);
                } else {
                    st.done = true;
                    destroy(sr);
                    st.rec = null;
                    // after Stop some engines report an error although nothing is wrong
                    endWithoutResult(st, st.stopping ? 0 : err);
                }
            }
        });

        Intent in = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        in.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        in.putExtra(RecognizerIntent.EXTRA_LANGUAGE, st.recLang != null ? st.recLang : Cfg.code(ctx, st.mode));
        in.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, VoiceOpts.on(ctx, "live"));
        in.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, ctx.getPackageName());
        // ask the speech engine to wait for the silence time too (some engines ignore this)
        in.putExtra("android.speech.extra.SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS", Cfg.silence(ctx) * 1000L);
        in.putExtra("android.speech.extra.SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS", Cfg.silence(ctx) * 1000L);
        try {
            sr.startListening(in);
        } catch (Exception e) {
            st.log.error("SPEECH", "سننا شروع نہیں ہوا", e);
            st.done = true;
            fail(st, 5);
        }
    }

    /** The final (or, if the engine gave none, the last partial) result of one dictation. Main thread. */
    private void handleResults(final S st, java.util.List<String> r) {
        st.done = true;
        String heard = UiEcho.clean(r.get(0));
        st.log.add("SPEECH", AiLog.OK, "فون کی recognition نے سنا: " + st.log.txt(r.get(0)));
        if (!heard.equals(r.get(0))) st.log.add("CORRECTION", AiLog.INFO, "screen reader کی آواز کے الفاظ ہٹائے گئے");
        Cfg.setLastHeard(ctx, heard);
        destroy(st.rec);
        st.rec = null;
        if (st.translate && !VoiceOpts.isCommand(ctx, heard)) {
            finishTranslated(st, heard);      // st stays current, so that cancel() stops the typing
            return;
        }
        String fin = heard;
        try {
            Dict.ensure(ctx, st.mode);
            String res = Dict.apply(heard, st.recLang);
            if (res != null && !res.isEmpty()) fin = res;
            fin = mixedEnglish(fin, st.recLang);     // Urdu and Hindi: English words in English letters
            logDict(st, heard, fin);
        } catch (Exception e) { st.log.error("CORRECTION", "ڈکشنری correction ناکام", e); }
        if (cur == st) cur = null;
        Cues.play(ctx, Cues.DONE);
        if (VoiceOpts.on(ctx, "alts")) {
            java.util.LinkedHashSet<String> other = new java.util.LinkedHashSet<>();
            for (String a : r) {
                String t = UiEcho.clean(a);
                if (t.isEmpty()) continue;
                String d = null;
                try { d = Dict.apply(t, st.recLang); } catch (Exception e) { }
                other.add(mixedEnglish(d == null || d.isEmpty() ? t : d, st.recLang));
            }
            other.remove(fin);
            st.cb.onAlternatives(new ArrayList<>(other));
        }
        type(st, fin, st.punct);
    }

    private static String mixedEnglish(String text, String recLang) {
        String base = baseOf(recLang);
        return base.equals("ur") || base.equals("hi") ? EnglishWords.fix(text, base, null) : text;
    }

    private void type(S st, String fin, String punct) {
        if (st.orphan) {
            keepText(fin);
            return;
        }
        Cfg.fromAi = false;
        try { st.cb.onText(Cfg.finished(ctx, fin, punct), fin); }
        catch (Exception e) { st.log.error("OUTPUT", "متن ٹائپ کرتے ہوئے خرابی", e); }
    }

    /** No final result: what was already heard is not thrown away. */
    private void endWithoutResult(S st, int code) {
        if (st.partial != null) {
            st.log.add("SPEECH", AiLog.WARN, "آخری نتیجہ نہیں آیا (code " + code + ")، اب تک سنا ہوا متن استعمال ہوا");
            handleResults(st, java.util.Collections.singletonList(st.partial));
        } else fail(st, code);
    }

    // ================== Translation without AI ==================

    private static String baseOf(String lang) {
        if (lang == null) return "";
        int i = lang.indexOf('-');
        if (i < 0) i = lang.indexOf('_');
        return (i > 0 ? lang.substring(0, i) : lang).toLowerCase(java.util.Locale.ROOT);
    }

    private void warn(S st, String w) {
        if (st.orphan) return;
        try { st.cb.onWarning(w); } catch (Exception e) { }
    }

    private void deliverPlain(S st, String fin, boolean translated) {
        if (st.cancelled) return;
        translating.remove(st);
        if (cur == st) cur = null;
        Cues.play(ctx, Cues.DONE);
        type(st, fin, translated ? TextGuard.stopFor(Cfg.aiTargetCode(ctx)) : st.punct);
    }

    /** The phone's speech recognition gave the text of the spoken language: correct it from the dictionary, translate it, type it. */
    private void finishTranslated(final S st, final String heard) {
        String src = heard;
        try {
            Dict.ensure(ctx, st.mode);
            String res = Dict.apply(heard, st.recLang);
            if (res != null && !res.isEmpty()) src = res;
            logDict(st, heard, src);
        } catch (Exception e) { st.log.error("CORRECTION", "ڈکشنری correction ناکام", e); }
        translating.add(st);
        final String source = src;
        final String target = Cfg.aiTargetCode(ctx);
        final String spoken = Cfg.aiSpokenCode(ctx);
        if (target.isEmpty()) {
            st.log.translateFailed = true;
            st.log.add("TRANSLATE", AiLog.FAIL, "Translation آن ہے مگر ہدف زبان منتخب نہیں");
            warn(st, "Translation is on, but no language to type is chosen in Settings. Typing what you said");
            deliverPlain(st, source, false);
            return;
        }
        boolean same = target.equals(spoken)
                || (spoken.isEmpty() && !target.startsWith("pa") && baseOf(st.recLang).equals(target));
        if (same) {
            st.log.add("TRANSLATE", AiLog.INFO, "بولنے اور لکھنے کی زبان ایک ہے، ترجمے کی ضرورت نہیں");
            deliverPlain(st, source, false);
            return;
        }
        Cues.play(ctx, Cues.SEND);
        warn(st, "Translating");
        new Thread(new Runnable() {
            @Override public void run() {
                String out = null;
                String err = null;
                long t0 = now();
                try {
                    out = Translator.translate(source, target);
                    st.log.add("TRANSLATE", AiLog.OK, "translation service نے " + (now() - t0) + " ms میں جواب دیا: " + st.log.txt(source) + " → " + st.log.txt(out));
                } catch (Exception e) {
                    err = e.getMessage() == null ? "unknown error" : e.getMessage();
                    st.log.translateFailed = true;
                    st.log.add("TRANSLATE", AiLog.FAIL, (now() - t0) + " ms بعد ناکام: " + err);
                }
                final String fout = out;
                final String ferr = err;
                h.post(new Runnable() {
                    @Override public void run() {
                        if (st.cancelled) return;
                        if (fout == null) {
                            Cues.play(ctx, Cues.ERROR);
                            warn(st, "Translation failed: " + ferr + ". Typing what you said");
                            deliverPlain(st, source, false);
                        } else {
                            deliverPlain(st, fout, true);
                        }
                    }
                });
            }
        }).start();
    }

    private static void logDict(S st, String before, String after) {
        if (before.equals(after)) st.log.add("CORRECTION", AiLog.INFO, "ڈکشنری نے کچھ نہیں بدلا");
        else st.log.add("CORRECTION", AiLog.OK, "ڈکشنری کی تبدیلیاں: " + st.log.txt(LogCheck.changes(before, after)));
    }

    // ================== Google Gemini: record the voice, send it, get the text ==================

    static volatile String geminiErr = "";

    private void geminiFail(final S st, final int code) {
        h.post(new Runnable() {
            @Override public void run() {
                if (st.done) return;
                st.done = true;
                fail(st, code);
            }
        });
    }

    private void beginGemini(final S st) {
        st.ready = true;
        st.last = now();
        new Thread(new Runnable() {
            @Override public void run() { geminiWork(st); }
        }).start();
    }

    static byte[] wavOf(byte[] pcm, int rate) {
        int len = pcm.length;
        byte[] w = new byte[44 + len];
        int byteRate = rate * 2;
        byte[] hd = {
            'R', 'I', 'F', 'F', (byte) (36 + len), (byte) ((36 + len) >> 8), (byte) ((36 + len) >> 16), (byte) ((36 + len) >> 24),
            'W', 'A', 'V', 'E', 'f', 'm', 't', ' ', 16, 0, 0, 0, 1, 0, 1, 0,
            (byte) rate, (byte) (rate >> 8), (byte) (rate >> 16), (byte) (rate >> 24),
            (byte) byteRate, (byte) (byteRate >> 8), (byte) (byteRate >> 16), (byte) (byteRate >> 24),
            2, 0, 16, 0, 'd', 'a', 't', 'a', (byte) len, (byte) (len >> 8), (byte) (len >> 16), (byte) (len >> 24)
        };
        System.arraycopy(hd, 0, w, 0, 44);
        System.arraycopy(pcm, 0, w, 44, len);
        return w;
    }

    /** A faint recording is made louder (at most 30 times) so that the AI can hear it. */
    private static byte[] louder(byte[] pcm) {
        if (pcm == null || pcm.length < 2) return pcm;
        int peak = 1;
        for (int i = 0; i + 1 < pcm.length; i += 2) {
            int x = Math.abs((short) ((pcm[i] & 0xff) | (pcm[i + 1] << 8)));
            if (x > peak) peak = x;
        }
        if (peak >= 16000) return pcm;
        float gain = Math.min(30f, 20000f / peak);
        if (gain < 1.2f) return pcm;
        for (int i = 0; i + 1 < pcm.length; i += 2) {
            float y = ((short) ((pcm[i] & 0xff) | (pcm[i + 1] << 8))) * gain;
            if (y > 32767f) y = 32767f;
            if (y < -32768f) y = -32768f;
            short v = (short) y;
            pcm[i] = (byte) (v & 0xff);
            pcm[i + 1] = (byte) ((v >> 8) & 0xff);
        }
        return pcm;
    }

    /** Without Remove noise: from a little before the first sound to a little after the last one, or null. */
    private static byte[] trimmed(byte[] all, long firstVoice, long lastVoice) {
        if (firstVoice < 0) return null;
        int from = (int) Math.max(0, firstVoice - 19200) & ~1;
        int to = (int) Math.min(all.length, lastVoice + 38400) & ~1;
        return to > from ? java.util.Arrays.copyOfRange(all, from, to) : null;
    }

    /** Sends one part to the AI on a thread of its own, so that the microphone goes on being read. Parts keep their order. */
    private java.util.concurrent.Future<String> send(final S st, java.util.concurrent.ExecutorService sender,
            final byte[] pcm, final int rate, final boolean retry) {
        return sender.submit(new java.util.concurrent.Callable<String>() {
            @Override public String call() throws Exception {
                if (st.done) return "";             // cancelled: no request is spent
                AiLog.bind(st.log);
                st.log.add("SPEECH", AiLog.OK, "AI کو " + (pcm.length / (rate * 2 / 1000)) + " ms آواز بھیجی جا رہی ہے (" + (pcm.length / 1024) + " KB)");
                String spokenSel = Cfg.aiSpokenCode(ctx);
                String lang = spokenSel.isEmpty() ? Cfg.aiCode(ctx, st.mode) : spokenSel;
                try {
                    return AiClient.transcribe(ctx, wavOf(pcm, rate), lang);
                } catch (Exception e) {
                    if (!retry || st.done) throw e;
                    Thread.sleep(5000);             // one more try, so that a part of a long recording is not lost
                    return AiClient.transcribe(ctx, wavOf(pcm, rate), lang);
                }
            }
        });
    }

    private void geminiWork(final S st) {
        AiLog.bind(st.log);
        final int rate = SpeechGate.RATE;
        // Remove noise ON: only the human voice is kept (SpeechGate). OFF: everything the microphone hears is kept,
        // the faintest and slowest speech too, and it is made louder before it is sent.
        final boolean cleanVoice = Cfg.aiNoise(ctx);
        final boolean hard = cleanVoice && Cfg.aiNoiseLevel(ctx) == 1;
        SpeechGate gate = cleanVoice ? new SpeechGate(hard) : null;
        java.io.ByteArrayOutputStream raw = cleanVoice ? null : new java.io.ByteArrayOutputStream();
        double rawFloor = 200.0;
        final java.util.concurrent.ExecutorService sender = java.util.concurrent.Executors.newSingleThreadExecutor();
        final java.util.ArrayList<java.util.concurrent.Future<String>> parts = new java.util.ArrayList<>();
        // Remove noise off, silence timer only: {time, loudness} of the last 3 seconds
        java.util.ArrayDeque<double[]> recent = new java.util.ArrayDeque<>();
        long total = 0, firstVoice = -1, lastVoice = -1;
        if (Cfg.cuesMode(ctx) >= 2) {
            try { Thread.sleep(300); } catch (Exception e) { }   // let the start sound finish before recording
        }
        AudioRecord ar = null;
        android.media.audiofx.NoiseSuppressor ns = null;
        android.media.audiofx.AutomaticGainControl agc = null;
        try {
            int min = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
            if (min <= 0) min = 8192;
            // Hard judges the distance by loudness: this source normally has no automatic gain that would hide it
            ar = new AudioRecord(hard ? MediaRecorder.AudioSource.VOICE_RECOGNITION : MediaRecorder.AudioSource.MIC, rate, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, min * 4);
            if (ar.getState() != AudioRecord.STATE_INITIALIZED) {
                st.log.add("SPEECH", AiLog.FAIL, "microphone (AudioRecord) شروع نہیں ہوا");
                sender.shutdown();
                geminiFail(st, 9);
                return;
            }
            try {
                if (cleanVoice) {
                    // the phone's own noise remover, when the phone has one
                    if (android.media.audiofx.NoiseSuppressor.isAvailable()) {
                        ns = android.media.audiofx.NoiseSuppressor.create(ar.getAudioSessionId());
                    }
                } else if (android.media.audiofx.AutomaticGainControl.isAvailable()) {
                    // no filtering: the phone's automatic gain makes a faint voice louder
                    agc = android.media.audiofx.AutomaticGainControl.create(ar.getAudioSessionId());
                }
            } catch (Exception e) { }
            ar.startRecording();
            byte[] buf = new byte[4096];
            long t0 = now();
            long lastPost = 0;
            long partBytes = 0, pauseBytes = 0;
            // no time limit: it ends with Stop, or when the silence time is over
            while (!st.gStop && !st.done) {
                int n = ar.read(buf, 0, buf.length);
                if (n < 0) { st.log.add("SPEECH", AiLog.FAIL, "microphone پڑھتے ہوئے error " + n); break; }
                if (n == 0) continue;
                boolean voice;
                if (cleanVoice) {
                    // only a human voice counts as speech, noise of cars or a fan does not
                    voice = gate.feed(buf, n);
                } else {
                    raw.write(buf, 0, n);
                    total += n;
                    // any sound clearly above the quietest level of the place counts, so very soft speech is heard
                    double sum = 0;
                    int cnt = n / 2;
                    for (int i = 0; i + 1 < n; i += 2) {
                        double x = (short) ((buf[i] & 0xff) | (buf[i + 1] << 8));
                        sum += x * x;
                    }
                    double rms = Math.sqrt(sum / Math.max(1, cnt));
                    if (rms < rawFloor) rawFloor += (rms - rawFloor) * 0.3;
                    else rawFloor += (rms - rawFloor) * 0.002;
                    voice = rms > Math.max(rawFloor * 1.7, 12.0);
                    if (voice) {
                        if (firstVoice < 0) firstVoice = total - n;
                        lastVoice = total;
                    }
                    // The silence timer compares with the quietest moment of the last 3 seconds, so that a steady fan
                    // or traffic hum is learned quickly and the recording can stop. What is sent to the AI is not changed.
                    long at = now();
                    if (rms >= 1.0) recent.addLast(new double[]{at, rms});
                    while (!recent.isEmpty() && at - recent.peekFirst()[0] > 3000) recent.removeFirst();
                    double quiet = rms;
                    for (double[] r : recent) quiet = Math.min(quiet, r[1]);
                    voice = voice && rms > Math.max(quiet * 1.7, 12.0);
                }
                // A long recording goes to the AI in parts while it continues: after 100 seconds at the next pause of half a
                // second, and at 120 seconds in any case. Shorter recordings are sent in one piece.
                partBytes += n;
                pauseBytes = voice ? 0 : pauseBytes + n;
                if (partBytes >= 100L * rate * 2 && pauseBytes >= rate || partBytes >= 120L * rate * 2) {
                    byte[] part = cleanVoice ? gate.take() : trimmed(raw.toByteArray(), firstVoice, lastVoice);
                    if (part != null) parts.add(send(st, sender, louder(part), rate, true));
                    if (!cleanVoice) {
                        raw.reset();
                        total = 0;
                        firstVoice = -1;
                        lastVoice = -1;
                    }
                    partBytes = 0;
                    pauseBytes = 0;
                }
                if (voice && now() - lastPost > 150) {
                    lastPost = now();
                    h.post(new Runnable() {
                        @Override public void run() {
                            st.speech = true;
                            st.last = now();
                        }
                    });
                }
            }
        } catch (Exception e) {
            st.log.error("SPEECH", "ریکارڈنگ ناکام", e);
            if (parts.isEmpty()) {              // else: what was already recorded is still typed
                sender.shutdownNow();
                geminiFail(st, 3);
                return;
            }
        } finally {
            if (ns != null) {
                try { ns.release(); } catch (Exception e) { }
            }
            if (agc != null) {
                try { agc.release(); } catch (Exception e) { }
            }
            if (ar != null) {
                try { ar.stop(); } catch (Exception e) { }
                try { ar.release(); } catch (Exception e) { }
            }
        }
        st.finishing = true;
        // the last part (the whole recording, when it was short)
        byte[] pcm = cleanVoice ? gate.take() : trimmed(raw.toByteArray(), firstVoice, lastVoice);
        pcm = louder(pcm);
        if (st.done) {
            sender.shutdownNow();
            return;
        }
        if (st.log.stopped == 0) st.log.stopped = now();
        if (pcm == null && parts.isEmpty()) {
            sender.shutdown();
            st.log.add("SPEECH", AiLog.WARN, "ریکارڈنگ میں انسانی آواز نہیں ملی (remove noise = " + (cleanVoice ? (hard ? "Hard" : "Soft") : "آف") + ")، AI کو کچھ نہیں بھیجا گیا");
            geminiFail(st, hard ? 91 : 0);
            return;
        }
        if (!st.orphan) Cues.play(ctx, Cues.SEND);
        st.log.sent = now();
        if (pcm != null) parts.add(send(st, sender, pcm, rate, !parts.isEmpty()));
        sender.shutdown();
        StringBuilder joined = new StringBuilder();
        int failed = 0;
        String error = "";
        for (java.util.concurrent.Future<String> part : parts) {
            try {
                String t = part.get();
                if (t != null && !t.trim().isEmpty()) joined.append(joined.length() == 0 ? "" : " ").append(t.trim());
            } catch (Exception e) {
                failed++;
                Throwable why = e.getCause() != null ? e.getCause() : e;
                error = why.getMessage() == null ? "unknown error" : why.getMessage();
            }
        }
        if (failed > 0) {
            geminiErr = error;
            st.log.add("AI", AiLog.FAIL, failed + " / " + parts.size() + " حصے ناکام، " + (now() - st.log.sent) + " ms: " + error);
            if (joined.length() == 0) {
                geminiFail(st, 90);
                return;
            }
        }
        final String lost = failed == 0 ? "" : failed + " of " + parts.size() + " parts of the long recording could not be typed: " + error;
        String text = joined.toString();
        // AI mode: the AI does all correcting and emoji itself; the dictionary and emoji files are NOT used
        String whole = text == null ? "" : text.trim();
        final EmojiKeeper keep = new EmojiKeeper(whole);                // only so "stop recording" is found between emoji
        final String heardText = UiEcho.clean(keep.plain);
        final String typed = heardText.equals(keep.plain) ? whole : keep.putBack(heardText, new EmojiKeeper.Fix() {
            @Override public String apply(String s) { return s; }
        });
        long waited = now() - st.log.sent;
        st.log.add("TIME", waited > 8000 ? AiLog.WARN : AiLog.INFO, "AI کا جواب " + waited + " ms میں آیا" + (waited > 8000 ? " (تاخیر)" : ""));
        if (!typed.equals(whole)) st.log.add("CORRECTION", AiLog.INFO, "app نے screen reader کے الفاظ ہٹائے: " + st.log.txt(LogCheck.changes(whole, typed)));
        h.post(new Runnable() {
            @Override public void run() {
                if (st.done) {
                    st.log.add("OUTPUT", AiLog.WARN, "AI کا جواب آیا مگر ریکارڈنگ منسوخ ہو چکی تھی، ٹائپ نہیں ہوا");
                    return;
                }
                st.done = true;
                if (typed.isEmpty()) {
                    st.log.add("AI", AiLog.WARN, "AI نے خالی متن واپس کیا");
                    fail(st, 0);
                    return;
                }
                if (st.orphan) {
                    keepText(typed);
                    if (!lost.isEmpty()) say(lost);
                    return;
                }
                if (!lost.isEmpty()) warn(st, lost);
                Cfg.setLastHeard(ctx, heardText);
                final String fin = typed;
                if (cur == st) cur = null;
                Cues.play(ctx, Cues.DONE);
                st.log.fromAiText = true;
                Cfg.fromAi = true; try { st.cb.onText(!Cfg.addPunct(ctx) ? fin + Cfg.stopSuffix(ctx) : Cfg.decorate(ctx, fin) + (!Cfg.aiTargetCode(ctx).isEmpty() || TextGuard.endsSentence(fin) ? " " : "ur".equals(Cfg.kbRule(ctx)) && !fin.matches("(?s).*[\\u0600-\\u06FF].*") || "hi".equals(Cfg.kbRule(ctx)) && !fin.matches("(?s).*[\\u0900-\\u097F].*") ? ". " : Cfg.punctFor(ctx, st.mode)) + Cfg.stopSuffix(ctx), fin); } catch (Exception e) { st.log.error("OUTPUT", "متن ٹائپ کرتے ہوئے خرابی", e); }
            }
        });
    }

    static String errorText(int code) {
        switch (code) {
            case 0: return "No speech heard";
            case 9: return "Microphone permission is missing";
            case 90: return "AI: " + geminiErr;
            case 91: return "No speech near the phone. Hold the phone close to your mouth, or choose Soft noise removal";
            case 1:
            case 2: return "Network error. Speech recognition for this language may need internet";
            case 3: return "Audio error";
            case 5: return "The speech recognizer could not start";
            case 8: return "The speech recognizer is busy, try again";
            case 12:
            case 13: return "This language is not supported by the speech engine";
            default: return "Speech recognition error " + code;
        }
    }
}
