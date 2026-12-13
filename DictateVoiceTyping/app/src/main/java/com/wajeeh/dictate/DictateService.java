package com.wajeeh.dictate;

import android.Manifest;
import android.accessibilityservice.AccessibilityService;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.Display;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import android.widget.Button;
import android.widget.LinearLayout;

import java.util.List;

/**
 * Shows the Dictate button (and Stop Recording while listening) on the right side of the screen,
 * above the keyboard when it is open. Words are corrected from the TXT dictionary of the chosen
 * language and typed into the focused edit box.
 */
public class DictateService extends AccessibilityService {

    static DictateService instance;

    private WindowManager wm;
    private LinearLayout box;
    private Button dictateBtn, stopBtn;
    private WindowManager.LayoutParams lp;
    private boolean added = false;
    private int lastY = Integer.MIN_VALUE;
    private final Handler h = new Handler(Looper.getMainLooper());
    private VoiceEngine engine;
    private boolean listening = false;
    private float dp = 1f;

    private final Runnable updater = new Runnable() {
        @Override public void run() { updateOverlay(); }
    };

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
        dp = getResources().getDisplayMetrics().density;
        wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
        engine = new VoiceEngine(this);
        Dict.ensureDefaults(this);
        buildOverlay();
        scheduleUpdate();
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        scheduleUpdate();
    }

    @Override
    public void onInterrupt() { }

    @Override
    public boolean onUnbind(Intent intent) {
        teardown();
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        teardown();
        super.onDestroy();
    }

    private void teardown() {
        h.removeCallbacks(updater);
        try { if (engine != null) engine.cancel(); } catch (Exception e) { }
        listening = false;
        hideOverlay();
        instance = null;
    }

    private void scheduleUpdate() {
        h.removeCallbacks(updater);
        h.postDelayed(updater, 120);
    }

    // ================== Overlay ==================
    private Button makeButton(String label, int color, View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(label);
        b.setContentDescription(label);
        b.setAllCaps(false);
        b.setTextSize(16);
        b.setTextColor(Color.WHITE);
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(24 * dp);
        b.setBackground(g);
        b.setMinHeight((int) (48 * dp));
        b.setMinimumHeight((int) (48 * dp));
        b.setOnClickListener(l);
        return b;
    }

    private void buildOverlay() {
        box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        dictateBtn = makeButton("Dictate", Color.parseColor("#1565C0"), new View.OnClickListener() {
            @Override public void onClick(View v) { onDictate(); }
        });
        stopBtn = makeButton("Stop Recording", Color.parseColor("#C62828"), new View.OnClickListener() {
            @Override public void onClick(View v) { onStop(); }
        });
        stopBtn.setVisibility(View.GONE);
        box.addView(stopBtn);
        box.addView(dictateBtn);
        lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        lp.gravity = Gravity.TOP | Gravity.END;
        lp.x = (int) (8 * dp);
        lp.setTitle("Dictate");
    }

    private int[] screenSize() {
        DisplayMetrics dm = new DisplayMetrics();
        try {
            DisplayManager dmg = (DisplayManager) getSystemService(Context.DISPLAY_SERVICE);
            Display d = dmg.getDisplay(Display.DEFAULT_DISPLAY);
            d.getRealMetrics(dm);
        } catch (Exception e) {
            dm = getResources().getDisplayMetrics();
        }
        return new int[]{dm.widthPixels, dm.heightPixels};
    }

    /** The keyboard window, or null when no keyboard is open. */
    private Rect keyboardBounds() {
        try {
            List<AccessibilityWindowInfo> ws = getWindows();
            if (ws == null) return null;
            for (AccessibilityWindowInfo w : ws) {
                if (w.getType() == AccessibilityWindowInfo.TYPE_INPUT_METHOD) {
                    Rect r = new Rect();
                    w.getBoundsInScreen(r);
                    if (r.height() > 0) return r;
                }
            }
        } catch (Exception e) { }
        return null;
    }

    private static boolean isEditable(AccessibilityNodeInfo n) {
        if (n == null) return false;
        try { if (n.isEditable()) return true; } catch (Exception e) { }
        try {
            CharSequence cn = n.getClassName();
            if (cn != null && cn.toString().contains("EditText")) return true;
        } catch (Exception e) { }
        return false;
    }

    /** The focused edit box, only if it is really an editable field. */
    private AccessibilityNodeInfo findFocusedEdit() {
        try {
            AccessibilityNodeInfo root = getRootInActiveWindow();
            if (root != null) {
                AccessibilityNodeInfo f = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
                if (isEditable(f)) return f;
            }
            List<AccessibilityWindowInfo> ws = getWindows();
            if (ws != null) {
                for (AccessibilityWindowInfo w : ws) {
                    if (w.getType() != AccessibilityWindowInfo.TYPE_APPLICATION) continue;
                    AccessibilityNodeInfo r = w.getRoot();
                    if (r == null) continue;
                    AccessibilityNodeInfo f = r.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
                    if (isEditable(f)) return f;
                }
            }
        } catch (Exception e) { }
        return null;
    }

    private void updateOverlay() {
        try {
            boolean always = Cfg.showAlways(this);
            Rect kb = keyboardBounds();
            boolean show = always || listening || kb != null || findFocusedEdit() != null;
            if (!show) {
                hideOverlay();
                return;
            }
            showOverlay(kb);
        } catch (Exception e) { }
    }

    private void showOverlay(Rect kb) {
        int[] wh = screenSize();
        box.measure(View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int bh = box.getMeasuredHeight();
        int y;
        if (kb != null) {
            y = kb.top - bh - (int) (Cfg.kbGap(this) * dp);
        } else {
            y = wh[1] - bh - (int) (Cfg.bottomOffset(this) * dp);
        }
        if (y < 0) y = 0;
        try {
            if (!added) {
                lp.y = y;
                lastY = y;
                wm.addView(box, lp);
                added = true;
            } else if (y != lastY) {
                lp.y = y;
                lastY = y;
                wm.updateViewLayout(box, lp);
            }
        } catch (Exception e) { }
    }

    private void hideOverlay() {
        if (added) {
            try { wm.removeView(box); } catch (Exception e) { }
            added = false;
            lastY = Integer.MIN_VALUE;
        }
    }

    private void announce(String msg) {
        try {
            if (box != null && added) box.announceForAccessibility(msg);
        } catch (Exception e) { }
    }

    private void setListening(boolean on) {
        listening = on;
        stopBtn.setVisibility(on ? View.VISIBLE : View.GONE);
        lastY = Integer.MIN_VALUE;
        scheduleUpdate();
    }

    // ================== Dictate / Stop ==================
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

    private void onDictate() {
        if (listening) return;
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            announce("Microphone permission is needed. Opening the app to allow it");
            openMain(true);
            return;
        }
        if (findFocusedEdit() == null) {
            // no edit box: the typing box opens and starts listening (like the extension's dialog)
            openTypingBox("", true);
            return;
        }
        startListening();
    }

    private void startListening() {
        final Modes.Mode m = Modes.byId(Cfg.getLang(this));
        setListening(true);
        announce("Listening, " + m.label);
        engine.start(m, new VoiceEngine.Callback() {
            @Override public void onText(String withPunct, String raw) {
                setListening(false);
                String text = Cfg.addPunct(DictateService.this) ? withPunct : Cfg.decorate(DictateService.this, raw) + Cfg.stopSuffix(DictateService.this);
                AccessibilityNodeInfo n = findFocusedEdit();
                if (n == null || !insertText(n, text)) {
                    openTypingBox(text, false);
                }
                if (Cfg.speakResult(DictateService.this)) announce(raw);
            }
            @Override public void onFail(int code) {
                setListening(false);
                announce(VoiceEngine.errorText(code));
                // the speech engine refused to work from the background: use the typing box (it works in front)
                if (code == 5 || code == 9) openTypingBox("", true);
            }
            @Override public void onWarning(String w) {
                announce(w);
            }
        });
    }

    private void onStop() {
        if (!listening) return;
        announce("Stopping");
        engine.stop();
    }

    // ================== Typing into the edit box ==================

    /** Generic labels that some apps / screen-reader layers report as the "text" of an EMPTY edit box. */
    private static boolean isGenericLabel(String t) {
        String x = t.trim().toLowerCase(java.util.Locale.ROOT);
        String[] labels = {"edit box", "editbox", "edit text", "edittext", "edit field", "text box",
                "textbox", "text field", "textfield", "input field", "input box",
                "android.widget.edittext"};
        for (String l : labels) {
            if (x.equals(l) || x.startsWith(l + ",") || x.startsWith(l + ".") || x.startsWith(l + ":")) {
                return true;
            }
        }
        return false;
    }

    /** Hint words that chat apps (WhatsApp, Telegram, Messenger ...) show in an empty box but do not mark as a hint. */
    private static boolean isSoftHint(String t) {
        String x = t.trim().toLowerCase(java.util.Locale.ROOT);
        String[] hints = {"message", "type a message", "write a message", "type message", "enter message",
                "enter a message", "send a message", "write a comment", "add a comment", "type here",
                "write here", "write something", "say something", "search", "reply",
                "\u067e\u06cc\u063a\u0627\u0645", "\u0938\u0902\u0926\u0947\u0936"};
        for (String h : hints) {
            if (x.equals(h) || x.equals(h + "...") || x.equals(h + "\u2026")) return true;
        }
        return false;
    }

    private static boolean sameText(CharSequence a, String b) {
        return a != null && b != null && a.toString().trim().equals(b.trim());
    }

    /**
     * True when the "text" of the node is only a placeholder / label (hint text, content description,
     * "Edit box" ...) and not something the person really typed. Such text must never be kept.
     */
    private static boolean isPlaceholderText(AccessibilityNodeInfo node, String cur, boolean cursorAtStartOrUnknown) {
        if (cur == null || cur.length() == 0) return true;
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                if (node.isShowingHintText()) return true;
                if (sameText(node.getHintText(), cur)) return true;
            }
        } catch (Exception e) { }
        try { if (sameText(node.getContentDescription(), cur)) return true; } catch (Exception e) { }
        try {
            if (Build.VERSION.SDK_INT >= 28) {
                if (sameText(node.getTooltipText(), cur)) return true;
                if (sameText(node.getPaneTitle(), cur)) return true;
            }
        } catch (Exception e) { }
        try {
            AccessibilityNodeInfo lb = node.getLabeledBy();
            if (lb != null && sameText(lb.getText(), cur)) return true;
        } catch (Exception e) { }
        // real typed text can also be "Edit box": it is only a label when the cursor is at the start / unknown
        if (cursorAtStartOrUnknown && isGenericLabel(cur)) return true;
        return false;
    }

    /** Pastes the text at the real cursor of the box. It never depends on (or rewrites) the text already in the box. */
    private boolean pasteText(AccessibilityNodeInfo node, String text) {
        try {
            final ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            ClipData old = null;
            try { old = cm.getPrimaryClip(); } catch (Exception e) { }
            ClipData nc = ClipData.newPlainText("dictate", text);
            try {
                // keeps the phone from showing the copied text in the clipboard preview
                android.os.PersistableBundle pb = new android.os.PersistableBundle();
                pb.putBoolean("android.content.extra.IS_SENSITIVE", true);
                nc.getDescription().setExtras(pb);
            } catch (Exception e) { }
            cm.setPrimaryClip(nc);
            boolean ok = node.performAction(AccessibilityNodeInfo.ACTION_PASTE);
            final ClipData restore = old;
            if (ok && restore != null) {
                // put back what was in the clipboard before
                new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
                    @Override public void run() {
                        try { cm.setPrimaryClip(restore); } catch (Exception e) { }
                    }
                }, 900);
            }
            return ok;
        } catch (Exception ex) {
            return false;
        }
    }

    private boolean insertText(AccessibilityNodeInfo node, String text) {
        try {
            node.refresh();
        } catch (Exception e) { }
        // preferred way: paste at the cursor, the text already in the box is not copied or written again
        if (pasteText(node, text)) return true;
        try {
            CharSequence curCs = node.getText();
            String cur = curCs == null ? "" : curCs.toString();
            int selA = node.getTextSelectionStart();
            int selB = node.getTextSelectionEnd();
            boolean cursorAtStartOrUnknown = selA <= 0 && selB <= 0;
            // a hint / label such as "Edit box" is NOT the person's text: treat the box as empty
            boolean placeholder = isPlaceholderText(node, cur, cursorAtStartOrUnknown);
            // Doubtful: the app shows text but the cursor is at the very start / unknown (WhatsApp shows "Message" like this),
            // or the text is a usual hint word. The reported text can not be trusted, so paste at the real cursor.
            boolean doubtful = !placeholder && cur.length() > 0
                    && (cursorAtStartOrUnknown || isSoftHint(cur));
            if (doubtful) {
                if (pasteText(node, text)) return true;
            }
            String base = placeholder ? "" : cur;
            int s = placeholder ? 0 : selA;
            int e = placeholder ? 0 : selB;
            if (s < 0 || e < 0) {
                s = base.length();
                e = base.length();
            }
            if (s > e) {
                int t = s;
                s = e;
                e = t;
            }
            if (e > base.length()) e = base.length();
            if (s > base.length()) s = base.length();
            String nt = base.substring(0, s) + text + base.substring(e);
            Bundle b = new Bundle();
            b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, nt);
            boolean ok = node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b);
            if (ok) {
                int pos = s + text.length();
                Bundle sb = new Bundle();
                sb.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_START_INT, pos);
                sb.putInt(AccessibilityNodeInfo.ACTION_ARGUMENT_SELECTION_END_INT, pos);
                node.performAction(AccessibilityNodeInfo.ACTION_SET_SELECTION, sb);
                return true;
            }
        } catch (Exception ex) { }
        // second way: paste from the clipboard
        return pasteText(node, text);
    }
}
