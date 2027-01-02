package com.wajeeh.dictate;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.AdapterView;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;


public class MainActivity extends Activity {
    private Spinner langSp;

    private TextView status;
    private boolean filling = false;
    private boolean askedMic = false;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setTitle("Dictate Voice Typing");
        LinearLayout root = Ui.col(this);

        Style.window(this);
        LinearLayout top = Style.card(this, "Status");
        LinearLayout setup = Style.card(this, "Set up the keyboard");
        LinearLayout typing = Style.card(this, "Typing and dictionary");
        root.addView(top);
        root.addView(setup);
        root.addView(typing);
        status = Ui.text(this, "");
        top.addView(status);

        setup.addView(Ui.button(this, "Turn on the Dictate keyboard", new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS));
                    Ui.say(MainActivity.this, "Find Dictate Voice Typing keyboard in the list and turn it on");
                } catch (Exception e) {
                    Ui.say(MainActivity.this, "Could not open the keyboard settings");
                }
            }
        }));
        setup.addView(Ui.button(this, "Choose the Dictate keyboard to type with", new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    ((android.view.inputmethod.InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE)).showInputMethodPicker();
                } catch (Exception e) {
                    Ui.say(MainActivity.this, "Could not open the keyboard list");
                }
            }
        }));
        setup.addView(Ui.button(this, "Allow microphone", new View.OnClickListener() {
            @Override public void onClick(View v) { askMic(); }
        }));
        setup.addView(Ui.button(this, "Privacy (microphone and your data)", new View.OnClickListener() {
            @Override public void onClick(View v) { MicConsent.show(MainActivity.this); }
        }));
        typing.addView(Ui.text(this, "Typing language:"));
        langSp = Ui.spinner(this, Modes.labels(), Modes.indexOf(Cfg.getLang(this)));
        langSp.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                if (filling) return;
                Cfg.setLang(MainActivity.this, Modes.ALL[pos].id);
            }
            @Override public void onNothingSelected(AdapterView<?> p) { }
        });
        typing.addView(langSp);

        typing.addView(Ui.button(this, "Add word to dictionary", new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(MainActivity.this, AddWordActivity.class)); }
        }));
        typing.addView(Ui.button(this, "Search, edit and delete dictionary words", new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(MainActivity.this, DictSearchActivity.class)); }
        }));
        typing.addView(Ui.button(this, "Typing box (voice typing inside the app)", new View.OnClickListener() {
            @Override public void onClick(View v) {
                Intent i = new Intent(MainActivity.this, TypingBoxActivity.class);
                i.putExtra("auto", false);
                startActivity(i);
            }
        }));
        root.addView(Ui.button(this, "Settings", new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(MainActivity.this, SettingsActivity.class)); }
        }));

        Style.apply(root);
        setContentView(Ui.scroll(root));
        handleIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        askedMic = false;   // every new press of Dictate may ask again
        handleIntent(intent);
    }

    private void handleIntent(Intent i) {
        if (i != null && i.getBooleanExtra("ask_mic", false) && !askedMic) {
            askedMic = true;
            askMic();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (Backup.autoRestoreIfFresh(this)) Ui.say(this, "Your settings were restored from the backup file");
        // the typing language may have been changed from the keyboard: show the saved one
        try {
            int want = Modes.indexOf(Cfg.getLang(this));
            if (langSp != null && langSp.getSelectedItemPosition() != want) {
                filling = true;
                langSp.setSelection(want);
                filling = false;
            }
        } catch (Exception e) { filling = false; }
        refreshStatus();
    }

    /** The Dictate keyboard is switched on in the phone's keyboard list. */
    private boolean keyboardOn() {
        try {
            android.view.inputmethod.InputMethodManager imm = (android.view.inputmethod.InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            for (android.view.inputmethod.InputMethodInfo i : imm.getEnabledInputMethodList()) {
                if (getPackageName().equals(i.getPackageName())) return true;
            }
        } catch (Exception e) { }
        return false;
    }

    /** The Dictate keyboard is the keyboard in use now. */
    private boolean keyboardSelected() {
        try {
            String d = Settings.Secure.getString(getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD);
            return d != null && d.startsWith(getPackageName() + "/");
        } catch (Exception e) { }
        return false;
    }

    private void refreshStatus() {
        boolean mic = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
        StringBuilder sb = new StringBuilder();
        sb.append("Dictate keyboard: ").append(!keyboardOn() ? "OFF, turn it on with the first button"
                : (keyboardSelected() ? "ON and in use" : "ON, choose it with the second button")).append("\n");
        sb.append("Microphone: ").append(mic ? "allowed" : "not allowed yet").append("\n");
        sb.append("Dictionaries: built into the app");
        status.setText(sb.toString());
    }

    private void askMic() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            Ui.say(this, "Microphone is already allowed");
            return;
        }
        MicConsent.ask(this, 1);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        super.onRequestPermissionsResult(code, perms, res);
        refreshStatus();
    }
}
