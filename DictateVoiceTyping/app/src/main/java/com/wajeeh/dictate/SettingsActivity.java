package com.wajeeh.dictate;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;

import java.util.ArrayList;

public class SettingsActivity extends Activity {

    private CheckBox englishBox;
    private CheckBox speakBox, punctBox, emojiBox, pureBox, wrapStartBox, wrapEndBox, wrapEmojiBox, stopBox;
    private Spinner wrapStartSp, wrapEndSp, stopSp;
    private EditText folderBox;
    private CheckBox geminiBox;
    private Spinner providerSp;
    private EditText groqKeyBox, orKeyBox, instrBox, promptBox;
    private CheckBox noiseBox, promptOnBox;
    private EditText geminiLimitBox;
    private LinearLayout gemBox, groqBox, orBox;                 // only the box of the chosen AI is shown
    private final Spinner[] modelSp = new Spinner[3];
    private final String[][] modelIds = new String[3][];
    private final boolean[] modelBusy = new boolean[3];
    private CheckBox fixBox, numbersBox, backupBox, translateBox, mixedBox;
    private android.widget.Spinner otherSp;
    private boolean outListOn;
    private CheckBox aiEmojiBox, aiSymbolBox, logBox, logTextBox;
    private LinearLayout mainPage, aiPage;
    private android.widget.ScrollView scroller;
    private boolean saving;             // our own save is running: the screen must not be changed from the half saved values
    private android.content.SharedPreferences.OnSharedPreferenceChangeListener watcher;    // kept here, or Android forgets it
    private Spinner outSp, spokenSp, styleSp, cuesSp;
    private final EditText[] keyBoxes = new EditText[Cfg.GEMINI_KEYS];
    private final EditText[] codes = new EditText[Modes.ALL.length];
    private final EditText[] puncts = new EditText[Modes.ALL.length];

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setTitle("Settings");
        LinearLayout root = Ui.col(this);
        // Two folded groups: everything that belongs to the AI, and everything that works without AI. Every control still exists
        // and is saved as before; a folded group only hides its controls until its button is pressed.
        final LinearLayout ai = vbox();
        final LinearLayout gen = vbox();

        gen.addView(Ui.text(this, "--- Keyboards ---"));
        gen.addView(Ui.button(this, "My keyboards (turn each one on or off)", new View.OnClickListener() {
            @Override public void onClick(View v) { showKeyboards(); }
        }));

