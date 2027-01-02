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
 * Favorites (button "Favorites" in the top row): a second list inside the same panel. Any clipboard item can be added to it (long press >
 * Add to favorites, or select items > Add to favorites). Favorites never expire; they are kept in one TXT file in the app's private folder
 * (FavStore). In the favorites list: tap = paste, long press = Paste, Edit, Copy, Delete (asks first); Search opens a search box
 * (FavSearchActivity). "Clipboard" goes back to the clipboard list.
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
        void openFavEdit(long id);
        void openFavSearch();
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
    private final Button favBtn, favSelBtn, favBackBtn, favSearchBtn, favClearSearchBtn, favAbcBtn, favNewBtn;
    private final LinearLayout favRow;
    private boolean favMode = false;
    private List<FavStore.Fav> currentFav = new ArrayList<>();
    private final java.text.DateFormat dateFmt;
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
        @Override public void run() { if (open && !favMode) rebuild(-1, -1); }
    };

    private final Runnable favChanged = new Runnable() {
        @Override public void run() { if (open && favMode) rebuild(-1, -1); }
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
        dateFmt = android.text.format.DateFormat.getMediumDateFormat(ctx);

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
        abcBtn = h.button("ABC", "Close clipboard. Double tap to go back to the keys", gray, dark, 14, new View.OnClickListener() {
            @Override public void onClick(View v) { host.closeClips(); }
        });
        selectBtn = h.button("Select", "Select items", gray, dark, 13, new View.OnClickListener() {
            @Override public void onClick(View v) { startSelecting(-1); }
        });
        clearBtn = h.button("Clear all", "Clear all clipboard items", Color.parseColor("#FFCDD2"), dark, 13, new View.OnClickListener() {
            @Override public void onClick(View v) { confirmClearAll(); }
        });
        pauseBtn = h.button("Pause", "Pause saving copied text", gray, dark, 13, new View.OnClickListener() {
            @Override public void onClick(View v) { togglePause(); }
        });
        favBtn = h.button("Favorites", "Favorites. Double tap to open your saved favorite items", Color.parseColor("#FFE082"), dark, 13,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { showFavorites(); }
                });
        topRow.addView(abcBtn, cell(1.0f));
        topRow.addView(selectBtn, cell(1.3f));
        topRow.addView(clearBtn, cell(1.45f));
        topRow.addView(pauseBtn, cell(1.3f));
        topRow.addView(favBtn, cell(1.7f));
        view.addView(topRow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // ---- select mode row ----
        selectRow = new LinearLayout(ctx);
        selectRow.setOrientation(LinearLayout.HORIZONTAL);
        selectRow.setVisibility(View.GONE);
        doneBtn = h.button("Done", "Done selecting. Back to the list", gray, dark, 13, new View.OnClickListener() {
            @Override public void onClick(View v) { stopSelecting(); }
        });
        allBtn = h.button("Select all", "Select all items", gray, dark, 13, new View.OnClickListener() {
            @Override public void onClick(View v) { toggleAll(); }
        });
        delSelBtn = h.button("Delete selected", "Delete selected items", Color.parseColor("#FFCDD2"), dark, 13, new View.OnClickListener() {
            @Override public void onClick(View v) { deleteSelected(); }
        });
        favSelBtn = h.button("Add to favorites", "Add the selected items to favorites", Color.parseColor("#FFE082"), dark, 13,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { addSelectedToFavorites(); }
                });
        selectRow.addView(doneBtn, cell(1.0f));
        selectRow.addView(allBtn, cell(1.4f));
        selectRow.addView(favSelBtn, cell(1.7f));
        selectRow.addView(delSelBtn, cell(1.6f));
        view.addView(selectRow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // ---- favorites row ----
        favRow = new LinearLayout(ctx);
        favRow.setOrientation(LinearLayout.HORIZONTAL);
        favRow.setVisibility(View.GONE);
        favBackBtn = h.button("Clipboard", "Back to the clipboard list", gray, dark, 13, new View.OnClickListener() {
            @Override public void onClick(View v) { showClipboard(); }
        });
        favSearchBtn = h.button("Search", "Search the favorites", Color.parseColor("#FFE082"), dark, 13, new View.OnClickListener() {
            @Override public void onClick(View v) { host.say("Opening the search box"); host.openFavSearch(); }
        });
        favClearSearchBtn = h.button("Clear search", "Clear the search and show all favorites", gray, dark, 13, new View.OnClickListener() {
            @Override public void onClick(View v) {
                FavStore.setQuery("");
                host.say("Search cleared. All favorites are shown");
            }
        });
        favNewBtn = h.button("New", "New favorite. Write a text and save it as a favorite", Color.parseColor("#FFE082"), dark, 13, new View.OnClickListener() {
            @Override public void onClick(View v) { host.say("Opening the new favorite box"); host.openFavEdit(-1); }
        });
        favAbcBtn = h.button("ABC", "Close clipboard. Double tap to go back to the keys", gray, dark, 13, new View.OnClickListener() {
            @Override public void onClick(View v) { host.closeClips(); }
        });
        favRow.addView(favBackBtn, cell(1.5f));
        favRow.addView(favSearchBtn, cell(1.3f));
        favRow.addView(favClearSearchBtn, cell(1.6f));
        favRow.addView(favNewBtn, cell(1.0f));
        favRow.addView(favAbcBtn, cell(1.0f));
        view.addView(favRow, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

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
        favMode = false;
        selecting = false;
        selected.clear();
        revealed.clear();
        ClipStore.setChangeListener(storeChanged);
        FavStore.setChangeListener(favChanged);
        updateModeRows();
        rebuild(-1, -1);
        host.handler().removeCallbacks(ticker);
        host.handler().postDelayed(ticker, REFRESH_MS);
    }

    void close() {
        open = false;
        favMode = false;
        selecting = false;
        selected.clear();
        revealed.clear();           // sensitive texts are hidden again
        host.handler().removeCallbacks(ticker);
        ClipStore.setChangeListener(null);
        FavStore.setChangeListener(null);
        FavStore.setQuery("");      // the search words of the favorites end with the panel; the favorites themselves stay
        list.removeAllViews();
        current = new ArrayList<>();
        currentFav = new ArrayList<>();
        signature = "";
    }

    /** The keyboard shows again (for instance after the edit box): the list is read again. */
    void onKeyboardShown() {
        if (open) rebuild(-1, -1);
    }

    private void refreshIfChanged() {
        if (favMode) return;                // favorites never expire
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
        if (favMode) {
            rebuildFav(focusId, focusIndex);
            return;
        }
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
        note.setTextColor(Color.parseColor("#BF360C"));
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
        topRow.setVisibility(!favMode && !selecting ? View.VISIBLE : View.GONE);
        selectRow.setVisibility(!favMode && selecting ? View.VISIBLE : View.GONE);
        favRow.setVisibility(favMode ? View.VISIBLE : View.GONE);
        if (favMode) {
            boolean q = !FavStore.getQuery().isEmpty();
            favClearSearchBtn.setVisibility(q ? View.VISIBLE : View.GONE);
            favSearchBtn.setText(q ? "Search: " + FavStore.getQuery() : "Search");
            favSearchBtn.setContentDescription(q ? "Search the favorites. Now searching for " + FavStore.getQuery() : "Search the favorites");
        }
        if (!favMode && selecting) {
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
            a.action("Add to favorites", new Runnable() { @Override public void run() { addToFavorites(it); } });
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
        add(names, codes, "Add to favorites", 7);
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
                    case 7: addToFavorites(it); break;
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

    // ================== favorites ==================
    private void addToFavorites(ClipStore.Item it) {
        host.say(favResultText(FavStore.add(ctx, it.text, it.sensitive)));
    }

    private void addSelectedToFavorites() {
        if (selected.isEmpty()) {
            host.say("No items are selected");
            return;
        }
        int added = 0, already = 0, failed = 0;
        for (ClipStore.Item it : current) {
            if (!selected.contains(it.id)) continue;
            int r = FavStore.add(ctx, it.text, it.sensitive);
            if (r == FavStore.ADDED) added++;
            else if (r == FavStore.DUPLICATE) already++;
            else failed++;
        }
        StringBuilder m = new StringBuilder();
        m.append(added == 1 ? "1 item added to favorites" : added + " items added to favorites");
        if (already > 0) m.append(", ").append(already).append(" already in favorites");
        if (failed > 0) m.append(", ").append(failed).append(" could not be added");
        host.say(m.toString());
    }

    private static String favResultText(int r) {
        switch (r) {
            case FavStore.ADDED: return "Added to favorites";
            case FavStore.DUPLICATE: return "Already in favorites";
            case FavStore.TOO_BIG: return "That text is too long for favorites";
            case FavStore.FULL: return "Favorites are full. Delete some favorites first";
            case FavStore.EMPTY: return "Nothing to add";
            default: return "Could not save to the favorites file";
        }
    }

    private void showFavorites() {
        favMode = true;
        selecting = false;
        selected.clear();
        host.say("Favorites open");
        rebuild(-1, 0);
    }

    private void showClipboard() {
        favMode = false;
        host.say("Clipboard list");
        rebuild(-1, 0);
    }

    private boolean favMasked(FavStore.Fav f) {
        return f.sensitive && !revealed.contains(f.id);
    }

    private void rebuildFav(long focusId, int focusIndex) {
        String q = FavStore.getQuery();
        int total = FavStore.count(ctx);
        currentFav = FavStore.search(ctx, q);
        list.removeAllViews();
        updateModeRows();
        String msg;
        if (total == 0) msg = "No favorites yet";
        else if (q.isEmpty()) msg = total + (total == 1 ? " favorite" : " favorites");
        else msg = currentFav.size() + " of " + total + " favorites match: " + q;
        note.setText(msg);
        note.setContentDescription(msg);
        note.setTextColor(Color.parseColor("#37474F"));
        note.setFocusable(true);
        note.setVisibility(View.VISIBLE);
        if (currentFav.isEmpty()) {
            TextView empty = new TextView(ctx);
            String m = total == 0
                    ? "No favorites yet. Go back to the clipboard list, long press an item and choose Add to favorites. "
                    + "Favorites stay until you delete them."
                    : "No favorite contains these words. Press Clear search to see all favorites.";
            empty.setText(m);
            empty.setContentDescription(m);
            empty.setTextSize(15);
            empty.setTextColor(Color.parseColor("#37474F"));
            empty.setPadding(host.px(10), host.px(14), host.px(10), host.px(14));
            empty.setFocusable(true);
            empty.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
            list.addView(empty);
            return;
        }
        View toFocus = null;
        for (int i = 0; i < currentFav.size(); i++) {
            FavStore.Fav f = currentFav.get(i);
            View row = makeFavRow(f, i, currentFav.size());
            list.addView(row);
            if ((focusId >= 0 && f.id == focusId) || (focusId < 0 && focusIndex == i)) toFocus = row;
        }
        if (toFocus == null && focusIndex >= 0) toFocus = list.getChildAt(Math.min(focusIndex, currentFav.size() - 1));
        if (toFocus != null) {
            final View fv = toFocus;
            fv.post(new Runnable() { @Override public void run() { focusA11y(fv); } });
        }
    }

    private View makeFavRow(final FavStore.Fav f, final int index, int total) {
        final boolean isMasked = favMasked(f);
        java.util.Date when = new java.util.Date(f.savedAt);
        String saved = dateFmt.format(when) + " " + timeFmt.format(when);

        String preview = isMasked ? "\u2022\u2022\u2022\u2022\u2022\u2022\u2022\u2022  Sensitive, hidden"
                : (f.text.length() > 240 ? f.text.substring(0, 240) + "\u2026" : f.text);
        String meta = "Saved " + saved + (isMasked ? "" : "  \u00B7  " + f.text.length() + " chars");
        SpannableStringBuilder sb = new SpannableStringBuilder(preview);
        sb.append('\n');
        int ms = sb.length();
        sb.append(meta);
        sb.setSpan(new RelativeSizeSpan(0.78f), ms, sb.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.setSpan(new ForegroundColorSpan(Color.parseColor("#546E7A")), ms, sb.length(), Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);

        StringBuilder say = new StringBuilder();
        say.append("Favorite ").append(index + 1).append(" of ").append(total).append(". ");
        if (isMasked) {
            say.append("Sensitive text, hidden. ");
        } else {
            say.append(condense(f.text, 200));
            if (f.text.length() > 200) say.append(" and more, ").append(f.text.length()).append(" characters");
            say.append(". ");
            if (f.sensitive) say.append("Sensitive, shown. ");
        }
        say.append("Saved ").append(saved).append(".");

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
        t.setBackground(host.shape(Color.parseColor("#FFF8E1"), 10));
        t.setClickable(true);
        t.setLongClickable(true);
        t.setTag(f.id);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(host.px(2), host.px(2), host.px(2), host.px(2));
        t.setLayoutParams(lp);

        PanelA11y a = new PanelA11y()
                .click("Paste favorite")
                .longClick("Favorite options")
                .focus(new Runnable() { @Override public void run() { keepInSight(t); } });
        a.action("Edit", new Runnable() { @Override public void run() { editFav(f); } });
        a.action("Copy", new Runnable() { @Override public void run() { copyFav(f); } });
        a.action("Delete", new Runnable() { @Override public void run() { confirmDeleteFav(f, index); } });
        if (f.sensitive) {
            a.action(revealed.contains(f.id) ? "Hide text" : "Show text", new Runnable() {
                @Override public void run() { toggleRevealFav(f); }
            });
        }
        a.action(f.sensitive ? "Remove sensitive mark" : "Mark as sensitive", new Runnable() {
            @Override public void run() { toggleSensitiveFav(f); }
        });
        t.setAccessibilityDelegate(a);
        t.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);

        t.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { pasteFav(f, v); }
        });
        t.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) {
                showFavOptions(f, index);
                return true;
            }
        });
        return t;
    }

    private void pasteFav(FavStore.Fav f, View from) {
        InputConnection ic = host.input();
        if (ic == null) {
            host.say("No text box is open");
            return;
        }
        ic.commitText(f.text, 1);               // the whole saved text, exactly as saved
        if (from != null) from.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        host.say(favMasked(f) ? "Sensitive favorite pasted" : "Pasted");
    }

    private void copyFav(FavStore.Fav f) {
        try {
            ClipboardManager cm = (ClipboardManager) ctx.getSystemService(Context.CLIPBOARD_SERVICE);
            ClipData clip = ClipData.newPlainText(CLIP_LABEL, f.text);      // this label: the history does not save it again
            if (f.sensitive && android.os.Build.VERSION.SDK_INT >= 26) {
                PersistableBundle pb = new PersistableBundle();
                pb.putBoolean("android.content.extra.IS_SENSITIVE", true);
                clip.getDescription().setExtras(pb);
            }
            cm.setPrimaryClip(clip);
            host.say(f.sensitive ? "Sensitive favorite copied" : "Copied");
        } catch (Throwable t) {
            host.say("Could not copy");
        }
    }

    private void editFav(FavStore.Fav f) {
        host.say("Opening the edit box");
        host.openFavEdit(f.id);
    }

    private void confirmDeleteFav(final FavStore.Fav f, final int index) {
        String what = favMasked(f) ? "this sensitive favorite" : "\"" + condense(f.text, 50) + "\"";
        host.pickList("Delete " + what + " from favorites? This cannot be undone.",
                new String[]{"Yes, delete it", "No, keep it"}, new Chooser() {
                    @Override public void pick(int which) {
                        if (which != 0) {
                            host.say("Kept");
                            return;
                        }
                        boolean ok = FavStore.delete(ctx, f.id);       // the change listener rebuilds the list
                        revealed.remove(f.id);
                        host.say(ok ? "Favorite deleted" : "Could not delete the favorite");
                        refocusAfterDelete(index);
                    }
                });
    }

    private void toggleRevealFav(FavStore.Fav f) {
        if (revealed.contains(f.id)) revealed.remove(f.id);
        else revealed.add(f.id);
        host.say(revealed.contains(f.id) ? "Text shown until you close the clipboard" : "Text hidden");
        rebuild(f.id, -1);
    }

    private void toggleSensitiveFav(FavStore.Fav f) {
        boolean now = !f.sensitive;
        revealed.remove(f.id);
        FavStore.setSensitive(ctx, f.id, now);
        host.say(now ? "Marked as sensitive. The preview is hidden" : "Sensitive mark removed");
        rebuild(f.id, -1);
    }

    private void showFavOptions(final FavStore.Fav f, final int index) {
        final ArrayList<String> names = new ArrayList<>();
        final ArrayList<Integer> codes = new ArrayList<>();
        add(names, codes, "Paste", 0);
        add(names, codes, "Edit", 1);
        add(names, codes, "Copy", 2);
        add(names, codes, "Delete", 3);
        if (f.sensitive) add(names, codes, revealed.contains(f.id) ? "Hide text" : "Show text", 4);
        add(names, codes, f.sensitive ? "Remove sensitive mark" : "Mark as sensitive", 5);
        host.pickList("Favorite options", names.toArray(new String[0]), new Chooser() {
            @Override public void pick(int which) {
                if (which < 0 || which >= codes.size()) return;
                switch (codes.get(which)) {
                    case 0: pasteFav(f, null); break;
                    case 1: editFav(f); break;
                    case 2: copyFav(f); break;
                    case 3: confirmDeleteFav(f, index); break;
                    case 4: toggleRevealFav(f); break;
                    case 5: toggleSensitiveFav(f); break;
                    default: break;
                }
            }
        });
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
