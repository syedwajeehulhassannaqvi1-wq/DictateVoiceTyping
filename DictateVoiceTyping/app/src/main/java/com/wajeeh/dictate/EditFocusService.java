package com.wajeeh.dictate;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

/**
 * Optional. One job: on the keyboard's Swipe up, the screen reader focus goes to the edit box that has the cursor.
 * It acts only after the person agreed in the app. It reads no text aloud, stores nothing, sends nothing, clicks nothing.
 */
public class EditFocusService extends AccessibilityService {
    private static volatile EditFocusService instance;

    @Override protected void onServiceConnected() { super.onServiceConnected(); instance = this; }
    @Override public boolean onUnbind(Intent intent) { instance = null; return super.onUnbind(intent); }
    @Override public void onDestroy() { instance = null; super.onDestroy(); }
    @Override public void onAccessibilityEvent(AccessibilityEvent event) { }
    @Override public void onInterrupt() { }

    static boolean isOn() { return instance != null && Cfg.focusConsent(instance); }

    static boolean focusEditor() {
        if (!isOn()) return false;
        try {
            // only application windows: the keyboard's own window is skipped
            for (AccessibilityWindowInfo w : instance.getWindows()) {
                if (w.getType() != AccessibilityWindowInfo.TYPE_APPLICATION) continue;
                AccessibilityNodeInfo root = w.getRoot();
                if (root == null) continue;
                AccessibilityNodeInfo n = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT);
                if (n != null && n.isEditable()
                        && (n.isAccessibilityFocused() || n.performAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS)))
                    return true;
            }
        } catch (Exception e) { }
        return false;
    }
}
