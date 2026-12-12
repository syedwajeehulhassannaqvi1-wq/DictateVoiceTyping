package com.wajeeh.dictate;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;

import java.util.ArrayList;

public class SettingsActivity extends Activity {

    private Spinner silenceSp;
    private CheckBox alwaysBox, speakBox, punctBox, emojiBox, pureBox, wrapStartBox, wrapEndBox, wrapEmojiBox, stopBox;
    private Spinner wrapStartSp, wrapEndSp, stopSp;
    private SeekBar gapBar, bottomBar;
    private TextView gapLabel, bottomLabel;
    private EditText folderBox;
    private final EditText[] codes = new EditText[Modes.ALL.length];
    private final EditText[] puncts = new EditText[Modes.ALL.length];

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setTitle("Settings");
        LinearLayout root = Ui.col(this);

        root.addView(Ui.text(this, "Stop listening after this many seconds without speech (1 to 30):"));
        ArrayList<String> vals = new ArrayList<>();
        for (int i = Cfg.SILENCE_MIN; i <= Cfg.SILENCE_MAX; i++) vals.add(String.valueOf(i));
        silenceSp = Ui.spinner(this, vals, Cfg.silence(this) - Cfg.SILENCE_MIN);
        root.addView(silenceSp);

        alwaysBox = Ui.check(this, "Always show the Dictate button (otherwise only when a typing field or the keyboard is open)", Cfg.showAlways(this));
        root.addView(alwaysBox);
        speakBox = Ui.check(this, "Read out the recognized text after typing", Cfg.speakResult(this));
        root.addView(speakBox);
        punctBox = Ui.check(this, "Add the full stop after the typed text", Cfg.addPunct(this));
        root.addView(punctBox);
        ArrayList<String> symNames = new ArrayList<>();
        for (String[] sy : Cfg.SYMBOLS) symNames.add(sy[1]);
        wrapStartBox = Ui.check(this, "Put a symbol at the START of every word (a space is still added between the words)", Cfg.wrapStartOn(this));
        root.addView(wrapStartBox);
        wrapStartSp = Ui.spinner(this, symNames, Cfg.symbolIndex(Cfg.wrapStart(this)));
        root.addView(wrapStartSp);
        wrapEndBox = Ui.check(this, "Put a symbol at the END of every word", Cfg.wrapEndOn(this));
        root.addView(wrapEndBox);
        wrapEndSp = Ui.spinner(this, symNames, Cfg.symbolIndex(Cfg.wrapEnd(this)));
        root.addView(wrapEndSp);
        wrapEmojiBox = Ui.check(this, "Also put these symbols on emoji (leave it off to keep emoji without symbols)", Cfg.wrapEmojiOn(this));
        root.addView(wrapEmojiBox);
        ArrayList<String> stopNames = new ArrayList<>();
        for (String[] sy : Cfg.STOP_SYMBOLS) stopNames.add(sy[1]);
        stopBox = Ui.check(this, "Put a symbol at the very end of the text when I stop the recording", Cfg.stopSymOn(this));
        root.addView(stopBox);
        stopSp = Ui.spinner(this, stopNames, Cfg.stopSymbolIndex(Cfg.stopSym(this)));
        root.addView(stopSp);
        emojiBox = Ui.check(this, "Use the emoji TXT file together with the dictionary in all three languages", Cfg.emojiOn(this));
        root.addView(emojiBox);
        pureBox = Ui.check(this, "Use the pure Urdu TXT file together with the Urdu + English dictionary (Urdu + English mode only)", Cfg.pureUrduOn(this));
        root.addView(pureBox);

