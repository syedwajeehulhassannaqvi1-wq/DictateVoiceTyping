package com.wajeeh.dictate;

import android.Manifest;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.inputmethodservice.InputMethodService;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.TextUtils;
import android.view.ContextThemeWrapper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Dictate Voice Typing keyboard (IME). Original code and original look. No accessibility service.
 *
 * Top bar:  [Dictate on/off]  [Stop Recording, only while dictating]  [Settings]
 * Keys:     English, Urdu, Hindi and Arabic letters, numbers and symbols, in phone-keyboard sizes.
 * Settings: panel inside the keyboard with the Translation and AI check boxes, the typing language and the language boxes,
 *           and buttons that open the app's Settings screen and the main app.
 * All keys and buttons are ordinary buttons with spoken names, so TalkBack and Jieshuo read them.
 */
public class DictateIME extends InputMethodService {

    // ---------------- keyboard layouts (written for this app) ----------------
    // A key is a word in the row string. "a|b": shown a, types b. "~x": a combining mark shown on a dotted circle.
    // "^x": a combining mark shown on a tatweel line.
    private static final class Layout {
        final String id, tag, name;
        final String[] rows, shifted;
        final String comma, period;
        final boolean latin;
        String numRow, numShift;      // optional number row (English USA)
        Layout(String id, String tag, String name, boolean latin, String r1, String r2, String r3,
               String s1, String s2, String s3, String comma, String period) {
            this.id = id; this.tag = tag; this.name = name; this.latin = latin;
            this.rows = new String[]{r1, r2, r3};
            this.shifted = s1 == null ? null : new String[]{s1, s2, s3};
            this.comma = comma; this.period = period;
        }
        Layout withNum(String n, String ns) { numRow = n; numShift = ns; return this; }
    }

    private static final Layout[] LAYOUTS = {
        new Layout("en", "EN", "English (USA)", true,
            "q w e r t y u i o p", "a s d f g h j k l", "z x c v b n m",
            null, null, null, ",", ".").withNum("1 2 3 4 5 6 7 8 9 0", "! @ # $ % ^ & * ( )"),
        // Urdu: every letter of the Urdu alphabet is on the first page. Shift shows the hamza forms, marks and punctuation.
        new Layout("ur", "\u0627\u0631\u062F\u0648", "Urdu", false,
            "\u0642 \u0648 \u0639 \u0631 \u062A \u06D2 \u0621 \u06CC \u06C1 \u067E",
            "\u0627 \u0633 \u062F \u0641 \u06AF \u06BE \u062C \u06A9 \u0644 \u06BA",
            "\u0632 \u0634 \u0686 \u0637 \u0638 \u063A \u0628 \u0646 \u0645",
            "\u0622 \u0623 \u0625 \u0624 \u0626 \u06D3 \u06C3 \u06C2 \u064A \u0649",
            "! \u061F \u060C \u061B : \" ' ( ) -",
            "\u06D4 . , / @ # % * _",
            "\u060C", "\u06D4")
            .withNum("\u0679 \u062B \u062D \u062E \u0688 \u0630 \u0691 \u0698 \u0635 \u0636",
                     "^\u064E ^\u064F ^\u0650 ^\u064B ^\u064C ^\u064D ^\u0651 ^\u0652 ^\u0670 ^\u0654"),
        new Layout("hi", "\u0939\u093F\u0928\u094D\u0926\u0940", "Hindi", false,
            "~\u094C ~\u0948 ~\u093E ~\u0940 ~\u0942 \u092C \u0939 \u0917 \u0926 \u091C \u0921",
            "~\u094B ~\u0947 ~\u094D ~\u093F ~\u0941 \u092A \u0930 \u0915 \u0924 \u091A \u091F",
            "~\u0902 \u092E \u0928 \u0935 \u0932 \u0938 \u092F ~\u093C",
            "\u0914 \u0910 \u0906 \u0908 \u090A \u092D \u0919 \u0918 \u0927 \u091D \u0922",
            "\u0913 \u090F \u0905 \u0907 \u0909 \u092B \u0931 \u0916 \u0925 \u091B \u0920",
            "\u090D ~\u0901 \u0923 \u0929 \u0934 \u0933 \u0936 \u0937 \u091E",
            ",", "\u0964"),
        new Layout("ar", "\u0639\u0631\u0628\u064A", "Arabic", false,
            "\u0636 \u0635 \u062B \u0642 \u0641 \u063A \u0639 \u0647 \u062E \u062D \u062C",
            "\u0634 \u0633 \u064A \u0628 \u0644 \u0627 \u062A \u0646 \u0645 \u0643 \u0637",
            "\u0630 \u062F \u0632 \u0631 \u0648 \u0629 \u0649 \u0638 \u0626",
            "^\u064E ^\u064B ^\u064F ^\u064C ^\u0650 ^\u064D ^\u0651 ^\u0652 ^\u0670 \u061F \u060C",
            "\u0621 \u0624 \u0623 \u0625 \u0622 \u0644\u0627 \u061B ! : \" -",
            "( ) [ ] / + * \u066A '",
            "\u060C", "."),
    };


    private static final int KEY_H = 52;     // dp, one key row (plus 2 dp gap above and below): about 56 dp a row
    private static final int BAR_H = 50;     // dp, the top bar

    private final Handler h = new Handler(Looper.getMainLooper());
    private VoiceEngine engine;
    private boolean listening = false;
    private float dp = 1f;

    private LinearLayout rootView, keysBox;
    private ScrollView panel;
    private Button dictateBtn, stopBtn, settingsBtn;
    private TextView status;
    private CheckBox translateBox, aiBox, noiseBox, promptBox, keysBoxCheck, longBox, dblBox, hintBox, aiEmojiBox, aiSymbolBox;
    private TextView longLabel;
    private android.widget.SeekBar longSeek;
    private Button modeBtn, spokenBtn, typeBtn;
    private Button enterBtn;
    private boolean binding = false;

    // single touch typing with a screen reader (the finger is lifted on a key)
    private View hoverView, pendingView;
    private boolean hoverFired, hoverClicking;
    private Runnable hoverTimer;
    private long lastHoverType = 0;

    private int layoutIx = 0;
    private boolean symbols = false;
    private int symPage = 0;          // 0 symbols, 1 more symbols
    private int shift = 0;            // 0 off, 1 next letter, 2 caps lock (English only)

    // ================== lifecycle ==================
    @Override
    public void onCreate() {
        super.onCreate();
        dp = getResources().getDisplayMetrics().density;
        engine = new VoiceEngine(this);
        try { Dict.ensureDefaults(this); } catch (Exception e) { }
        layoutIx = Math.max(0, Math.min(LAYOUTS.length - 1, Cfg.p(this).getInt("kb_layout", 0)));
    }

    @Override
    public void onDestroy() {
        try { if (engine != null) engine.cancel(); } catch (Exception e) { }
        h.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    @Override
    public boolean onEvaluateFullscreenMode() { return false; }

    @Override
    public View onCreateInputView() {
        buildView();
        return rootView;
    }

    @Override
    public void onStartInputView(EditorInfo info, boolean restarting) {
        super.onStartInputView(info, restarting);
        if (rootView == null) return;
        if (!restarting) {
            showPanel(false);
            int cls = info == null ? 0 : (info.inputType & InputType.TYPE_MASK_CLASS);
            symbols = (cls == InputType.TYPE_CLASS_NUMBER || cls == InputType.TYPE_CLASS_PHONE
                    || cls == InputType.TYPE_CLASS_DATETIME);
            shift = 0;
            buildKeys();
        }
        updateEnterKey();
        refreshPanel();
    }

    @Override
    public void onFinishInputView(boolean finishingInput) {
        // the keyboard goes away (another app, another screen): the recording stops, the saved choices stay
        try { engine.cancel(); } catch (Exception e) { }
        if (listening) setListening(false);
        super.onFinishInputView(finishingInput);
    }

    // ================== small view helpers ==================
    private int px(int v) { return (int) (v * dp + 0.5f); }

    private GradientDrawable shape(int color, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radiusDp * dp);
        return g;
    }

