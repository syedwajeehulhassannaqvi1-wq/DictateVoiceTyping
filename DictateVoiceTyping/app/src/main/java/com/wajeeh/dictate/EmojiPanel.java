package com.wajeeh.dictate;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Handler;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inputmethod.InputConnection;
import android.widget.Button;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;

/**
 * The emoji panel of the Dictate keyboard. Own code, own look (nothing of Gboard or any other keyboard or app is used). It shows
 *   top row:  ABC (back to the letters), Search emoji, Clear search (only with a search), Backspace
 *   tabs:     Recent, then the nine Unicode categories
 *   grid:     the emoji of the tab (or the search results), rows from left to right, from top to bottom.
 *
 * Screen reader: every emoji is one plain text view in a row of a vertical list, so the ordinary swipe right / swipe left of the
 * screen reader moves from one emoji to the next / the previous one, in this order, row after row, over the tabs and buttons of
 * this panel only. The keys of the letter keyboard are not touched by anything in this class. A double tap on an emoji writes it
 * into the text box that is open (commitText), no copy and no paste. A long press (double tap and hold, or the "Skin tone" action
 * of the reader) on an emoji that has skin tones opens the list of its tones.
 *
 * Search: the search box is not a real edit box. While "typing the search" the letter keyboard is shown under the results and
 * the keys write into the search words, not into the text box (DictateIME asks isTyping()). Enter shows all the results.
 */
final class EmojiPanel {

    interface Chooser { void pick(int which); }

    interface Host {
        Context ctx();
        Handler handler();
        InputConnection input();
        int px(int dp);
        GradientDrawable shape(int color, int radiusDp);
        Button button(String label, String desc, int color, int textColor, int textSp, View.OnClickListener l);
        void backspaceKey(Button b);
        void closeEmoji();
        void keysForSearch(boolean show);
        void say(String msg);
        void pickList(String title, String[] names, Chooser c);
        boolean screenReaderOn();
    }

    private static final int BROWSE = 0, TYPING = 1, RESULTS = 2;
    private static final int PANEL_H = 280;      // dp: the same height as the letter keys
    private static final int ROW_H = 44;         // dp: the top row and the tabs
    private static final int CELL_H = 46;        // dp: one emoji
    private static final int TYPING_GRID_H = 2 * CELL_H + 4;

    private final Host host;
    private final Context ctx;
    private final int cols;

    final LinearLayout view;
    private final LinearLayout.LayoutParams viewLp;
    private final Button abcBtn, searchBtn, clearBtn, delBtn;
    private final HorizontalScrollView tabScroll;
    private final Button[] tabBtns = new Button[10];
    private final ScrollView gridScroll;
    private final LinearLayout gridCol;
    private final LinearLayout.LayoutParams gridLp;
    private final CellA11y cellA11y = new CellA11y();
    private final StateListDrawable cellBg;

    private int mode = BROWSE;
    private int cat = 0;                         // 0 Recent, 1..9 the categories
    private String query = "";
    private boolean open = false;