        gapLabel = Ui.text(this, "");
        root.addView(gapLabel);
        gapBar = new SeekBar(this);
        gapBar.setMax(200);
        gapBar.setProgress(Cfg.kbGap(this));
        root.addView(gapBar);
        bottomLabel = Ui.text(this, "");
        root.addView(bottomLabel);
        bottomBar = new SeekBar(this);
        bottomBar.setMax(500);
        bottomBar.setProgress(Cfg.bottomOffset(this));
        root.addView(bottomBar);
        SeekBar.OnSeekBarChangeListener l = new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean u) { labels(); }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { }
        };
        gapBar.setOnSeekBarChangeListener(l);
        bottomBar.setOnSeekBarChangeListener(l);
        labels();

        root.addView(Ui.text(this, "Folder of the dictionary TXT files (leave it as it is to use the Dictate Voice Typing folder in Documents):"));
        folderBox = Ui.edit(this, Dict.DEFAULT_DIR);
        folderBox.setText(Cfg.dictFolder(this));
        root.addView(folderBox);

        for (int i = 0; i < Modes.ALL.length; i++) {
            Modes.Mode m = Modes.ALL[i];
            root.addView(Ui.text(this, m.label + ": speech recognition language code (for example " + m.code + ")"));
            codes[i] = Ui.edit(this, m.code);
            codes[i].setText(Cfg.code(this, m));
            root.addView(codes[i]);
            root.addView(Ui.text(this, m.label + ": text added after what you said"));
            puncts[i] = Ui.edit(this, "full stop");
            puncts[i].setText(Cfg.punct(this, m));
            root.addView(puncts[i]);
        }

        root.addView(Ui.button(this, "Save", new View.OnClickListener() {
            @Override public void onClick(View v) {
                save();
                Ui.say(SettingsActivity.this, "Saved");
                finish();
            }
        }));
        setContentView(Ui.scroll(root));
    }

    private void labels() {
        gapLabel.setText("Height above the keyboard: " + gapBar.getProgress() + " dp");
        bottomLabel.setText("Height from the bottom when the keyboard is closed: " + bottomBar.getProgress() + " dp");
    }

    private void save() {
        Cfg.setSilence(this, silenceSp.getSelectedItemPosition() + Cfg.SILENCE_MIN);
        Cfg.setShowAlways(this, alwaysBox.isChecked());
        Cfg.setSpeakResult(this, speakBox.isChecked());
        Cfg.setAddPunct(this, punctBox.isChecked());
        Cfg.setWrapStartOn(this, wrapStartBox.isChecked());
        Cfg.setWrapEmojiOn(this, wrapEmojiBox.isChecked());
        Cfg.setStopSymOn(this, stopBox.isChecked());
        Cfg.setStopSym(this, Cfg.STOP_SYMBOLS[stopSp.getSelectedItemPosition()][0]);
        Cfg.setWrapEndOn(this, wrapEndBox.isChecked());
        Cfg.setWrapStart(this, Cfg.SYMBOLS[wrapStartSp.getSelectedItemPosition()][0]);
        Cfg.setWrapEnd(this, Cfg.SYMBOLS[wrapEndSp.getSelectedItemPosition()][0]);
        if (pureBox.isChecked() != Cfg.pureUrduOn(this)) {
            Cfg.setPureUrduOn(this, pureBox.isChecked());
            Dict.invalidate();
        }
        if (emojiBox.isChecked() != Cfg.emojiOn(this)) {
            Cfg.setEmojiOn(this, emojiBox.isChecked());
            Dict.invalidate();
        }
        Cfg.setKbGap(this, gapBar.getProgress());
        Cfg.setBottomOffset(this, bottomBar.getProgress());
        String fo = folderBox.getText().toString().trim();
        if (!fo.equals(Cfg.dictFolder(this))) {
            Cfg.setDictFolder(this, fo.equals(Dict.DEFAULT_DIR) ? "" : fo);
            Dict.invalidate();
        }
        for (int i = 0; i < Modes.ALL.length; i++) {
            Cfg.setCode(this, Modes.ALL[i], codes[i].getText().toString());
            Cfg.setPunct(this, Modes.ALL[i], puncts[i].getText().toString());
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        save();
    }
}
