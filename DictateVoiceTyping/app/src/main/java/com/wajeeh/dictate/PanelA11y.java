package com.wajeeh.dictate;

import android.view.View;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.ArrayList;

/**
 * One complete screen reader node for a row of the Clipboard or Screenshots panel (one instance per row). Own code, same idea as the
 * delegates of the keys and of the stickers: the spoken name is the text and the description of the node, the click and long click
 * actions have clear names, extra actions (Edit, Copy, Delete ...) are in the screen reader's actions menu, a row in selection mode is a
 * check box that says whether it is checked, and the movement by character and word over the name works (Jieshuo "character by character").
 * When the reader puts its focus on the row, onFocus runs (the list scrolls so that the row is fully on the screen).
 */
final class PanelA11y extends View.AccessibilityDelegate {

    private static final class Extra {
        final int id;
        final String label;
        final Runnable run;
        Extra(int id, String label, Runnable run) { this.id = id; this.label = label; this.run = run; }
    }

    private static final int BASE_ID = 0x7F0C0001;      // custom action ids: the top byte is not zero, as Android asks of an app

    private final ArrayList<Extra> extras = new ArrayList<>();
    private String clickLabel, longLabel;
    private boolean checkable = false, checked = false;
    private Runnable onFocus;
    private int pos = -1;

    PanelA11y click(String label) { clickLabel = label; return this; }

    PanelA11y longClick(String label) { longLabel = label; return this; }

    PanelA11y check(boolean isChecked) { checkable = true; checked = isChecked; return this; }

    PanelA11y focus(Runnable r) { onFocus = r; return this; }

    PanelA11y action(String label, Runnable r) {
        extras.add(new Extra(BASE_ID + extras.size(), label, r));
        return this;
    }

    private static String nameOf(View v) {
        CharSequence d = v.getContentDescription();
        return d == null ? "" : d.toString();
    }

    @Override
    public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(host, info);
        String name = nameOf(host);
        if (name.length() == 0) return;
        info.setText(name);
        info.setContentDescription(name);
        info.setVisibleToUser(host.isShown());
        info.setEnabled(host.isEnabled());
        info.setFocusable(true);
        info.setImportantForAccessibility(true);
        if (checkable) {
            info.setClassName("android.widget.CheckBox");
            info.setCheckable(true);
            info.setChecked(checked);
        } else {
            info.setClassName("android.widget.Button");
        }
        info.setClickable(true);
        info.addAction(clickLabel == null ? AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK
                : new AccessibilityNodeInfo.AccessibilityAction(AccessibilityNodeInfo.ACTION_CLICK, clickLabel));
        if (longLabel != null) {
            info.setLongClickable(true);
            info.addAction(new AccessibilityNodeInfo.AccessibilityAction(AccessibilityNodeInfo.ACTION_LONG_CLICK, longLabel));
        }
        for (Extra e : extras) info.addAction(new AccessibilityNodeInfo.AccessibilityAction(e.id, e.label));
        info.addAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS);
        info.addAction(AccessibilityNodeInfo.ACTION_CLEAR_ACCESSIBILITY_FOCUS);
        info.addAction(AccessibilityNodeInfo.ACTION_NEXT_AT_MOVEMENT_GRANULARITY);
        info.addAction(AccessibilityNodeInfo.ACTION_PREVIOUS_AT_MOVEMENT_GRANULARITY);
        info.setMovementGranularities(AccessibilityNodeInfo.MOVEMENT_GRANULARITY_CHARACTER
                | AccessibilityNodeInfo.MOVEMENT_GRANULARITY_WORD);
        if (android.os.Build.VERSION.SDK_INT >= 28) info.setScreenReaderFocusable(true);
    }

    @Override
    public void onInitializeAccessibilityEvent(View host, AccessibilityEvent event) {
        super.onInitializeAccessibilityEvent(host, event);
        String name = nameOf(host);
        if (name.length() > 0 && event.getText().isEmpty()) event.getText().add(name);
        if (checkable) event.setChecked(checked);
    }

    @Override
    public void sendAccessibilityEventUnchecked(final View host, AccessibilityEvent event) {
        int et = event.getEventType();
        if (et == AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED || et == AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUS_CLEARED) {
            pos = -1;           // a place left at the END of the name would make a character-by-character reader skip this row
        }
        if (event.getEventType() == AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED && onFocus != null) {
            host.post(onFocus);
        }
        super.sendAccessibilityEventUnchecked(host, event);
    }

    @Override
    public boolean performAccessibilityAction(View host, int action, android.os.Bundle args) {
        for (Extra e : extras) {
            if (e.id == action) {
                e.run.run();
                return true;
            }
        }
        boolean next = action == AccessibilityNodeInfo.ACTION_NEXT_AT_MOVEMENT_GRANULARITY;
        boolean prev = action == AccessibilityNodeInfo.ACTION_PREVIOUS_AT_MOVEMENT_GRANULARITY;
        if (!next && !prev) return super.performAccessibilityAction(host, action, args);
        String name = nameOf(host);
        if (name.length() == 0 || args == null) return super.performAccessibilityAction(host, action, args);
        int gran = args.getInt(AccessibilityNodeInfo.ACTION_ARGUMENT_MOVEMENT_GRANULARITY_INT);
        java.text.BreakIterator it;
        if (gran == AccessibilityNodeInfo.MOVEMENT_GRANULARITY_CHARACTER) it = java.text.BreakIterator.getCharacterInstance();
        else if (gran == AccessibilityNodeInfo.MOVEMENT_GRANULARITY_WORD) it = java.text.BreakIterator.getWordInstance();
        else return false;
        it.setText(name);
        int cur = pos < 0 ? (next ? 0 : name.length()) : Math.max(0, Math.min(name.length(), pos));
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
        pos = next ? to : from;
        AccessibilityEvent ev = AccessibilityEvent.obtain(AccessibilityEvent.TYPE_VIEW_TEXT_TRAVERSED_AT_MOVEMENT_GRANULARITY);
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
