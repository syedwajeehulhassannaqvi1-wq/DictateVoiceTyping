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
        /** code 0 = nothing was said, otherwise the SpeechRecognizer error code */
        void onFail(int code);
        void onWarning(String warning);
    }

    private static final class S {
        volatile boolean done, gStop;
        boolean speech, stopping, ready, gemini;
        long last;
        SpeechRecognizer rec;
        Modes.Mode mode;
        Callback cb;
        long silenceMs;
    }

    private final Context ctx;
    private final Handler h = new Handler(Looper.getMainLooper());
    private S cur;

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
        cancel();
        String w = null;
        try { w = Dict.ensure(ctx, m); } catch (Exception e) { }
        if (w != null) cb.onWarning(w);
        final S st = new S();
        st.mode = m;
        st.cb = cb;
        st.silenceMs = Cfg.silence(ctx) * 1000L;
        st.last = now();
        cur = st;
        if (Cfg.geminiOn(ctx)) {
            if (!Cfg.aiReady(ctx)) cb.onWarning(Cfg.aiName(ctx) + " is chosen but its API key is not saved, using the phone's speech recognition");
            else st.gemini = true;
        }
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
        stopEngine(st);
    }

    void cancel() {
        S st = cur;
        cur = null;
        if (st != null) {
            st.done = true;
            st.gStop = true;
            destroy(st.rec);
            st.rec = null;
        }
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
                        st.done = true;
                        destroy(st.rec);
                        st.rec = null;
                        fail(st, 0);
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
        if (code != 0 && code != 6 && code != 7) Cues.play(ctx, Cues.ERROR);
        try { st.cb.onFail(code); } catch (Exception e) { }
    }

    // watches the silence time
    private void tick(final S st, Runnable self) {
        if (st.done) return;
        if (!st.stopping && (now() - st.last) >= st.silenceMs) {
            st.stopping = true;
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
            fail(st, 0);
            return;
        }
        h.postDelayed(new Runnable() {
            @Override public void run() { begin(st); }
        }, 150);
    }

    private void begin(final S st) {
        if (st.done) return;
        if (st.stopping) {
            st.done = true;
            return;
        }
        final SpeechRecognizer sr;
        try {
            sr = SpeechRecognizer.createSpeechRecognizer(ctx);
        } catch (Exception e) {
            st.done = true;
            fail(st, 5);
            return;
        }
        st.rec = sr;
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
            @Override public void onPartialResults(Bundle partialResults) { }
            @Override public void onEvent(int eventType, Bundle params) { }
            @Override public void onResults(Bundle results) {
                if (st.done || st.rec != sr) return;
                ArrayList<String> r = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if (r != null && r.size() > 0) {
                    st.done = true;
                    String heard = r.get(0);
                    Cfg.setLastHeard(ctx, heard);
                    String fin = heard;
                    try {
                        Dict.ensure(ctx, st.mode);
                        String res = Dict.apply(heard);
                        if (res != null && !res.isEmpty()) fin = res;
                    } catch (Exception e) { }
                    st.rec = null;
                    destroy(sr);
                    if (cur == st) cur = null;
                    Cues.play(ctx, Cues.DONE);
                try { st.cb.onText(Cfg.decorate(ctx, fin) + Cfg.punct(ctx, st.mode) + Cfg.stopSuffix(ctx), fin); } catch (Exception e) { }
                } else {
                    retryOrEnd(st);
                }
            }
            @Override public void onError(int err) {
                if (st.done || st.rec != sr) return;
                // 6 = no speech heard, 7 = nothing recognised
                if (err == SpeechRecognizer.ERROR_SPEECH_TIMEOUT || err == SpeechRecognizer.ERROR_NO_MATCH) {
                    retryOrEnd(st);
                } else {
                    st.done = true;
                    destroy(sr);
                    st.rec = null;
                    fail(st, err);
                }
            }
        });

        Intent in = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        in.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        in.putExtra(RecognizerIntent.EXTRA_LANGUAGE, Cfg.code(ctx, st.mode));
        in.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, ctx.getPackageName());
        // ask the speech engine to wait for the silence time too (some engines ignore this)
        in.putExtra("android.speech.extra.SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS", st.silenceMs);
        in.putExtra("android.speech.extra.SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS", st.silenceMs);
        try {
            sr.startListening(in);
        } catch (Exception e) {
            st.done = true;
            fail(st, 5);
        }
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

    private void geminiWork(final S st) {
        final int rate = SpeechGate.RATE;
        SpeechGate gate = new SpeechGate();
        if (Cfg.cuesMode(ctx) >= 2) {
            try { Thread.sleep(300); } catch (Exception e) { }   // let the start sound finish before recording
        }
        AudioRecord ar = null;
        android.media.audiofx.NoiseSuppressor ns = null;
        try {
            int min = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
            if (min <= 0) min = 8192;
            ar = new AudioRecord(MediaRecorder.AudioSource.MIC, rate, AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT, min * 4);
            if (ar.getState() != AudioRecord.STATE_INITIALIZED) {
                geminiFail(st, 9);
                return;
            }
            try {
                // the phone's own noise remover, when the phone has one
                if (android.media.audiofx.NoiseSuppressor.isAvailable()) {
                    ns = android.media.audiofx.NoiseSuppressor.create(ar.getAudioSessionId());
                }
            } catch (Exception e) { }
            ar.startRecording();
            byte[] buf = new byte[4096];
            long t0 = now();
            long lastPost = 0;
            while (!st.gStop && !st.done && (now() - t0) < 120000) {
                int n = ar.read(buf, 0, buf.length);
                if (n < 0) break;
                if (n == 0) continue;
                // only a human voice counts as speech, noise of cars or a fan does not
                boolean voice = gate.feed(buf, n);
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
            geminiFail(st, 3);
            return;
        } finally {
            if (ns != null) {
                try { ns.release(); } catch (Exception e) { }
            }
            if (ar != null) {
                try { ar.stop(); } catch (Exception e) { }
                try { ar.release(); } catch (Exception e) { }
            }
        }
        // only the parts with a human voice are kept and sent
        byte[] pcm = gate.speechPcm();
        if (st.done) return;
        if (pcm == null) {
            geminiFail(st, 0);
            return;
        }
        Cues.play(ctx, Cues.SEND);
        String text;
        try {
            String spokenSel = Cfg.aiSpokenCode(ctx);
            text = AiClient.transcribe(ctx, wavOf(pcm, rate), spokenSel.isEmpty() ? Cfg.code(ctx, st.mode) : spokenSel);
        } catch (Exception e) {
            geminiErr = e.getMessage() == null ? "unknown error" : e.getMessage();
            geminiFail(st, 90);
            return;
        }
        final String heardText = text == null ? "" : text.trim();
        h.post(new Runnable() {
            @Override public void run() {
                if (st.done) return;
                st.done = true;
                if (heardText.isEmpty()) {
                    fail(st, 0);
                    return;
                }
                Cfg.setLastHeard(ctx, heardText);
                String fin = heardText;
                try {
                    Dict.ensure(ctx, st.mode);
                    String res = Dict.apply(heardText);
                    if (res != null && !res.isEmpty()) fin = res;
                } catch (Exception e) { }
                if (cur == st) cur = null;
                Cues.play(ctx, Cues.DONE);
                try { st.cb.onText(Cfg.decorate(ctx, fin) + (Cfg.aiTargetCode(ctx).isEmpty() ? Cfg.punct(ctx, st.mode) : " ") + Cfg.stopSuffix(ctx), fin); } catch (Exception e) { }
            }
        });
    }

    static String errorText(int code) {
        switch (code) {
            case 0: return "No speech heard";
            case 9: return "Microphone permission is missing";
            case 90: return "AI: " + geminiErr;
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
