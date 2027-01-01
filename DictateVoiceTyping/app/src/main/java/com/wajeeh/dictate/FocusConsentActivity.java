package com.wajeeh.dictate;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.provider.Settings;

/** The disclosure Google Play asks for, shown before the person is sent to the accessibility settings. */
public class FocusConsentActivity extends Activity {
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        new AlertDialog.Builder(this)
                .setTitle("Accessibility service for Swipe up")
                .setMessage("Dictate Voice Typing is made for blind and low vision users. It uses the Android AccessibilityService API for one thing: when you swipe up on "
                        + "the keyboard, it finds the edit box that has the cursor in the open app and moves the screen reader "
                        + "focus to it.\n\nTo find that box it can access the content of the windows on your screen. Nothing "
                        + "is collected, stored or shared.\n\nDo you agree? If you agree, turn on \"Dictate: edit box focus\" "
                        + "on the next screen.")
                .setCancelable(false)
                .setPositiveButton("Agree", (d, w) -> {
                    Cfg.setGesture(this, "kb_focus_consent", true);
                    try { startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); } catch (Exception e) { }
                    finish();
                })
                .setNegativeButton("No", (d, w) -> {
                    Cfg.setGesture(this, "kb_focus_consent", false);
                    finish();
                })
                .show();
    }
}
