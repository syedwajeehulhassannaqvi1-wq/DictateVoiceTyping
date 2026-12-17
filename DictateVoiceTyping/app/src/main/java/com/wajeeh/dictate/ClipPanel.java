package com.wajeeh.dictate;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.PersistableBundle;
import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inputmethod.InputConnection;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

/**
 * The Clipboard panel of the Dictate keyboard. Own code, own look.
 *
 *   top row:       ABC (close, back to the keys), Select, Clear all, Pause saving / Resume saving
 *   select mode:   Done, Select all, Delete selected
 *   list:          every item of the last hour, newest first; a tap pastes it into the open text box exactly as it was copied;
 *                  a long press opens the options of the item: Paste, Edit, Copy, Delete, Select, Show / Hide text, Mark as sensitive.
 *
 * A sensitive item (marked by the source app, a code of 4 to 8 digits, a password-like word, or marked by the person) shows only dots.
 * Its text is still saved, edited, copied and pasted as always; "Show text" shows it until the panel is closed.
 *
 * Screen reader (Jieshuo, TalkBack): every item is ONE node (see PanelA11y): swipe right / left moves to the next / previous item, the
 * double tap pastes, the long press and the actions menu offer every option, and every action is announced.
 */
final class ClipPanel {

    interface Chooser { void pick(int which); }

    interface Host {
        Context ctx();
        Handler handler();
        InputConnection input();
        int px(int dp);
        GradientDrawable shape(int color, int radiusDp);
        Button button(String label, String desc, int color, int textColor, int textSp, View.OnClickListener l);
        void closeClips();
        void say(String msg);
        void pickList(String title, String[] names, Chooser c);
        void openEdit(long id);
    }

    static final String CLIP_LABEL = "DictateClipHistory";    // the clips that the panel itself puts on the clipboard (not saved again)

    private static final int PANEL_H = 300;     // dp
    private static final int ROW_H = 44;        // dp: the button rows
    private static final long REFRESH_MS = 15000;

    private final Host host;
    private final Context ctx;

    final LinearLayout view;
    private final LinearLayout.LayoutParams viewLp;
    private final LinearLayout topRow, selectRow;
    private final Button abcBtn, selectBtn, clearBtn, pauseBtn, doneBtn, allBtn, delSelBtn;
    private final TextView note;
    private final ScrollView scroll;
    private final LinearLayout list;

    private boolean open = false;
    private boolean selecting = false;
    private final HashSet<Long> selected = new HashSet<>();
    private final HashSet<Long> revealed = new HashSet<>();
    private List<ClipStore.Item> current = new ArrayList<>();
    private String signature = "";
    private final java.text.DateFormat timeFmt;