    // ================== accessibility nodes (screen readers that browse character by character) ==================
    /**
     * Every key and button gives the screen reader one complete, consistent node: the same spoken name as its text and as its
     * description, a clear class, the click and long click actions, the screen reader focus actions and the movement by character
     * and by word over that name. A reader that browses character by character (Jieshuo) asks a node for its text and then moves over
     * it character by character; a node that does not offer this (the key's drawn text is only a mark such as a dotted circle, or the
     * name is only in the description) is not found or not spoken by that reader. TalkBack and the other modes do not need it and are
     * not changed: they still read the same name.
     */
    private final class KeyA11y extends View.AccessibilityDelegate {
        private final java.util.WeakHashMap<View, Integer> pos = new java.util.WeakHashMap<>();

        private String nameOf(View v) {
            CharSequence d = v.getContentDescription();
            if (d == null || d.length() == 0) d = (v instanceof TextView) ? ((TextView) v).getText() : null;
            return d == null ? "" : d.toString();
        }

        @Override public void onInitializeAccessibilityNodeInfo(View host, android.view.accessibility.AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(host, info);
            String name = nameOf(host);
            if (name.length() == 0) return;
            info.setText(name);
            info.setContentDescription(name);
            info.setVisibleToUser(host.isShown());
            info.setEnabled(host.isEnabled());
            info.setFocusable(true);
            info.setImportantForAccessibility(true);
            if (host.isClickable()) {
                info.setClickable(true);
                info.addAction(android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK);
            }
            if (host.isLongClickable()) {
                info.setLongClickable(true);
                info.addAction(android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_LONG_CLICK);
            }
            info.addAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS);
            info.addAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLEAR_ACCESSIBILITY_FOCUS);
            info.addAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_NEXT_AT_MOVEMENT_GRANULARITY);
            info.addAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_PREVIOUS_AT_MOVEMENT_GRANULARITY);
            info.setMovementGranularities(android.view.accessibility.AccessibilityNodeInfo.MOVEMENT_GRANULARITY_CHARACTER
                    | android.view.accessibility.AccessibilityNodeInfo.MOVEMENT_GRANULARITY_WORD);
            if (android.os.Build.VERSION.SDK_INT >= 28) info.setScreenReaderFocusable(true);
        }

        @Override public void onInitializeAccessibilityEvent(View host, android.view.accessibility.AccessibilityEvent event) {
            super.onInitializeAccessibilityEvent(host, event);
            String name = nameOf(host);
            if (name.length() > 0 && event.getText().isEmpty()) event.getText().add(name);
        }

        @Override public boolean performAccessibilityAction(View host, int action, android.os.Bundle args) {
            boolean next = action == android.view.accessibility.AccessibilityNodeInfo.ACTION_NEXT_AT_MOVEMENT_GRANULARITY;
            boolean prev = action == android.view.accessibility.AccessibilityNodeInfo.ACTION_PREVIOUS_AT_MOVEMENT_GRANULARITY;
            if (!next && !prev) return super.performAccessibilityAction(host, action, args);
            String name = nameOf(host);
            if (name.length() == 0 || args == null) return super.performAccessibilityAction(host, action, args);
            int gran = args.getInt(android.view.accessibility.AccessibilityNodeInfo.ACTION_ARGUMENT_MOVEMENT_GRANULARITY_INT);
            java.text.BreakIterator it;
            if (gran == android.view.accessibility.AccessibilityNodeInfo.MOVEMENT_GRANULARITY_CHARACTER) {
                it = java.text.BreakIterator.getCharacterInstance();
            } else if (gran == android.view.accessibility.AccessibilityNodeInfo.MOVEMENT_GRANULARITY_WORD) {
                it = java.text.BreakIterator.getWordInstance();
            } else {
                return false;
            }
            it.setText(name);
            Integer saved = pos.get(host);
            int cur = saved == null ? (next ? 0 : name.length()) : Math.max(0, Math.min(name.length(), saved));
            int from, to;
            if (next) {
                if (cur >= name.length()) return false;
                from = cur;
                to = it.following(cur);
                if (to == java.text.BreakIterator.DONE) to = name.length();
            } else {
                if (cur <= 0) return false;
                to = cur;
                from = it.preceding(cur);
                if (from == java.text.BreakIterator.DONE) from = 0;
            }
            pos.put(host, next ? to : from);
            android.view.accessibility.AccessibilityEvent ev = android.view.accessibility.AccessibilityEvent.obtain(
                    android.view.accessibility.AccessibilityEvent.TYPE_VIEW_TEXT_TRAVERSED_AT_MOVEMENT_GRANULARITY);
            host.onInitializeAccessibilityEvent(ev);
            ev.setFromIndex(from);
            ev.setToIndex(to);
            ev.setMovementGranularity(gran);
            ev.setAction(action);
            ev.getText().clear();
            ev.getText().add(name);
            host.sendAccessibilityEventUnchecked(ev);
            return true;
        }
    }

    private final KeyA11y keyA11y = new KeyA11y();

    /** Gives a key, a button or a check box the complete screen reader node (see KeyA11y). */
    private <T extends View> T a11y(T v) {
        v.setAccessibilityDelegate(keyA11y);
        v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        return v;
    }

    private Button makeButton(String label, String desc, int color, int textColor, int textSp, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(label);
        b.setContentDescription(desc != null ? desc : label);
        b.setAllCaps(false);
        b.setTextSize(textSp);
        b.setTextColor(textColor);
        b.setBackground(shape(color, 10));
        b.setMinHeight(0);
        b.setMinimumHeight(0);
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setPadding(px(2), 0, px(2), 0);
        b.setStateListAnimator(null);
        if (l != null) b.setOnClickListener(l);
        return a11y(b);
    }

    /** A key fills its whole cell, so that there is no gap between two keys where a finger is on no key. The gap is only drawn. */
    private LinearLayout.LayoutParams keyCell(float w) {
        return new LinearLayout.LayoutParams(0, px(KEY_H + 4), w);
    }

    private android.graphics.drawable.Drawable inset(android.graphics.drawable.Drawable d) {
        return new android.graphics.drawable.InsetDrawable(d, px(2));
    }

    private LinearLayout.LayoutParams cell(float w, int heightDp, int marginDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, px(heightDp), w);
        lp.setMargins(px(marginDp), px(marginDp), px(marginDp), px(marginDp));
        return lp;
    }

    private void paint(Button b, int color) { b.setBackground(shape(color, 10)); }

    // ================== top bar, status, panel ==================
    private void buildView() {
        rootView = new LinearLayout(this);
        rootView.setOrientation(LinearLayout.VERTICAL);
        rootView.setBackgroundColor(Color.parseColor("#E8ECEF"));
        rootView.setPadding(px(3), px(2), px(3), px(4));

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        dictateBtn = makeButton("Dictate", "Dictate, off. Double tap to start", Color.parseColor("#1565C0"), Color.WHITE, 18,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { if (listening) onStop(); else onDictate(); }
                });
        stopBtn = makeButton("Stop Recording", "Stop Recording", Color.parseColor("#C62828"), Color.WHITE, 17,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { onStop(); }
                });
        stopBtn.setVisibility(View.GONE);
        settingsBtn = makeButton("Settings", "Settings", Color.parseColor("#546E7A"), Color.WHITE, 17,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { showPanel(panel.getVisibility() != View.VISIBLE); }
                });
        bar.addView(dictateBtn, cell(2f, BAR_H, 2));
        bar.addView(stopBtn, cell(2f, BAR_H, 2));
        bar.addView(settingsBtn, cell(1.4f, BAR_H, 2));
        rootView.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        status = new TextView(this);
        status.setTextSize(13);
        status.setTextColor(Color.parseColor("#37474F"));
        status.setSingleLine(true);
        status.setEllipsize(TextUtils.TruncateAt.END);
        status.setPadding(px(6), 0, px(6), 0);
        status.setMinHeight(px(18));
        rootView.addView(status, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        keysBox = new LinearLayout(this);
        keysBox.setOrientation(LinearLayout.VERTICAL);
        rootView.addView(keysBox, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        buildPanel();
        buildKeys();
        refreshPanel();
    }

    private CheckBox makeCheck(String label, CompoundButton.OnCheckedChangeListener l) {
        CheckBox c = new CheckBox(this);
        c.setText(label);
        c.setContentDescription(label);
        c.setTextSize(18);
        c.setTextColor(Color.parseColor("#102027"));
        c.setButtonTintList(new ColorStateList(
                new int[][]{new int[]{android.R.attr.state_checked}, new int[]{}},
                new int[]{Color.parseColor("#1565C0"), Color.parseColor("#455A64")}));
        c.setOnCheckedChangeListener(l);
        c.setMinHeight(px(48));
        return a11y(c);
    }

    private Button panelButton(String label, View.OnClickListener l) {
        return makeButton(label, label, Color.WHITE, Color.parseColor("#102027"), 16, l);
    }

    private void buildPanel() {
        panel = new ScrollView(this);
        panel.setVisibility(View.GONE);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(px(4), px(2), px(4), px(2));

        translateBox = makeCheck("Translation", new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton b, boolean on) {
                if (binding) return;
                Cfg.setAiTranslate(DictateIME.this, on);
                // keep the "language to type" valid for the list that belongs to the new state
                String[] codes = on ? Cfg.LANG_CODES : Cfg.TYPE_OFF_CODES;
                Cfg.setAiOutCode(DictateIME.this, codes[Cfg.indexOf(codes, Cfg.aiOutCode(DictateIME.this))]);
                refreshPanel();
                say(on ? "Translation on" : "Translation off");
            }
        });
        aiBox = makeCheck("AI", new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton b, boolean on) {
                if (binding) return;
                Cfg.setAiOn(DictateIME.this, on);
                say(on ? "AI on" : "AI off");
            }
        });
        aiEmojiBox = makeCheck("AI emoji", new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton b, boolean on) {
                if (binding) return;
                Cfg.setAiEmoji(DictateIME.this, on);
                say(!on ? "AI emoji off" : Cfg.aiOn(DictateIME.this) ? "AI emoji on" : "AI emoji on, also turn AI on");
            }
        });
        aiSymbolBox = makeCheck("AI beautify with symbols", new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton b, boolean on) {
                if (binding) return;
                Cfg.setAiSymbols(DictateIME.this, on);
                say(!on ? "AI symbols off" : Cfg.aiOn(DictateIME.this) ? "AI symbols on" : "AI symbols on, they work only when AI is on");
            }
        });
        noiseBox = makeCheck("Remove noise", new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton b, boolean on) {
                if (binding) return;
                Cfg.setAiNoise(DictateIME.this, on);
                say(on ? "Remove noise on" : "Remove noise off, every faint sound is sent");
            }
        });
        promptBox = makeCheck("My own AI prompt", new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton b, boolean on) {
                if (binding) return;
                Cfg.setAiPromptOn(DictateIME.this, on);
                say(on ? "My own prompt on" : "My own prompt off");
            }
        });
        keysBoxCheck = makeCheck("Show keyboard", new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton b, boolean on) {
                if (binding) return;
                Cfg.setShowKeys(DictateIME.this, on);
                say(on ? "Keyboard keys shown" : "Keyboard keys hidden, only Dictate and Settings are shown");
            }
        });
        longBox = makeCheck("Long press types the character under the key", new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton b, boolean on) {
                if (binding) return;
                Cfg.setKbLongOn(DictateIME.this, on);
                buildKeys();
                say(on ? "Long press on: holding a key types the character under it"
                        : "Long press off: a touch types the character, holding does nothing more");
            }
        });
        dblBox = makeCheck("Type with double touch (unchecked: single touch)", new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton b, boolean on) {
                if (binding) return;
                Cfg.setKbDouble(DictateIME.this, on);
                say(on ? "Double touch typing: touch to hear a key, double touch to type"
                        : "Single touch typing: touch to hear a key, lift the finger to type it");
            }
        });
        hintBox = makeCheck("Show the character under each key (small)", new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton b, boolean on) {
                if (binding) return;
                Cfg.setKbHint(DictateIME.this, on);
                buildKeys();
                say(on ? "The character under each key is shown" : "The character under each key is hidden");
            }
        });
        longLabel = new TextView(this);
        longLabel.setTextSize(16);
        longLabel.setTextColor(Color.parseColor("#102027"));
        longLabel.setPadding(px(6), px(4), px(6), 0);
        longSeek = new android.widget.SeekBar(this);
        longSeek.setMax(28);                                  // 100 ms ... 1500 ms in steps of 50 ms
        longSeek.setContentDescription("Long press time in milliseconds");
        longSeek.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(android.widget.SeekBar sb, int progress, boolean fromUser) {
                if (binding) return;
                Cfg.setKbLongMs(DictateIME.this, 100 + progress * 50);
                showLongMs();
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar sb) { }
            @Override public void onStopTrackingTouch(android.widget.SeekBar sb) { say("Long press time " + Cfg.kbLongMs(DictateIME.this) + " milliseconds"); }
        });
        LinearLayout msRow = new LinearLayout(this);
        msRow.setGravity(Gravity.CENTER_VERTICAL);
        msRow.addView(makeButton("\u2212", "Shorter long press time", Color.WHITE, Color.parseColor("#102027"), 20,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { stepLongMs(-50); }
                }), cell(1f, 46, 2));
        msRow.addView(longSeek, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 4f));
        msRow.addView(makeButton("+", "Longer long press time", Color.WHITE, Color.parseColor("#102027"), 20,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { stepLongMs(50); }
                }), cell(1f, 46, 2));
        col.addView(translateBox);
        col.addView(aiBox);
        col.addView(aiEmojiBox);
        col.addView(aiSymbolBox);
        col.addView(noiseBox);
        col.addView(promptBox);
        col.addView(keysBoxCheck);
        col.addView(dblBox);
        col.addView(longBox);
        col.addView(hintBox);
        col.addView(longLabel);
        col.addView(msRow);

        modeBtn = panelButton("", new View.OnClickListener() {
            @Override public void onClick(View v) { pickMode(); }
        });
        spokenBtn = panelButton("", new View.OnClickListener() {
            @Override public void onClick(View v) { pickSpoken(); }
        });
        typeBtn = panelButton("", new View.OnClickListener() {
            @Override public void onClick(View v) { pickType(); }
        });
        col.addView(modeBtn, cell1(46));
        col.addView(spokenBtn, cell1(46));
        col.addView(typeBtn, cell1(46));

        LinearLayout r1 = new LinearLayout(this);
        r1.addView(makeButton("Settings", "Open the app Settings", Color.parseColor("#1565C0"), Color.WHITE, 16,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { openApp(SettingsActivity.class); }
                }), cell(1f, 46, 2));
        r1.addView(makeButton("Open app", "Open the main application", Color.parseColor("#1565C0"), Color.WHITE, 16,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { openApp(MainActivity.class); }
                }), cell(1f, 46, 2));
        col.addView(r1);

        LinearLayout r2 = new LinearLayout(this);
        r2.addView(panelButton("Add keyboard", new View.OnClickListener() {
            @Override public void onClick(View v) { addKeyboard(); }
        }), cell(1f, 46, 2));
        r2.addView(panelButton("Choose keyboard", new View.OnClickListener() {
            @Override public void onClick(View v) { switchKeyboard(); }
        }), cell(1f, 46, 2));
        col.addView(r2);
        LinearLayout r3b = new LinearLayout(this);
        r3b.addView(panelButton("Back to keys", new View.OnClickListener() {
            @Override public void onClick(View v) { showPanel(false); }
        }), cell(1f, 46, 2));
        col.addView(r3b);

        panel.addView(col);
        rootView.addView(panel, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(4 * (KEY_H + 4))));
    }

    private LinearLayout.LayoutParams cell1(int heightDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(heightDp));
        lp.setMargins(px(2), px(2), px(2), px(2));
        return lp;
    }

    /**
     * The keyboard language is the language that is dictated (phone recognition and AI alike), for English, Urdu, Hindi and Arabic.
     * With Translation ON the language I speak stays as chosen in Settings (for example speak Urdu, type English).
     */
    private void syncDictationLanguage() {
        if (Cfg.aiTranslate(this)) return;
        String id = LAYOUTS[layoutIx].id;
        String out = Cfg.aiOutCode(this);
        if (id.equals("en")) {
            if (out.equals("roman_ur")) {
                // Roman Urdu: Urdu is spoken, English letters are typed
                Cfg.setLang(this, "urdu_english");
                Cfg.setAiSpokenCode(this, "");
            } else {
                // English (USA): English is spoken and typed
                Cfg.setLang(this, "english");
                Cfg.setAiOutCode(this, "en");
                Cfg.setAiSpokenCode(this, "");
            }
            return;
        }
        if (out.equals("en")) Cfg.setAiOutCode(this, "");
        if (id.equals("ur")) Cfg.setLang(this, "urdu_english");
        else if (id.equals("hi")) Cfg.setLang(this, "hindi_english");
        Cfg.setAiSpokenCode(this, id.equals("ar") ? "ar" : "");
    }

    private void showLongMs() {
        if (longLabel == null) return;
        int ms = Cfg.kbLongMs(this);
        longLabel.setText("Long press time: " + ms + " ms");
        if (android.os.Build.VERSION.SDK_INT >= 30 && longSeek != null) longSeek.setStateDescription(ms + " milliseconds");
    }

    private void stepLongMs(int delta) {
        int ms = Cfg.kbLongMs(this) + delta;
        Cfg.setKbLongMs(this, ms);
        binding = true;
        try { longSeek.setProgress((Cfg.kbLongMs(this) - 100) / 50); } finally { binding = false; }
        showLongMs();
        say("Long press time " + Cfg.kbLongMs(this) + " milliseconds");
    }

    private void showPanel(boolean on) {
        if (panel == null) return;
        panel.setVisibility(on ? View.VISIBLE : View.GONE);
        // the letter keys show only when the panel is closed and Show keyboard is checked
        keysBox.setVisibility(on || !Cfg.showKeys(this) ? View.GONE : View.VISIBLE);
        settingsBtn.setContentDescription(on ? "Settings, open. Double tap to go back to the keys" : "Settings");
        if (on) refreshPanel();
    }

    /** Reads the saved choices again (they are the same ones as in the app's Settings). */
    private void refreshPanel() {
        if (translateBox == null) return;
        binding = true;
        try {
            translateBox.setChecked(Cfg.aiTranslate(this));
            aiBox.setChecked(Cfg.aiOn(this));
            aiEmojiBox.setChecked(Cfg.aiEmoji(this));
            aiSymbolBox.setChecked(Cfg.aiSymbols(this));
            noiseBox.setChecked(Cfg.aiNoise(this));
            promptBox.setChecked(Cfg.aiPromptOn(this));
            keysBoxCheck.setChecked(Cfg.showKeys(this));
            dblBox.setChecked(Cfg.kbDouble(this));
            longBox.setChecked(Cfg.kbLongOn(this));
            hintBox.setChecked(Cfg.kbHint(this));
            longSeek.setProgress((Cfg.kbLongMs(this) - 100) / 50);
        } finally {
            binding = false;
        }
        showLongMs();
        Modes.Mode m = Modes.byId(Cfg.getLang(this));
        modeBtn.setText("Typing language: " + m.label);
        spokenBtn.setText("I speak: " + Cfg.SPOKEN_NAMES[Cfg.indexOf(Cfg.SPOKEN_CODES, Cfg.aiSpokenCode(this))]);
        boolean tr = Cfg.aiTranslate(this);
        String[] codes = tr ? Cfg.LANG_CODES : Cfg.TYPE_OFF_CODES;
        String[] names = tr ? Cfg.LANG_NAMES : Cfg.TYPE_OFF_NAMES;
        typeBtn.setText((tr ? "Translate into: " : "Type in: ") + names[Cfg.indexOf(codes, Cfg.aiOutCode(this))]);
    }

    private void pickList(String title, final String[] names, final int current, final Picked p) {
        try {
            AlertDialog.Builder b = new AlertDialog.Builder(new ContextThemeWrapper(this, android.R.style.Theme_DeviceDefault_Light_Dialog_Alert));
            b.setTitle(title);
            b.setSingleChoiceItems(names, current, new DialogInterface.OnClickListener() {
                @Override public void onClick(DialogInterface d, int which) {
                    d.dismiss();
                    p.pick(which);
                    refreshPanel();
                }
            });
            b.setNegativeButton("Cancel", null);
            AlertDialog d = b.create();
            WindowManager.LayoutParams lp = d.getWindow().getAttributes();
            lp.token = rootView.getWindowToken();
            lp.type = WindowManager.LayoutParams.TYPE_APPLICATION_ATTACHED_DIALOG;
            d.getWindow().setAttributes(lp);
            d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
            d.show();
        } catch (Exception e) {
            say("Could not open the list. Use the app Settings button");
        }
    }

    private interface Picked { void pick(int which); }

    private void pickMode() {
        if (listening) return;
        pickList("Typing language", Modes.labels().toArray(new String[0]), Modes.indexOf(Cfg.getLang(this)), new Picked() {
            @Override public void pick(int w) { Cfg.setLang(DictateIME.this, Modes.ALL[w].id); }
        });
    }

    private void pickSpoken() {
        pickList("Language I speak", Cfg.SPOKEN_NAMES, Cfg.indexOf(Cfg.SPOKEN_CODES, Cfg.aiSpokenCode(this)), new Picked() {
            @Override public void pick(int w) { Cfg.setAiSpokenCode(DictateIME.this, Cfg.SPOKEN_CODES[w]); }
        });
    }

    private void pickType() {
        final boolean tr = Cfg.aiTranslate(this);
        final String[] codes = tr ? Cfg.LANG_CODES : Cfg.TYPE_OFF_CODES;
        String[] names = tr ? Cfg.LANG_NAMES : Cfg.TYPE_OFF_NAMES;
        pickList(tr ? "Translate into" : "Language to type", names, Cfg.indexOf(codes, Cfg.aiOutCode(this)), new Picked() {
            @Override public void pick(int w) {
                Cfg.setAiOutCode(DictateIME.this, codes[w]);
                if (!tr && (codes[w].equals("en") || codes[w].equals("roman_ur"))) {
                    // English (USA) and Roman Urdu are both typed with the English keyboard
                    layoutIx = 0;
                    Cfg.p(DictateIME.this).edit().putInt("kb_layout", 0).commit();
                    symbols = false;
                    shift = 0;
                    syncDictationLanguage();
                    buildKeys();
                }
            }
        });
    }

    /** Shows a short message and lets the screen reader read it. */
    private void say(String msg) {
        if (status == null) return;
        status.setText(msg);
        if (msg != null && !msg.isEmpty()) {
            try { status.announceForAccessibility(msg); } catch (Exception e) { }
        }
    }

    private void setListening(boolean on) {
        listening = on;
        if (!on) stopping = false;
        if (stopBtn == null) return;
        stopBtn.setVisibility(on ? View.VISIBLE : View.GONE);
        // the words on the Dictate button never change while the microphone is open: a screen reader would read them
        // aloud and the microphone could hear them. Only the colour tells that it is on.
        paint(dictateBtn, Color.parseColor(on ? "#2E7D32" : "#1565C0"));
    }

    // ================== other screens ==================
    private void openApp(Class<?> cls) {
        Intent i = new Intent(this, cls);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { startActivity(i); } catch (Exception e) { say("Could not open the app"); }
    }

    private void openMain(boolean askMic) {
        Intent i = new Intent(this, MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        if (askMic) i.putExtra("ask_mic", true);
        try { startActivity(i); } catch (Exception e) { }
    }

    private void openTypingBox(String text, boolean auto) {
        Intent i = new Intent(this, TypingBoxActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        i.putExtra("text", text == null ? "" : text);
        i.putExtra("auto", auto);
        try { startActivity(i); } catch (Exception e) { }
    }

    /** Opens the keyboard list of Android, where more keyboards can be turned on. Then Choose keyboard picks the one to type with. */
    private void addKeyboard() {
        Intent i = new Intent(android.provider.Settings.ACTION_INPUT_METHOD_SETTINGS);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { startActivity(i); } catch (Exception e) { say("Could not open the keyboard settings"); }
    }

    private void switchKeyboard() {
        try {
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.showInputMethodPicker();
        } catch (Exception e) { }
    }

    // ================== Dictate / Stop ==================
    private void onDictate() {
        if (listening) return;
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            say("Microphone permission is needed. Opening the app to allow it");
            openMain(true);
            return;
        }
        if (getCurrentInputConnection() == null) {
            openTypingBox("", true);       // no text field: the typing box opens and listens
            return;
        }
        showPanel(false);
        startListening();
    }

    private Runnable pendingStart;
    private boolean stopping;

    /** Shows a message without any spoken announcement (used while the microphone may be open). */
    private void quiet(String msg) {
        if (status != null) status.setText(msg);
    }

    private void startListening() {
        final Modes.Mode m = Modes.byId(Cfg.getLang(this));
        setListening(true);
        stopping = false;
        String sp = Cfg.aiSpokenCode(this);
        quiet("Listening, " + (sp.isEmpty() ? m.label : Cfg.spokenName(sp)));
        final VoiceEngine.Callback cb = new VoiceEngine.Callback() {
            @Override public void onText(String withPunct, String raw) {
                setListening(false);
                String text = Cfg.addPunct(DictateIME.this) ? withPunct
                        : Cfg.decorate(DictateIME.this, raw) + Cfg.stopSuffix(DictateIME.this);
                InputConnection ic = getCurrentInputConnection();
                if (ic != null) ic.commitText(text, 1);
                else openTypingBox(text, false);
                if (Cfg.speakResult(DictateIME.this)) say(raw); else quiet("");
            }
            @Override public void onFail(int code) {
                setListening(false);
                say(VoiceEngine.errorText(code));
                if (code == 5 || code == 9) openTypingBox("", true);
            }
            @Override public void onWarning(String w) { if (listening) quiet(w); else say(w); }
        };
        pendingStart = new Runnable() {
            @Override public void run() {
                pendingStart = null;
                if (listening) engine.start(m, cb);
            }
        };
        // with a screen reader on, the microphone opens a moment later so that the reader has finished speaking
        AccessibilityManager am = (AccessibilityManager) getSystemService(Context.ACCESSIBILITY_SERVICE);
        if (am != null && am.isEnabled()) h.postDelayed(pendingStart, 450);
        else pendingStart.run();
    }

    /**
     * Stop: the microphone is stopped at once. The buttons stay as they are for a moment, so that the screen reader does not
     * move its focus and speak while the last words are being finished; then they go back. The words heard are still typed.
     */
    private void onStop() {
        if (!listening || stopping) return;
        stopping = true;
        if (pendingStart != null) {                 // stopped before the microphone had opened
            h.removeCallbacks(pendingStart);
            pendingStart = null;
            setListening(false);
            quiet("Stopped");
            return;
        }
        try { engine.stop(); } catch (Exception e) { }
        quiet("Stopped, finishing the text");
        h.postDelayed(new Runnable() {
            @Override public void run() {
                if (stopping) {
                    stopping = false;
                    setListening(false);
                }
            }
        }, 700);
    }

    // ================== keys ==================
    private static final String[] SYM_PAGE1 = {
        "1 2 3 4 5 6 7 8 9 0",
        "@ # $ % & - + ( ) /",
        "* \" ' : ; ! ? _"};
    private static final String[] SYM_PAGE2 = {
        "~ ` | \u2022 \u221A \u03C0 \u00F7 \u00D7 \u00B6 \u2206",
        "\u00A3 \u00A2 \u20AC \u00A5 ^ \u00B0 = { } \\",
        "% \u00A9 \u00AE \u2122 \u2713 [ ] < >"};

    private static final String DIG_LATIN = "1 2 3 4 5 6 7 8 9 0";
    private static final String DIG_URDU = "\u06F1 \u06F2 \u06F3 \u06F4 \u06F5 \u06F6 \u06F7 \u06F8 \u06F9 \u06F0";
    private static final String DIG_ARABIC = "\u0661 \u0662 \u0663 \u0664 \u0665 \u0666 \u0667 \u0668 \u0669 \u0660";
    private static final String DIG_HINDI = "\u0967 \u0968 \u0969 \u096A \u096B \u096C \u096D \u096E \u096F \u0966";

    // The ONE character that belongs under a key. A long press on the key types exactly this character.
    // Key: layout id + ":" + typed character. Written for this app.
    private static final java.util.HashMap<String, String> SEC = new java.util.HashMap<>();
    static {
        // ---- Urdu: the hamza forms that belong to the letters ----
        SEC.put("ur:\u0627", "\u0622");                // alif gives alif madda
        SEC.put("ur:\u0648", "\u0624");                // waw gives waw with hamza
        SEC.put("ur:\u06CC", "\u0626");                // yeh gives yeh with hamza
        SEC.put("ur:\u06D2", "\u06D3");                // bari ye gives bari ye with hamza
        SEC.put("ur:\u06C1", "\u06C3");                // heh goal gives teh marbuta goal
        // ---- Arabic ----
        SEC.put("ar:\u0627", "\u0623");                // alif gives alif with hamza above
        SEC.put("ar:\u0648", "\u0624");                // waw gives waw with hamza
        SEC.put("ar:\u064A", "\u0626");                // yeh gives yeh with hamza
        SEC.put("ar:\u0649", "\u064A");                // alef maksura gives yeh
        SEC.put("ar:\u0628", "\u067E");                // beh gives peh
        SEC.put("ar:\u062C", "\u0686");                // jeem gives cheh
        SEC.put("ar:\u0632", "\u0698");                // zain gives jeh
        SEC.put("ar:\u0643", "\u06AF");                // kaf gives gaf
        SEC.put("ar:\u0644", "\u0644\u0627");          // lam gives lam alif
        // ---- Hindi ----
        SEC.put("hi:\u0915", "\u0915\u094D\u0937");    // ka gives kssa
        SEC.put("hi:\u0916", "\u0916\u093C");          // kha gives khha
        SEC.put("hi:\u0917", "\u0917\u093C");          // ga gives ghha
        SEC.put("hi:\u091C", "\u091C\u093C");          // ja gives za
        SEC.put("hi:\u0921", "\u0921\u093C");          // dda gives rra
        SEC.put("hi:\u0922", "\u0922\u093C");          // ddha gives rha
        SEC.put("hi:\u092B", "\u092B\u093C");          // pha gives fa
        SEC.put("hi:\u0924", "\u0924\u094D\u0930");    // ta gives tra
        SEC.put("hi:\u0936", "\u0936\u094D\u0930");    // sha gives shra
        SEC.put("hi:\u0930", "\u090B");                // ra gives vocalic ri
        SEC.put("hi:\u0913", "\u0911");                // o gives candra o
        SEC.put("hi:\u0902", "~\u0901");               // anusvara gives chandrabindu
        SEC.put("hi:\u093E", "~\u0949");               // aa sign gives candra o sign
        SEC.put("hi:\u0942", "~\u0943");               // uu sign gives ri sign
    }

    /** What the screen reader says for a key. Only the name of the character, never the word "button". */
    private static String spoken(String k) {
        switch (k) {
            case ",": return "comma";
            case ".": return "full stop";
            case "@": return "at";
            case "#": return "hash";
            case "$": return "dollar";
            case "%": return "percent";
            case "&": return "and sign";
            case "-": return "dash";
            case "_": return "underscore";
            case "+": return "plus";
            case "=": return "equals";
            case "(": return "open bracket";
            case ")": return "close bracket";
            case "[": return "open square bracket";
            case "]": return "close square bracket";
            case "{": return "open brace";
            case "}": return "close brace";
            case "<": return "less than";
            case ">": return "greater than";
            case "/": return "slash";
            case "\\": return "backslash";
            case "|": return "vertical bar";
            case "*": return "star";
            case "^": return "caret";
            case "~": return "tilde";
            case "`": return "grave accent";
            case "\"": return "double quote";
            case "'": return "single quote";
            case ":": return "colon";
            case ";": return "semicolon";
            case "!": return "exclamation mark";
            case "?": return "question mark";
            case "\u2022": return "bullet";
            case "\u221A": return "square root";
            case "\u03C0": return "pi";
            case "\u00F7": return "division sign";
            case "\u00D7": return "multiplication sign";
            case "\u00B6": return "paragraph sign";
            case "\u2206": return "delta";
            case "\u00A3": return "pound";
            case "\u00A2": return "cent";
            case "\u20AC": return "euro";
            case "\u00A5": return "yen";
            case "\u20B9": return "rupee";
            case "\u00B0": return "degree";
            case "\u00A9": return "copyright";
            case "\u00AE": return "registered";
            case "\u2122": return "trademark";
            case "\u2713": return "check mark";
            case "\u2013": return "en dash";
            case "\u2014": return "em dash";
            case "\u2018": return "left single quote";
            case "\u2019": return "right single quote";
            case "\u201C": return "left double quote";
            case "\u201D": return "right double quote";
            case "\u00AB": return "left double angle quote";
            case "\u00BB": return "right double angle quote";
            case "\u2030": return "per mille";
            case "\u00B1": return "plus or minus";
            case "\u00BF": return "inverted question mark";
            case "\u00A1": return "inverted exclamation mark";
            case "\u2260": return "not equal";
            case "\u2248": return "almost equal";
            case "\u2264": return "less than or equal";
            case "\u2265": return "greater than or equal";
            case "\u06D4": return "Urdu full stop";
            case "\u0964": return "Hindi full stop";
            case "\u0965": return "double danda";
            case "\u060C": return "Arabic comma";
            case "\u061F": return "Arabic question mark";
            case "\u061B": return "Arabic semicolon";
            case "\u066A": return "percent";
            // Arabic and Urdu marks
            case "\u064E": return "fatha";
            case "\u064B": return "fathatan";
            case "\u064F": return "damma";
            case "\u064C": return "dammatan";
            case "\u0650": return "kasra";
            case "\u064D": return "kasratan";
            case "\u0651": return "shadda";
            case "\u0652": return "sukun";
            case "\u0670": return "dagger alif";
            case "\u0654": return "hamza above";
            // Hindi signs
            case "\u093E": return "aa sign";
            case "\u093F": return "i sign";
            case "\u0940": return "ii sign";
            case "\u0941": return "u sign";
            case "\u0942": return "uu sign";
            case "\u0943": return "ri sign";
            case "\u0947": return "e sign";
            case "\u0948": return "ai sign";
            case "\u094B": return "o sign";
            case "\u094C": return "au sign";
            case "\u0949": return "candra o sign";
            case "\u094D": return "halant";
            case "\u0902": return "anusvara";
            case "\u0901": return "chandrabindu";
            case "\u0903": return "visarga";
            case "\u093C": return "nukta";
            default: return k;
        }
    }

    private LinearLayout newRow() {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER);
        keysBox.addView(r, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return r;
    }

    private void spacer(LinearLayout row, float w) {
        if (w <= 0) return;
        row.addView(new View(this), new LinearLayout.LayoutParams(0, px(KEY_H + 4), w));
    }

    private android.graphics.drawable.StateListDrawable pressable(int color) {
        android.graphics.drawable.StateListDrawable d = new android.graphics.drawable.StateListDrawable();
        d.addState(new int[]{android.R.attr.state_pressed}, shape(Color.parseColor("#B3E5FC"), 10));
        d.addState(new int[]{}, shape(color, 10));
        return d;
    }

    /** A character key that also draws, small in its corner, the character that a long press types. */
    private final class KeyView extends TextView {
        private String hintText;
        private final android.graphics.Paint hp = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        KeyView(Context c) {
            super(c);
            hp.setColor(Color.parseColor("#607D8B"));
            hp.setTextSize(11f * getResources().getDisplayMetrics().scaledDensity);
            hp.setTextAlign(android.graphics.Paint.Align.RIGHT);
        }
        void setHint2(String t) { hintText = t; invalidate(); }
        @Override protected void onDraw(android.graphics.Canvas canvas) {
            super.onDraw(canvas);
            if (hintText != null) canvas.drawText(hintText, getWidth() - px(4), px(13), hp);
        }
    }

    /**
     * A character key. It is a text view that can be clicked, not a Button, so TalkBack and Jieshuo say only the name of the
     * character (for example "A") and not "A button". It can get the screen reader focus and is clicked by a double tap.
     */
    private KeyView charKey(String shown, String desc) {
        KeyView t = new KeyView(this);
        t.setText(shown);
        t.setContentDescription(desc);
        t.setGravity(Gravity.CENTER);
        t.setTextSize(22);
        t.setTextColor(Color.parseColor("#102027"));
        t.setBackground(inset(pressable(Color.WHITE)));
        t.setClickable(true);
        t.setFocusable(true);
        t.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        return a11y(t);
    }

    /** A row word as {shown, typed}. */
    private static String[] parseToken(String token) {
        if (token.length() > 1 && token.startsWith("~")) {
            String typed = token.substring(1);
            return new String[]{"\u25CC" + typed, typed};
        }
        if (token.length() > 1 && token.startsWith("^")) {
            String typed = token.substring(1);
            return new String[]{"\u0640" + typed, typed};
        }
        int bar = token.indexOf('|');
        if (bar > 0) return new String[]{token.substring(0, bar), token.substring(bar + 1)};
        return new String[]{token, token};
    }

    /** The one character under a key, or null. On the top row of Urdu and Arabic that is the digit. */
    private String secondaryFor(String typed, int digitIdx) {
        Layout L = LAYOUTS[layoutIx];
        String s = SEC.get(L.id + ":" + typed);
        if (s == null && digitIdx >= 0 && digitIdx < 10) s = DIG_LATIN.split(" ")[digitIdx];
        return s;
    }

    private boolean screenReaderTouch() {
        AccessibilityManager am = (AccessibilityManager) getSystemService(Context.ACCESSIBILITY_SERVICE);
        return am != null && am.isTouchExplorationEnabled();
    }

    /**
     * Typing with a key. A touch that ends on the key types the character. A finger that stays on the key for the chosen number of
     * milliseconds types the character under it instead (only when the long press check box is on). The character is typed into the
     * text field, nothing is pasted. With a screen reader on, the double tap types and a long press (double tap and hold, or the
     * action menu) types the character under the key.
     */
    private void bindKey(final KeyView k, final String prim, final String sec) {
        k.setOnClickListener(guard(new View.OnClickListener() {
            @Override public void onClick(View v) { typeLater(prim); }
        }));
        k.setTag(sec);
        if (sec != null) {
            k.setLongClickable(true);
            k.setOnLongClickListener(new View.OnLongClickListener() {
                @Override public boolean onLongClick(View v) {
                    if (!Cfg.kbLongOn(DictateIME.this)) return false;
                    typeKey(sec);
                    return true;
                }
            });
        }
        k.setOnTouchListener(slideListener);
        slideKeys.add(k);
    }

    // ---------------- finger slide: only the key where the finger is lifted types ----------------
    // A finger put on a key may slide over other keys. Nothing is typed on the way. When the finger is lifted, the key under the
    // finger is typed (the key that was first touched is not typed, if the finger left it). Keeping the finger on a key for the long
    // press time types the character under that key; sliding to another key starts the time again for that key.

    private final java.util.ArrayList<View> slideKeys = new java.util.ArrayList<>();
    private final java.util.HashMap<View, Slide> slides = new java.util.HashMap<>();

    private final class Slide {
        View cur;
        boolean fired;
        Runnable timer;
    }

    private final View.OnTouchListener slideListener = new View.OnTouchListener() {
        @Override public boolean onTouch(View v, MotionEvent e) { return slideTouch(v, e); }
    };

    /** The normal key under the finger, or null. */
    private View keyAt(MotionEvent e) {
        float x = e.getRawX(), y = e.getRawY();
        int[] loc = new int[2];
        for (View k : slideKeys) {
            if (!k.isShown()) continue;
            k.getLocationOnScreen(loc);
            if (x >= loc[0] && x <= loc[0] + k.getWidth() && y >= loc[1] && y <= loc[1] + k.getHeight()) return k;
        }
        return null;
    }

    private void slideArm(final Slide s, final View k) {
        s.cur = k;
        s.fired = false;
        k.setPressed(true);
        Object tag = k.getTag();
        if (tag instanceof String && Cfg.kbLongOn(this)) {
            final String sec = (String) tag;
            s.timer = new Runnable() {
                @Override public void run() {
                    s.fired = true;
                    k.setPressed(false);
                    k.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
                    typeKey(sec);
                }
            };
            h.postDelayed(s.timer, Cfg.kbLongMs(this));
        }
    }

    private void slideDisarm(Slide s) {
        if (s.timer != null) h.removeCallbacks(s.timer);
        s.timer = null;
        if (s.cur != null) s.cur.setPressed(false);
    }

    private boolean slideTouch(final View origin, MotionEvent e) {
        if (screenReaderTouch()) return false;          // with a screen reader the double tap (or the lift, see below) types
        Slide s = slides.get(origin);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (s != null) slideDisarm(s);
                s = new Slide();
                slides.put(origin, s);
                slideArm(s, origin);
                return true;
            case MotionEvent.ACTION_MOVE: {
                if (s == null) return true;
                View k = keyAt(e);
                if (k != s.cur) {
                    slideDisarm(s);
                    s.cur = null;
                    s.fired = false;
                    if (k != null) slideArm(s, k);
                }
                return true;
            }
            case MotionEvent.ACTION_UP: {
                if (s == null) return true;
                final View fin = s.cur;
                boolean fired = s.fired;
                slideDisarm(s);
                slides.remove(origin);
                if (fin != null && !fired) {
                    fin.performHapticFeedback(android.view.HapticFeedbackConstants.KEYBOARD_TAP);
                    h.post(new Runnable() {
                        @Override public void run() { fin.performClick(); }
                    });
                }
                return true;
            }
            case MotionEvent.ACTION_CANCEL:
                if (s != null) slideDisarm(s);
                slides.remove(origin);
                return true;
            default:
                return true;
        }
    }

    // ---------------- single touch typing with a screen reader ----------------
    // With the screen reader on, a touch on the screen explores (the key is read aloud). When "double touch typing" is unchecked,
    // lifting the finger on a key types it, and keeping the finger on a key for the long press time types the character under it.
    // The screen reader still reads the keys as usual.

    /** A click that comes right after a lift-to-type is the same touch again (for example the screen reader's own touch typing). */
    private boolean ignoreClick() {
        if (hoverClicking) return false;
        return !Cfg.kbDouble(this) && screenReaderTouch() && android.os.SystemClock.uptimeMillis() - lastHoverType < 500;
    }

    private View.OnClickListener guard(final View.OnClickListener l) {
        return new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (ignoreClick()) return;
                l.onClick(v);
            }
        };
    }

    /** Only the normal keys (characters, space, backspace, enter, shift) work with a single touch. Every other button needs a double tap. */
    private void attachHover(View v) {
        v.setOnHoverListener(new View.OnHoverListener() {
            @Override public boolean onHover(View view, MotionEvent e) {
                if (!screenReaderTouch() || Cfg.kbDouble(DictateIME.this)) return false;
                int a = e.getActionMasked();
                if (a == MotionEvent.ACTION_HOVER_ENTER) hoverEnter(view);
                else if (a == MotionEvent.ACTION_HOVER_EXIT) hoverExit(view, e);
                return false;                         // the screen reader reads the key as always
            }
        });
    }

    private void singleTouch(Button b, View.OnClickListener l) {
        b.setOnClickListener(guard(l));
        attachHover(b);
        b.setOnTouchListener(slideListener);
        slideKeys.add(b);
    }

    private void hoverEnter(View v) {
        if (hoverTimer != null) h.removeCallbacks(hoverTimer);
        pendingView = null;
        hoverView = v;
        hoverFired = false;
        Object tag = v.getTag();
        if (tag instanceof String && Cfg.kbLongOn(this)) {
            final String sec = (String) tag;
            hoverTimer = new Runnable() {
                @Override public void run() {
                    hoverFired = true;
                    lastHoverType = android.os.SystemClock.uptimeMillis();
                    typeKey(sec);
                }
            };
            h.postDelayed(hoverTimer, Cfg.kbLongMs(this));
        }
    }

    private void hoverExit(final View v, MotionEvent e) {
        if (hoverView != v) return;
        if (hoverTimer != null) h.removeCallbacks(hoverTimer);
        hoverView = null;
        if (hoverFired) return;
        // Nothing is typed while the finger moves. When the finger slides off a key (onto another key, a gap, another button or out
        // of the keyboard) the exit is reported OUTSIDE the key. When the finger is lifted the exit is reported INSIDE the key.
        int slack = px(1);
        boolean lifted = e.getX() >= -slack && e.getY() >= -slack && e.getX() <= v.getWidth() + slack && e.getY() <= v.getHeight() + slack;
        if (!lifted) return;
        // sliding from one key to the next gives an enter on the next key at once; a lift gives nothing more
        pendingView = v;
        h.post(new Runnable() {
            @Override public void run() {
                if (pendingView != v) return;
                pendingView = null;
                lastHoverType = android.os.SystemClock.uptimeMillis();
                hoverClicking = true;
                try { v.performClick(); } finally { hoverClicking = false; }
            }
        });
    }

    /** Types after the touch has been handled (typing may rebuild the keys, for example when Shift goes off). */
    private void typeLater(final String s) {
        h.post(new Runnable() {
            @Override public void run() { typeKey(s); }
        });
    }

    private static boolean inside(View v, MotionEvent e) {
        return e.getX() >= 0 && e.getY() >= 0 && e.getX() <= v.getWidth() && e.getY() <= v.getHeight();
    }

    /** One key from a row word (see the notes at the top). digitIdx: the top row of Urdu and Arabic gives the digit when held. */
    private void addKey(LinearLayout row, String token, int digitIdx) {
        Layout L = LAYOUTS[layoutIx];
        String[] sd = parseToken(token);
        String shown = sd[0], typed = sd[1];
        if (!symbols && L.latin && shift != 0) {
            shown = shown.toUpperCase();
            typed = typed.toUpperCase();
        }
        KeyView k = charKey(shown, spoken(typed));
        String sec = secondaryFor(sd[1], digitIdx);
        String secTyped = null;
        if (sec != null) {
            String[] ss = parseToken(sec);
            secTyped = ss[1];
            if (Cfg.kbLongOn(this) && Cfg.kbHint(this)) k.setHint2(ss[0]);
        }
        bindKey(k, typed, secTyped);
        attachHover(k);
        row.addView(k, keyCell(1f));
    }

    private Button special(LinearLayout row, String label, String desc, float w, View.OnClickListener l) {
        Button b = makeButton(label, desc, Color.parseColor("#B8C4CC"), Color.parseColor("#102027"), 16, l);
        b.setBackground(inset(b.getBackground()));
        row.addView(b, keyCell(w));
        return b;
    }

    private void buildKeys() {
        if (keysBox == null) return;
        for (Slide sl : slides.values()) slideDisarm(sl);
        slides.clear();
        slideKeys.clear();
        keysBox.removeAllViews();
        Layout L = LAYOUTS[layoutIx];
        boolean shifted = shift != 0;
        java.util.ArrayList<String> rows = new java.util.ArrayList<>();
        if (symbols) {
            java.util.Collections.addAll(rows, symPage == 0 ? SYM_PAGE1 : SYM_PAGE2);
        } else {
            if (L.numRow != null) rows.add(shifted ? L.numShift : L.numRow);
            java.util.Collections.addAll(rows, (shifted && L.shifted != null) ? L.shifted : L.rows);
        }
        int cols = rows.get(0).split(" ").length;
        int last = rows.size() - 1;
        boolean digitsOnFirst = !symbols && !shifted && (L.id.equals("ur") || L.id.equals("ar"));

        for (int r = 0; r < last; r++) {
            LinearLayout row = newRow();
            String[] t = rows.get(r).split(" ");
            spacer(row, (cols - t.length) / 2f);
            for (int i = 0; i < t.length; i++) addKey(row, t[i], (r == 0 && digitsOnFirst) ? i : -1);
            spacer(row, (cols - t.length) / 2f);
        }

        // last letter / symbol row: shift (or the symbols switch), keys, backspace
        LinearLayout r3 = newRow();
        String[] t3 = rows.get(last).split(" ");
        float side = Math.max(1f, Math.min(1.5f, (cols - t3.length) / 2f));
        if (!symbols) {
            String sd = shift == 0 ? "Shift, off" : shift == 1 ? "Shift, on for one key" : "Caps lock on";
            singleTouch(special(r3, shift == 2 ? "\u21EA" : "\u21E7", sd, side, null), new View.OnClickListener() {
                @Override public void onClick(View v) {
                    Layout cur = LAYOUTS[layoutIx];
                    int max = cur.latin ? 3 : 2;
                    shift = (shift + 1) % max;
                    buildKeys();
                    say(shift == 0 ? "Shift off" : shift == 1 ? "Shift on" : "Caps lock on");
                }
            });
        } else {
            special(r3, symPage == 0 ? "=\\<" : "?123", symPage == 0 ? "More symbols" : "Symbols, first page", side,
                    new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            symPage = symPage == 0 ? 1 : 0;
                            buildKeys();
                            say(symPage == 1 ? "More symbols" : "Symbols");
                        }
                    });
        }
        float rest = Math.max(0f, cols - (side * 2 + t3.length));
        spacer(r3, rest / 2f);
        for (String k : t3) addKey(r3, k, -1);
        spacer(r3, rest / 2f);
        Button back = special(r3, "\u232B", "Backspace", side, null);
        attachBackspace(back);

        // bottom row: symbols / letters, language, comma, space, full stop, enter
        LinearLayout r4 = newRow();
        special(r4, symbols ? "ABC" : "123", symbols ? "Letters" : "Numbers and symbols", 1.5f, new View.OnClickListener() {
            @Override public void onClick(View v) {
                symbols = !symbols;
                symPage = 0;
                shift = 0;
                buildKeys();
                say(symbols ? "Symbols" : LAYOUTS[layoutIx].name + " letters");
            }
        });
        if (!symbols) {
            special(r4, L.tag, "Keyboard language " + L.name + ". Double tap for the next language", 1.3f, new View.OnClickListener() {
                @Override public void onClick(View v) {
                    layoutIx = (layoutIx + 1) % LAYOUTS.length;
                    Cfg.p(DictateIME.this).edit().putInt("kb_layout", layoutIx).commit();
                    syncDictationLanguage();
                    refreshPanel();
                    symbols = false;
                    shift = 0;
                    buildKeys();
                    say(LAYOUTS[layoutIx].name + " keyboard");
                }
            });
        }
        addKey(r4, L.comma, -1);
        Button sp = makeButton(L.name, "Space", Color.WHITE, Color.parseColor("#607D8B"), 14, null);
        sp.setBackground(inset(sp.getBackground()));
        r4.addView(sp, keyCell(4f));
        singleTouch(sp, new View.OnClickListener() {
            @Override public void onClick(View v) { typeKey(" "); }
        });
        addKey(r4, L.period, -1);
        enterBtn = special(r4, "\u21B5", "New line", 1.5f, null);
        singleTouch(enterBtn, new View.OnClickListener() {
            @Override public void onClick(View v) { pressEnter(); }
        });
        updateEnterKey();
    }

    private void typeKey(String s) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        ic.commitText(s, 1);
        if (shift == 1) {
            shift = 0;
            buildKeys();
        }
    }

    /**
     * What the Enter key does in the field that is open, like the standard keyboards: the action the field asks for (Next, Previous,
     * Search, Go, Send, Done), Go in a web address field, New line where the field takes several lines or asks for no action.
     * Returns the action number, or IME_ACTION_NONE for a new line.
     */
    private int enterAction() {
        EditorInfo ei = getCurrentInputEditorInfo();
        if (ei == null) return EditorInfo.IME_ACTION_NONE;
        if ((ei.imeOptions & EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0) return EditorInfo.IME_ACTION_NONE;
        int action = ei.imeOptions & EditorInfo.IME_MASK_ACTION;
        switch (action) {
            case EditorInfo.IME_ACTION_GO:
            case EditorInfo.IME_ACTION_SEARCH:
            case EditorInfo.IME_ACTION_SEND:
            case EditorInfo.IME_ACTION_NEXT:
            case EditorInfo.IME_ACTION_DONE:
            case EditorInfo.IME_ACTION_PREVIOUS:
                return action;
            default:
                break;
        }
        int cls = ei.inputType & InputType.TYPE_MASK_CLASS;
        if (cls == InputType.TYPE_CLASS_TEXT) {
            int var = ei.inputType & InputType.TYPE_MASK_VARIATION;
            boolean multi = (ei.inputType & InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0;
            if (!multi && var == InputType.TYPE_TEXT_VARIATION_URI) return EditorInfo.IME_ACTION_GO;
        }
        return EditorInfo.IME_ACTION_NONE;
    }

    /** The label of the Enter key: {drawn text, spoken name}. A label the app asks for is used as it is. */
    private String[] enterLabel() {
        int a = enterAction();
        switch (a) {
            case EditorInfo.IME_ACTION_GO: return new String[]{"Go", "Go"};
            case EditorInfo.IME_ACTION_SEARCH: return new String[]{"Search", "Search"};
            case EditorInfo.IME_ACTION_SEND: return new String[]{"Send", "Send"};
            case EditorInfo.IME_ACTION_NEXT: return new String[]{"Next", "Next"};
            case EditorInfo.IME_ACTION_PREVIOUS: return new String[]{"Prev", "Previous"};
            case EditorInfo.IME_ACTION_DONE: return new String[]{"Done", "Done"};
            default: return new String[]{"\u21B5", "New line"};
        }
    }

    /** Shows the right name on the Enter key. The spoken name is read again by the screen reader when it changes. */
    private void updateEnterKey() {
        if (enterBtn == null) return;
        String[] l = enterLabel();
        if (!l[1].contentEquals(enterBtn.getContentDescription() == null ? "" : enterBtn.getContentDescription())) {
            enterBtn.setContentDescription(l[1]);
        }
        if (!l[0].contentEquals(enterBtn.getText())) enterBtn.setText(l[0]);
        enterBtn.setTextSize(l[0].length() > 1 ? 13 : 16);
    }

    private void pressEnter() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        int action = enterAction();
        if (action != EditorInfo.IME_ACTION_NONE) {
            ic.performEditorAction(action);
            return;
        }
        sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER);
    }

    private void deleteOne() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        CharSequence sel = ic.getSelectedText(0);
        if (sel != null && sel.length() > 0) ic.commitText("", 1);
        else ic.deleteSurroundingTextInCodePoints(1, 0);
    }

    /** Backspace: a tap deletes one character, holding it keeps deleting. A screen reader double tap is a normal click. */
    private void attachBackspace(Button b) {
        attachHover(b);
        final Runnable repeat = new Runnable() {
            @Override public void run() {
                deleteOne();
                h.postDelayed(this, 55);
            }
        };
        b.setOnClickListener(guard(new View.OnClickListener() {
            @Override public void onClick(View v) { deleteOne(); }
        }));
        slideKeys.add(b);
        b.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View v, MotionEvent e) {
                AccessibilityManager am = (AccessibilityManager) getSystemService(Context.ACCESSIBILITY_SERVICE);
                if (am != null && am.isTouchExplorationEnabled()) return false;
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        v.setPressed(true);
                        deleteOne();
                        h.postDelayed(repeat, 420);
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        v.setPressed(false);
                        h.removeCallbacks(repeat);
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        if (!inside(v, e)) {              // the finger slid away from the key: no more deleting
                            v.setPressed(false);
                            h.removeCallbacks(repeat);
                        }
                        return true;
                    default:
                        return true;
                }
            }
        });
    }
}
