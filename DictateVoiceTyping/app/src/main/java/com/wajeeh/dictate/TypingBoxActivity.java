package com.wajeeh.dictate;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;

/** Typing box (used when no edit box is focused): type here or use Speak for voice typing. */
public class TypingBoxActivity extends Activity {

    private EditText box;
    private Button speakBtn, stopBtn;
    private VoiceEngine engine;
    private boolean pendingAuto = false;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Modes.Mode m = Modes.byId(Cfg.getLang(this));
        setTitle("Typing box - " + m.label);
        engine = new VoiceEngine(this);

        LinearLayout root = Ui.col(this);
        box = Ui.edit(this, "Type here, or use Speak for voice typing");
        box.setMinLines(3);
        String t = getIntent().getStringExtra("text");
        if (t != null) box.setText(t);
        root.addView(box);

        speakBtn = Ui.button(this, "Speak", new View.OnClickListener() {
            @Override public void onClick(View v) { startSpeak(); }
        });
        root.addView(speakBtn);
        stopBtn = Ui.button(this, "Stop Recording", new View.OnClickListener() {
            @Override public void onClick(View v) { engine.stop(); }
        });
        stopBtn.setVisibility(View.GONE);
        stopBtn.setKeepScreenOn(true);      // works only while the button is shown, that is while recording
        root.addView(stopBtn);
        root.addView(Ui.button(this, "Language", new View.OnClickListener() {
            @Override public void onClick(View v) { chooseLanguage(); }
        }));
        root.addView(Ui.button(this, "Add word to dictionary", new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(TypingBoxActivity.this, AddWordActivity.class)); }
        }));
        root.addView(Ui.button(this, "Search, edit and delete dictionary words", new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(TypingBoxActivity.this, DictSearchActivity.class)); }
        }));
        root.addView(Ui.button(this, "Settings", new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(TypingBoxActivity.this, SettingsActivity.class)); }
        }));
        root.addView(Ui.button(this, "Copy & close", new View.OnClickListener() {
            @Override public void onClick(View v) {
                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                cm.setPrimaryClip(ClipData.newPlainText("text", box.getText().toString()));
                finish();
            }
        }));
        root.addView(Ui.button(this, "Close", new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        }));
        setContentView(Ui.scroll(root));

        if (getIntent().getBooleanExtra("auto", false)) {
            pendingAuto = true;
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (pendingAuto) {
            pendingAuto = false;
            startSpeak();
        }
    }

    // like the "language" button of the Lua typing box: choose a language, then listening starts
    private void chooseLanguage() {
        if (engine.isListening()) engine.cancel();      // what was already said is kept in the Clipboard
        stopBtn.setVisibility(View.GONE);
        final java.util.List<String> labels = Modes.labels();
        new AlertDialog.Builder(this)
                .setTitle("Typing language")
                .setItems(labels.toArray(new String[0]), new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int which) {
                        Cfg.setLang(TypingBoxActivity.this, Modes.ALL[which].id);
                        // without Translation the chosen language must also be the one the phone listens for
                        if (!Cfg.geminiOn(TypingBoxActivity.this) && !Cfg.aiTranslate(TypingBoxActivity.this)) {
                            Cfg.setAiSpokenCode(TypingBoxActivity.this, "");
                            String out = Cfg.aiOutCode(TypingBoxActivity.this);
                            if (Modes.ALL[which].id.equals("english")) Cfg.setAiOutCode(TypingBoxActivity.this, "en");
                            else if (out.equals("en")) Cfg.setAiOutCode(TypingBoxActivity.this, "");
                        }
                        setTitle("Typing box - " + Modes.ALL[which].label);
                        startSpeak();
                    }
                })
                .setNegativeButton("Close", null)
                .show();
    }

    private void startSpeak() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            MicConsent.ask(this, 1);
            return;
        }
        if (engine.isFinishing()) {
            Ui.say(this, "Please wait, the last recording is still being typed");
            return;
        }
        if (engine.isListening()) return;
        Modes.Mode m = Modes.byId(Cfg.getLang(this));
        stopBtn.setVisibility(View.VISIBLE);
        Ui.say(this, "Listening, " + m.label);
        AiLog.from("Typing box (ایپ کے اندر)", false);
        engine.start(m, new VoiceEngine.Callback() {
            @Override public void onText(String withPunct, String raw) {
                stopBtn.setVisibility(View.GONE);
                String text = withPunct;
                text = VoiceOpts.format(TypingBoxActivity.this, text, Cfg.code(TypingBoxActivity.this, Modes.byId(Cfg.getLang(TypingBoxActivity.this))).split("[-_]")[0]);
                String cur = box.getText().toString();
                box.setText(cur + text);
                box.setSelection(box.getText().length());
                AiLog.Session log = AiLog.last();
                if (log != null) {
                    log.add("OUTPUT", AiLog.OK, "متن Typing box میں لکھا گیا: " + log.txt(text));
                    log.add("TIME", AiLog.INFO, "کل وقت " + (System.currentTimeMillis() - log.started) + " ms");
                    AiLog.checkResult(log, text);
                }
                if (Cfg.speakResult(TypingBoxActivity.this)) Ui.say(TypingBoxActivity.this, raw);
            }
            @Override public void onFail(int code) {
                stopBtn.setVisibility(View.GONE);
                Ui.say(TypingBoxActivity.this, VoiceEngine.errorText(code));
            }
            @Override public void onWarning(String w) {
                Ui.say(TypingBoxActivity.this, w);
            }
        });
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        super.onRequestPermissionsResult(code, perms, res);
        if (res.length > 0 && res[0] == PackageManager.PERMISSION_GRANTED) startSpeak();
    }

    @Override
    protected void onDestroy() {
        try { engine.cancel(); } catch (Exception e) { }
        super.onDestroy();
    }
}