    private final Runnable storeChanged = new Runnable() {
        @Override public void run() { if (open) rebuild(-1, -1); }
    };

    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            if (!open) return;
            refreshIfChanged();
            host.handler().postDelayed(this, REFRESH_MS);
        }
    };

    ClipPanel(Host h) {
        host = h;
        ctx = h.ctx();
        timeFmt = android.text.format.DateFormat.getTimeFormat(ctx);

        view = new LinearLayout(ctx);
        view.setOrientation(LinearLayout.VERTICAL);
        view.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        view.setVisibility(View.GONE);
        if (android.os.Build.VERSION.SDK_INT >= 28) view.setAccessibilityPaneTitle("Clipboard panel");
        viewLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h.px(PANEL_H));

        int dark = Color.parseColor("#102027");
        int gray = Color.parseColor("#B8C4CC");

        // ---- normal top row ----
        topRow = new LinearLayout(ctx);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        abcBtn = h.button("ABC", "Close clipboard. Double tap to go back to the keys", gray, dark, 15, new View.OnClickListener() {
            @Override public void onClick(View v) { host.closeClips(); }
        });
        selectBtn = h.button("Select", "Select items", gray, dark, 14, new View.OnClickListener() {
            @Override public void onClick(View v) { startSelecting(-1); }
        });
        clearBtn = h.button("Clear all", "Clear all clipboard items", Color.parseColor("#FFCDD2"), dark, 14, new View.OnClickListener() {
            @Override public void onClick(View v) { confirmClearAll(); }
        });
        pauseBtn = h.button("Pause", "Pause saving copied text", gray, dark, 14, new View.OnClickListener() {
            @Override public void onClick(View v) { togglePause(); }
        });
        topRow.addView(abcBtn, cell(1.2f));
        topRow.addView(selectBtn, cell(1.4f));
        topRow.addView(clearBtn, cell(1.6f));
        topRow.addView(pauseBtn, cell(1.5f));
        view.addView(topRow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // ---- select mode row ----
        selectRow = new LinearLayout(ctx);
        selectRow.setOrientation(LinearLayout.HORIZONTAL);
        selectRow.setVisibility(View.GONE);
        doneBtn = h.button("Done", "Done selecting. Back to the list", gray, dark, 14, new View.OnClickListener() {
            @Override public void onClick(View v) { stopSelecting(); }
        });
        allBtn = h.button("Select all", "Select all items", gray, dark, 14, new View.OnClickListener() {
            @Override public void onClick(View v) { toggleAll(); }
        });
        delSelBtn = h.button("Delete selected", "Delete selected items", Color.parseColor("#FFCDD2"), dark, 14, new View.OnClickListener() {
            @Override public void onClick(View v) { deleteSelected(); }
        });
        selectRow.addView(doneBtn, cell(1.2f));
        selectRow.addView(allBtn, cell(1.6f));
        selectRow.addView(delSelBtn, cell(2.2f));
        view.addView(selectRow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // ---- note (paused, no encryption) ----
        note = new TextView(ctx);
        note.setTextSize(13);
        note.setTextColor(Color.parseColor("#BF360C"));
        note.setPadding(h.px(8), h.px(2), h.px(8), h.px(2));
        note.setVisibility(View.GONE);
        view.addView(note, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // ---- the list ----
        scroll = new ScrollView(ctx);
        scroll.setFillViewport(false);
        list = new LinearLayout(ctx);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(h.px(2), h.px(2), h.px(2), h.px(2));
        scroll.addView(list, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        view.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
    }

    private LinearLayout.LayoutParams cell(float w) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, host.px(ROW_H), w);
        lp.setMargins(host.px(2), host.px(2), host.px(2), host.px(2));
        return lp;
    }

    LinearLayout.LayoutParams layoutParams() { return viewLp; }

    boolean isOpen() { return open; }

    // ================== open / close ==================
    void open() {
        open = true;
        selecting = false;
        selected.clear();
        revealed.clear();
        ClipStore.setChangeListener(storeChanged);
        updateModeRows();
        rebuild(-1, -1);
        host.handler().removeCallbacks(ticker);
        host.handler().postDelayed(ticker, REFRESH_MS);
    }

    void close() {
        open = false;
        selecting = false;
        selected.clear();
        revealed.clear();           // sensitive texts are hidden again
        host.handler().removeCallbacks(ticker);
        ClipStore.setChangeListener(null);
        list.removeAllViews();
        current = new ArrayList<>();
        signature = "";
    }

    /** The keyboard shows again (for instance after the edit box): the list is read again. */
    void onKeyboardShown() {
        if (open) rebuild(-1, -1);
    }

    private void refreshIfChanged() {
        List<ClipStore.Item> now = ClipStore.list(ctx);
        String sig = signatureOf(now);
        if (!sig.equals(signature)) rebuild(-1, -1);
    }

    private String signatureOf(List<ClipStore.Item> items) {
        StringBuilder sb = new StringBuilder();
        sb.append(ClipStore.isPaused(ctx)).append(ClipStore.isMemoryOnly()).append(selecting).append('|');
        for (ClipStore.Item it : items) {
            sb.append(it.id).append(':').append(it.text.hashCode()).append(':').append(it.sensitive)
                    .append(':').append(revealed.contains(it.id)).append(':').append(selected.contains(it.id)).append(';');
        }
        return sb.toString();
    }

    // ================== building the list ==================
    /** Builds the list again. focusId / focusIndex: where the screen reader focus goes afterwards (an item id, or an index; -1 none). */
    private void rebuild(long focusId, int focusIndex) {
        current = ClipStore.list(ctx);
        signature = signatureOf(current);
        selected.retainAll(idsOf(current));
        list.removeAllViews();
        showNote();
        updateModeRows();

        if (current.isEmpty()) {
            TextView empty = new TextView(ctx);
            String msg = "Nothing copied in the last hour. Copy text in any app while this keyboard is on, and it shows here for one hour.";
            empty.setText(msg);
            empty.setContentDescription(msg);
            empty.setTextSize(15);
            empty.setTextColor(Color.parseColor("#37474F"));
            empty.setPadding(host.px(10), host.px(14), host.px(10), host.px(14));
            empty.setFocusable(true);
            empty.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
            list.addView(empty);
            return;
        }
        View toFocus = null;
        for (int i = 0; i < current.size(); i++) {
            ClipStore.Item it = current.get(i);
            View row = makeRow(it, i, current.size());
            list.addView(row);
            if ((focusId >= 0 && it.id == focusId) || (focusId < 0 && focusIndex == i)) toFocus = row;
        }
        if (toFocus == null && focusIndex >= 0 && !current.isEmpty()) {
            toFocus = list.getChildAt(Math.min(focusIndex, current.size() - 1));
        }
        if (toFocus != null) {
            final View f = toFocus;
            f.post(new Runnable() { @Override public void run() { focusA11y(f); } });
        }
    }

    private HashSet<Long> idsOf(List<ClipStore.Item> items) {
        HashSet<Long> s = new HashSet<>();
        for (ClipStore.Item it : items) s.add(it.id);
        return s;
    }

    private void showNote() {
        String msg = null;
        if (ClipStore.isPaused(ctx)) msg = "Saving is paused: new copies are not added to the history.";
        else if (ClipStore.isMemoryOnly()) msg = "This phone cannot encrypt the history, so it is kept only while the keyboard runs.";
        if (msg == null) {
            note.setVisibility(View.GONE);
        } else {
            note.setText(msg);
            note.setContentDescription(msg);
            note.setFocusable(true);
            note.setVisibility(View.VISIBLE);
        }
        pauseBtn.setText(ClipStore.isPaused(ctx) ? "Resume" : "Pause");
        pauseBtn.setContentDescription(ClipStore.isPaused(ctx) ? "Resume saving copied text" : "Pause saving copied text");
    }

    private void updateModeRows() {
        topRow.setVisibility(selecting ? View.GONE : View.VISIBLE);
        selectRow.setVisibility(selecting ? View.VISIBLE : View.GONE);
        if (selecting) {
            int n = selected.size();
            delSelBtn.setText(n > 0 ? "Delete (" + n + ")" : "Delete selected");
            delSelBtn.setContentDescription(n > 0 ? "Delete selected items, " + n + " selected" : "Delete selected items, none selected");
            boolean all = !current.isEmpty() && selected.size() == current.size();
            allBtn.setText(all ? "Select none" : "Select all");
            allBtn.setContentDescription(all ? "Clear the selection" : "Select all items");
        }
    }

    private boolean masked(ClipStore.Item it) {
        return it.sensitive && !revealed.contains(it.id);
    }

    private static String condense(String s, int max) {
        String t = s.replace('\r', ' ').replace('\n', ' ').replace('\t', ' ');
        StringBuilder sb = new StringBuilder();
        boolean sp = false;
        for (int i = 0; i < t.length() && sb.length() < max; i++) {
            char c = t.charAt(i);
            if (c == ' ') {
                if (!sp && sb.length() > 0) sb.append(' ');
                sp = true;
            } else {
                sb.append(c);
                sp = false;
            }
        }
        return sb.toString().trim();
    }

    private View makeRow(final ClipStore.Item it, final int index, int total) {
        final boolean isMasked = masked(it);
        final boolean isSel = selected.contains(it.id);
        String copied = timeFmt.format(new java.util.Date(it.copiedAt));
        String ends = timeFmt.format(new java.util.Date(it.expiresAt()));

        String preview;
        if (isMasked) {
            preview = "\u2022\u2022\u2022\u2022\u2022\u2022\u2022\u2022  Sensitive, hidden";
        } else {
            String t = it.text.length() > 240 ? it.text.substring(0, 240) + "\u2026" : it.text;
            preview = t;
        }
        String meta = "Copied " + copied + "  \u00B7  deletes " + ends + (isMasked ? "" : "  \u00B7  " + it.text.length() + " chars");
        SpannableStringBuilder sb = new SpannableStringBuilder(preview);
        sb.append('\n');
        int ms = sb.length();
        sb.append(meta);
        sb.setSpan(new RelativeSizeSpan(0.78f), ms, sb.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.setSpan(new ForegroundColorSpan(Color.parseColor("#546E7A")), ms, sb.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);

        StringBuilder say = new StringBuilder();
        say.append("Item ").append(index + 1).append(" of ").append(total).append(". ");
        if (isMasked) {
            say.append("Sensitive text, hidden. ");
        } else {
            String c = condense(it.text, 200);
            say.append(c);
            if (it.text.length() > 200) say.append(" and more, ").append(it.text.length()).append(" characters");
            say.append(". ");
            if (it.sensitive) say.append("Sensitive, shown. ");
        }
        say.append("Copied at ").append(copied).append(". Deletes at ").append(ends).append(".");
        if (selecting) say.append(isSel ? " Selected." : " Not selected.");

        final TextView t = new TextView(ctx);
        t.setText(sb);
        t.setContentDescription(say.toString());
        t.setTextSize(15);
        t.setTextColor(Color.parseColor("#102027"));
        t.setMaxLines(4);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        t.setTextAlignment(View.TEXT_ALIGNMENT_TEXT_START);
        t.setPadding(host.px(10), host.px(8), host.px(10), host.px(8));
        t.setMinHeight(host.px(56));
        t.setBackground(host.shape(isSel ? Color.parseColor("#B3E5FC") : Color.WHITE, 10));
        t.setClickable(true);
        t.setLongClickable(true);
        t.setTag(it.id);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(host.px(2), host.px(2), host.px(2), host.px(2));
        t.setLayoutParams(lp);

        PanelA11y a = new PanelA11y()
                .click(selecting ? (isSel ? "Unselect item" : "Select item") : "Paste item")
                .longClick(selecting ? "Select or unselect item" : "Item options")
                .focus(new Runnable() { @Override public void run() { keepInSight(t); } });
        if (selecting) a.check(isSel);
        if (!selecting) {
            a.action("Edit", new Runnable() { @Override public void run() { edit(it); } });
            a.action("Copy", new Runnable() { @Override public void run() { copy(it); } });
            a.action("Delete", new Runnable() { @Override public void run() { delete(it, index); } });
            a.action("Select", new Runnable() { @Override public void run() { startSelecting(it.id); } });
            if (it.sensitive) {
                a.action(revealed.contains(it.id) ? "Hide text" : "Show text", new Runnable() {
                    @Override public void run() { toggleReveal(it); }
                });
            }
            a.action(it.sensitive ? "Remove sensitive mark" : "Mark as sensitive", new Runnable() {
                @Override public void run() { toggleSensitive(it); }
            });
        }
        t.setAccessibilityDelegate(a);
        t.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);

        t.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (selecting) toggleSelected(it.id);
                else paste(it, v);
            }
        });
        t.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) {
                if (selecting) toggleSelected(it.id);
                else showOptions(it, index);
                return true;
            }
        });
        return t;
    }

    // ================== actions on one item ==================
    private void paste(ClipStore.Item it, View from) {
        InputConnection ic = host.input();
        if (ic == null) {
            host.say("No text box is open");
            return;
        }
        ic.commitText(it.text, 1);              // exactly the saved text: no change, no format, line breaks stay
        if (from != null) from.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        host.say(masked(it) ? "Sensitive item pasted" : "Pasted");
    }

    private void copy(ClipStore.Item it) {
        try {
            ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
            ClipData clip = ClipData.newPlainText(CLIP_LABEL, it.text);
            if (it.sensitive && android.os.Build.VERSION.SDK_INT >= 26) {
                // tells Android 13+ not to show the copied text in its clipboard preview
                PersistableBundle pb = new PersistableBundle();
                pb.putBoolean("android.content.extra.IS_SENSITIVE", true);
                clip.getDescription().setExtras(pb);
            }
            cm.setPrimaryClip(clip);
            host.say(it.sensitive ? "Sensitive item copied" : "Copied. The saving time of the item is not changed");
        } catch (Throwable t) {
            host.say("Could not copy");
        }
    }

    private void edit(ClipStore.Item it) {
        host.say("Opening the edit box");
        host.openEdit(it.id);
    }

    private void delete(ClipStore.Item it, int index) {
        ClipStore.delete(ctx, it.id);           // the change listener rebuilds the list at once
        host.say("Deleted");
        refocusAfterDelete(index);
    }

    private void refocusAfterDelete(final int index) {
        scroll.post(new Runnable() {
            @Override public void run() {
                int n = list.getChildCount();
                if (n == 0) return;
                View v = list.getChildAt(Math.min(index, n - 1));
                if (v != null) focusA11y(v);
            }
        });
    }

    private void toggleReveal(ClipStore.Item it) {
        if (revealed.contains(it.id)) revealed.remove(it.id);
        else revealed.add(it.id);
        host.say(revealed.contains(it.id) ? "Text shown until you close the clipboard" : "Text hidden");
        rebuild(it.id, -1);
    }

    private void toggleSensitive(ClipStore.Item it) {
        boolean now = !it.sensitive;
        revealed.remove(it.id);
        ClipStore.setSensitive(ctx, it.id, now);    // the change listener rebuilds the list
        host.say(now ? "Marked as sensitive. The preview is hidden" : "Sensitive mark removed");
        rebuild(it.id, -1);                         // and the screen reader focus stays on this item
    }

    private void showOptions(final ClipStore.Item it, final int index) {
        final ArrayList<String> names = new ArrayList<>();
        final ArrayList<Integer> codes = new ArrayList<>();
        add(names, codes, "Paste", 0);
        add(names, codes, "Edit", 1);
        add(names, codes, "Copy", 2);
        add(names, codes, "Delete", 3);
        add(names, codes, "Select", 4);
        if (it.sensitive) add(names, codes, revealed.contains(it.id) ? "Hide text" : "Show text", 5);
        add(names, codes, it.sensitive ? "Remove sensitive mark" : "Mark as sensitive", 6);
        host.pickList("Clipboard item options", names.toArray(new String[0]), new Chooser() {
            @Override public void pick(int which) {
                if (which < 0 || which >= codes.size()) return;
                switch (codes.get(which)) {
                    case 0: paste(it, null); break;
                    case 1: edit(it); break;
                    case 2: copy(it); break;
                    case 3: delete(it, index); break;
                    case 4: startSelecting(it.id); break;
                    case 5: toggleReveal(it); break;
                    case 6: toggleSensitive(it); break;
                    default: break;
                }
            }
        });
    }

    private static void add(ArrayList<String> names, ArrayList<Integer> codes, String name, int code) {
        names.add(name);
        codes.add(code);
    }

    // ================== selecting and deleting ==================
    private void startSelecting(long firstId) {
        selecting = true;
        selected.clear();
        if (firstId >= 0) selected.add(firstId);
        host.say(firstId >= 0 ? "Selecting. 1 item selected" : "Selecting. Tap items to select them");
        rebuild(firstId, firstId >= 0 ? -1 : 0);
    }

    private void stopSelecting() {
        selecting = false;
        selected.clear();
        host.say("Done selecting");
        rebuild(-1, 0);
    }

    private void toggleSelected(long id) {
        if (selected.contains(id)) selected.remove(id);
        else selected.add(id);
        boolean now = selected.contains(id);
        host.say((now ? "Selected. " : "Unselected. ") + selected.size() + " selected");
        rebuild(id, -1);
    }

    private void toggleAll() {
        boolean all = !current.isEmpty() && selected.size() == current.size();
        selected.clear();
        if (!all) selected.addAll(idsOf(current));
        host.say(all ? "Selection cleared" : "All " + current.size() + " items selected");
        rebuild(-1, 0);
    }

    private void deleteSelected() {
        if (selected.isEmpty()) {
            host.say("No items are selected");
            return;
        }
        int n = ClipStore.deleteMany(ctx, new HashSet<>(selected));
        selected.clear();
        selecting = false;
        host.say(n == 1 ? "1 item deleted" : n + " items deleted");
        rebuild(-1, 0);
    }

    private void confirmClearAll() {
        final int n = ClipStore.list(ctx).size();
        if (n == 0) {
            host.say("Nothing to clear");
            return;
        }
        host.pickList("Clear all " + n + " clipboard items?",
                new String[]{"Yes, delete all " + n + " items", "No, keep them"}, new Chooser() {
                    @Override public void pick(int which) {
                        if (which == 0) {
                            ClipStore.clearAll(ctx);
                            host.say("Clipboard history cleared");
                        }
                    }
                });
    }

    private void togglePause() {
        boolean now = !ClipStore.isPaused(ctx);
        ClipStore.setPaused(ctx, now);
        host.say(now ? "Saving paused. New copies are not added to the history" : "Saving resumed");
        showNote();
    }

    // ================== screen reader helpers ==================
    private void focusA11y(View v) {
        try { v.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null); } catch (Exception e) { }
    }

    /** Scrolls the list so that the focused row is fully on the screen (the reader moves the focus, the list follows). */
    private void keepInSight(View v) {
        if (v.getParent() == null || scroll.getHeight() == 0) return;
        Rect r = new Rect();
        v.getDrawingRect(r);
        try { scroll.offsetDescendantRectToMyCoords(v, r); } catch (Exception e) { return; }
        int top = scroll.getScrollY();
        int bottom = top + scroll.getHeight();
        if (r.top < top) scroll.smoothScrollTo(0, Math.max(0, r.top));
        else if (r.bottom > bottom) scroll.smoothScrollTo(0, r.bottom - scroll.getHeight());
    }
}
