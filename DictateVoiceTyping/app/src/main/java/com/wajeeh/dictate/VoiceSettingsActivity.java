package com.wajeeh.dictate;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.widget.*;
import java.util.ArrayList;
import java.util.Arrays;

/** Voice Typing Settings. Every change is saved at once. */
public class VoiceSettingsActivity extends Activity {
    private LinearLayout col;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Style.window(this);
        LinearLayout page = Ui.col(this);
        col = Style.card(this, "Only with AI");
        page.addView(col);
        sw("Write English words in English (AI typing)", Cfg.aiStrictEnglish(this),
                on -> Cfg.p(this).edit().putBoolean("ai_strict_english", on).apply());
        opt("spelling", "Spelling and commas (AI typing)");
        opt("capitals", "Capital letters in names (AI typing)");
        opt("punct", "Auto punctuation (AI typing)");
        col = Style.card(this, "Only without AI and translation");
        page.addView(col);
        opt("live", "Live text while speaking");
        opt("alts", "Alternative results, choose another sentence");
        col = Style.card(this, "Writing (with or without AI)");
        page.addView(col);
        opt("keep_english", "Keep words like mobile in English letters");
        sw("End sentence when you pause (add full stop)", Cfg.addPunct(this), on -> Cfg.setAddPunct(this, on));
        label("English spelling");
        combo(Arrays.asList("No preference", "British English, Colour", "American English, Color"),
                VoiceOpts.p(this).getInt("vo_english", 0), i -> VoiceOpts.p(this).edit().putInt("vo_english", i).apply());
        opt("phone", "Phone number spacing");
        label("Phone number format");
        combo(Arrays.asList("Standard: 0311 6674054", "Two digits: 03 11 66 74 05 4", "Single digits: 0 3 1 1 6 6 7 4 0 5 4",
                "Zero and three: 0 311 6674054", "Zero, two and two: 0 31 16 67 40 54"),
                VoiceOpts.p(this).getInt("vo_phone_style", 0), i -> VoiceOpts.p(this).edit().putInt("vo_phone_style", i).apply());
        opt("lists", "Spoken lists, say number one, number two");
        opt("commands", "Voice commands");
        col.addView(Ui.button(this, "What you can say", v -> new android.app.AlertDialog.Builder(this)
                .setTitle("What you can say")
                .setMessage("Say a command alone, after turning Voice commands on.\n\n"
                        + "New line: goes to the next line.\nNew paragraph: leaves an empty line.\n"
                        + "Delete word: removes the word before the cursor.\nDelete last sentence: removes the sentence before the cursor.\n"
                        + "Select all: selects all the text.\nUndo: removes the last dictated text.\n"
                        + "Stop dictation: ends without typing.\n\nWith Spoken lists on: say number one ..., number two ...")
                .setPositiveButton("OK", null).show()));
        col = Style.card(this, "Stopping and sound");
        page.addView(col);
        sw("Stop after silence", VoiceOpts.p(this).getBoolean("vo_stop_silence", true),
                on -> VoiceOpts.p(this).edit().putBoolean("vo_stop_silence", on).apply());
        label("Seconds of silence");
        ArrayList<String> secs = new ArrayList<>();
        for (int i = Cfg.SILENCE_MIN; i <= Cfg.SILENCE_MAX; i++) secs.add(String.valueOf(i));
        combo(secs, Cfg.silence(this) - Cfg.SILENCE_MIN, i -> Cfg.setSilence(this, i + Cfg.SILENCE_MIN));
        opt("sound", "Sound after each sentence");
        Style.apply(page);
        setContentView(Ui.scroll(page));
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (Cfg.autoBackup(this) && Dict.usingMainFolder(this)) {
            try { Backup.save(this); } catch (Exception e) { }
        }
    }

    private interface Flag { void set(boolean on); }
    private interface Pick { void set(int i); }

    private void sw(String name, boolean on, Flag f) {
        CheckBox box = Ui.check(this, name, on);
        box.setOnCheckedChangeListener((v, x) -> f.set(x));
        col.addView(box);
    }

    private void opt(String key, String name) {
        sw(name, VoiceOpts.on(this, key), on -> VoiceOpts.p(this).edit().putBoolean("vo_" + key, on).apply());
    }

    private TextView lastLabel;

    private void label(String t) {
        lastLabel = Ui.text(this, t);
        col.addView(lastLabel);
    }

    private void combo(java.util.List<String> items, int sel, Pick pick) {
        Spinner s = Ui.spinner(this, items, sel);
        s.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> a, View v, int i, long id) { pick.set(i); }
            @Override public void onNothingSelected(AdapterView<?> a) { }
        });
        s.setId(View.generateViewId());
        if (lastLabel != null) lastLabel.setLabelFor(s.getId());
        col.addView(s);
    }
}