    EmojiPanel(Host h) {
        host = h;
        ctx = h.ctx();
        DisplayMetrics dm = ctx.getResources().getDisplayMetrics();
        float availDp = (dm.widthPixels - h.px(10)) / dm.density;
        cols = Math.max(6, Math.min(14, (int) (availDp / 40f)));

        view = new LinearLayout(ctx);
        view.setOrientation(LinearLayout.VERTICAL);
        view.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);       // the order of the emoji is always left to right
        view.setVisibility(View.GONE);
        if (android.os.Build.VERSION.SDK_INT >= 28) view.setAccessibilityPaneTitle("Emoji panel");
        viewLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h.px(PANEL_H));

        cellBg = new StateListDrawable();
        cellBg.addState(new int[]{android.R.attr.state_pressed}, h.shape(Color.parseColor("#B3E5FC"), 8));
        cellBg.addState(new int[]{}, h.shape(Color.TRANSPARENT, 8));

        int dark = Color.parseColor("#102027");
        int gray = Color.parseColor("#B8C4CC");

        // ---- top row: ABC, search, clear, backspace ----
        LinearLayout top = new LinearLayout(ctx);
        top.setOrientation(LinearLayout.HORIZONTAL);
        abcBtn = h.button("ABC", "Letters. Double tap to go back to the keys", gray, dark, 15, new View.OnClickListener() {
            @Override public void onClick(View v) { host.closeEmoji(); }
        });
        searchBtn = h.button("", "Search emoji", Color.WHITE, dark, 16, new View.OnClickListener() {
            @Override public void onClick(View v) { startTyping(); }
        });
        searchBtn.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        searchBtn.setPadding(h.px(10), 0, h.px(8), 0);
        searchBtn.setSingleLine(true);
        searchBtn.setEllipsize(android.text.TextUtils.TruncateAt.END);
        clearBtn = h.button("\u2715", "Clear search", gray, dark, 16, new View.OnClickListener() {
            @Override public void onClick(View v) { clearSearch(true); }
        });
        clearBtn.setVisibility(View.GONE);
        delBtn = h.button("\u232B", "Backspace", gray, dark, 16, null);
        h.backspaceKey(delBtn);
        top.addView(abcBtn, cell(1.4f, ROW_H));
        top.addView(searchBtn, cell(5f, ROW_H));
        top.addView(clearBtn, cell(1f, ROW_H));
        top.addView(delBtn, cell(1.4f, ROW_H));
        view.addView(top, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // ---- tabs ----
        tabScroll = new HorizontalScrollView(ctx);
        tabScroll.setHorizontalScrollBarEnabled(false);
        tabScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        LinearLayout tabRow = new LinearLayout(ctx);
        tabRow.setOrientation(LinearLayout.HORIZONTAL);
        String[] icons = {cp(0x1F552), cp(0x1F600), cp(0x1F44B), cp(0x1F43B), cp(0x1F354), cp(0x1F697), cp(0x26BD),
                cp(0x1F4A1), cp(0x2764) + "\uFE0F", cp(0x1F3C1)};
        for (int i = 0; i < 10; i++) {
            final int ix = i;
            String name = tabName(i);
            Button b = h.button(icons[i], name, Color.parseColor("#D5DDE2"), dark, 22, new View.OnClickListener() {
                @Override public void onClick(View v) { selectCat(ix, true); }
            });
            tabBtns[i] = b;
            tabRow.addView(b, cellPx(h.px(48), ROW_H));
        }
        tabScroll.addView(tabRow, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        view.addView(tabScroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // ---- grid ----
        gridScroll = new ScrollView(ctx);
        gridScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        gridScroll.setBackground(h.shape(Color.parseColor("#F7F9FA"), 8));
        gridCol = new LinearLayout(ctx);
        gridCol.setOrientation(LinearLayout.VERTICAL);
        gridScroll.addView(gridCol, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        gridLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        gridLp.setMargins(h.px(2), h.px(2), h.px(2), h.px(2));
        view.addView(gridScroll, gridLp);
    }

    LinearLayout.LayoutParams layoutParams() { return viewLp; }

    // ================== small helpers ==================
    private static String cp(int c) { return new String(Character.toChars(c)); }

    private LinearLayout.LayoutParams cell(float w, int hDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, host.px(hDp), w);
        lp.setMargins(host.px(2), host.px(2), host.px(2), host.px(2));
        return lp;
    }

    private LinearLayout.LayoutParams cellPx(int wPx, int hDp) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(wPx, host.px(hDp));
        lp.setMargins(host.px(2), host.px(2), host.px(2), host.px(2));
        return lp;
    }

    private String tabName(int i) {
        return i == 0 ? EmojiData.recentName() : EmojiData.groupName(i - 1);
    }

    boolean isOpen() { return open; }
    boolean isTyping() { return open && mode == TYPING; }

    // ================== open / close ==================
    void open() {
        open = true;
        mode = BROWSE;
        query = "";
        cat = 0;
        view.setVisibility(View.VISIBLE);
        applyMode();
        refreshField();
        selectCat(0, false);
    }

    void close() {
        open = false;
        mode = BROWSE;
        query = "";
        host.handler().removeCallbacks(searchRun);
        host.handler().removeCallbacks(announceRun);
        view.setVisibility(View.GONE);
    }

    /** The mode decides what is visible and how tall the panel is. */
    private void applyMode() {
        boolean typing = mode == TYPING;
        tabScroll.setVisibility(mode == BROWSE ? View.VISIBLE : View.GONE);
        clearBtn.setVisibility(query.isEmpty() && mode == BROWSE ? View.GONE : View.VISIBLE);
        if (typing) {
            viewLp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
            gridLp.height = host.px(TYPING_GRID_H);
            gridLp.weight = 0f;
        } else {
            viewLp.height = host.px(PANEL_H);
            gridLp.height = 0;
            gridLp.weight = 1f;
        }
        view.setLayoutParams(viewLp);
        gridScroll.setLayoutParams(gridLp);
        host.keysForSearch(typing);
    }

    private void refreshField() {
        boolean typing = mode == TYPING;
        String mark = cp(0x1F50D) + "  ";
        if (query.isEmpty()) {
            searchBtn.setText(mark + "Search emoji");
            searchBtn.setTextColor(Color.parseColor("#607D8B"));
            searchBtn.setContentDescription(typing ? "Search emoji, typing, empty" : "Search emoji. Double tap to type");
        } else {
            searchBtn.setText(mark + query + (typing ? "\u258F" : ""));
            searchBtn.setTextColor(Color.parseColor("#102027"));
            searchBtn.setContentDescription("Search emoji, " + (typing ? "typing: " : "text: ") + query + (typing ? "" : ". Double tap to change"));
        }
        clearBtn.setVisibility(query.isEmpty() && mode == BROWSE ? View.GONE : View.VISIBLE);
    }

    // ================== search ==================
    private void startTyping() {
        if (!open) return;
        mode = TYPING;
        applyMode();
        refreshField();
        showSearch();
        host.say("Type the emoji to search. The results are above the keys. Enter shows all the results.");
    }

    /** Enter: the keys go away and all the results show. */
    void finishTyping() {
        if (mode != TYPING) return;
        if (query.trim().isEmpty()) {
            clearSearch(false);
            return;
        }
        mode = RESULTS;
        applyMode();
        refreshField();
        showSearch();
        final int n = lastCount;
        host.say(n == 0 ? "No emoji found" : n + " emoji found");
        focusFirstCell();
    }

    /** Dictate was pressed: the keys must not stay open for a search that no longer takes the typing. */
    void suspendTyping() {
        if (mode == TYPING) {
            if (query.trim().isEmpty()) clearSearch(false);
            else { mode = RESULTS; applyMode(); refreshField(); showSearch(); }
        }
    }

    private void clearSearch(boolean say) {
        query = "";
        mode = BROWSE;
        host.handler().removeCallbacks(searchRun);
        host.handler().removeCallbacks(announceRun);
        applyMode();
        refreshField();
        selectCat(cat, false);
        if (say) {
            host.say("Search cleared");
            searchBtn.post(new Runnable() { @Override public void run() { focusA11y(searchBtn); } });
        }
    }

    /** A key of the letter keyboard while the search is being typed. */
    void typeQuery(String s) {
        if (mode != TYPING || s == null) return;
        if (s.equals(" ") && (query.isEmpty() || query.endsWith(" "))) return;
        query += s;
        queryChanged();
    }

    /** Backspace while the search is being typed. Returns false when the search is not being typed (the text box gets it). */
    boolean deleteQuery() {
        if (mode != TYPING) return false;
        if (!query.isEmpty()) {
            query = query.substring(0, query.offsetByCodePoints(query.length(), -1));
            queryChanged();
        }
        return true;
    }

    private final Runnable searchRun = new Runnable() {
        @Override public void run() { showSearch(); }
    };
    private final Runnable announceRun = new Runnable() {
        @Override public void run() {
            if (mode != TYPING) return;
            if (query.trim().isEmpty()) return;
            host.say(lastCount == 0 ? "No emoji found" : lastCount + " emoji found");
        }
    };

    private void queryChanged() {
        refreshField();
        host.handler().removeCallbacks(searchRun);
        host.handler().removeCallbacks(announceRun);
        host.handler().postDelayed(searchRun, 120);
        host.handler().postDelayed(announceRun, 900);
    }

    private int lastCount = 0;

    private void showSearch() {
        final EmojiData d = EmojiData.get();
        if (d == null) { showLoading(); return; }
        ArrayList<String> list = new ArrayList<>();
        if (query.trim().isEmpty()) {
            list = d.recentTab(ctx);
            lastCount = list.size();
            fill(list, "", true);
            return;
        }
        for (EmojiData.Item it : d.search(query)) list.add(it.emoji);
        lastCount = list.size();
        fill(list, "No emoji found for " + query.trim(), false);
    }

    // ================== categories ==================
    private void selectCat(int c, boolean announce) {
        cat = Math.max(0, Math.min(9, c));
        for (int i = 0; i < tabBtns.length; i++) {
            boolean sel = i == cat;
            tabBtns[i].setSelected(sel);
            tabBtns[i].setBackground(host.shape(Color.parseColor(sel ? "#90CAF9" : "#D5DDE2"), 10));
        }
        // keep the chosen tab in sight
        final Button tb = tabBtns[cat];
        tabScroll.post(new Runnable() {
            @Override public void run() {
                int left = tb.getLeft() - (tabScroll.getWidth() - tb.getWidth()) / 2;
                tabScroll.smoothScrollTo(Math.max(0, left), 0);
            }
        });
        final EmojiData d = EmojiData.get();
        if (d == null) { showLoading(); return; }
        ArrayList<String> list = new ArrayList<>();
        if (cat == 0) list = d.recentTab(ctx);
        else for (EmojiData.Item it : d.byGroup.get(cat - 1)) list.add(it.emoji);
        fill(list, "", true);
        if (announce) host.say(tabName(cat) + ", " + list.size() + " emoji");
    }

    private void showLoading() {
        gridCol.removeAllViews();
        TextView t = message("Loading emoji");
        gridCol.addView(t);
        EmojiData.whenReady(ctx, new Runnable() {
            @Override public void run() {
                if (!open) return;
                if (EmojiData.get() == null) {
                    gridCol.removeAllViews();
                    gridCol.addView(message("The emoji list could not be loaded"));
                    return;
                }
                if (mode == BROWSE) selectCat(cat, false); else showSearch();
            }
        });
    }

    private TextView message(String s) {
        TextView t = new TextView(ctx);
        t.setText(s);
        t.setTextSize(16);
        t.setTextColor(Color.parseColor("#37474F"));
        t.setGravity(Gravity.CENTER);
        t.setPadding(host.px(8), host.px(16), host.px(8), host.px(16));
        return t;
    }

    // ================== the grid ==================
    private void fill(ArrayList<String> list, String emptyMsg, boolean topAgain) {
        gridCol.removeAllViews();
        if (list.isEmpty()) {
            gridCol.addView(message(emptyMsg.isEmpty() ? "No emoji" : emptyMsg));
            return;
        }
        LinearLayout row = null;
        for (int i = 0; i < list.size(); i++) {
            if (i % cols == 0) {
                row = new LinearLayout(ctx);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setBaselineAligned(false);
                gridCol.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, host.px(CELL_H)));
            }
            row.addView(makeCell(list.get(i)), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
        }
        if (row != null) {
            for (int i = row.getChildCount(); i < cols; i++) {
                row.addView(new View(ctx), new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));
            }
        }
        gridScroll.scrollTo(0, 0);
    }

    private final View.OnClickListener cellClick = new View.OnClickListener() {
        @Override public void onClick(View v) {
            Object t = v.getTag();
            if (t instanceof String) insert((String) t, v);
        }
    };

    private final View.OnLongClickListener cellLong = new View.OnLongClickListener() {
        @Override public boolean onLongClick(View v) {
            Object t = v.getTag();
            if (t instanceof String) return showTones((String) t);
            return false;
        }
    };

    private TextView makeCell(String emoji) {
        EmojiData d = EmojiData.get();
        TextView t = new TextView(ctx);
        t.setText(emoji);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26);
        t.setGravity(Gravity.CENTER);
        t.setIncludeFontPadding(false);
        t.setTextColor(Color.BLACK);
        t.setBackground(cellBg.getConstantState().newDrawable());
        t.setContentDescription(d == null ? emoji : d.nameOf(emoji));
        t.setTag(emoji);
        t.setClickable(true);
        t.setFocusable(true);
        t.setOnClickListener(cellClick);
        EmojiData.Item it = d == null ? null : d.find(emoji);
        if (it != null && it.skins != null) t.setOnLongClickListener(cellLong);
        t.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        t.setAccessibilityDelegate(cellA11y);
        return t;
    }

    /** Writes the emoji straight into the text box that is open. */
    private void insert(String emoji, View from) {
        InputConnection ic = host.input();
        if (ic == null) {
            host.say("No text box is open");
            return;
        }
        ic.commitText(emoji, 1);
        EmojiData.addRecent(ctx, emoji);
        if (from != null) from.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
    }

    private boolean showTones(final String emoji) {
        EmojiData d = EmojiData.get();
        if (d == null) return false;
        EmojiData.Item it = d.find(emoji);
        if (it == null || it.skins == null) return false;
        final String[] emojis = new String[6];
        String[] names = new String[6];
        boolean sr = host.screenReaderOn();
        emojis[0] = it.emoji;
        names[0] = (sr ? "" : it.emoji + "  ") + it.name;
        for (int k = 0; k < 5; k++) {
            emojis[k + 1] = it.skins[k];
            names[k + 1] = (sr ? "" : it.skins[k] + "  ") + d.nameOf(it.skins[k]);
        }
        host.pickList("Skin tone", names, new Chooser() {
            @Override public void pick(int which) {
                if (which >= 0 && which < emojis.length) insert(emojis[which], null);
            }
        });
        return true;
    }

    private void focusFirstCell() {
        gridScroll.post(new Runnable() {
            @Override public void run() {
                View first = firstCell();
                if (first != null) focusA11y(first);
                else focusA11y(searchBtn);
            }
        });
    }

    /** Puts the screen reader focus on a view of this panel (it does nothing when no screen reader is on). */
    private void focusA11y(View v) {
        try { v.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null); } catch (Exception e) { }
    }

    private View firstCell() {
        if (gridCol.getChildCount() == 0) return null;
        View r = gridCol.getChildAt(0);
        if (r instanceof LinearLayout && ((LinearLayout) r).getChildCount() > 0) {
            View c = ((LinearLayout) r).getChildAt(0);
            return c.getTag() instanceof String ? c : null;
        }
        return null;
    }

    /** Scrolls the list so that a focused emoji is fully on the screen (the reader moves the focus, the list follows). */
    private void keepInSight(View v) {
        if (v.getParent() == null || gridScroll.getHeight() == 0) return;
        Rect r = new Rect();
        v.getDrawingRect(r);
        try { gridScroll.offsetDescendantRectToMyCoords(v, r); } catch (Exception e) { return; }
        int top = gridScroll.getScrollY();
        int bottom = top + gridScroll.getHeight();
        if (r.top < top) gridScroll.smoothScrollTo(0, Math.max(0, r.top));
        else if (r.bottom > bottom) gridScroll.smoothScrollTo(0, r.bottom - gridScroll.getHeight());
    }

    // ================== accessibility node of one emoji ==================
    /**
     * One complete node for every emoji: its spoken English name (from assets/emoji_data.txt) as text and as description, the click action
     * (double tap writes the emoji), the "Skin tone" action where the emoji has tones, the focus actions, and movement by character
     * and word over the name (for a reader that browses character by character). When the reader puts its focus on an emoji, the list
     * scrolls so that the emoji is fully visible. The delegate is only used by the emoji of this panel.
     */
    private final class CellA11y extends View.AccessibilityDelegate {
        private final java.util.WeakHashMap<View, Integer> pos = new java.util.WeakHashMap<>();

        private String nameOf(View v) {
            CharSequence d = v.getContentDescription();
            if (d == null || d.length() == 0) d = (v instanceof TextView) ? ((TextView) v).getText() : null;
            return d == null ? "" : d.toString();
        }

        @Override public void onInitializeAccessibilityNodeInfo(View host, AccessibilityNodeInfo info) {
            super.onInitializeAccessibilityNodeInfo(host, info);
            String name = nameOf(host);
            if (name.length() == 0) return;
            info.setText(name);
            info.setContentDescription(name);
            info.setVisibleToUser(host.isShown());
            info.setEnabled(host.isEnabled());
            info.setFocusable(true);
            info.setImportantForAccessibility(true);
            info.setClickable(true);
            info.addAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_CLICK);
            if (host.isLongClickable()) {
                info.setLongClickable(true);
                info.addAction(new AccessibilityNodeInfo.AccessibilityAction(AccessibilityNodeInfo.ACTION_LONG_CLICK, "Skin tone"));
            }
            info.addAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS);
            info.addAction(AccessibilityNodeInfo.ACTION_CLEAR_ACCESSIBILITY_FOCUS);
            info.addAction(AccessibilityNodeInfo.ACTION_NEXT_AT_MOVEMENT_GRANULARITY);
            info.addAction(AccessibilityNodeInfo.ACTION_PREVIOUS_AT_MOVEMENT_GRANULARITY);
            info.setMovementGranularities(AccessibilityNodeInfo.MOVEMENT_GRANULARITY_CHARACTER
                    | AccessibilityNodeInfo.MOVEMENT_GRANULARITY_WORD);
            if (android.os.Build.VERSION.SDK_INT >= 28) info.setScreenReaderFocusable(true);
        }

        @Override public void onInitializeAccessibilityEvent(View host, AccessibilityEvent event) {
            super.onInitializeAccessibilityEvent(host, event);
            String name = nameOf(host);
            if (name.length() > 0 && event.getText().isEmpty()) event.getText().add(name);
        }

        @Override public void sendAccessibilityEventUnchecked(final View host, AccessibilityEvent event) {
            if (event.getEventType() == AccessibilityEvent.TYPE_VIEW_ACCESSIBILITY_FOCUSED) {
                host.post(new Runnable() { @Override public void run() { keepInSight(host); } });
            }
            super.sendAccessibilityEventUnchecked(host, event);
        }

        @Override public boolean performAccessibilityAction(View host, int action, android.os.Bundle args) {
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
}
