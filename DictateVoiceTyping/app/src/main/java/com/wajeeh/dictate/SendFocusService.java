package com.wajeeh.dictate;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import java.util.List;
import java.util.Locale;

/**
 * Optional helper, written for this app. It does nothing until the user turns it on in the Android accessibility settings.
 * It finds the Send button of the app that is open under the keyboard (a chat or a group) and puts the screen reader focus on it,
 * because a keyboard cannot reach a button of another app by itself. It reads no text, stores nothing and clicks nothing.
 */
public class SendFocusService extends AccessibilityService {
    private static volatile SendFocusService instance;

    private static final String[] NAMES = {
        "send", "send message", "\u0628\u06BE\u06CC\u062C\u06CC\u06BA", "\u0627\u0631\u0633\u0627\u0644", "\u0625\u0631\u0633\u0627\u0644",
        "\u092D\u0947\u091C\u0947\u0902"
    };

    @Override protected void onServiceConnected() { super.onServiceConnected(); instance = this; }
    @Override public boolean onUnbind(Intent intent) { instance = null; return super.onUnbind(intent); }
    @Override public void onDestroy() { instance = null; super.onDestroy(); }
    @Override public void onAccessibilityEvent(AccessibilityEvent event) { }
    @Override public void onInterrupt() { }

    /** True when the helper is on. */
    static boolean isOn() { return instance != null; }

    /** True when the app under the keyboard has a Send button right now. */
    static boolean hasSend() {
        SendFocusService s = instance;
        if (s == null) return false;
        try {
            AccessibilityNodeInfo n = s.findSend();
            if (n == null) return false;
            n.recycle();
            return true;
        } catch (Exception e) { return false; }
    }

    /** Puts the screen reader focus on the Send button of the app under the keyboard. */
    static boolean focusSend() {
        SendFocusService s = instance;
        if (s == null) return false;
        try {
            AccessibilityNodeInfo n = s.findSend();
            if (n == null) return false;
            boolean ok = n.performAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS);
            n.recycle();
            return ok;
        } catch (Exception e) { return false; }
    }

    private AccessibilityNodeInfo findSend() {
        List<AccessibilityWindowInfo> ws = getWindows();
        if (ws == null) return null;
        for (AccessibilityWindowInfo w : ws) {
            if (w.getType() != AccessibilityWindowInfo.TYPE_APPLICATION) continue;
            AccessibilityNodeInfo root = w.getRoot();
            if (root == null) continue;
            int[] budget = {1500};
            AccessibilityNodeInfo r = search(root, budget);
            if (r != null) return r;
            root.recycle();
        }
        return null;
    }

    private static boolean isSend(AccessibilityNodeInfo n) {
        if (!n.isVisibleToUser() || !n.isEnabled()) return false;
        String id = n.getViewIdResourceName();
        if (id != null) {
            String low = id.toLowerCase(Locale.ROOT);
            int c = low.lastIndexOf('/');
            String tail = c >= 0 ? low.substring(c + 1) : low;
            if (tail.equals("send") || tail.equals("send_button") || tail.equals("btn_send") || tail.equals("send_btn")
                    || tail.equals("button_send") || tail.equals("sendbutton") || tail.equals("send_message_button")) return true;
        }
        if (!n.isClickable()) return false;
        CharSequence d = n.getContentDescription();
        CharSequence t = n.getText();
        for (String name : NAMES) {
            if (d != null && d.toString().trim().equalsIgnoreCase(name)) return true;
            if (t != null && t.toString().trim().equalsIgnoreCase(name)) return true;
        }
        return false;
    }

    /** Depth first search; the node that is returned is a copy the caller recycles, other nodes are recycled here. */
    private AccessibilityNodeInfo search(AccessibilityNodeInfo node, int[] budget) {
        if (node == null || budget[0]-- <= 0) return null;
        if (isSend(node)) return AccessibilityNodeInfo.obtain(node);
        int n = node.getChildCount();
        for (int i = 0; i < n; i++) {
            AccessibilityNodeInfo c = node.getChild(i);
            if (c == null) continue;
            AccessibilityNodeInfo r = search(c, budget);
            c.recycle();
            if (r != null) return r;
        }
        return null;
    }
}
