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
    private CheckBox geminiBox;
    private Spinner providerSp;
    private EditText groqKeyBox, orKeyBox, instrBox, promptBox;
    private CheckBox noiseBox, promptOnBox;
    private EditText geminiLimitBox;
    private LinearLayout gemBox, groqBox, orBox;                 // only the box of the chosen AI is shown
    private final Spinner[] modelSp = new Spinner[3];
    private final String[][] modelIds = new String[3][];
    private final boolean[] modelBusy = new boolean[3];
    private CheckBox nextModelBox, fixBox, numbersBox, backupBox, translateBox, mixedBox;
    private android.widget.Spinner otherSp;
    private boolean outListOn;
    private CheckBox aiEmojiBox, aiSymbolBox, logBox, logTextBox;
    private static final int HOME = 0, AI = 1, PLAIN = 2, KEYS = 3, BACKUP = 4, LOGS = 5;
    private static final String[] TITLES = {"Settings", "AI typing", "Typing without AI", "Keyboard", "Backup and restore", "Logs"};
    private LinearLayout mainPage;
    private final LinearLayout[] subPages = new LinearLayout[TITLES.length];
    private final Button[] homeButtons = new Button[TITLES.length];
    private int page = HOME;
    private android.widget.ScrollView scroller;
    private boolean saving;             // our own save is running: the screen must not be changed from the half saved values
    private android.content.SharedPreferences.OnSharedPreferenceChangeListener watcher;    // kept here, or Android forgets it
    private Spinner outSp, spokenSp, styleSp, cuesSp, noiseSp;
    private final EditText[] keyBoxes = new EditText[Cfg.GEMINI_KEYS];
    private final EditText[] codes = new EditText[Modes.ALL.length];
    private final EditText[] puncts = new EditText[Modes.ALL.length];

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setTitle("Settings");
        LinearLayout root = Ui.col(this);
        Style.window(this);
        // One page for each kind of setting. Every control is built and saved as before; only its place is different.
        final LinearLayout aiMain = Style.card(this, "AI on and AI service");
        final LinearLayout aiLang = Style.card(this, "Languages and translation");
        final LinearLayout aiWrite = Style.card(this, "How the AI writes");
        final LinearLayout aiVoice = Style.card(this, "Voice and noise");
        final LinearLayout aiOwn = Style.card(this, "My own instruction and prompt");
        final LinearLayout aiUse = Style.card(this, "Usage and credits");
        final LinearLayout symbols = Style.card(this, "Symbols (AI off)");
        final LinearLayout kb = Style.card(this, "My keyboards");
        final LinearLayout feel = Style.card(this, "Sound, vibration and reading out");
        final LinearLayout dicts = Style.card(this, "Dictionaries");
        final LinearLayout langs = Style.card(this, "Language codes and ending text");
        final LinearLayout backup = Style.card(this, "Backup of settings and API keys");
        final LinearLayout logs = Style.card(this, "Logs");
        kb.addView(Ui.button(this, "My keyboards (turn each one on or off)", new View.OnClickListener() {
            @Override public void onClick(View v) { showKeyboards(); }
        }));

        speakBox = Ui.check(this, "Read out the recognized text after typing", Cfg.speakResult(this));
        feel.addView(speakBox);
        ArrayList<String> symNames = new ArrayList<>();
        for (String[] sy : Cfg.SYMBOLS) symNames.add(sy[1]);
        wrapStartBox = Ui.check(this, "Symbol at the START of every word\nOnly when AI is off. A space is still added between words", Cfg.wrapStartOn(this));
        symbols.addView(wrapStartBox);
        wrapStartSp = Ui.spinner(this, symNames, Cfg.symbolIndex(Cfg.wrapStart(this)));
        symbols.addView(wrapStartSp);
        wrapEndBox = Ui.check(this, "Symbol at the END of every word\nOnly when AI is off", Cfg.wrapEndOn(this));
        symbols.addView(wrapEndBox);
        wrapEndSp = Ui.spinner(this, symNames, Cfg.symbolIndex(Cfg.wrapEnd(this)));
        symbols.addView(wrapEndSp);
        wrapEmojiBox = Ui.check(this, "Also put these symbols on emoji\nOff: emoji stay without symbols", Cfg.wrapEmojiOn(this));
        symbols.addView(wrapEmojiBox);
        ArrayList<String> stopNames = new ArrayList<>();
        for (String[] sy : Cfg.STOP_SYMBOLS) stopNames.add(sy[1]);
        stopBox = Ui.check(this, "Symbol at the end when I stop recording", Cfg.stopSymOn(this));
        symbols.addView(stopBox);
        stopSp = Ui.spinner(this, stopNames, Cfg.stopSymbolIndex(Cfg.stopSym(this)));
        symbols.addView(stopSp);
        geminiBox = Ui.check(this, "AI typing\nSame as the AI box on the keyboard. Needs internet and an API key. Off: the phone's own speech recognition is used", Cfg.geminiOn(this));
        aiMain.addView(geminiBox);
        aiMain.addView(Ui.text(this, "AI to type with:"));
        providerSp = Ui.spinner(this, java.util.Arrays.asList(Cfg.AI_NAMES), Cfg.aiProvider(this));
        aiMain.addView(providerSp);
        aiMain.addView(Ui.text(this, "Below you see only the model and the API keys of the AI chosen here. What you choose is saved and stays."));
        providerSp.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> parent, View view, int pos, long id) {
                Cfg.setAiProvider(SettingsActivity.this, pos);
                showProvider(pos);
                autoFetch(pos);
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) { }
        });

        gemBox = Style.card(this, "Google Gemini");
        gemBox.addView(Ui.button(this, "Make a Gemini API key (opens Google)", opener("https://aistudio.google.com/app/apikey")));
        gemBox.addView(Ui.text(this, "Gemini model (all the models that Google offers online for your key; the one you choose is saved):"));
        modelSp[0] = modelSpinner(0);
        gemBox.addView(modelSp[0]);
        gemBox.addView(Ui.button(this, "Fetch online models (Gemini)", fetchClick(0)));
        gemBox.addView(savedBox(0));
        nextModelBox = Ui.check(this, "Busy Gemini model: try the next model\nOn: when a model is busy, has no limit left or is not found, the next model is asked at once", Cfg.geminiNextModel(this));
        nextModelBox.setOnCheckedChangeListener((btn, on) -> Cfg.setGeminiNextModel(this, on));     // saved at once
        gemBox.addView(nextModelBox);
        gemBox.addView(Ui.text(this, "Gemini API keys (up to 7). When one key has no limit left, the next key is used by itself:"));
        for (int i = 0; i < Cfg.GEMINI_KEYS; i++) {
            keyBoxes[i] = Ui.edit(this, "Gemini API key " + (i + 1));
            keyBoxes[i].setText(Cfg.geminiKey(this, i));
            gemBox.addView(keyBoxes[i]);
        }
        gemBox.addView(Ui.button(this, "Test the Gemini keys", tester(0)));
        

        groqBox = Style.card(this, "Groq (Whisper speech to text, free)");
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
        

        orBox = Style.card(this, "OpenRouter");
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
        
        showProvider(Cfg.aiProvider(this));

        noiseBox = Ui.check(this, "Remove noise\nOn: only the human voice is sent. Off: everything is sent, even faint speech, and made louder", Cfg.aiNoise(this));
        aiVoice.addView(noiseBox);
        aiVoice.addView(Ui.text(this, "Noise removal level (AI typing only). Soft: every human voice. Hard: only a voice close to the phone, hold it near your mouth"));
        noiseSp = Ui.spinner(this, java.util.Arrays.asList(Cfg.NOISE_NAMES), Cfg.aiNoiseLevel(this));
        noiseSp.setEnabled(noiseBox.isChecked());
        noiseBox.setOnCheckedChangeListener((btn, on) -> noiseSp.setEnabled(on));
        aiVoice.addView(noiseSp);

        fixBox = Ui.check(this, "Fix spelling, grammar and punctuation\nOff: typed as you said it (a translation is always corrected)", Cfg.aiFix(this));
        aiWrite.addView(fixBox);
        mixedBox = Ui.check(this, "Mixed language recognition\nEach word in its own language and script. If this and Strict English are off, the keyboard alphabet is used", Cfg.aiMixed(this));
        aiLang.addView(mixedBox);
        englishBox = Ui.check(this, "Strict English\nEnglish words always in English letters (AI only, not with Translation)", Cfg.aiStrictEnglish(this));
        englishBox.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean on) {
                Cfg.setAiStrictEnglish(SettingsActivity.this, on);       // saved at once
            }
        });
        aiLang.addView(englishBox);
        aiLang.addView(Ui.text(this, "The other language I mix in:"));
        otherSp = Ui.spinner(this, java.util.Arrays.asList(MixedText.NAMES), Cfg.indexOf(MixedText.CODES, Cfg.aiOtherLang(this)));
        aiLang.addView(otherSp);
        translateBox = Ui.check(this, "Translation\nSpeak one language, type another. Works with AI on or off (off needs internet)", Cfg.aiTranslate(this));
        aiLang.addView(translateBox);
        aiLang.addView(Ui.text(this, "Language I speak:"));
        spokenSp = Ui.spinner(this, java.util.Arrays.asList(Cfg.SPOKEN_NAMES), Cfg.indexOf(Cfg.SPOKEN_CODES, Cfg.aiSpokenCode(this)));
        aiLang.addView(spokenSp);
        aiLang.addView(Ui.text(this, "Language to type:"));
        outSp = Ui.spinner(this, java.util.Arrays.asList(Cfg.LANG_NAMES), 0);
        outListOn = translateBox.isChecked();
        fillOutSpinner(outListOn, Cfg.aiOutCode(this));
        aiLang.addView(outSp);
        aiLang.addView(Ui.text(this, "Translation unchecked: the text is typed in the language chosen in the first box. Here only Roman Urdu (when you speak Urdu, AI on) and the two Punjabi choices count. Translation checked: choose the language the text is translated into (Roman Urdu is not used then). Without AI, Punjabi in the Shahmukhi script and Roman Urdu can not be the language to type."));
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
        aiWrite.addView(aiEmojiBox);
        aiSymbolBox = Ui.check(this, "AI beautify with symbols (turns AI on)", Cfg.aiSymbols(this));
        aiSymbolBox.setOnCheckedChangeListener((btn, on) -> {
            if (on == Cfg.aiSymbols(this)) return;           // only the screen catching up with a saved value
            Cfg.setAiSymbols(this, on);
            if (on) turnAiOn();
        });
        aiWrite.addView(aiSymbolBox);
        aiWrite.addView(Ui.text(this, "Style:"));
        styleSp = Ui.spinner(this, java.util.Arrays.asList(Cfg.STYLE_NAMES), Cfg.aiStyle(this));
        aiWrite.addView(styleSp);
        numbersBox = Ui.check(this, "Numbers and dates as digits\nfive hundred = 500, fifteenth December = 15 December", Cfg.aiNumbers(this));
        aiWrite.addView(numbersBox);
        aiOwn.addView(Ui.text(this, "My own instruction for the AI (optional), for example: always write numbers in digits"));
        instrBox = Ui.edit(this, "My own instruction");
        instrBox.setText(Cfg.aiInstr(this));
        aiOwn.addView(instrBox);
        promptOnBox = Ui.check(this, "Use my own prompt\nYour text below becomes the AI prompt; fix, translation, style, numbers and instruction are not used", Cfg.aiPromptOn(this));
        aiOwn.addView(promptOnBox);
        promptBox = Ui.edit(this, "Write my own prompt here, for example: Write what I say as a polite email in English");
        promptBox.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        promptBox.setMinLines(5);
        promptBox.setGravity(android.view.Gravity.TOP);
        promptBox.setText(Cfg.aiPromptText(this));
        aiOwn.addView(promptBox);

        gemBox.addView(Ui.button(this, "Show Gemini key status (today)", keyStatus()));
        gemBox.addView(Ui.text(this, "Daily request limit of ONE Gemini key (optional, 0 = unknown). Google does not tell what is left, so with this number the report counts what is left:"));
        geminiLimitBox = Ui.edit(this, "0");
        geminiLimitBox.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        geminiLimitBox.setText(String.valueOf(Cfg.geminiDailyLimit(this)));
        gemBox.addView(geminiLimitBox);
        aiUse.addView(Ui.button(this, "AI usage and credits (every key of every AI)", usageReport()));

        // the logs: both check boxes are saved as soon as they are changed
        logBox = Ui.check(this, "Keep logs of voice and AI typing\nTo find what works and what fails", AiLog.enabled(this));
        logBox.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean on) {
                AiLog.setEnabled(SettingsActivity.this, on);
            }
        });
        logs.addView(logBox);
        logTextBox = Ui.check(this, "Write my words in the logs too\nStays on this phone, never for password boxes", AiLog.saveText(this));
        logTextBox.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(android.widget.CompoundButton b, boolean on) {
                AiLog.setSaveText(SettingsActivity.this, on);
            }
        });
        logs.addView(logTextBox);
        logs.addView(Ui.button(this, "Open the AI typing logs", new View.OnClickListener() {
            @Override public void onClick(View v) {
                startActivity(new android.content.Intent(SettingsActivity.this, LogActivity.class));
            }
        }));

        feel.addView(Ui.text(this, "Sound / vibration at each step (recording starts, sent to the AI, text written, problem)"));
        cuesSp = Ui.spinner(this, java.util.Arrays.asList(Cfg.CUE_NAMES), Cfg.cuesMode(this));
        feel.addView(cuesSp);

        backupBox = Ui.check(this, "Automatic backup when I press Save\nSaved in the backup folder. The file holds your API keys, keep it private", Cfg.autoBackup(this));
        backup.addView(backupBox);
        backup.addView(Ui.button(this, "Choose the backup folder. Now: " + Backup.where(this), v ->
            startActivityForResult(new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT_TREE), 7003)));
        backup.addView(Ui.button(this, "Save a backup now", new View.OnClickListener() {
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
        backup.addView(Ui.button(this, "Restore the settings from the backup", new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    int n = Backup.restore(SettingsActivity.this);
                    reload(n);
                } catch (Exception e) {
                    Ui.say(SettingsActivity.this, "Could not restore: " + e.getMessage());
                }
            }
        }));

        backup.addView(Ui.button(this, "Save a backup to a place I choose (holds your API keys)", v -> {
            saveSettingsNow();
            startActivityForResult(new android.content.Intent(android.content.Intent.ACTION_CREATE_DOCUMENT)
                    .addCategory(android.content.Intent.CATEGORY_OPENABLE).setType("application/json")
                    .putExtra(android.content.Intent.EXTRA_TITLE, Backup.FILE), 7001);
        }));
        backup.addView(Ui.button(this, "Restore from a file I choose", v ->
            startActivityForResult(new android.content.Intent(android.content.Intent.ACTION_OPEN_DOCUMENT)
                    .addCategory(android.content.Intent.CATEGORY_OPENABLE).setType("*/*"), 7002)));
        backup.addView(Ui.button(this, "Undo the last restore", v -> {
            try { reload(Backup.restore(this, Backup.undoFile(this))); }
            catch (Exception e) { Ui.say(this, "Nothing to undo: " + e.getMessage()); }
        }));

        emojiBox = Ui.check(this, "Emoji dictionary\nIn all three languages", Cfg.emojiOn(this));
        dicts.addView(emojiBox);
        pureBox = Ui.check(this, "Pure Urdu dictionary\nIn Urdu + English mode only", Cfg.pureUrduOn(this));
        dicts.addView(pureBox);

        for (int i = 0; i < Modes.ALL.length; i++) {
            Modes.Mode m = Modes.ALL[i];
            langs.addView(Ui.text(this, m.label + ": speech recognition language code (for example " + m.code + ")"));
            codes[i] = Ui.edit(this, m.code);
            codes[i].setText(Cfg.code(this, m));
            langs.addView(codes[i]);
            langs.addView(Ui.text(this, m.label + ": text added after what you said"));
            puncts[i] = Ui.edit(this, "full stop");
            puncts[i].setText(Cfg.punct(this, m));
            langs.addView(puncts[i]);
        }

        logs.addView(Ui.button(this, "Share logs", new View.OnClickListener() {
            @Override public void onClick(View v) { shareLogs(); }
        }));
        try {
            AiLog.saveTxt(this);        // the TXT file is in the folder from the first time Settings is opened
        } catch (Exception e) { }
        root.addView(homeButton(AI, "AI on/off, AI service and keys, languages, writing, noise, prompt"));
        root.addView(homeButton(PLAIN, "Symbols on words, translation and languages without AI"));
        Button voice = Ui.button(this, "Voice Typing Settings\nSilence, punctuation, numbers, lists, commands",
                v -> startActivity(new android.content.Intent(this, VoiceSettingsActivity.class)));
        root.addView(voice);
        root.addView(homeButton(KEYS, "My keyboards, sound, dictionaries, language codes"));
        root.addView(homeButton(BACKUP, "Save, restore and choose the backup folder"));
        root.addView(homeButton(LOGS, "Keep, open and share the logs"));
        Button done = Ui.button(this, "Save", new View.OnClickListener() {
            @Override public void onClick(View v) {
                save();
                Ui.say(SettingsActivity.this, "Saved");
                finish();
            }
        });
        root.addView(done);
        mainPage = root;

        LinearLayout more = Style.card(this, "Also used without AI");
        more.addView(Ui.text(this, "Translation, the language you speak and the language to type also work with AI off. "
                + "They are on the AI typing page, under Languages and translation."));
        more.addView(Ui.button(this, "Open translation and languages", v -> showPage(AI)));

        LinearLayout pages = vbox();
        pages.addView(mainPage);
        pages.addView(subPage(AI, aiMain, gemBox, groqBox, orBox, aiLang, aiWrite, aiVoice, aiOwn, aiUse));
        pages.addView(subPage(PLAIN, symbols, more));
        pages.addView(subPage(KEYS, kb, feel, dicts, langs));
        pages.addView(subPage(BACKUP, backup));
        pages.addView(subPage(LOGS, logs));
        Style.apply(pages);
        Style.primary(done);
        scroller = Ui.scroll(pages);
        setContentView(scroller);
        watchAiSettings();
        int start = b != null ? b.getInt("page", HOME) : getIntent().getBooleanExtra("open_ai", false) ? AI : HOME;
        if (start != HOME) showPage(start);
    }

    /** One category on the first page. */
    private Button homeButton(final int which, String about) {
        homeButtons[which] = Ui.button(this, TITLES[which] + "\n" + about, v -> showPage(which));
        return homeButtons[which];
    }

    private LinearLayout subPage(int which, View... cards) {
        LinearLayout p = Ui.col(this);
        p.addView(Ui.button(this, "Back", v -> showPage(HOME)));
        for (View c : cards) p.addView(c);
        p.addView(Ui.button(this, "Back", v -> showPage(HOME)));
        p.setVisibility(View.GONE);
        subPages[which] = p;
        return p;
    }

    /** Shows one page. Leaving a category page saves, as leaving the AI page always did. */
    private void showPage(int which) {
        int was = page;
        if (was != HOME && was != which) save();
        page = which;
        mainPage.setVisibility(which == HOME ? View.VISIBLE : View.GONE);
        for (int i = 1; i < subPages.length; i++) subPages[i].setVisibility(i == which ? View.VISIBLE : View.GONE);
        setTitle(TITLES[which]);
        scroller.scrollTo(0, 0);
        // the screen reader starts at the top of the new page, and comes back to the category it was opened from
        final View focus = which == HOME ? homeButtons[was] : subPages[which].getChildAt(0);
        if (focus != null && was != which)
            focus.post(() -> focus.performAccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null));
    }

    @Override
    public void onBackPressed() {
        if (page != HOME) showPage(HOME);
        else super.onBackPressed();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("page", page);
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
                case "ai_noise_level": noiseSp.setSelection(Cfg.aiNoiseLevel(this)); break;
                case "gemini_next_model": nextModelBox.setChecked(Cfg.geminiNextModel(this)); break;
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
        Cfg.setAiNoiseLevel(this, noiseSp.getSelectedItemPosition());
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
            if (nextModelBox != null) nextModelBox.setChecked(Cfg.geminiNextModel(this));
            if (geminiBox != null && geminiBox.isChecked() != Cfg.geminiOn(this)) geminiBox.setChecked(Cfg.geminiOn(this));
            if (translateBox != null && translateBox.isChecked() != Cfg.aiTranslate(this)) translateBox.setChecked(Cfg.aiTranslate(this));
            if (aiEmojiBox != null) aiEmojiBox.setChecked(Cfg.aiEmoji(this));
            if (aiSymbolBox != null) aiSymbolBox.setChecked(Cfg.aiSymbols(this));
            if (noiseBox != null && noiseBox.isChecked() != Cfg.aiNoise(this)) noiseBox.setChecked(Cfg.aiNoise(this));
            if (noiseSp != null) noiseSp.setSelection(Cfg.aiNoiseLevel(this));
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
        Style.apply(box);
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
