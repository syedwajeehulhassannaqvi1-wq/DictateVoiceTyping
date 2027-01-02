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
import android.view.accessibility.AccessibilityNodeInfo;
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
        NewKeyboards.Def extra;        // only for the keyboards of NewKeyboards: alternatives, spoken names, symbol row
    }

    /** The older keyboards first (their places are saved in the settings), then those of NewKeyboards. */
    private static Layout[] withNewKeyboards(Layout[] old) {
        Layout[] all = java.util.Arrays.copyOf(old, old.length + NewKeyboards.ALL.length);
        for (int i = 0; i < NewKeyboards.ALL.length; i++) {
            NewKeyboards.Def d = NewKeyboards.ALL[i];
            String[] s = d.shifted;
            int top = d.rows.length - 3;      // 1 when there is a fourth row of letters on top
            Layout l = new Layout(d.id, d.tag, d.name, d.capitals, d.rows[top], d.rows[top + 1], d.rows[top + 2],
                    s == null ? null : s[top], s == null ? null : s[top + 1], s == null ? null : s[top + 2], d.comma, d.period);
            if (top == 1) l.withNum(d.rows[0], s == null ? d.rows[0] : s[0]);
            l.extra = d;
            all[old.length + i] = l;
        }
        return all;
    }

    private static final Layout[] LAYOUTS = withNewKeyboards(new Layout[]{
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
    });


    private static final int KEY_H = 52;     // dp, one key row (plus 2 dp gap above and below): about 56 dp a row
    private static final int BAR_H = 50;     // dp, the top bar

    private final Handler h = new Handler(Looper.getMainLooper());
    private VoiceEngine engine;
    private boolean listening = false;
    private boolean previewing = false;         // live text is in the edit box
    private java.util.List<String> alternatives;
    private float dp = 1f;

    private LinearLayout rootView, keysBox;
    private ScrollView panel;
    private Button dictateBtn, stopBtn, settingsBtn;
    private Button barBtn;               // Close / Expand of the top bar
    private TextView status;
    private CheckBox translateBox, aiBox, noiseBox, promptBox, keysBoxCheck, longBox, dblBox, hintBox, aiEmojiBox, aiSymbolBox;
    private TextView longLabel;
    private android.widget.SeekBar longSeek;
    private Button modeBtn, spokenBtn, typeBtn, noiseLevelBtn;
    private Button enterBtn;
    private boolean binding = false;
    // the AI page of the keyboard settings: every AI check box and combo box, left with a Back button
    private LinearLayout mainPage, aiPage;
    // the Gesture controls page, left with a Back button like the AI page
    private LinearLayout gesturePage;
    private Button gestureBtn;
    private Button aiPageBtn, providerBtn, modelBtn, otherBtn, styleBtn;
    private CheckBox fixBox, mixedBox, englishBox, numbersBox, logBox, logTextBox, nextModelBox;

    // emoji panel (EmojiPanel.java): the toolbar button, the panel, and whether the letter keys are shown for typing its search
    private Button emojiBtn;
    private EmojiPanel emoji;
    private boolean searchKeys = false;

    // sticker panel (StickerPanel.java): the toolbar button and the panel; its search types with the same letter keys
    private Button stickerBtn;
    private StickerPanel stickers;

    // clipboard history (ClipPanel.java, ClipStore.java) and recent screenshots (ShotPanel.java, ShotStore.java): toolbar buttons and panels
    private Button clipBtn, shotBtn;
    private ClipPanel clips;
    private ShotPanel shots;
    private android.content.ClipboardManager clipMgr;
    private android.content.ClipboardManager.OnPrimaryClipChangedListener clipListener;

    // single touch typing with a screen reader (the finger is lifted on a key)
    private View hoverView, pendingView, backKey;
    private boolean hoverFired, hoverClicking;
    private Runnable hoverTimer;
    private long lastHoverType = 0;

    private int layoutIx = 0;

    /** Every keyboard of this app, for the list in Settings. Made from LAYOUTS, so a new keyboard appears there by itself. */
    static String[] keyboardIds() {
        String[] out = new String[LAYOUTS.length];
        for (int i = 0; i < out.length; i++) out[i] = LAYOUTS[i].id;
        return out;
    }

    static String[] keyboardNames() {
        String[] out = new String[LAYOUTS.length];
        for (int i = 0; i < out.length; i++) out[i] = LAYOUTS[i].name;
        return out;
    }

    private String keyboardsOff() { return Cfg.p(this).getString(Keyboards.KEY, ""); }

    /** Leaves a keyboard that was switched off in Settings. True when the keyboard was changed. */
    private boolean leaveOffKeyboard() {
        int ix = Keyboards.usable(keyboardsOff(), keyboardIds(), layoutIx);
        if (ix == layoutIx) return false;
        layoutIx = ix;
        Cfg.p(this).edit().putInt("kb_layout", layoutIx).commit();
        syncDictationLanguage();
        return true;
    }
    private boolean symbols = false;
    private int symPage = 0;          // 0 symbols, 1 more symbols
    private int shift = 0;            // 0 off, 1 next letter, 2 caps lock (English only)

    // ================== lifecycle ==================
    @Override
    public void onCreate() {
        super.onCreate();
        dp = getResources().getDisplayMetrics().density;
        engine = new VoiceEngine(this);
        layoutIx = Math.max(0, Math.min(LAYOUTS.length - 1, Cfg.p(this).getInt("kb_layout", 0)));
        ClipExpiryReceiver.purgeAll(this);          // what ended while the keyboard was not running is removed now
        startClipboardHistory();
    }

    @Override
    public void onDestroy() {
        try { if (engine != null) engine.cancel(); } catch (Exception e) { }
        stopClipboardHistory();
        h.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    @Override
    public boolean onEvaluateFullscreenMode() { return false; }

    @Override
    public View onCreateInputView() {
        View v = buildInputView();
        // Android 15+ draws behind the navigation bar: keep the bottom row of keys above it
        if (v != null && android.os.Build.VERSION.SDK_INT >= 35) {
            final int left = v.getPaddingLeft(), top = v.getPaddingTop(), right = v.getPaddingRight(), bottom = v.getPaddingBottom();
            v.setOnApplyWindowInsetsListener((view, insets) -> {
                view.setPadding(left, top, right, bottom + insets.getInsets(android.view.WindowInsets.Type.navigationBars()).bottom);
                return insets;
            });
        }
        return v;
    }

    /** Lets the person replace the typed sentence with another result of the speech engine. */
    private void showAlternatives(final String typed, final String lang) {
        final java.util.List<String> list = alternatives;
        alternatives = null;
        if (list == null || list.isEmpty() || rootView == null || rootView.getWindowToken() == null) return;
        final String[] items = list.toArray(new String[0]);
        AiLog.event(this, "VOICE", AiLog.OK, "متبادل نتائج دکھائے گئے: " + list.size());
        android.app.AlertDialog d = new android.app.AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Alternative results")
                .setItems(items, (dialog, which) -> {
                    InputConnection ic = getCurrentInputConnection();
                    CharSequence before = ic == null ? null : ic.getTextBeforeCursor(typed.length(), 0);
                    if (before == null || !typed.equals(before.toString())) {
                        say("The text has changed, nothing was replaced");
                        return;
                    }
                    String next = VoiceOpts.format(this,
                            Cfg.finished(this, items[which], engine.plainPunct), lang);
                    ic.beginBatchEdit();
                    ic.deleteSurroundingText(typed.length(), 0);
                    ic.commitText(next, 1);
                    ic.endBatchEdit();
                    VoiceOpts.typed(next);
                    say(items[which]);
                })
                .setNegativeButton("Keep typed text", null)
                .create();
        android.view.Window w = d.getWindow();
        android.view.WindowManager.LayoutParams lp = w.getAttributes();
        lp.token = rootView.getWindowToken();
        lp.type = android.view.WindowManager.LayoutParams.TYPE_APPLICATION_ATTACHED_DIALOG;
        w.setAttributes(lp);
        w.addFlags(android.view.WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
        d.show();
    }

    private View buildInputView() {
        leaveOffKeyboard();
        buildView();
        return rootView;
    }

    @Override
    public void onUpdateSelection(int oldSelStart, int oldSelEnd, int newSelStart, int newSelEnd, int candStart, int candEnd) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candStart, candEnd);
        keyA11y.resetPos();       // reading / selecting text in the field must not leave the keys at the end of their names
    }

    @Override
    public void onStartInputView(EditorInfo info, boolean restarting) {
        super.onStartInputView(info, restarting);
        keyA11y.resetPos();
        if (rootView == null) return;
        if (leaveOffKeyboard()) {
            shift = 0;
            buildKeys();
        }
        if (!restarting) {
            resetEmoji();
            showPanel(false);
            int cls = info == null ? 0 : (info.inputType & InputType.TYPE_MASK_CLASS);
            symbols = (cls == InputType.TYPE_CLASS_NUMBER || cls == InputType.TYPE_CLASS_PHONE
                    || cls == InputType.TYPE_CLASS_DATETIME);
            shift = 0;
            buildKeys();
        }
        updateEnterKey();
        refreshPanel();
        if (clips != null) clips.onKeyboardShown();
        if (shots != null) shots.onKeyboardShown();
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

        /**
         * The place of the reader inside the name of each key is forgotten whenever the focus comes to a key (or leaves it) and
         * whenever the text field's selection changes. A place that stayed at the END of a name made the key answer "no more
         * characters" at once, so a character-by-character reader skipped every key after the person had read the text field.
         */
        void resetPos() { pos.clear(); }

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
            if (android.os.Build.VERSION.SDK_INT >= 29 && host instanceof KeyView)
                info.setTextEntryKey(!Cfg.kbDouble(DictateIME.this));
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

        @Override public void sendAccessibilityEventUnchecked(View host, android.view.accessibility.AccessibilityEvent event) {
            int t = event.getEventType();
            if (t == android.view.accessibility.AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED) { pos.remove(host); }
            else if (t == android.view.accessibility.AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUS_CLEARED) { pos.remove(host); }
            super.sendAccessibilityEventUnchecked(host, event);
        }

        @Override public boolean performAccessibilityAction(View host, int action, android.os.Bundle args) {
            boolean next = action == android.view.accessibility.AccessibilityNodeInfo.ACTION_NEXT_AT_MOVEMENT_GRANULARITY;
            boolean prev = action == android.view.accessibility.AccessibilityNodeInfo.ACTION_PREVIOUS_AT_MOVEMENT_GRANULARITY;
            if (action == android.view.accessibility.AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS) {
                pos.remove(host);
                return super.performAccessibilityAction(host, action, args);
            }
            if (action == android.view.accessibility.AccessibilityNodeInfo.ACTION_CLEAR_ACCESSIBILITY_FOCUS) {
                pos.remove(host);
                return super.performAccessibilityAction(host, action, args);
            }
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

    // ================== swipe gestures (inside this keyboard only) ==================
    private SwipeGesture swipe;
    private boolean swipeTaken, gestureCancelled, upAllowed;

    private static boolean insideView(View v, MotionEvent e) {
        if (v == null || !v.isShown()) return false;
        int[] loc = new int[2];
        v.getLocationOnScreen(loc);
        float x = e.getRawX(), y = e.getRawY();
        return x >= loc[0] && x <= loc[0] + v.getWidth() && y >= loc[1] && y <= loc[1] + v.getHeight();
    }

    /** True when this event belongs to a recognised swipe. */
    private boolean gestureTouch(MotionEvent e) {
        int a = e.getActionMasked();
        if (a == MotionEvent.ACTION_DOWN) {
            swipeTaken = false;
            gestureCancelled = false;
            if (swipe == null) swipe = new SwipeGesture(dp);
            // Backspace deletes as soon as it is touched, so no swipe starts there
            if (insideView(backKey, e)) { swipe.cancel(); return false; }
            // one finger up only over the keys and the status line: the panels above need it for scrolling
            upAllowed = insideView(keysBox, e) || insideView(status, e);
            swipe.down(e.getPointerId(0), e.getX(), e.getY(), e.getEventTime(), screenReaderTouch());
            return false;
        }
        if (swipe == null) return false;
        if (swipeTaken) return true;
        int found = SwipeGesture.NONE;
        if (a == MotionEvent.ACTION_POINTER_DOWN) {
            int i = e.getActionIndex();
            swipe.add(e.getPointerId(i), e.getX(i), e.getY(i));
        } else if (a == MotionEvent.ACTION_MOVE || a == MotionEvent.ACTION_UP) {
            for (int i = 0; i < e.getPointerCount(); i++) swipe.at(e.getPointerId(i), e.getX(i), e.getY(i));
            found = a == MotionEvent.ACTION_MOVE ? swipe.moved(e.getEventTime()) : swipe.lifted(e.getEventTime());
        } else if (a == MotionEvent.ACTION_POINTER_UP || a == MotionEvent.ACTION_CANCEL) {
            swipe.cancel();
        }
        if (found == SwipeGesture.NONE) return false;
        final int g = found;
        boolean on = g == SwipeGesture.RIGHT ? Cfg.gestureTranslate(this)
                : g == SwipeGesture.LEFT ? Cfg.gestureEmoji(this)
                : upAllowed && Cfg.gestureUp(this);
        if (!on) return false;                          // switched off in Settings: the touch goes on as before
        swipeTaken = true;
        h.post(new Runnable() {
            @Override public void run() { runGesture(g); }
        });
        return true;
    }

    private void runGesture(int g) {
        if (g == SwipeGesture.RIGHT) {
            refreshPanel();
            if (translateBox != null) translateBox.toggle();    // the same check box as in Settings does the work
        } else if (g == SwipeGesture.LEFT) {
            refreshPanel();
            if (aiEmojiBox != null) aiEmojiBox.toggle();        // AI emoji on or off; its check box turns AI on and says it
        } else {
            cursorToEditBox();
        }
    }

    /** Swipe up: the screen reader focus leaves the keyboard for the edit box. The keyboard stays open. */
    private void cursorToEditBox() {
        if (getCurrentInputConnection() == null) { say("No edit box is active"); return; }
        if (EditFocusService.focusEditor()) return;        // the reader reads the edit box itself
        if (!screenReaderTouch()) say("Cursor is in the edit box");
        else if (!EditFocusService.isOn()) say("Turn Swipe up off and on again in Gesture controls to allow edit box focus");
        else say("The edit box was not found");
    }

    /** The page with the three gesture check boxes. Nothing opens in place: it is left with Back. */
    private LinearLayout buildGesturePage() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(px(4), px(2), px(4), px(2));
        box.setVisibility(View.GONE);
        box.addView(backFromGestures(), cell1(46));
        section(box, "Gesture controls");
        CheckBox t = makeCheck("Two finger swipe right: Translation on or off", null);
        CheckBox m = makeCheck("Two finger swipe left: AI emoji on or off", null);
        CheckBox u = makeCheck("Swipe up: cursor to the edit box", null);
        t.setChecked(Cfg.gestureTranslate(this));
        m.setChecked(Cfg.gestureEmoji(this));
        u.setChecked(Cfg.gestureUp(this));
        t.setOnCheckedChangeListener((b, on) -> Cfg.setGesture(DictateIME.this, "kb_gesture_translate", on));
        m.setOnCheckedChangeListener((b, on) -> Cfg.setGesture(DictateIME.this, "kb_gesture_emoji", on));
        u.setOnCheckedChangeListener((b, on) -> {
            Cfg.setGesture(DictateIME.this, "kb_gesture_up", on);
            if (on && !EditFocusService.isOn()) openApp(FocusConsentActivity.class);
        });
        box.addView(t);
        box.addView(m);
        box.addView(u);
        box.addView(backFromGestures(), cell1(46));
        return box;
    }

    private Button backFromGestures() {
        Button b = panelButton("Back", new View.OnClickListener() {
            @Override public void onClick(View v) { showGesturePage(false); }
        });
        b.setContentDescription("Back to the keyboard settings");
        return b;
    }

    /** Opens or leaves the Gesture controls page of the keyboard settings. */
    private void showGesturePage(boolean on) {
        if (gesturePage == null) return;
        boolean was = gesturePage.getVisibility() == View.VISIBLE;
        gesturePage.setVisibility(on ? View.VISIBLE : View.GONE);
        if (on || was) mainPage.setVisibility(on ? View.GONE : View.VISIBLE);
        panel.scrollTo(0, 0);
        if (on != was && panel.getVisibility() == View.VISIBLE) {
            say(on ? "Gesture controls. Press Back to leave" : "Keyboard settings");
            final View focus = on ? gesturePage.getChildAt(0) : gestureBtn;
            focus.post(new Runnable() {
                @Override public void run() { focus.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null); }
            });
        }
    }

    private boolean gesturePageOpen() {
        return isInputViewShown() && panel != null && panel.getVisibility() == View.VISIBLE
                && gesturePage != null && gesturePage.getVisibility() == View.VISIBLE;
    }

    // ================== top bar, status, panel ==================
    private void buildView() {
        rootView = new LinearLayout(this) {
            @Override public boolean dispatchTouchEvent(MotionEvent e) {
                if (gestureTouch(e)) {                  // a swipe: the key under the finger must not be typed
                    if (!gestureCancelled) {
                        gestureCancelled = true;
                        MotionEvent c = MotionEvent.obtain(e);
                        c.setAction(MotionEvent.ACTION_CANCEL);
                        super.dispatchTouchEvent(c);
                        c.recycle();
                    }
                    return true;
                }
                super.dispatchTouchEvent(e);
                return true;                            // the later fingers and moves must keep arriving here
            }
            @Override protected boolean dispatchHoverEvent(MotionEvent e) {
                trackFinger(e);         // sees the screen reader's finger over every part of the keyboard, before the keys do
                return super.dispatchHoverEvent(e);
            }
        };
        rootView.setOrientation(LinearLayout.VERTICAL);
        rootView.setBackgroundColor(Color.parseColor("#E8ECEF"));
        rootView.setPadding(px(3), px(2), px(3), px(4));

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        emojiBtn = makeButton("\uD83D\uDE00", "Emoji", Color.parseColor("#7B1FA2"), Color.WHITE, 22,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { toggleEmoji(); }
                });
        stickerBtn = makeButton("\uD83D\uDE3A", "Stickers", Color.parseColor("#00897B"), Color.WHITE, 22,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { toggleStickers(); }
                });
        clipBtn = makeButton("\uD83D\uDCCB", "Clipboard", Color.parseColor("#EF6C00"), Color.WHITE, 22,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { toggleClips(); }
                });
        shotBtn = makeButton("\uD83D\uDDBC", "Recent screenshots", Color.parseColor("#3949AB"), Color.WHITE, 22,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { toggleShots(); }
                });
        dictateBtn = makeButton("Dictate", "Dictate, off. Double tap to start", Color.parseColor("#1565C0"), Color.WHITE, 18,
                new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        if (emoji != null) emoji.suspendTyping();
                        if (stickers != null) stickers.suspendTyping();
                        if (listening) onStop(); else onDictate();
                    }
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
        barBtn = makeButton("\u2715", "Close", Color.parseColor("#455A64"), Color.WHITE, 18,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { toggleBar(); }
                });
        // order: Emoji, Stickers, Clipboard, Screenshots, Dictate, Stop Recording, Settings, Close/Expand
        bar.addView(emojiBtn, cell(1f, BAR_H, 2));
        bar.addView(stickerBtn, cell(1f, BAR_H, 2));
        bar.addView(clipBtn, cell(1f, BAR_H, 2));
        bar.addView(shotBtn, cell(1f, BAR_H, 2));
        bar.addView(dictateBtn, cell(1.9f, BAR_H, 2));
        bar.addView(stopBtn, cell(1.9f, BAR_H, 2));
        bar.addView(settingsBtn, cell(1.5f, BAR_H, 2));
        bar.addView(barBtn, cell(0.8f, BAR_H, 2));
        applyBar();
        rootView.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        status = new TextView(this);
        status.setTextSize(13);
        status.setTextColor(Color.parseColor("#37474F"));
        status.setSingleLine(true);
        status.setEllipsize(TextUtils.TruncateAt.END);
        status.setPadding(px(6), 0, px(6), 0);
        status.setMinHeight(px(18));
        rootView.addView(status, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        emoji = new EmojiPanel(emojiHost);
        rootView.addView(emoji.view, emoji.layoutParams());

        stickers = new StickerPanel(stickerHost);
        rootView.addView(stickers.view, stickers.layoutParams());

        clips = new ClipPanel(clipHost);
        rootView.addView(clips.view, clips.layoutParams());

        shots = new ShotPanel(shotHost);
        rootView.addView(shots.view, shots.layoutParams());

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

    /** A heading of the keyboard settings: it names the group below it. */
    private void section(LinearLayout page, String title) {
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(15);
        t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        t.setTextColor(Color.parseColor("#0D47A1"));
        t.setBackground(shape(Color.parseColor("#DCEBFB"), 10));
        t.setPadding(px(10), px(6), px(10), px(6));
        if (android.os.Build.VERSION.SDK_INT >= 28) t.setAccessibilityHeading(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(px(2), px(8), px(2), px(2));
        page.addView(t, lp);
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
                if (!on) restoreSpokenForKeyboard();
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
                if (on && !Cfg.aiOn(DictateIME.this)) turnAiOn();
                say(!on ? "AI emoji off" : "AI emoji on");
            }
        });
        aiSymbolBox = makeCheck("AI beautify with symbols", new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton b, boolean on) {
                if (binding) return;
                Cfg.setAiSymbols(DictateIME.this, on);
                if (on && !Cfg.aiOn(DictateIME.this)) turnAiOn();
                say(!on ? "AI symbols off" : "AI symbols on");
            }
        });
        noiseBox = makeCheck("Remove noise", new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton b, boolean on) {
                if (binding) return;
                Cfg.setAiNoise(DictateIME.this, on);
                showNoiseLevel();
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
                buildKeys();        // the screen reader learns the new typing way from freshly built keys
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
        aiPageBtn = panelButton("AI", new View.OnClickListener() {
            @Override public void onClick(View v) { showAiPage(true); }
        });
        aiPageBtn.setContentDescription("AI settings. Opens the page with all AI check boxes and choices");
        aiPageBtn.setTextColor(Color.WHITE);
        aiPageBtn.setBackground(shape(Color.parseColor("#1565C0"), 10));
        col.addView(aiPageBtn, cell1(46));
        section(col, "Keys and touch");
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
        gestureBtn = panelButton("Gesture controls", new View.OnClickListener() {
            @Override public void onClick(View v) { showGesturePage(true); }
        });
        gestureBtn.setContentDescription("Gesture controls. Opens the page with the gesture check boxes");
        col.addView(gestureBtn, cell1(46));
        section(col, "Keyboard and language");
        col.addView(modeBtn, cell1(46));

        LinearLayout r2 = new LinearLayout(this);
        r2.addView(panelButton("Add keyboard", new View.OnClickListener() {
            @Override public void onClick(View v) { addKeyboard(); }
        }), cell(1f, 46, 2));
        r2.addView(panelButton("Choose keyboard", new View.OnClickListener() {
            @Override public void onClick(View v) { switchKeyboard(); }
        }), cell(1f, 46, 2));
        col.addView(r2);
        section(col, "Application");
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

        LinearLayout r3b = new LinearLayout(this);
        r3b.addView(panelButton("Back to keys", new View.OnClickListener() {
            @Override public void onClick(View v) { showPanel(false); }
        }), cell(1f, 46, 2));
        col.addView(r3b);

        mainPage = col;
        aiPage = buildAiPage();
        LinearLayout pages = new LinearLayout(this);
        pages.setOrientation(LinearLayout.VERTICAL);
        pages.addView(mainPage);
        pages.addView(aiPage);
        gesturePage = buildGesturePage();
        pages.addView(gesturePage);
        panel.addView(pages);
        rootView.addView(panel, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, px(4 * (KEY_H + 4))));
    }

    private CheckBox savedCheck(String label, final Saver s, final String name) {
        return makeCheck(label, new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton b, boolean on) {
                if (binding) return;
                s.save(on);
                say(name + (on ? " on" : " off"));
            }
        });
    }

    private interface Saver { void save(boolean on); }

    /** A combo box of the keyboard: a button that shows the choice and opens the list. */
    private Button addChoice(LinearLayout page, final Runnable open) {
        Button b = panelButton("", new View.OnClickListener() {
            @Override public void onClick(View v) { open.run(); }
        });
        page.addView(b, cell1(46));
        return b;
    }

    private Button backFromAi() {
        Button b = panelButton("Back", new View.OnClickListener() {
            @Override public void onClick(View v) { showAiPage(false); }
        });
        b.setContentDescription("Back to the keyboard settings");
        return b;
    }

    private LinearLayout buildAiPage() {
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(px(4), px(2), px(4), px(2));
        page.setVisibility(View.GONE);
        page.addView(backFromAi(), cell1(46));
        section(page, "AI service");
        page.addView(aiBox);
        providerBtn = addChoice(page, new Runnable() { @Override public void run() { pickProvider(); } });
        modelBtn = addChoice(page, new Runnable() { @Override public void run() { pickModel(); } });
        nextModelBox = savedCheck("Busy Gemini model: try the next model", new Saver() {
            @Override public void save(boolean on) { Cfg.setGeminiNextModel(DictateIME.this, on); }
        }, "Next model");
        page.addView(nextModelBox);
        section(page, "Voice and noise");
        page.addView(noiseBox);
        noiseLevelBtn = addChoice(page, new Runnable() { @Override public void run() { pickNoiseLevel(); } });
        section(page, "Writing and languages");
        fixBox = savedCheck("Fix spelling, grammar and punctuation", new Saver() {
            @Override public void save(boolean on) { Cfg.setAiFix(DictateIME.this, on); }
        }, "Fix grammar");
        page.addView(fixBox);
        mixedBox = savedCheck("Mixed language recognition", new Saver() {
            @Override public void save(boolean on) { Cfg.setAiMixed(DictateIME.this, on); }
        }, "Mixed language");
        page.addView(mixedBox);
        otherBtn = addChoice(page, new Runnable() { @Override public void run() { pickOther(); } });
        englishBox = savedCheck("Strict: English words in English letters", new Saver() {
            @Override public void save(boolean on) { Cfg.setAiStrictEnglish(DictateIME.this, on); }
        }, "Strict English");
        page.addView(englishBox);
        page.addView(translateBox);
        page.addView(spokenBtn, cell1(46));
        page.addView(typeBtn, cell1(46));
        section(page, "Style and extras");
        styleBtn = addChoice(page, new Runnable() { @Override public void run() { pickStyle(); } });
        numbersBox = savedCheck("Numbers and dates as digits", new Saver() {
            @Override public void save(boolean on) { Cfg.setAiNumbers(DictateIME.this, on); }
        }, "Numbers as digits");
        page.addView(numbersBox);
        page.addView(aiEmojiBox);
        page.addView(aiSymbolBox);
        page.addView(promptBox);
        section(page, "Logs and keys");
        logBox = savedCheck("Keep logs of voice and AI typing", new Saver() {
            @Override public void save(boolean on) { AiLog.setEnabled(DictateIME.this, on); }
        }, "Logs");
        page.addView(logBox);
        logTextBox = savedCheck("Write the spoken and typed words in the logs", new Saver() {
            @Override public void save(boolean on) { AiLog.setSaveText(DictateIME.this, on); }
        }, "Words in logs");
        page.addView(logTextBox);
        Button keys = panelButton("API keys and my own prompt", new View.OnClickListener() {
            @Override public void onClick(View v) {
                Intent i = new Intent(DictateIME.this, SettingsActivity.class);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
                i.putExtra("open_ai", true);
                try { startActivity(i); } catch (Exception e) { say("Could not open the app"); }
            }
        });
        keys.setContentDescription("API keys, my own prompt and instruction. Opens the AI page of the app");
        page.addView(keys, cell1(46));
        page.addView(backFromAi(), cell1(46));
        return page;
    }

    /** Opens or leaves the AI page of the keyboard settings. */
    private void showAiPage(boolean on) {
        if (aiPage == null) return;
        boolean was = aiPage.getVisibility() == View.VISIBLE;
        aiPage.setVisibility(on ? View.VISIBLE : View.GONE);
        mainPage.setVisibility(on ? View.GONE : View.VISIBLE);
        panel.scrollTo(0, 0);
        if (on) refreshPanel();
        if (on != was && panel.getVisibility() == View.VISIBLE) {
            say(on ? "AI settings. Press Back to leave" : "Keyboard settings");
            final View focus = on ? aiPage.getChildAt(0) : aiPageBtn;
            focus.post(new Runnable() {
                @Override public void run() { focus.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null); }
            });
        }
    }

    private boolean aiPageOpen() {
        return isInputViewShown() && panel != null && panel.getVisibility() == View.VISIBLE
                && aiPage != null && aiPage.getVisibility() == View.VISIBLE;
    }

    /** The Back button of the phone leaves the AI or Gesture controls page first; only the next Back closes the keyboard. */
    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK && (aiPageOpen() || gesturePageOpen())) {
            event.startTracking();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public boolean onKeyUp(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK && (aiPageOpen() || gesturePageOpen())) {
            if (event.isTracking() && !event.isCanceled()) {
                if (gesturePageOpen()) showGesturePage(false);
                else showAiPage(false);
            }
            return true;
        }
        return super.onKeyUp(keyCode, event);
    }

    /** The Soft / Hard combo box works only while Remove noise is checked. */
    private void showNoiseLevel() {
        if (noiseLevelBtn == null) return;
        boolean on = Cfg.aiNoise(this);
        noiseLevelBtn.setText("Noise removal level: " + Cfg.NOISE_NAMES[Cfg.aiNoiseLevel(this)]);
        noiseLevelBtn.setEnabled(on);
        noiseLevelBtn.setAlpha(on ? 1f : 0.5f);
    }

    private void pickNoiseLevel() {
        pickList("Noise removal level", Cfg.NOISE_NAMES, Cfg.aiNoiseLevel(this), new Picked() {
            @Override public void pick(int w) { Cfg.setAiNoiseLevel(DictateIME.this, w); }
        });
    }

    private void pickProvider() {
        pickList("AI to type with", Cfg.AI_NAMES, Cfg.aiProvider(this), new Picked() {
            @Override public void pick(int w) { Cfg.setAiProvider(DictateIME.this, w); }
        });
    }

    private void pickModel() {
        final int prov = Cfg.aiProvider(this);
        final String[] ids = Cfg.modelChoices(this, prov);
        pickList("Model", ids, java.util.Arrays.asList(ids).indexOf(Cfg.modelOf(this, prov)), new Picked() {
            @Override public void pick(int w) { Cfg.setModelOf(DictateIME.this, prov, ids[w]); }
        });
    }

    private void pickOther() {
        pickList("The other language I mix in", MixedText.NAMES, Cfg.indexOf(MixedText.CODES, Cfg.aiOtherLang(this)), new Picked() {
            @Override public void pick(int w) { Cfg.setAiOtherLang(DictateIME.this, MixedText.CODES[w]); }
        });
    }

    private void pickStyle() {
        pickList("Style", Cfg.STYLE_NAMES, Cfg.aiStyle(this), new Picked() {
            @Override public void pick(int w) { Cfg.setAiStyle(DictateIME.this, w); }
        });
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
        String id = LAYOUTS[layoutIx].id;
        applyKeyboardLanguage(id);
        Cfg.setRuleKeyboard(this, id);       // after the other settings: the chosen keyboard decides the script of AI typing
    }

    private void applyKeyboardLanguage(String id) {
        if (Cfg.aiTranslate(this)) return;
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
        // Urdu and Hindi are chosen by the typing mode above; every other keyboard (Arabic and any added later) names its own language
        Cfg.setAiSpokenCode(this, id.equals("ur") || id.equals("hi") ? "" : id);
    }

    /**
     * Translation switched off: the keyboard may have been changed while it was on, so the dictated language is set again
     * to the one of the keyboard. The chosen translation language is not touched.
     */
    private void restoreSpokenForKeyboard() {
        String id = LAYOUTS[layoutIx].id;
        String spoken = Cfg.aiSpokenRaw(this);
        if (id.equals("ur")) Cfg.setLang(this, "urdu_english");
        else if (id.equals("hi")) Cfg.setLang(this, "hindi_english");
        boolean own = !id.equals("en") && !id.equals("ur") && !id.equals("hi");     // Arabic and any keyboard added later
        // a "spoken" value that another keyboard had set (not one that names the typing mode itself)
        boolean fromKeyboard = !spoken.equals("en") && !spoken.equals("ur") && !spoken.equals("hi")
                && java.util.Arrays.asList(keyboardIds()).contains(spoken);
        if (own && (spoken.isEmpty() || (fromKeyboard && !spoken.equals(id)))) Cfg.setAiSpokenCode(this, id);
        else if (!own && fromKeyboard) Cfg.setAiSpokenCode(this, "");
        Cfg.setRuleKeyboard(this, id);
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
        panel.setVisibility(View.GONE);
        showGesturePage(false);
        showAiPage(false);                  // Settings always starts at its first page
        panel.setVisibility(on ? View.VISIBLE : View.GONE);
        applyBody();
        settingsBtn.setContentDescription(on ? "Settings, open. Double tap to go back to the keys" : "Settings");
        if (on) refreshPanel();
    }

    /**
     * What shows under the toolbar. Settings panel open: only it. Otherwise the emoji panel when it is open (with the letter keys
     * under it only while its search is being typed), or the letter keys when Show keyboard is checked (as before).
     */
    private void applyBody() {
        if (keysBox == null) return;
        boolean settings = panel != null && panel.getVisibility() == View.VISIBLE;
        boolean eo = emoji != null && emoji.isOpen();
        boolean so = stickers != null && stickers.isOpen();
        boolean co = clips != null && clips.isOpen();
        boolean xo = shots != null && shots.isOpen();
        if (emoji != null) emoji.view.setVisibility(eo && !settings ? View.VISIBLE : View.GONE);
        if (stickers != null) stickers.view.setVisibility(so && !settings ? View.VISIBLE : View.GONE);
        if (clips != null) clips.view.setVisibility(co && !settings ? View.VISIBLE : View.GONE);
        if (shots != null) shots.view.setVisibility(xo && !settings ? View.VISIBLE : View.GONE);
        boolean keys = !settings && ((eo || so) ? searchKeys : (co || xo) ? false : Cfg.showKeys(this));
        keysBox.setVisibility(keys ? View.VISIBLE : View.GONE);
        applyBar();
        if (clipBtn != null) {
            clipBtn.setContentDescription(co ? "Clipboard, open. Double tap to go back to the keys" : "Clipboard");
        }
        if (shotBtn != null) {
            shotBtn.setContentDescription(xo ? "Recent screenshots, open. Double tap to go back to the keys" : "Recent screenshots");
        }
        if (emojiBtn != null) {
            emojiBtn.setContentDescription(eo ? "Emoji, open. Double tap to go back to the keys" : "Emoji");
        }
        if (stickerBtn != null) {
            stickerBtn.setContentDescription(so ? "Stickers, open. Double tap to go back to the keys" : "Stickers");
        }
    }

    // ================== emoji panel ==================
    private void toggleEmoji() {
        if (emoji == null) return;
        if (emoji.isOpen()) {
            closeEmoji(false);
            return;
        }
        if (panel != null && panel.getVisibility() == View.VISIBLE) panel.setVisibility(View.GONE);
        settingsBtn.setContentDescription("Settings");
        if (stickers != null && stickers.isOpen()) stickers.close();
        if (clips != null && clips.isOpen()) clips.close();
        if (shots != null && shots.isOpen()) shots.close();
        searchKeys = false;
        emoji.open();
        applyBody();
        updateEnterKey();
    }

    /** Leaves the emoji panel and shows the letter keys again. fromPanel: the ABC button of the panel was used. */
    private void closeEmoji(boolean fromPanel) {
        if (emoji == null) return;
        emoji.close();
        searchKeys = false;
        applyBody();
        updateEnterKey();
        say(LAYOUTS[layoutIx].name + " letters");
        if (emojiBtn != null) {
            emojiBtn.post(new Runnable() {
                @Override public void run() { emojiBtn.performAccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null); }
            });
        }
    }

    /** A new text box has opened: the emoji panel is closed and the keys show as always. */
    private void resetEmoji() {
        if (emoji != null) emoji.close();
        if (stickers != null) stickers.close();
        if (clips != null) clips.close();
        if (shots != null) shots.close();
        searchKeys = false;
    }

    // ================== sticker panel ==================
    private void toggleStickers() {
        if (stickers == null) return;
        if (stickers.isOpen()) {
            closeStickers();
            return;
        }
        if (panel != null && panel.getVisibility() == View.VISIBLE) panel.setVisibility(View.GONE);
        settingsBtn.setContentDescription("Settings");
        if (emoji != null && emoji.isOpen()) emoji.close();
        if (clips != null && clips.isOpen()) clips.close();
        if (shots != null && shots.isOpen()) shots.close();
        searchKeys = false;
        stickers.open();
        applyBody();
        updateEnterKey();
        say("Stickers panel open");
    }

    /** Leaves the sticker panel and shows the letter keys again; the screen reader focus goes back to the Stickers button. */
    private void closeStickers() {
        if (stickers == null) return;
        stickers.close();
        searchKeys = false;
        applyBody();
        updateEnterKey();
        say("Stickers closed. " + LAYOUTS[layoutIx].name + " letters");
        if (stickerBtn != null) {
            stickerBtn.post(new Runnable() {
                @Override public void run() { stickerBtn.performAccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null); }
            });
        }
    }

    // ================== clipboard history ==================
    /**
     * Saves what the person copies (their own Copy action in any app) into the clipboard history. Android lets only the keyboard that is in
     * use read the clipboard in the background, so this works while Dictate Voice Typing is the active keyboard. Nothing is read at other
     * times, nothing is sent anywhere. The panel's own Copy is not saved again (its clip has its own label).
     */
    private void startClipboardHistory() {
        try {
            clipMgr = (android.content.ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipMgr == null) return;
            clipListener = new android.content.ClipboardManager.OnPrimaryClipChangedListener() {
                @Override public void onPrimaryClipChanged() { saveCopiedText(); }
            };
            clipMgr.addPrimaryClipChangedListener(clipListener);
        } catch (Throwable t) { }
    }

    private void stopClipboardHistory() {
        try { if (clipMgr != null && clipListener != null) clipMgr.removePrimaryClipChangedListener(clipListener); } catch (Throwable t) { }
        clipListener = null;
        if (clips != null) clips.close();
        if (shots != null) shots.close();
    }

    private void saveCopiedText() {
        try {
            if (clipMgr == null || ClipStore.isPaused(this)) return;
            android.content.ClipData clip = clipMgr.getPrimaryClip();
            if (clip == null || clip.getItemCount() == 0) return;
            android.content.ClipDescription d = clip.getDescription();
            if (d != null && d.getLabel() != null && ClipPanel.CLIP_LABEL.contentEquals(d.getLabel())) return;
            CharSequence cs = clip.getItemAt(0).getText();
            if (cs == null || cs.length() == 0) return;
            String text = cs.toString();
            boolean flagged = false;
            if (android.os.Build.VERSION.SDK_INT >= 26 && d != null) {
                android.os.PersistableBundle ex = d.getExtras();
                if (ex != null) flagged = ex.getBoolean("android.content.extra.IS_SENSITIVE", false);
            }
            int r = ClipStore.add(this, text, flagged || ClipStore.looksSensitive(text));
            if (r == ClipStore.TOO_BIG) say("That copied text is too long for the clipboard history");
        } catch (Throwable t) { }
    }

    private void toggleClips() {
        if (clips == null) return;
        if (clips.isOpen()) {
            closeClips();
            return;
        }
        if (panel != null && panel.getVisibility() == View.VISIBLE) panel.setVisibility(View.GONE);
        settingsBtn.setContentDescription("Settings");
        if (emoji != null && emoji.isOpen()) emoji.close();
        if (stickers != null && stickers.isOpen()) stickers.close();
        if (shots != null && shots.isOpen()) shots.close();
        searchKeys = false;
        clips.open();
        applyBody();
        updateEnterKey();
        say("Clipboard open");
    }

    /** Leaves the clipboard panel and shows the letter keys again; the screen reader focus goes back to the Clipboard button. */
    private void closeClips() {
        if (clips == null) return;
        clips.close();
        searchKeys = false;
        applyBody();
        updateEnterKey();
        say("Clipboard closed. " + LAYOUTS[layoutIx].name + " letters");
        if (clipBtn != null) {
            clipBtn.post(new Runnable() {
                @Override public void run() { clipBtn.performAccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null); }
            });
        }
    }

    // ================== recent screenshots ==================
    private void toggleShots() {
        if (shots == null) return;
        if (shots.isOpen()) {
            closeShots();
            return;
        }
        if (panel != null && panel.getVisibility() == View.VISIBLE) panel.setVisibility(View.GONE);
        settingsBtn.setContentDescription("Settings");
        if (emoji != null && emoji.isOpen()) emoji.close();
        if (stickers != null && stickers.isOpen()) stickers.close();
        if (clips != null && clips.isOpen()) clips.close();
        searchKeys = false;
        shots.open();
        applyBody();
        updateEnterKey();
        say("Recent screenshots open");
    }

    /** Leaves the screenshots panel and shows the letter keys again; the screen reader focus goes back to the Screenshots button. */
    private void closeShots() {
        if (shots == null) return;
        shots.close();
        searchKeys = false;
        applyBody();
        updateEnterKey();
        say("Recent screenshots closed. " + LAYOUTS[layoutIx].name + " letters");
        if (shotBtn != null) {
            shotBtn.post(new Runnable() {
                @Override public void run() { shotBtn.performAccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null); }
            });
        }
    }

    private final ClipPanel.Host clipHost = new ClipPanel.Host() {
        @Override public Context ctx() { return DictateIME.this; }
        @Override public Handler handler() { return h; }
        @Override public InputConnection input() { return getCurrentInputConnection(); }
        @Override public int px(int dpv) { return DictateIME.this.px(dpv); }
        @Override public GradientDrawable shape(int color, int radiusDp) { return DictateIME.this.shape(color, radiusDp); }
        @Override public Button button(String label, String desc, int color, int textColor, int textSp, View.OnClickListener l) {
            return makeButton(label, desc, color, textColor, textSp, l);
        }
        @Override public void closeClips() { DictateIME.this.closeClips(); }
        @Override public void say(String msg) { DictateIME.this.say(msg); }
        @Override public void pickList(String title, String[] names, final ClipPanel.Chooser c) {
            DictateIME.this.pickList(title, names, -1, new Picked() {
                @Override public void pick(int which) { c.pick(which); }
            });
        }
        @Override public void openEdit(long id) {
            Intent i = new Intent(DictateIME.this, ClipEditActivity.class);
            i.putExtra("id", id);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try { startActivity(i); } catch (Exception e) { DictateIME.this.say("Could not open the edit box"); }
        }
        @Override public void openFavEdit(long id) {
            Intent i = new Intent(DictateIME.this, FavEditActivity.class);
            i.putExtra("id", id);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try { startActivity(i); } catch (Exception e) { DictateIME.this.say("Could not open the edit box"); }
        }
        @Override public void openFavSearch() {
            Intent i = new Intent(DictateIME.this, FavSearchActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try { startActivity(i); } catch (Exception e) { DictateIME.this.say("Could not open the search box"); }
        }
    };

    private final ShotPanel.Host shotHost = new ShotPanel.Host() {
        @Override public Context ctx() { return DictateIME.this; }
        @Override public Handler handler() { return h; }
        @Override public InputConnection input() { return getCurrentInputConnection(); }
        @Override public EditorInfo editor() { return getCurrentInputEditorInfo(); }
        @Override public int px(int dpv) { return DictateIME.this.px(dpv); }
        @Override public GradientDrawable shape(int color, int radiusDp) { return DictateIME.this.shape(color, radiusDp); }
        @Override public Button button(String label, String desc, int color, int textColor, int textSp, View.OnClickListener l) {
            return makeButton(label, desc, color, textColor, textSp, l);
        }
        @Override public void closeShots() { DictateIME.this.closeShots(); }
        @Override public void say(String msg) { DictateIME.this.say(msg); }
        @Override public void pickList(String title, String[] names, final ShotPanel.Chooser c) {
            DictateIME.this.pickList(title, names, -1, new Picked() {
                @Override public void pick(int which) { c.pick(which); }
            });
        }
        @Override public void launch(Intent i) {
            try { startActivity(i); } catch (Exception e) { DictateIME.this.say("Could not open it from the keyboard"); }
        }
    };

    private final StickerPanel.Host stickerHost = new StickerPanel.Host() {
        @Override public Context ctx() { return DictateIME.this; }
        @Override public Handler handler() { return h; }
        @Override public InputConnection input() { return getCurrentInputConnection(); }
        @Override public EditorInfo editor() { return getCurrentInputEditorInfo(); }
        @Override public int px(int dpv) { return DictateIME.this.px(dpv); }
        @Override public GradientDrawable shape(int color, int radiusDp) { return DictateIME.this.shape(color, radiusDp); }
        @Override public Button button(String label, String desc, int color, int textColor, int textSp, View.OnClickListener l) {
            return makeButton(label, desc, color, textColor, textSp, l);
        }
        @Override public void backspaceKey(Button b) { attachBackspace(b); }
        @Override public void closeStickers() { DictateIME.this.closeStickers(); }
        @Override public void keysForSearch(boolean show) {
            searchKeys = show;
            applyBody();
            updateEnterKey();
        }
        @Override public void say(String msg) { DictateIME.this.say(msg); }
    };

    private final EmojiPanel.Host emojiHost = new EmojiPanel.Host() {
        @Override public Context ctx() { return DictateIME.this; }
        @Override public Handler handler() { return h; }
        @Override public InputConnection input() { return getCurrentInputConnection(); }
        @Override public int px(int dpv) { return DictateIME.this.px(dpv); }
        @Override public GradientDrawable shape(int color, int radiusDp) { return DictateIME.this.shape(color, radiusDp); }
        @Override public Button button(String label, String desc, int color, int textColor, int textSp, View.OnClickListener l) {
            return makeButton(label, desc, color, textColor, textSp, l);
        }
        @Override public void backspaceKey(Button b) { attachBackspace(b); }
        @Override public void closeEmoji() { DictateIME.this.closeEmoji(true); }
        @Override public void keysForSearch(boolean show) {
            searchKeys = show;
            applyBody();
            updateEnterKey();
        }
        @Override public void say(String msg) { DictateIME.this.say(msg); }
        @Override public void pickList(String title, String[] names, final EmojiPanel.Chooser c) {
            DictateIME.this.pickList(title, names, -1, new Picked() {
                @Override public void pick(int which) { c.pick(which); }
            });
        }
        @Override public boolean screenReaderOn() { return screenReaderTouch(); }
    };

    /** AI emoji and AI symbols work only through the AI, so ticking one of them turns the AI on too. */
    private void turnAiOn() {
        Cfg.setAiOn(this, true);
        boolean was = binding;
        binding = true;
        try { if (aiBox != null) aiBox.setChecked(true); } finally { binding = was; }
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
            showNoiseLevel();
            promptBox.setChecked(Cfg.aiPromptOn(this));
            fixBox.setChecked(Cfg.aiFix(this));
            nextModelBox.setChecked(Cfg.geminiNextModel(this));
            mixedBox.setChecked(Cfg.aiMixed(this));
            englishBox.setChecked(Cfg.aiStrictEnglish(this));
            numbersBox.setChecked(Cfg.aiNumbers(this));
            logBox.setChecked(AiLog.enabled(this));
            logTextBox.setChecked(AiLog.saveText(this));
            keysBoxCheck.setChecked(Cfg.showKeys(this));
            dblBox.setChecked(Cfg.kbDouble(this));
            longBox.setChecked(Cfg.kbLongOn(this));
            hintBox.setChecked(Cfg.kbHint(this));
            longSeek.setProgress((Cfg.kbLongMs(this) - 100) / 50);
        } finally {
            binding = false;
        }
        showLongMs();
        int prov = Cfg.aiProvider(this);
        providerBtn.setText("AI to type with: " + Cfg.AI_NAMES[prov]);
        modelBtn.setText("Model: " + Cfg.modelOf(this, prov));
        otherBtn.setText("Other language I mix in: " + MixedText.NAMES[Cfg.indexOf(MixedText.CODES, Cfg.aiOtherLang(this))]);
        styleBtn.setText("Style: " + Cfg.STYLE_NAMES[Cfg.aiStyle(this)]);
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
                    if (!Keyboards.isOn(keyboardsOff(), LAYOUTS[0].id)) {
                        Cfg.setRuleKeyboard(DictateIME.this, "");      // the chosen language to type decides
                        return;
                    }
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
        // a long recording must not be cut off by the screen going dark (that closes the keyboard)
        if (rootView != null) rootView.setKeepScreenOn(on);
        if (stopBtn == null) return;
        stopBtn.setVisibility(on ? View.VISIBLE : View.GONE);
        applyBar();
        // the words on the Dictate button never change while the microphone is open: a screen reader would read them
        // aloud and the microphone could hear them. Only the colour tells that it is on.
        paint(dictateBtn, Color.parseColor(on ? "#2E7D32" : "#1565C0"));
    }

    // ================== top bar: Close / Expand ==================
    private boolean barClosed() {
        return getSharedPreferences("typing_plugin", MODE_PRIVATE).getBoolean("kb_bar_closed", false);
    }

    /**
     * Expanded: every button. Closed: Clipboard, Screenshots and Settings are hidden; Emoji and Stickers show while not
     * recording; while recording they make room for Stop Recording (an open panel keeps its button). Dictate and Stop
     * Recording are never changed here.
     */
    private void applyBar() {
        if (barBtn == null) return;
        boolean closed = barClosed();
        boolean eo = emoji != null && emoji.isOpen();
        boolean so = stickers != null && stickers.isOpen();
        emojiBtn.setVisibility(!closed || !listening || eo ? View.VISIBLE : View.GONE);
        stickerBtn.setVisibility(!closed || !listening || so ? View.VISIBLE : View.GONE);
        int rest = closed ? View.GONE : View.VISIBLE;
        clipBtn.setVisibility(rest);
        shotBtn.setVisibility(rest);
        settingsBtn.setVisibility(rest);
        barBtn.setText(closed ? "\u2630" : "\u2715");
        barBtn.setContentDescription(closed ? "Expand" : "Close");
    }

    private void toggleBar() {
        boolean close = !barClosed();
        getSharedPreferences("typing_plugin", MODE_PRIVATE).edit().putBoolean("kb_bar_closed", close).apply();
        if (close) {
            // a panel whose button is going to be hidden is closed first
            if (clips != null && clips.isOpen()) clips.close();
            if (shots != null && shots.isOpen()) shots.close();
            if (panel != null && panel.getVisibility() == View.VISIBLE) showPanel(false);
            applyBody();
        }
        applyBar();
        if (!listening) say(close ? "Closed" : "Expanded");   // nothing is spoken into an open microphone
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

    /** Changes the keyboard language (layout) and says it. */
    private void setLayout(int ix) {
        layoutIx = ix;
        Cfg.p(this).edit().putInt("kb_layout", layoutIx).commit();
        syncDictationLanguage();
        refreshPanel();
        symbols = false;
        shift = 0;
        buildKeys();
        say(LAYOUTS[layoutIx].name + " keyboard");
    }

    /**
     * Long press on Space: one list with the languages of this keyboard and every other keyboard that is turned on in Android
     * (Gboard, Samsung Keyboard ...), and a last item that opens the Android list to turn on more keyboards. It is a normal
     * dialog list, so TalkBack and Jieshuo read and choose its items.
     */
    private void pickKeyboardOrLanguage() {
        if (listening) return;
        final java.util.ArrayList<String> names = new java.util.ArrayList<>();
        final java.util.ArrayList<Runnable> acts = new java.util.ArrayList<>();
        java.util.List<Integer> on = Keyboards.on(keyboardsOff(), keyboardIds());
        for (final int ix : on) {
            final int i = ix;
            names.add("Language: " + LAYOUTS[i].name);
            acts.add(new Runnable() { @Override public void run() { setLayout(ix); } });
        }
        int current = Math.max(0, on.indexOf(layoutIx));
        try {
            final InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) {
                for (final android.view.inputmethod.InputMethodInfo info : imm.getEnabledInputMethodList()) {
                    if (info.getPackageName().equals(getPackageName())) continue;       // this keyboard: its languages are above
                    CharSequence label = info.loadLabel(getPackageManager());
                    names.add("Keyboard: " + (label == null ? info.getPackageName() : label.toString()));
                    acts.add(new Runnable() {
                        @Override public void run() { switchToKeyboard(info.getId()); }
                    });
                }
            }
        } catch (Exception e) { }
        names.add("Turn on more keyboards");
        acts.add(new Runnable() { @Override public void run() { addKeyboard(); } });
        pickList("Keyboards and languages", names.toArray(new String[0]), current, new Picked() {
            @Override public void pick(int w) {
                if (w >= 0 && w < acts.size()) acts.get(w).run();
            }
        });
    }

    private void switchToKeyboard(String id) {
        try {
            if (android.os.Build.VERSION.SDK_INT >= 28) {
                switchInputMethod(id);
            } else {
                InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
                if (imm != null) imm.setInputMethod(getWindow().getWindow().getAttributes().token, id);
            }
        } catch (Exception e) {
            say("Could not switch the keyboard");
            switchKeyboard();
        }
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
        if (engine.isFinishing()) {         // a new recording now would disturb the text that is still coming
            say("Please wait, the last recording is still being typed");
            return;
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            logSource();
            AiLog.start(this).add("SPEECH", AiLog.FAIL, "Dictate دبایا مگر microphone کی اجازت نہیں");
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

    /** Tells the log which keyboard and app the next recording belongs to. */
    private void logSource() {
        try {
            EditorInfo info = getCurrentInputEditorInfo();
            int type = info == null ? 0 : info.inputType;
            int variation = type & InputType.TYPE_MASK_VARIATION;
            int cls = type & InputType.TYPE_MASK_CLASS;
            boolean secret = cls == InputType.TYPE_CLASS_TEXT && (variation == InputType.TYPE_TEXT_VARIATION_PASSWORD
                    || variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                    || variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD)
                    || cls == InputType.TYPE_CLASS_NUMBER && variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD;
            AiLog.from("کی بورڈ: Dictate (" + LAYOUTS[layoutIx].name + " layout)، ایپ: "
                    + (info == null ? "نامعلوم" : info.packageName), secret);
        } catch (Exception e) {
            AiLog.from("کی بورڈ: Dictate", true);
        }
    }

    /** Was the text accepted by the text box, and is it there before the cursor? */
    private void logTyped(AiLog.Session log, InputConnection ic, String text, boolean sent) {
        if (log == null) return;
        try {
            long now = System.currentTimeMillis();
            if (!sent) {
                log.add("OUTPUT", AiLog.FAIL, "text field نے متن قبول نہیں کیا: " + log.txt(text));
            } else {
                CharSequence before = ic.getTextBeforeCursor(text.length(), 0);
                if (before != null && before.toString().equals(text))
                    log.add("OUTPUT", AiLog.OK, "متن ٹائپ ہو گیا: " + log.txt(text));
                else
                    log.add("OUTPUT", AiLog.WARN, "متن بھیجا گیا مگر field میں ویسا ہی ہونے کی تصدیق نہیں ہوئی (ایپ نے بدلا ہو سکتا ہے): " + log.txt(text));
            }
            log.add("TIME", AiLog.INFO, "کل وقت " + (now - log.started) + " ms"
                    + (log.stopped > 0 ? "، ریکارڈنگ بند ہونے کے بعد " + (now - log.stopped) + " ms" : ""));
        } catch (Exception e) {
            log.error("OUTPUT", "ٹائپ ہونے کی تصدیق نہیں ہو سکی", e);
        }
    }

    /** Shows a message without any spoken announcement (used while the microphone may be open). */
    private void quiet(String msg) {
        if (status != null) status.setText(msg);
    }

    private void startListening() {
        final Modes.Mode m = Modes.byId(Cfg.getLang(this));
        logSource();
        setListening(true);
        stopping = false;
        String sp = Cfg.aiSpokenCode(this);
        if (!Cfg.geminiOn(this) && !Cfg.aiTranslate(this)) {        // without AI: announce the keyboard's language
            String id = LAYOUTS[layoutIx].id;
            sp = id.equals("ur") || id.equals("hi") ? "" : id;
            if (sp.isEmpty()) {
                quiet("Listening, " + Modes.byId(id.equals("ur") ? "urdu_english" : "hindi_english").label);
            }
        }
        if (Cfg.geminiOn(this) || Cfg.aiTranslate(this) || !sp.isEmpty()) quiet("Listening, " + (sp.isEmpty() ? m.label : Cfg.spokenName(sp)));
        VoiceOpts.logState(this);
        alternatives = null;
        if (previewing && getCurrentInputConnection() != null) getCurrentInputConnection().finishComposingText();
        previewing = false;
        final VoiceEngine.Callback cb = new VoiceEngine.Callback() {
            @Override public void onText(String withPunct, String raw) {
                // a translation of the sentence before can arrive while the next one is being recorded
                if (!engine.isListening() && pendingStart == null) setListening(false);
                String text = withPunct;
                InputConnection ic = getCurrentInputConnection();
                AiLog.Session log = AiLog.last();
                if (ic != null && previewing) ic.setComposingText("", 1);     // the live preview is replaced by the final text
                previewing = false;
                if (VoiceOpts.command(DictateIME.this, raw, ic)) { quiet(""); return; }
                final String lang = Cfg.fromAi ? Cfg.code(DictateIME.this, m).split("[-_]")[0] : engine.plainLang;
                text = VoiceOpts.format(DictateIME.this, text, lang);
                if (ic != null) {
                    boolean sent = ic.commitText(text, 1);
                    logTyped(log, ic, text, sent);
                    if (!sent) engine.keepText(text);       // the text field is gone
                    VoiceOpts.typed(text);
                    VoiceOpts.sentenceSound(DictateIME.this);
                    showAlternatives(text, lang);
                } else {
                    if (log != null) log.add("OUTPUT", AiLog.WARN, "کوئی text field نہیں، متن Typing box میں بھیجا: " + log.txt(text));
                    openTypingBox(text, false);
                }
                AiLog.checkResult(log, text);
                if (Cfg.speakResult(DictateIME.this)) say(raw); else quiet("");
            }
            @Override public void onAlternatives(java.util.List<String> heard) { alternatives = heard; }
            @Override public void onPartial(String t) {
                InputConnection ic = getCurrentInputConnection();
                if (ic != null) {
                    boolean first = !previewing;
                    previewing = ic.setComposingText(t, 1);
                    if (first) AiLog.event(DictateIME.this, "VOICE", previewing ? AiLog.OK : AiLog.FAIL, "Live text");
                }
            }
            @Override public void onFail(int code) {
                setListening(false);
                if (previewing && getCurrentInputConnection() != null) getCurrentInputConnection().setComposingText("", 1);
                previewing = false;
                alternatives = null;
                say(VoiceEngine.errorText(code));
                if (code == 5 || code == 9) openTypingBox("", true);
            }
            @Override public void onWarning(String w) { if (listening) quiet(w); else say(w); }
        };
        pendingStart = new Runnable() {
            @Override public void run() {
                pendingStart = null;
                if (!listening) return;
                engine.keyboard = LAYOUTS[layoutIx].id;
                engine.start(m, cb);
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
            logSource();
            AiLog.start(this).add("SESSION", AiLog.INFO, "microphone کھلنے سے پہلے Stop دبایا گیا");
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
        SEC.put("hi:\u091E", "\u091C\u094D\u091E");    // nya gives gya
        SEC.put("hi:\u093C", "~\u0903");               // nukta gives visarga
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
        t.setId(View.generateViewId());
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
        if (tag instanceof Runnable) {
            final Runnable act = (Runnable) tag;
            s.timer = new Runnable() {
                @Override public void run() {
                    s.fired = true;
                    k.setPressed(false);
                    k.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
                    act.run();
                }
            };
            h.postDelayed(s.timer, Cfg.kbLongMs(this));
        } else if (tag instanceof Alternatives && Cfg.kbLongOn(this)) {
            final Alternatives alts = (Alternatives) tag;
            s.timer = new Runnable() {
                @Override public void run() {
                    s.fired = true;
                    k.setPressed(false);
                    k.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
                    pickAlternative(alts);
                }
            };
            h.postDelayed(s.timer, Cfg.kbLongMs(this));
        } else if (tag instanceof String && Cfg.kbLongOn(this)) {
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
                if (fin != null && !fired && fin != backKey) {      // slid onto Backspace: nothing happens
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

    private View readerClicked;
    private long readerClickTime;
    private View fingerOn;              // the key under the exploring finger; null: another button, a gap or anywhere else
    private boolean fingerDown;
    private long fingerTime;

    /**
     * With single touch typing a lift types only the key that the finger is on. When the finger goes on to a button that needs a
     * double tap (symbols, language, the buttons above the keys ...) or to a gap, the key it came from must not be typed.
     */
    private void trackFinger(MotionEvent e) {
        fingerTime = android.os.SystemClock.uptimeMillis();
        int a = e.getActionMasked();
        fingerDown = a != MotionEvent.ACTION_HOVER_EXIT;
        if (!fingerDown) return;        // the lift: the last place stays
        fingerOn = keyAt(e);
        if (fingerOn == null || fingerOn == backKey) {      // not on a typing key: forget the key that was left
            if (hoverTimer != null) h.removeCallbacks(hoverTimer);
            hoverView = null;
            pendingView = null;
        }
    }

    /** True when the finger is, or was just lifted, somewhere else than on this key. */
    private boolean fingerElsewhere(View v) {
        return fingerTime != 0 && fingerOn != v
                && (fingerDown || android.os.SystemClock.uptimeMillis() - fingerTime < 600);
    }

    /** A click that comes right after a lift-to-type is the same touch again (for example the screen reader's own touch typing). */
    private boolean ignoreClick() {
        if (hoverClicking) return false;
        return !Cfg.kbDouble(this) && screenReaderTouch() && android.os.SystemClock.uptimeMillis() - lastHoverType < 500;
    }

    private View.OnClickListener guard(final View.OnClickListener l) {
        return new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (ignoreClick()) return;
                if (!hoverClicking && !Cfg.kbDouble(DictateIME.this) && screenReaderTouch() && fingerElsewhere(v)) return;
                if (!hoverClicking && !Cfg.kbDouble(DictateIME.this) && screenReaderTouch()) {
                    if (pendingView == v) pendingView = null;       // the reader's lift came first: do not type a second time
                    readerClicked = v;
                    readerClickTime = android.os.SystemClock.uptimeMillis();
                }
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
        readerClicked = null;
        hoverView = v;
        hoverFired = false;
        Object tag = v.getTag();
        if (tag instanceof Runnable) {
            // Space: a finger that only rests on it while the screen reader explores must NOT open the keyboards list.
            // The list opens by a real long press (double tap and hold, or the actions menu), see setOnLongClickListener of Space.
            hoverTimer = null;
        } else if (tag instanceof Alternatives && Cfg.kbLongOn(this)) {
            final Alternatives alts = (Alternatives) tag;
            hoverTimer = new Runnable() {
                @Override public void run() {
                    hoverFired = true;
                    lastHoverType = android.os.SystemClock.uptimeMillis();
                    pickAlternative(alts);
                }
            };
            h.postDelayed(hoverTimer, Cfg.kbLongMs(this));
        } else if (tag instanceof String && Cfg.kbLongOn(this)) {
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
        // the screen reader has already clicked this key for this touch
        if (readerClicked == v && android.os.SystemClock.uptimeMillis() - readerClickTime < 250) return;
        pendingView = v;
        h.postDelayed(new Runnable() {
            @Override public void run() {
                if (pendingView != v || fingerOn != v && fingerTime != 0) return;
                pendingView = null;
                lastHoverType = android.os.SystemClock.uptimeMillis();
                hoverClicking = true;
                try { v.performClick(); } finally { hoverClicking = false; }
            }
        }, 40);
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
        KeyView k = charKey(shown, L.extra == null ? spoken(typed) : spokenNew(L.id, typed));
        String sec = secondaryFor(sd[1], digitIdx);
        final Alternatives alts = symbols || L.extra == null ? null : alternativesFor(L, sd[1]);
        if (alts != null && alts.typed.length == 1) sec = alts.shown[0] + "|" + alts.typed[0];
        String secTyped = null;
        if (sec != null) {
            String[] ss = parseToken(sec);
            secTyped = ss[1];
            if (Cfg.kbLongOn(this) && Cfg.kbHint(this)) k.setHint2(ss[0]);
        }
        // letter layouts only: 1 pixel on each side of the drawn key (the touch cell is unchanged); symbol pages stay as before
        if (!symbols) k.setBackground(new android.graphics.drawable.InsetDrawable(pressable(Color.WHITE), 1));
        bindKey(k, typed, secTyped);
        if (alts != null && alts.typed.length > 1) {
            if (Cfg.kbLongOn(this) && Cfg.kbHint(this)) k.setHint2(alts.shown[0]);
            k.setTag(alts);
            k.setLongClickable(true);
            k.setOnLongClickListener(new View.OnLongClickListener() {
                @Override public boolean onLongClick(View v) {
                    if (!Cfg.kbLongOn(DictateIME.this)) return false;
                    pickAlternative(alts);
                    return true;
                }
            });
        }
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
        fingerOn = null;
        fingerTime = 0;
        keysBox.removeAllViews();
        Layout L = LAYOUTS[layoutIx];
        boolean shifted = shift != 0;
        java.util.ArrayList<String> rows = new java.util.ArrayList<>();
        if (symbols) {
            if (symPage == 0 && L.extra != null) rows.add(L.extra.symbolRow);
            java.util.Collections.addAll(rows, symPage == 0 ? SYM_PAGE1 : SYM_PAGE2);
        } else {
            if (L.numRow != null) rows.add(shifted ? L.numShift : L.numRow);
            java.util.Collections.addAll(rows, (shifted && L.shifted != null) ? L.shifted : L.rows);
        }
        int cols = rows.get(0).split(" ").length;
        int last = rows.size() - 1;
        boolean digitsOnFirst = !symbols && !shifted && L.id.equals("ar");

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
                    int next = Keyboards.next(keyboardsOff(), keyboardIds(), layoutIx);
                    if (next == layoutIx) say("Only " + LAYOUTS[layoutIx].name + " is on. Turn on more keyboards in Settings");
                    else setLayout(next);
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
        // long press on Space: the list of keyboards and of the languages of this keyboard
        final Runnable spaceLong = new Runnable() {
            @Override public void run() { pickKeyboardOrLanguage(); }
        };
        sp.setTag(spaceLong);
        sp.setLongClickable(true);
        sp.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) { pickKeyboardOrLanguage(); return true; }
        });
        addKey(r4, L.period, -1);
        enterBtn = special(r4, "\u21B5", "New line", 1.5f, null);
        singleTouch(enterBtn, new View.OnClickListener() {
            @Override public void onClick(View v) { pressEnter(); }
        });
        updateEnterKey();
    }

    // ================== the keyboards of NewKeyboards: alternatives and spoken names ==================
    private static final class Alternatives {
        final String[] shown, typed;
        Alternatives(int n) { shown = new String[n]; typed = new String[n]; }
    }

    private Alternatives alternativesFor(Layout L, String key) {
        String[] list = L.extra.alts.get(key);
        if (list == null) return null;
        Alternatives a = new Alternatives(list.length);
        boolean upper = L.latin && shift != 0;
        for (int i = 0; i < list.length; i++) {
            String[] p = parseToken(list[i]);
            a.shown[i] = upper ? p[0].toUpperCase(java.util.Locale.ROOT) : p[0];
            a.typed[i] = upper ? p[1].toUpperCase(java.util.Locale.ROOT) : p[1];
        }
        return a;
    }

    private static String spokenNew(String id, String typed) {
        String name = NewKeyboards.name(id, typed);
        return name != null ? name : spoken(typed);
    }

    /** The list of the characters under a key. An ordinary list dialog, so every screen reader can go through it. */
    private void pickAlternative(final Alternatives a) {
        CharSequence[] items = new CharSequence[a.typed.length];
        for (int i = 0; i < items.length; i++) {
            String id = LAYOUTS[layoutIx].id;
            String name = NewKeyboards.name(id, a.typed[i]);
            // punctuation in the list is named too, on every keyboard (a screen reader may be silent on it)
            if (name == null && !spoken(a.typed[i]).equals(a.typed[i]))
                name = spoken(a.typed[i]);
            items[i] = name == null ? a.shown[i] : a.shown[i] + "   " + name;
        }
        showList("Alternative characters", items, new Picked() {
            @Override public void pick(int w) { typeKey(a.typed[w]); }
        });
    }

    private void showList(String title, CharSequence[] items, final Picked p) {
        try {
            AlertDialog.Builder b = new AlertDialog.Builder(new ContextThemeWrapper(this, android.R.style.Theme_DeviceDefault_Light_Dialog_Alert));
            b.setTitle(title);
            b.setItems(items, new DialogInterface.OnClickListener() {
                @Override public void onClick(DialogInterface d, int which) { p.pick(which); }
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
            say("Could not open the list");
        }
    }

    private void typeKey(String s) {
        if (emoji != null && emoji.isTyping()) {          // the emoji search is being typed: the key goes to the search words
            emoji.typeQuery(s);
            if (shift == 1) {
                shift = 0;
                buildKeys();
            }
            return;
        }
        if (stickers != null && stickers.isTyping()) {    // the sticker search is being typed: the key goes to the search words
            stickers.typeQuery(s);
            if (shift == 1) {
                shift = 0;
                buildKeys();
            }
            return;
        }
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
        if (emoji != null && emoji.isTyping()) return new String[]{"Search", "Search, show all the emoji found"};
        if (stickers != null && stickers.isTyping()) return new String[]{"Search", "Search, show all the stickers found"};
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
        if (emoji != null && emoji.isTyping()) {              // Enter ends the typing of the emoji search and shows all the results
            emoji.finishTyping();
            return;
        }
        if (stickers != null && stickers.isTyping()) {        // Enter ends the typing of the sticker search and shows all the results
            stickers.finishTyping();
            return;
        }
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
        if (emoji != null && emoji.deleteQuery()) return;     // the emoji search is being typed: backspace edits the search words
        if (stickers != null && stickers.deleteQuery()) return; // the sticker search is being typed: backspace edits the search words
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
        backKey = b;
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
