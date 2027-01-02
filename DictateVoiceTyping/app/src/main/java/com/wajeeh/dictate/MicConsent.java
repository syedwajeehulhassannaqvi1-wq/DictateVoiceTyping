package com.wajeeh.dictate;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;

/** The privacy disclosure that is shown, and must be agreed to, before Android is asked for the microphone. */
final class MicConsent {

    private static final String TEXT =
            "Dictate Voice Typing uses the microphone only for voice typing, after you press Dictate.\n\n"
            + "• With AI off, your voice goes to the speech recognition service of your phone (often Google), "
            + "which may process it online under its own privacy policy.\n"
            + "• With AI on, your voice is sent over the internet to the AI service you chose (Google Gemini, "
            + "OpenRouter or Groq), using your own API key.\n"
            + "• When translation is used, the text is sent to Google Translate.";

    private static AlertDialog open;

    /** Disclosure first; the Android permission question only after "I agree". */
    static void ask(final Activity a, final int requestCode) {
        if (open != null && open.isShowing() && open.getOwnerActivity() == a) return;
        open = new AlertDialog.Builder(a)
                .setTitle("Microphone and privacy")
                .setMessage(TEXT)
                .setPositiveButton("I agree", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        a.requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, requestCode);
                    }
                })
                .setNegativeButton("Not now", null)
                .create();
        open.setOwnerActivity(a);
        open.show();
    }

    /** Reading it again at any time. */
    static void show(Activity a) {
        new AlertDialog.Builder(a).setTitle("Privacy").setMessage(TEXT).setPositiveButton("Close", null).show();
    }
}