        speakBox = Ui.check(this, "Read out the recognized text after typing", Cfg.speakResult(this));
        gen.addView(speakBox);
        ArrayList<String> symNames = new ArrayList<>();
        for (String[] sy : Cfg.SYMBOLS) symNames.add(sy[1]);
        wrapStartBox = Ui.check(this, "Put a symbol at the START of every word, only when AI is off (a space is still added between the words)", Cfg.wrapStartOn(this));
        gen.addView(wrapStartBox);
        wrapStartSp = Ui.spinner(this, symNames, Cfg.symbolIndex(Cfg.wrapStart(this)));
        gen.addView(wrapStartSp);
        wrapEndBox = Ui.check(this, "Put a symbol at the END of every word, only when AI is off", Cfg.wrapEndOn(this));
        gen.addView(wrapEndBox);
        wrapEndSp = Ui.spinner(this, symNames, Cfg.symbolIndex(Cfg.wrapEnd(this)));
        gen.addView(wrapEndSp);
        wrapEmojiBox = Ui.check(this, "Also put these symbols on emoji (leave it off to keep emoji without symbols)", Cfg.wrapEmojiOn(this));
        gen.addView(wrapEmojiBox);
        ArrayList<String> stopNames = new ArrayList<>();
        for (String[] sy : Cfg.STOP_SYMBOLS) stopNames.add(sy[1]);
        stopBox = Ui.check(this, "Put a symbol at the very end of the text when I stop the recording", Cfg.stopSymOn(this));
        gen.addView(stopBox);
        stopSp = Ui.spinner(this, stopNames, Cfg.stopSymbolIndex(Cfg.stopSym(this)));
        gen.addView(stopSp);
        geminiBox = Ui.check(this, "AI (same as the AI check box on the keyboard): the voice is sent to the AI chosen below, needs internet and its API key. Off: the phone's own speech recognition is used and no AI is called", Cfg.geminiOn(this));
        ai.addView(geminiBox);
        ai.addView(Ui.text(this, "AI to type with:"));
        providerSp = Ui.spinner(this, java.util.Arrays.asList(Cfg.AI_NAMES), Cfg.aiProvider(this));
        ai.addView(providerSp);
        ai.addView(Ui.text(this, "Below you see only the model and the API keys of the AI chosen here. What you choose is saved and stays."));
        providerSp.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> parent, View view, int pos, long id) {
                Cfg.setAiProvider(SettingsActivity.this, pos);
                showProvider(pos);
                autoFetch(pos);
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) { }
        });

        gemBox = vbox();
        gemBox.addView(Ui.text(this, "--- Google Gemini ---"));
        gemBox.addView(Ui.button(this, "Make a Gemini API key (opens Google)", opener("https://aistudio.google.com/app/apikey")));
        gemBox.addView(Ui.text(this, "Gemini model (all the models that Google offers online for your key; the one you choose is saved):"));
        modelSp[0] = modelSpinner(0);
        gemBox.addView(modelSp[0]);
        gemBox.addView(Ui.button(this, "Fetch online models (Gemini)", fetchClick(0)));
        gemBox.addView(savedBox(0));
        gemBox.addView(Ui.text(this, "Gemini API keys (up to 7). When one key has no limit left, the next key is used by itself:"));
        for (int i = 0; i < Cfg.GEMINI_KEYS; i++) {
            keyBoxes[i] = Ui.edit(this, "Gemini API key " + (i + 1));
            keyBoxes[i].setText(Cfg.geminiKey(this, i));
            gemBox.addView(keyBoxes[i]);
        }
        gemBox.addView(Ui.button(this, "Test the Gemini keys", tester(0)));
        ai.addView(gemBox);

        groqBox = vbox();
        groqBox.addView(Ui.text(this, "--- Groq (Whisper speech to text, free) ---"));
        groqBox.addView(Ui.button(this, "Make a Groq API key (opens Groq)", opener("https://console.groq.com/keys")));
        groqBox.addView(Ui.text(this, "Groq model (the speech models that Groq offers online; the one you choose is saved):"));
        modelSp[1] = modelSpinner(1);
        groqBox.addView(modelSp[1]);
        groqBox.addView(Ui.button(this, "Fetch online models (Groq)", fetchClick(1)));
        groqBox.addView(savedBox(1));
        groqKeyBox = Ui.edit(this, "Groq API key");
        groqKeyBox.setText(Cfg.groqKey(this));
        groqBox.addView(groqKeyBox);
        groqBox.addView(Ui.button(this, "Test the Groq key", tester(1)));
        ai.addView(groqBox);

        orBox = vbox();
        orBox.addView(Ui.text(this, "--- OpenRouter ---"));
        orBox.addView(Ui.button(this, "Make an OpenRouter API key (opens OpenRouter)", opener("https://openrouter.ai/settings/keys")));
        orBox.addView(Ui.text(this, "OpenRouter model (press Fetch online models to tick free models; auto then tries your ticked voice models one by one; free models have a small daily limit):"));
        modelSp[2] = modelSpinner(2);
        orBox.addView(modelSp[2]);
        orBox.addView(Ui.button(this, "Fetch online models (OpenRouter)", fetchClick(2)));
        orBox.addView(savedBox(2));
        orKeyBox = Ui.edit(this, "OpenRouter API key");
        orKeyBox.setText(Cfg.orKey(this));
        orBox.addView(orKeyBox);
        orBox.addView(Ui.button(this, "Test the OpenRouter key", tester(2)));
        ai.addView(orBox);
        showProvider(Cfg.aiProvider(this));

        ai.addView(Ui.text(this, "--- The voice sent to the AI ---"));
        noiseBox = Ui.check(this, "Remove noise (same as the noise check box on the keyboard): checked, only the human voice is sent to the AI and noise of a fan or traffic is thrown away. Unchecked, everything the microphone hears is sent, even the faintest and slowest speech, and it is made louder", Cfg.aiNoise(this));
        ai.addView(noiseBox);

        ai.addView(Ui.text(this, "--- Translation and how the AI writes your words ---"));
        fixBox = Ui.check(this, "Fix spelling, grammar and punctuation. Unchecked: your grammar and words are typed as you said them (a translation is always corrected)", Cfg.aiFix(this));
        ai.addView(fixBox);
        mixedBox = Ui.check(this, "Mixed language recognition (AI only): every spoken word is typed in its own language and script. Unchecked, together with Strict English unchecked: everything is typed in the alphabet of the keyboard", Cfg.aiMixed(this));
        ai.addView(mixedBox);
        englishBox = Ui.check(this, "Strict: English words are always typed in English letters, in every language (AI only, not with Translation)", Cfg.aiStrictEnglish(this));
        englishBox.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean on) {
                Cfg.setAiStrictEnglish(SettingsActivity.this, on);       // saved at once
            }
        });
        ai.addView(englishBox);
        ai.addView(Ui.text(this, "The other language I mix in:"));
        otherSp = Ui.spinner(this, java.util.Arrays.asList(MixedText.NAMES), Cfg.indexOf(MixedText.CODES, Cfg.aiOtherLang(this)));
        ai.addView(otherSp);
        translateBox = Ui.check(this, "Translation (same as the Translation check box on the keyboard): what I speak is translated into the language chosen in the second box. Works with AI on (by the AI) and with AI off (by a plain translation service, needs internet). Unchecked: I type in the language I speak", Cfg.aiTranslate(this));
        ai.addView(translateBox);
        ai.addView(Ui.text(this, "Language I speak:"));
        spokenSp = Ui.spinner(this, java.util.Arrays.asList(Cfg.SPOKEN_NAMES), Cfg.indexOf(Cfg.SPOKEN_CODES, Cfg.aiSpokenCode(this)));
        ai.addView(spokenSp);
        ai.addView(Ui.text(this, "Language to type:"));
        outSp = Ui.spinner(this, java.util.Arrays.asList(Cfg.LANG_NAMES), 0);
        outListOn = translateBox.isChecked();
        fillOutSpinner(outListOn, Cfg.aiOutCode(this));
        ai.addView(outSp);
        ai.addView(Ui.text(this, "Translation unchecked: the text is typed in the language chosen in the first box. Here only Roman Urdu (when you speak Urdu, AI on) and the two Punjabi choices count. Translation checked: choose the language the text is translated into (Roman Urdu is not used then). Without AI, Punjabi in the Shahmukhi script and Roman Urdu can not be the language to type."));
        translateBox.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(android.widget.CompoundButton btn, boolean checked) {
                String keep = currentOutCode();
                outListOn = checked;
                fillOutSpinner(checked, keep);
            }
        });
        aiEmojiBox = Ui.check(this, "AI emoji (turns AI on)", Cfg.aiEmoji(this));
        aiEmojiBox.setOnCheckedChangeListener((btn, on) -> {
            if (on == Cfg.aiEmoji(this)) return;           // only the screen catching up with a saved value
            Cfg.setAiEmoji(this, on);                            // saved at once, as on the keyboard
            if (on) turnAiOn();
        });
        ai.addView(aiEmojiBox);
        aiSymbolBox = Ui.check(this, "AI beautify with symbols (turns AI on)", Cfg.aiSymbols(this));
        aiSymbolBox.setOnCheckedChangeListener((btn, on) -> {
            if (on == Cfg.aiSymbols(this)) return;           // only the screen catching up with a saved value
            Cfg.setAiSymbols(this, on);
            if (on) turnAiOn();
        });
        ai.addView(aiSymbolBox);
        ai.addView(Ui.text(this, "Style:"));
        styleSp = Ui.spinner(this, java.util.Arrays.asList(Cfg.STYLE_NAMES), Cfg.aiStyle(this));
        ai.addView(styleSp);
        numbersBox = Ui.check(this, "Write numbers and dates as digits (five hundred = 500, fifteenth December = 15 December)", Cfg.aiNumbers(this));
        ai.addView(numbersBox);
        ai.addView(Ui.text(this, "My own instruction for the AI (optional), for example: always write numbers in digits"));
        instrBox = Ui.edit(this, "My own instruction");
        instrBox.setText(Cfg.aiInstr(this));
        ai.addView(instrBox);
        promptOnBox = Ui.check(this, "Use my own prompt (same as the prompt check box on the keyboard): the text below becomes THE prompt of the AI. The writing options above (fix, translation, style, numbers, my own instruction) are then not used. Unchecked: the normal options are used", Cfg.aiPromptOn(this));
        ai.addView(promptOnBox);
        promptBox = Ui.edit(this, "Write my own prompt here, for example: Write what I say as a polite email in English");
        promptBox.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        promptBox.setMinLines(5);
        promptBox.setGravity(android.view.Gravity.TOP);
        promptBox.setText(Cfg.aiPromptText(this));
        ai.addView(promptBox);

        ai.addView(Ui.text(this, "--- Gemini keys ---"));
        gemBox.addView(Ui.button(this, "Show Gemini key status (today)", keyStatus()));
        ai.addView(Ui.text(this, "--- What every AI key has used, and what is left ---"));
        gemBox.addView(Ui.text(this, "Daily request limit of ONE Gemini key (optional, 0 = unknown). Google does not tell what is left, so with this number the report counts what is left:"));
        geminiLimitBox = Ui.edit(this, "0");
        geminiLimitBox.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        geminiLimitBox.setText(String.valueOf(Cfg.geminiDailyLimit(this)));
        gemBox.addView(geminiLimitBox);
        ai.addView(Ui.button(this, "AI usage and credits (every key of every AI)", usageReport()));

        // the logs: both check boxes are saved as soon as they are changed
        logBox = Ui.check(this, "Keep logs of voice and AI typing (to find what works and what fails)", AiLog.enabled(this));
        logBox.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean on) {
                AiLog.setEnabled(SettingsActivity.this, on);
            }
        });
        ai.addView(logBox);
        logTextBox = Ui.check(this, "Also write the spoken and typed words in the logs (stays on this phone; never for password boxes)", AiLog.saveText(this));
        logTextBox.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean on) {
                AiLog.setSaveText(SettingsActivity.this, on);
            }
        });
        ai.addView(logTextBox);
        ai.addView(Ui.button(this, "Open the AI typing logs", new View.OnClickListener() {
            @Override public void onClick(View v) {
                startActivity(new android.content.Intent(SettingsActivity.this, LogActivity.class));
            }
        }));

        gen.addView(Ui.text(this, "--- Sound / vibration at each step (recording starts, sent to the AI, text written, problem) ---"));
        cuesSp = Ui.spinner(this, java.util.Arrays.asList(Cfg.CUE_NAMES), Cfg.cuesMode(this));
        gen.addView(cuesSp);

        gen.addView(Ui.text(this, "--- Backup of the settings and API keys ---"));
        backupBox = Ui.check(this, "Keep a backup file in the dictionary folder, saved every time I press Save. A new install takes it back by itself (the file holds your API keys, keep it private)", Cfg.autoBackup(this));
        gen.addView(backupBox);
        gen.addView(Ui.button(this, "Choose the backup folder. Now: " + Backup.where(this), v ->
            startActivityForResult(new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT_TREE), 7003)));
        gen.addView(Ui.button(this, "Save a backup now", new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    saveSettingsNow();
                    Backup.release(SettingsActivity.this);
                    Backup.save(SettingsActivity.this);
                    Ui.say(SettingsActivity.this, "Backup saved in " + Backup.where(SettingsActivity.this));
                } catch (Exception e) {
                    Ui.say(SettingsActivity.this, "Could not save the backup: " + e.getMessage());
                }
            }
        }));
        gen.addView(Ui.button(this, "Restore the settings from the backup", new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    int n = Backup.restore(SettingsActivity.this);
                    reload(n);
                } catch (Exception e) {
                    Ui.say(SettingsActivity.this, "Could not restore: " + e.getMessage());
                }
            }
        }));

        gen.addView(Ui.button(this, "Save a backup to a place I choose (holds your API keys)", v -> {
            saveSettingsNow();
            startActivityForResult(new android.content.Intent(android.content.Intent.ACTION_CREATE_DOCUMENT)
                    .addCategory(android.content.Intent.CATEGORY_OPENABLE).setType("application/json")
                    .putExtra(android.content.Intent.EXTRA_TITLE, Backup.FILE), 7001);
        }));
        gen.addView(Ui.button(this, "Restore from a file I choose", v ->
            startActivityForResult(new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(android.content.Intent.CATEGORY_OPENABLE).setType("*/*"), 7002)));
        gen.addView(Ui.button(this, "Undo the last restore", v -> {
            try { reload(Backup.restore(this, Backup.undoFile(this))); }
            catch (Exception e) { Ui.say(this, "Nothing to undo: " + e.getMessage()); }
        }));

        emojiBox = Ui.check(this, "Use the emoji TXT file together with the dictionary in all three languages", Cfg.emojiOn(this));
        gen.addView(emojiBox);
        pureBox = Ui.check(this, "Use the pure Urdu TXT file together with the Urdu + English dictionary (Urdu + English mode only)", Cfg.pureUrduOn(this));
        gen.addView(pureBox);

        gen.addView(Ui.text(this, "Folder of the dictionary TXT files (leave it as it is to use the Dictate Voice Typing folder in Documents):"));
        folderBox = Ui.edit(this, Dict.DEFAULT_DIR);
        folderBox.setText(Cfg.dictFolder(this));
        gen.addView(folderBox);

        for (int i = 0; i < Modes.ALL.length; i++) {
            Modes.Mode m = Modes.ALL[i];
            gen.addView(Ui.text(this, m.label + ": speech recognition language code (for example " + m.code + ")"));
            codes[i] = Ui.edit(this, m.code);
            codes[i].setText(Cfg.code(this, m));
            gen.addView(codes[i]);
            gen.addView(Ui.text(this, m.label + ": text added after what you said"));
            puncts[i] = Ui.edit(this, "full stop");
            puncts[i].setText(Cfg.punct(this, m));
            gen.addView(puncts[i]);
        }

        root.addView(Ui.button(this, "Share logs", new View.OnClickListener() {
            @Override public void onClick(View v) { shareLogs(); }
        }));
        root.addView(Ui.button(this, "Logs (open and read)", new View.OnClickListener() {
            @Override public void onClick(View v) {
                startActivity(new android.content.Intent(SettingsActivity.this, LogActivity.class));
            }
        }));
        try {
            AiLog.saveTxt(this);        // the TXT file is in the folder from the first time Settings is opened
        } catch (Exception e) { }
        root.addView(Ui.button(this, "Voice Typing Settings", v -> startActivity(new android.content.Intent(this, VoiceSettingsActivity.class))));
        Button aiOpen = Ui.button(this, "AI", v -> showAiPage(true));
        aiOpen.setTextSize(18);
        aiOpen.setContentDescription("AI settings. Opens the page with all AI check boxes and choices");
        root.addView(aiOpen);
        root.addView(groupButton("General settings (without AI)", "General settings without AI: my keyboards, silence time, symbols, full stop, sound and vibration, backup, dictionary and emoji files, language codes", gen));
        root.addView(gen);
        root.addView(Ui.button(this, "Save", new View.OnClickListener() {
            @Override public void onClick(View v) {
                save();
                Ui.say(SettingsActivity.this, "Saved");
                finish();
            }
        }));
        mainPage = root;
        aiPage = Ui.col(this);
        aiPage.addView(Ui.button(this, "Back", v -> showAiPage(false)));
        aiPage.addView(ai);
        aiPage.addView(Ui.button(this, "Back", v -> showAiPage(false)));
        aiPage.setVisibility(View.GONE);
        LinearLayout pages = vbox();
        pages.addView(mainPage);
        pages.addView(aiPage);
        scroller = Ui.scroll(pages);
        setContentView(scroller);
        watchAiSettings();
        if (b != null ? b.getBoolean("ai_open") : getIntent().getBooleanExtra("open_ai", false)) showAiPage(true);
    }

    /** The AI settings are a page of their own, left with a Back button. */
    private void showAiPage(boolean on) {
        if (!on) save();
        aiPage.setVisibility(on ? View.VISIBLE : View.GONE);
        mainPage.setVisibility(on ? View.GONE : View.VISIBLE);
        setTitle(on ? "AI settings" : "Settings");
        scroller.scrollTo(0, 0);
    }

    @Override
    public void onBackPressed() {
        if (aiPage != null && aiPage.getVisibility() == View.VISIBLE) showAiPage(false);
        else super.onBackPressed();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putBoolean("ai_open", aiPage != null && aiPage.getVisibility() == View.VISIBLE);
    }

    @Override
    protected void onDestroy() {
        if (watcher != null) Cfg.p(this).unregisterOnSharedPreferenceChangeListener(watcher);
        super.onDestroy();
    }

    private void turnAiOn() {
        Cfg.setAiOn(this, true);
        if (geminiBox != null) geminiBox.setChecked(true);
    }

    /**
     * The keyboard can be used on this very screen. What is changed on its AI page is shown here at once, so that leaving this
     * screen never saves an old choice over the new one.
     */
    private void watchAiSettings() {
        watcher = (prefs, key) -> {
            if (saving || key == null) return;
            switch (key) {
                case "gemini_on": geminiBox.setChecked(Cfg.geminiOn(this)); break;
                case "ai_provider": providerSp.setSelection(Cfg.aiProvider(this)); break;
                case "gemini_model": fillModels(0); break;
                case "groq_model": fillModels(1); break;
                case "or_model": fillModels(2); break;
                case "ai_noise": noiseBox.setChecked(Cfg.aiNoise(this)); break;
                case "ai_grammar": fixBox.setChecked(Cfg.aiFix(this)); break;
                case "ai_mixed": mixedBox.setChecked(Cfg.aiMixed(this)); break;
                case "ai_other_lang": otherSp.setSelection(Cfg.indexOf(MixedText.CODES, Cfg.aiOtherLang(this))); break;
                case "ai_strict_english": englishBox.setChecked(Cfg.aiStrictEnglish(this)); break;
                case "ai_translate": translateBox.setChecked(Cfg.aiTranslate(this)); break;
                case "ai_spoken": spokenSp.setSelection(Cfg.indexOf(Cfg.SPOKEN_CODES, Cfg.aiSpokenRaw(this))); break;
                case "ai_out_lang": fillOutSpinner(translateBox.isChecked(), Cfg.aiOutCode(this)); break;
                case "ai_style": styleSp.setSelection(Cfg.aiStyle(this)); break;
                case "ai_numbers": numbersBox.setChecked(Cfg.aiNumbers(this)); break;
                case "ai_emoji": aiEmojiBox.setChecked(Cfg.aiEmoji(this)); break;
                case "ai_symbols": aiSymbolBox.setChecked(Cfg.aiSymbols(this)); break;
                case "ai_prompt_on": promptOnBox.setChecked(Cfg.aiPromptOn(this)); break;
                case "log_on": logBox.setChecked(AiLog.enabled(this)); break;
                case "log_text": logTextBox.setChecked(AiLog.saveText(this)); break;
                default: break;
            }
        };
        Cfg.p(this).registerOnSharedPreferenceChangeListener(watcher);
    }

    /** Sends the log TXT file to the app the person chooses (WhatsApp, email, Drive ...). */
    private void shareLogs() {
        try {
            if (AiLog.read(this).isEmpty()) {
                Ui.say(this, "There are no logs yet. Type once with your voice, then share");
                return;
            }
            AiLog.prepareShare(this);
            try { AiLog.saveTxt(this); } catch (Exception e) { }
            android.content.Intent i = new android.content.Intent(android.content.Intent.ACTION_SEND);
            i.setType("text/plain");
            i.putExtra(android.content.Intent.EXTRA_STREAM, LogProvider.URI);
            i.setClipData(android.content.ClipData.newRawUri(AiLog.TXT_NAME, LogProvider.URI));
            i.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
            android.content.Intent chooser = android.content.Intent.createChooser(i, "Share logs");
            chooser.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(chooser);
        } catch (Exception e) {
            Ui.say(this, "Could not share the logs: " + e.getMessage());
        }
    }

    /** Only the keyboards of this app, each with a check box. Every tick is saved at once. */
    private void showKeyboards() {
        final String[] ids = DictateIME.keyboardIds();
        final String[] names = DictateIME.keyboardNames();
        final boolean[] on = new boolean[ids.length];
        String off = Cfg.p(this).getString(Keyboards.KEY, "");
        for (int i = 0; i < ids.length; i++) on[i] = Keyboards.isOn(off, ids[i]);
        new android.app.AlertDialog.Builder(this)
                .setTitle("My keyboards")
                .setMultiChoiceItems(names, on, new android.content.DialogInterface.OnMultiChoiceClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int which, boolean checked) {
                        String now = Keyboards.set(Cfg.p(SettingsActivity.this).getString(Keyboards.KEY, ""), ids[which], checked);
                        boolean any = false;
                        for (String id : ids) any |= Keyboards.isOn(now, id);
                        if (!any) {                    // the last keyboard stays on, else nothing could be typed
                            on[which] = true;
                            ((android.app.AlertDialog) d).getListView().setItemChecked(which, true);
                            Ui.say(SettingsActivity.this, "At least one keyboard must stay on");
                            return;
                        }
                        Cfg.p(SettingsActivity.this).edit().putString(Keyboards.KEY, now).apply();
                    }
                })
                .setPositiveButton("Close", null)
                .show();
    }

    /** A button that opens and closes one group of settings; the screen reader is told whether the group is open. */
    private Button groupButton(final String title, final String about, final LinearLayout group) {
        final Button b = Ui.button(this, title + "  (tap to open)", null);
        b.setTextSize(18);
        b.setContentDescription(title + ", closed. " + about + ". Double tap to open");
        group.setVisibility(View.GONE);
        b.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                boolean open = group.getVisibility() != View.VISIBLE;
                group.setVisibility(open ? View.VISIBLE : View.GONE);
                b.setText(title + (open ? "  (tap to close)" : "  (tap to open)"));
                b.setContentDescription(title + (open ? ", open. Double tap to close" : ", closed. " + about + ". Double tap to open"));
                Ui.say(SettingsActivity.this, title + (open ? " open" : " closed"));
            }
        });
        return b;
    }

    private boolean restored;           // the screen still shows the old values: they must not be saved over the restored ones

    private void reload(int n) {
        restored = true;
        Ui.say(this, n + " settings restored");
        recreate();
    }

    @Override
    protected void onActivityResult(int request, int result, android.content.Intent data) {
        super.onActivityResult(request, result, data);
        if (request == 7003 && result == RESULT_OK && data != null && data.getData() != null) {
            try {
                boolean has = Backup.setTree(this, data.getData());
                if (!has) Backup.save(this);
                AiLog.event(this, "BACKUP", AiLog.OK, "بیک اپ فولڈر چنا گیا: " + Backup.where(this));
                Ui.say(this, has ? "Folder saved. It already has a backup. Press Restore to take it, or Save a backup now to replace it"
                        : "Folder saved and backup written");
                recreate();
            } catch (Exception e) {
                AiLog.event(this, "BACKUP", AiLog.FAIL, "بیک اپ فولڈر: " + e.getMessage());
                Ui.say(this, "Could not use this folder: " + e.getMessage());
            }
            return;
        }
        if ((request != 7001 && request != 7002) || result != RESULT_OK || data == null || data.getData() == null) return;
        try {
            if (request == 7001) {
                java.io.OutputStream os = getContentResolver().openOutputStream(data.getData(), "wt");
                try { os.write(Backup.json(this).getBytes("UTF-8")); } finally { os.close(); }
                AiLog.event(this, "BACKUP", AiLog.OK, "بیک اپ چنی ہوئی فائل میں محفوظ ہوا");
                Ui.say(this, "Backup saved");
            } else {
                reload(Backup.apply(this, Backup.read(getContentResolver().openInputStream(data.getData()))));
            }
        } catch (Exception e) {
            AiLog.event(this, "BACKUP", AiLog.FAIL, "بیک اپ یا ریسٹور ناکام: " + e.getMessage());
            Ui.say(this, "Failed: " + e.getMessage());
        }
    }

    private void save() {
        if (restored) return;
        saveSettingsNow();
        if (Cfg.autoBackup(this) && Dict.usingMainFolder(this)) {
            try { Backup.save(this); } catch (Exception e) { }
        }
    }

    private void saveSettingsNow() {
        saving = true;
        try { writeSettings(); } finally { saving = false; }
    }

    private void writeSettings() {
        Cfg.setSpeakResult(this, speakBox.isChecked());
        Cfg.setWrapStartOn(this, wrapStartBox.isChecked());
        Cfg.setGeminiOn(this, geminiBox.isChecked());
        Cfg.setAiProvider(this, providerSp.getSelectedItemPosition());
        Cfg.setGeminiModel(this, selectedModel(0));
        for (int i = 0; i < Cfg.GEMINI_KEYS; i++) Cfg.setGeminiKey(this, i, keyBoxes[i].getText().toString());
        Cfg.setGroqModel(this, selectedModel(1));
        Cfg.setGroqKey(this, groqKeyBox.getText().toString());
        Cfg.setOrModel(this, selectedModel(2));
        Cfg.setOrKey(this, orKeyBox.getText().toString());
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
        String fo = folderBox.getText().toString().trim();
        if (!fo.equals(Cfg.dictFolder(this))) {
            Cfg.setDictFolder(this, fo.equals(Dict.DEFAULT_DIR) ? "" : fo);
            Dict.invalidate();
        }
        for (int i = 0; i < Modes.ALL.length; i++) {
            Cfg.setCode(this, Modes.ALL[i], codes[i].getText().toString());
            Cfg.setPunct(this, Modes.ALL[i], puncts[i].getText().toString());
        }
            Cfg.setAiFix(this, fixBox.isChecked());
        Cfg.setAiMixed(this, mixedBox.isChecked());
        Cfg.setAiOtherLang(this, MixedText.CODES[otherSp.getSelectedItemPosition()]);
        Cfg.setAiSpokenCode(this, Cfg.SPOKEN_CODES[spokenSp.getSelectedItemPosition()]);
        Cfg.setAiTranslate(this, translateBox.isChecked());
        Cfg.setAiOutCode(this, currentOutCode());
        Cfg.setAiStyle(this, styleSp.getSelectedItemPosition());
        Cfg.setAiNumbers(this, numbersBox.isChecked());
        Cfg.setAiInstr(this, instrBox.getText().toString());
        try {
            Cfg.setGeminiDailyLimit(this, Integer.parseInt(geminiLimitBox.getText().toString().trim()));
        } catch (Exception e) {
            Cfg.setGeminiDailyLimit(this, 0);
        }
        Cfg.setAiNoise(this, noiseBox.isChecked());
        Cfg.setAiPromptOn(this, promptOnBox.isChecked());
        Cfg.setAiPromptText(this, promptBox.getText().toString());
        Cfg.setCuesMode(this, cuesSp.getSelectedItemPosition());
        Cfg.setAutoBackup(this, backupBox.isChecked());
        Cfg.p(this).edit().putBoolean("settings_saved", true).apply();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // the AI and Translation check boxes of the keyboard may have been changed while this screen was waiting
        try {
            if (englishBox != null) englishBox.setChecked(Cfg.aiStrictEnglish(this));
            if (geminiBox != null && geminiBox.isChecked() != Cfg.geminiOn(this)) geminiBox.setChecked(Cfg.geminiOn(this));
            if (translateBox != null && translateBox.isChecked() != Cfg.aiTranslate(this)) translateBox.setChecked(Cfg.aiTranslate(this));
            if (aiEmojiBox != null) aiEmojiBox.setChecked(Cfg.aiEmoji(this));
            if (aiSymbolBox != null) aiSymbolBox.setChecked(Cfg.aiSymbols(this));
            if (noiseBox != null && noiseBox.isChecked() != Cfg.aiNoise(this)) noiseBox.setChecked(Cfg.aiNoise(this));
            if (promptOnBox != null && promptOnBox.isChecked() != Cfg.aiPromptOn(this)) promptOnBox.setChecked(Cfg.aiPromptOn(this));
            // the language I speak and the language to type may have been changed from the keyboard panel: show the saved ones,
            // so that leaving this screen never saves an old choice over the new one
            if (spokenSp != null) spokenSp.setSelection(Cfg.indexOf(Cfg.SPOKEN_CODES, Cfg.aiSpokenRaw(this)));
            if (outSp != null) fillOutSpinner(translateBox != null && translateBox.isChecked(), Cfg.aiOutCode(this));
        } catch (Exception e) { }
    }

    @Override
    protected void onPause() {
        super.onPause();
        save();
    }

    /** Opens a web page (where the API key is made). */
    private View.OnClickListener opener(final String url) {
        return new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)));
                } catch (Exception e) {
                    Ui.say(SettingsActivity.this, "Could not open the browser");
                }
            }
        };
    }

    /** Test button: tries the typed key(s) with the chosen model and shows the result. */
    private View.OnClickListener tester(final int provider) {
        return new View.OnClickListener() {
            @Override public void onClick(View v) {
                final ArrayList<String> keys = new ArrayList<>();
                final String model;
                if (provider == 0) {
                    for (EditText e : keyBoxes) keys.add(e.getText().toString().trim());
                    model = selectedModel(0);
                } else if (provider == 1) {
                    keys.add(groqKeyBox.getText().toString().trim());
                    model = selectedModel(1);
                } else {
                    keys.add(orKeyBox.getText().toString().trim());
                    model = selectedModel(2);
                }
                Ui.say(SettingsActivity.this, "Testing, please wait...");
                new Thread(new Runnable() {
                    @Override public void run() {
                        final String report = AiClient.test(SettingsActivity.this, provider, keys, model);
                        runOnUiThread(new Runnable() {
                            @Override public void run() {
                                try {
                                    new android.app.AlertDialog.Builder(SettingsActivity.this)
                                            .setTitle("Test result").setMessage(report)
                                            .setPositiveButton("OK", null).show();
                                } catch (Exception e) {
                                    Ui.say(SettingsActivity.this, report);
                                }
                            }
                        });
                    }
                }).start();
            }
        };
    }

    /** Shows how many requests every Gemini key had today and which key is in use. */
    private View.OnClickListener keyStatus() {
        return new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    new android.app.AlertDialog.Builder(SettingsActivity.this)
                            .setTitle("Gemini keys (saved keys)")
                            .setMessage(Cfg.keyReport(SettingsActivity.this))
                            .setPositiveButton("OK", null)
                            .setNeutralButton("Reset counters", new android.content.DialogInterface.OnClickListener() {
                                @Override public void onClick(android.content.DialogInterface d, int w) {
                                    Cfg.resetKeyStats(SettingsActivity.this);
                                }
                            }).show();
                } catch (Exception e) {
                    Ui.say(SettingsActivity.this, Cfg.keyReport(SettingsActivity.this));
                }
            }
        };
    }

    // ===================== online models, one box per AI =====================

    private LinearLayout vbox() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private void showProvider(int pos) {
        if (gemBox == null) return;
        gemBox.setVisibility(pos == 0 ? View.VISIBLE : View.GONE);
        groqBox.setVisibility(pos == 1 ? View.VISIBLE : View.GONE);
        orBox.setVisibility(pos == 2 ? View.VISIBLE : View.GONE);
    }

    private String savedModel(int prov) {
        return prov == 0 ? Cfg.geminiModel(this) : prov == 1 ? Cfg.groqModel(this) : Cfg.orModel(this);
    }

    private void saveModel(int prov, String m) {
        if (prov == 0) Cfg.setGeminiModel(this, m);
        else if (prov == 1) Cfg.setGroqModel(this, m);
        else Cfg.setOrModel(this, m);
    }

    /** The model that is chosen in the combo box now (the saved one if the list is not ready). */
    private String selectedModel(int prov) {
        String[] ids = modelIds[prov];
        Spinner sp = modelSp[prov];
        if (ids != null && sp != null) {
            int pos = sp.getSelectedItemPosition();
            if (pos >= 0 && pos < ids.length) return ids[pos];
        }
        return savedModel(prov);
    }

    private Spinner modelSpinner(final int prov) {
        Spinner sp = new Spinner(this);
        modelSp[prov] = sp;
        fillModels(prov);
        // a model that is chosen is saved at once, so that it stays after the app is closed
        sp.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> parent, View view, int pos, long id) {
                if (modelBusy[prov]) return;
                String[] ids = modelIds[prov];
                if (ids != null && pos >= 0 && pos < ids.length) saveModel(prov, ids[pos]);
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) { }
        });
        return sp;
    }

    /** Fills the combo box of an AI with the models fetched online, the usual ones and the saved one, and selects the saved one. */
    private void fillModels(final int prov) {
        final Spinner sp = modelSp[prov];
        if (sp == null) return;
        String saved = savedModel(prov);
        String[] ids = Cfg.modelChoices(this, prov);
        java.util.ArrayList<String> labels = new java.util.ArrayList<>();
        for (String id : ids) labels.add(prov == 2 && id.endsWith(":free") ? id + " (free)" : id);
        modelBusy[prov] = true;
        modelIds[prov] = ids;
        android.widget.ArrayAdapter<String> a = new android.widget.ArrayAdapter<>(this, android.R.layout.simple_spinner_item, labels);
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        sp.setAdapter(a);
        sp.setSelection(Math.max(0, java.util.Arrays.asList(ids).indexOf(saved)));
        sp.post(new Runnable() {
            @Override public void run() { modelBusy[prov] = false; }
        });
    }

    private View.OnClickListener fetchClick(final int prov) {
        return new View.OnClickListener() {
            @Override public void onClick(View v) { fetchModels(prov, true); }
        };
    }

    private void autoFetch(int prov) {
        long age = System.currentTimeMillis() - Cfg.modelCacheTime(this, prov);
        if (Cfg.modelCache(this, prov).isEmpty() || age > 12L * 3600L * 1000L) fetchModels(prov, false);
    }

    // ================== saved models: tap to use, long press to delete ==================
    private final LinearLayout[] savedBoxes = new LinearLayout[3];

    private LinearLayout savedBox(int prov) {
        savedBoxes[prov] = vbox();
        fillSaved(prov);
        return savedBoxes[prov];
    }

    private void fillSaved(final int prov) {
        LinearLayout box = savedBoxes[prov];
        if (box == null) return;
        box.removeAllViews();
        java.util.ArrayList<String> list = Cfg.savedModels(this, prov);
        box.addView(Ui.text(this, list.isEmpty() ? "No saved models yet."
                : "Saved models (" + list.size() + "). Tap to use, long press to delete:"));
        for (final String id : list) {
            android.widget.Button b = Ui.button(this, id, new View.OnClickListener() {
                @Override public void onClick(View v) {
                    saveModel(prov, id);
                    fillModels(prov);
                    Ui.say(SettingsActivity.this, "Selected " + id);
                }
            });
            b.setOnLongClickListener(new View.OnLongClickListener() {
                @Override public boolean onLongClick(View v) { askDelete(prov, id); return true; }
            });
            box.addView(b);
        }
    }

    private void askDelete(final int prov, final String id) {
        new android.app.AlertDialog.Builder(this)
                .setTitle("Delete saved model?")
                .setMessage(id)
                .setPositiveButton("Delete", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int which) { deleteSaved(prov, id); }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void deleteSaved(int prov, String id) {
        java.util.ArrayList<String> list = Cfg.savedModels(this, prov);
        list.remove(id);
        if (prov == 2) {
            java.util.ArrayList<String> voice = Cfg.orChecked(this, true);
            voice.remove(id);
            Cfg.setOrChecked(this, list, voice);
            if (id.equals(Cfg.orAutoLast(this))) Cfg.setOrAutoLast(this, "");
        } else {
            Cfg.setSavedModels(this, prov, list);
        }
        if (id.equals(savedModel(prov)))
            saveModel(prov, prov == 0 ? Cfg.GEMINI_MODELS[0] : prov == 1 ? Cfg.GROQ_MODELS[0] : Cfg.OR_AUTO);
        fillModels(prov);
        fillSaved(prov);
        Ui.say(this, "Deleted " + id);
    }

    /** Gemini and Groq: the fetched models with check boxes; the ticked ones are saved. */
    private void pickModels(final int prov, final java.util.ArrayList<String> list) {
        final java.util.ArrayList<String> old = Cfg.savedModels(this, prov);
        final java.util.LinkedHashSet<String> all = new java.util.LinkedHashSet<>(old);
        all.addAll(list);
        final String[] ids = all.toArray(new String[0]);
        final boolean[] on = new boolean[ids.length];
        for (int i = 0; i < ids.length; i++) on[i] = old.contains(ids[i]);
        new android.app.AlertDialog.Builder(this)
                .setTitle(ids.length + " models")
                .setMultiChoiceItems(ids, on, new android.content.DialogInterface.OnMultiChoiceClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int which, boolean checked) { on[which] = checked; }
                })
                .setPositiveButton("Save", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int which) {
                        java.util.ArrayList<String> ticked = new java.util.ArrayList<>();
                        for (int i = 0; i < ids.length; i++) if (on[i]) ticked.add(ids[i]);
                        Cfg.setSavedModels(SettingsActivity.this, prov, ticked);
                        // one newly ticked model becomes the model in use
                        for (String m : ticked) if (!old.contains(m)) { saveModel(prov, m); break; }
                        fillModels(prov);
                        fillSaved(prov);
                        Ui.say(SettingsActivity.this, ticked.size() + " models saved");
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    /** A list of all free OpenRouter models with check boxes; the ticked ones are saved. */
    private void pickFreeModels(java.util.ArrayList<String> list) {
        if (list.isEmpty()) {
            Ui.say(this, "No free model was found on OpenRouter");
            return;
        }
        final String[] ids = new String[list.size()];
        final String[] labels = new String[list.size()];
        final boolean[] on = new boolean[list.size()];
        final boolean[] voice = new boolean[list.size()];
        java.util.ArrayList<String> old = Cfg.orChecked(this, false);
        for (int i = 0; i < ids.length; i++) {
            voice[i] = !list.get(i).endsWith(AiClient.NO_VOICE);
            ids[i] = list.get(i).replace(AiClient.NO_VOICE, "");
            labels[i] = ids[i] + (voice[i] ? " (free, hears voice)" : " (free, text only, cannot type from voice)");
            on[i] = old.contains(ids[i]);
        }
        new android.app.AlertDialog.Builder(this)
                .setTitle(ids.length + " free models")
                .setMultiChoiceItems(labels, on, new android.content.DialogInterface.OnMultiChoiceClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int which, boolean checked) { on[which] = checked; }
                })
                .setPositiveButton("Save", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int which) {
                        java.util.ArrayList<String> all = new java.util.ArrayList<>(), heard = new java.util.ArrayList<>();
                        for (int i = 0; i < ids.length; i++) {
                            if (!on[i]) continue;
                            all.add(ids[i]);
                            if (voice[i]) heard.add(ids[i]);
                        }
                        Cfg.setOrChecked(SettingsActivity.this, all, heard);
                        Cfg.setOrModel(SettingsActivity.this, Cfg.OR_AUTO);
                        fillModels(2);
                        fillSaved(2);
                        Ui.say(SettingsActivity.this, all.size() + " models saved, " + heard.size() + " of them hear voice");
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    /** Asks the provider for every online model that can be used here. manual: tells the person what happened. */
    private void fetchModels(final int prov, final boolean manual) {
        final java.util.ArrayList<String> keys = new java.util.ArrayList<>();
        if (prov == 0) {
            for (EditText e : keyBoxes) {
                String k = e.getText().toString().trim();
                if (!k.isEmpty()) keys.add(k);
            }
        } else if (prov == 1) {
            String k = groqKeyBox.getText().toString().trim();
            if (!k.isEmpty()) keys.add(k);
        }
        if (prov != 2 && keys.isEmpty()) {
            if (manual) Ui.say(this, "Write the API key first, then fetch the models");
            return;
        }
        if (manual) Ui.say(this, "Fetching the online models, please wait...");
        new Thread(new Runnable() {
            @Override public void run() {
                String err = null;
                java.util.ArrayList<String> list = null;
                try {
                    list = AiClient.fetchModels(prov, keys);
                } catch (Exception e) {
                    err = e.getMessage() == null ? "unknown error" : e.getMessage();
                }
                final java.util.ArrayList<String> fl = list;
                final String ferr = err;
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (isFinishing()) return;
                        if (fl != null) {
                            if (prov == 2) {
                                if (manual) pickFreeModels(fl);
                                return;
                            }
                            Cfg.setModelCache(SettingsActivity.this, prov, fl);
                            fillModels(prov);
                            if (manual) pickModels(prov, fl);
                        } else if (manual) {
                            Ui.say(SettingsActivity.this, "Could not fetch the models: " + ferr);
                        }
                    }
                });
            }
        }).start();
    }

    /** The report of the used and the left numbers of every AI key (OpenRouter is asked live, so it runs away from the screen thread). */
    private View.OnClickListener usageReport() {
        return new View.OnClickListener() {
            @Override public void onClick(View v) {
                save();
                showUsage();
            }
        };
    }

    private void showUsage() {
        Ui.say(this, "Getting the numbers, please wait...");
        new Thread(new Runnable() {
            @Override public void run() {
                String rep;
                try {
                    rep = Usage.report(SettingsActivity.this);
                } catch (Exception e) {
                    rep = "Could not make the report: " + e.getMessage();
                }
                final String text = rep;
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        try {
                            new android.app.AlertDialog.Builder(SettingsActivity.this)
                                    .setTitle("AI usage and credits")
                                    .setMessage(text)
                                    .setPositiveButton("OK", null)
                                    .setNeutralButton("Refresh", new android.content.DialogInterface.OnClickListener() {
                                        @Override public void onClick(android.content.DialogInterface d, int w) { showUsage(); }
                                    })
                                    .setNegativeButton("Reset counters", new android.content.DialogInterface.OnClickListener() {
                                        @Override public void onClick(android.content.DialogInterface d, int w) {
                                            Usage.reset(SettingsActivity.this);
                                            Cfg.resetKeyStats(SettingsActivity.this);
                                            Ui.say(SettingsActivity.this, "The counters on this phone were reset");
                                        }
                                    }).show();
                        } catch (Exception e) {
                            Ui.say(SettingsActivity.this, text);
                        }
                    }
                });
            }
        }).start();
    }

    private String[] outCodes(boolean translation) { return translation ? Cfg.LANG_CODES : Cfg.TYPE_OFF_CODES; }
    private String[] outNames(boolean translation) { return translation ? Cfg.LANG_NAMES : Cfg.TYPE_OFF_NAMES; }

    /** The language code chosen in the second combo box now. */
    private String currentOutCode() {
        String[] codes = outCodes(outListOn);
        int i = outSp.getSelectedItemPosition();
        return (i >= 0 && i < codes.length) ? codes[i] : "";
    }

    /** Fills the second combo box: with Translation on it has only languages, with Translation off it also has Roman Urdu. */
    private void fillOutSpinner(boolean translation, String wantedCode) {
        String[] names = outNames(translation);
        int sel = Cfg.indexOf(outCodes(translation), wantedCode);
        android.widget.ArrayAdapter<String> a = new android.widget.ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, java.util.Arrays.asList(names));
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        outSp.setAdapter(a);
        outSp.setSelection(sel);
    }
}
