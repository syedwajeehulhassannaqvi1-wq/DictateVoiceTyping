package com.wajeeh.dictate;

import android.content.ClipDescription;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.net.Uri;
import android.os.Handler;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputContentInfo;
import android.widget.Button;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;

/**
 * The sticker panel of the Dictate keyboard. Own code, own look, own pictures (nothing of another keyboard, app or sticker pack is used).
 *
 *   top row:  ABC (closes the panel, back to the letter keys), Search stickers, Clear search (only with a search), Backspace
 *   tabs:     Recent, then the categories of assets/sticker_data.txt
 *   grid:     the stickers of the tab (or the search results), rows from left to right, from top to bottom.
 *
 * Screen reader (Jieshuo, TalkBack): every sticker is ONE node (an ImageView) with its English name as its description, in a row of a
 * vertical list, so the ordinary swipe right / swipe left moves to the next / the previous sticker, row after row, over the tabs and
 * buttons of this panel only. The keys of the letter keyboard are not touched by anything in this class. A double tap on a sticker sends
 * it to the open text box or chat and the panel stays open, so more stickers can be chosen at once. The "Insert as emoji text" action
 * (or a long press) writes the emoji of the sticker as text instead.
 *
 * Sending: commitContent (the standard way a keyboard sends a picture: the chat gets the sticker as an image). When the open app does
 * not take images, the emoji of the sticker is written as text and the user is told so.
 *
 * Search: the search box is not a real edit box. While "typing the search" the letter keyboard is shown under the results and the keys
 * write into the search words, not into the text box (DictateIME asks isTyping()). Enter shows all the results. English only.
 */
final class StickerPanel {

    interface Host {
        Context ctx();
        Handler handler();
        InputConnection input();
        EditorInfo editor();
        int px(int dp);
        GradientDrawable shape(int color, int radiusDp);
        Button button(String label, String desc, int color, int textColor, int textSp, View.OnClickListener l);
        void backspaceKey(Button b);
        void closeStickers();
        void keysForSearch(boolean show);
        void say(String msg);
    }

    private static final int BROWSE = 0, TYPING = 1, RESULTS = 2;
    private static final int PANEL_H = 300;      // dp
    private static final int ROW_H = 44;         // dp: the top row and the tabs
    private static final int CELL_H = 92;        // dp: one sticker
    private static final int TYPING_GRID_H = CELL_H + 8;

    private final Host host;
    private final Context ctx;
    private final int cols;

    final LinearLayout view;
    private final LinearLayout.LayoutParams viewLp;
    private final Button abcBtn, searchBtn, clearBtn, delBtn;
    private final HorizontalScrollView tabScroll;
    private final LinearLayout tabRow;
    private Button[] tabBtns = new Button[0];
    private final ScrollView gridScroll;
    private final LinearLayout gridCol;
    private final LinearLayout.LayoutParams gridLp;
    private final CellA11y cellA11y = new CellA11y();
    private final StateListDrawable cellBg;

    private int mode = BROWSE;
    private int cat = 0;                         // 0 Recent, 1..n the categories
    private String query = "";
    private boolean open = false;
    private boolean tabsBuilt = false;
    private int lastCount = 0;

    StickerPanel(Host h) {
        host = h;
        ctx = h.ctx();
        DisplayMetrics dm = ctx.getResources().getDisplayMetrics();
        float availDp = (dm.widthPixels - h.px(10)) / dm.density;
        cols = Math.max(3, Math.min(6, (int) (availDp / 84f)));

        view = new LinearLayout(ctx);
        view.setOrientation(LinearLayout.VERTICAL);
        view.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);       // the order of the stickers is always left to right
        view.setVisibility(View.GONE);
        if (android.os.Build.VERSION.SDK_INT >= 28) view.setAccessibilityPaneTitle("Stickers panel");
        viewLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h.px(PANEL_H));

        cellBg = new StateListDrawable();
        cellBg.addState(new int[]{android.R.attr.state_pressed}, h.shape(Color.parseColor("#B3E5FC"), 10));
        cellBg.addState(new int[]{}, h.shape(Color.TRANSPARENT, 10));

        int dark = Color.parseColor("#102027");
        int gray = Color.parseColor("#B8C4CC");

        // ---- top row: ABC (close), search, clear, backspace ----
        LinearLayout top = new LinearLayout(ctx);
        top.setOrientation(LinearLayout.HORIZONTAL);
        abcBtn = h.button("ABC", "Close stickers. Double tap to go back to the keys", gray, dark, 15, new View.OnClickListener() {
            @Override public void onClick(View v) { host.closeStickers(); }
        });
        searchBtn = h.button("", "Search stickers", Color.WHITE, dark, 16, new View.OnClickListener() {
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

        // ---- tabs (built when the list is ready) ----
        tabScroll = new HorizontalScrollView(ctx);
        tabScroll.setHorizontalScrollBarEnabled(false);
        tabScroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        tabRow = new LinearLayout(ctx);
        tabRow.setOrientation(LinearLayout.HORIZONTAL);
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

    private static String shortLabel(String name) {
        if (name.equals("Congratulations")) return "Congrats";
        if (name.equals("Laughing")) return "Laugh";
        if (name.equals("Greetings")) return "Greet";
        return name;
    }

    private String tabName(int i) {
        StickerData d = StickerData.get();
        if (i == 0 || d == null) return StickerData.RECENT_NAME;
        return d.categories.get(i - 1);
    }

    private int tabCount() { return tabBtns.length; }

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
        String mark = new String(Character.toChars(0x1F50D)) + "  ";
        if (query.isEmpty()) {
            searchBtn.setText(mark + "Search stickers");
            searchBtn.setTextColor(Color.parseColor("#607D8B"));
            searchBtn.setContentDescription(typing ? "Search stickers, typing, empty" : "Search stickers. Double tap to type");
        } else {
            searchBtn.setText(mark + query + (typing ? "\u258F" : ""));
            searchBtn.setTextColor(Color.parseColor("#102027"));
            searchBtn.setContentDescription("Search stickers, " + (typing ? "typing: " : "text: ") + query + (typing ? "" : ". Double tap to change"));
        }
        clearBtn.setVisibility(query.isEmpty() && mode == BROWSE ? View.GONE : View.VISIBLE);
    }

    // ================== tabs ==================
    private void buildTabs(StickerData d) {
        if (tabsBuilt) return;
        tabsBuilt = true;
        int n = d.categories.size() + 1;
        tabBtns = new Button[n];
        int dark = Color.parseColor("#102027");
        for (int i = 0; i < n; i++) {
            final int ix = i;
            String name = i == 0 ? StickerData.RECENT_NAME : d.categories.get(i - 1);
            Button b = host.button(shortLabel(name), name + " stickers, tab " + (i + 1) + " of " + n,
                    Color.parseColor("#D5DDE2"), dark, 14, new View.OnClickListener() {
                        @Override public void onClick(View v) { selectCat(ix, true); }
                    });
            tabBtns[i] = b;
            tabRow.addView(b, cellPx(host.px(i == 0 ? 74 : 84), ROW_H));
        }
    }

    private void selectCat(int c, boolean announce) {
        final StickerData d = StickerData.get();
        if (d == null) { showLoading(); return; }
        buildTabs(d);
        cat = Math.max(0, Math.min(tabCount() - 1, c));
        for (int i = 0; i < tabBtns.length; i++) {
            boolean sel = i == cat;
            tabBtns[i].setSelected(sel);
            tabBtns[i].setBackground(host.shape(Color.parseColor(sel ? "#90CAF9" : "#D5DDE2"), 10));
            String name = i == 0 ? StickerData.RECENT_NAME : d.categories.get(i - 1);
            tabBtns[i].setContentDescription(name + " stickers, tab " + (i + 1) + " of " + tabBtns.length + (sel ? ", selected" : ""));
        }
        final Button tb = tabBtns[cat];
        tabScroll.post(new Runnable() {
            @Override public void run() {
                int left = tb.getLeft() - (tabScroll.getWidth() - tb.getWidth()) / 2;
                tabScroll.smoothScrollTo(Math.max(0, left), 0);
            }
        });
        ArrayList<StickerData.Item> list = cat == 0 ? d.recentTab(ctx) : d.byCategory.get(cat - 1);
        fill(list, "", true);
        if (announce) host.say(tabName(cat) + " stickers, " + list.size() + " stickers");
    }

    // ================== search ==================
    private void startTyping() {
        if (!open) return;
        mode = TYPING;
        applyMode();
        refreshField();
        showSearch();
        host.say("Type the sticker to search. The results are above the keys. Enter shows all the results.");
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
        host.say(lastCount == 0 ? "No stickers found" : lastCount + " stickers found");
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
            host.say(lastCount == 0 ? "No stickers found" : lastCount + " stickers found");
        }
    };

    private void queryChanged() {
        refreshField();
        host.handler().removeCallbacks(searchRun);
        host.handler().removeCallbacks(announceRun);
        host.handler().postDelayed(searchRun, 120);
        host.handler().postDelayed(announceRun, 900);
    }

    private void showSearch() {
        final StickerData d = StickerData.get();
        if (d == null) { showLoading(); return; }
        if (query.trim().isEmpty()) {
            ArrayList<StickerData.Item> list = d.recentTab(ctx);
            lastCount = list.size();
            fill(list, "", true);
            return;
        }
        ArrayList<StickerData.Item> list = d.search(query);
        lastCount = list.size();
        fill(list, "No stickers found for " + query.trim(), false);
    }

    // ================== loading ==================
    private void showLoading() {
        gridCol.removeAllViews();
        gridCol.addView(message("Loading stickers"));
        StickerData.whenReady(ctx, new Runnable() {
            @Override public void run() {
                if (!open) return;
                if (StickerData.get() == null) {
                    gridCol.removeAllViews();
                    gridCol.addView(message("The sticker list could not be loaded"));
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
    private void fill(ArrayList<StickerData.Item> list, String emptyMsg, boolean topAgain) {
        gridCol.removeAllViews();
        if (list.isEmpty()) {
            gridCol.addView(message(emptyMsg.isEmpty() ? "No stickers" : emptyMsg));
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
        if (topAgain) gridScroll.scrollTo(0, 0);
    }

    private final View.OnClickListener cellClick = new View.OnClickListener() {
        @Override public void onClick(View v) {
            Object t = v.getTag();
            if (t instanceof StickerData.Item) send((StickerData.Item) t, v, false);
        }
    };

    private final View.OnLongClickListener cellLong = new View.OnLongClickListener() {
        @Override public boolean onLongClick(View v) {
            Object t = v.getTag();
            if (t instanceof StickerData.Item) { send((StickerData.Item) t, v, true); return true; }
            return false;
        }
    };

    private ImageView makeCell(StickerData.Item it) {
        ImageView iv = new ImageView(ctx);
        Bitmap b = StickerData.thumb(ctx, it.id);
        if (b != null) iv.setImageBitmap(b);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iv.setPadding(host.px(4), host.px(4), host.px(4), host.px(4));
        iv.setBackground(cellBg.getConstantState().newDrawable());
        iv.setContentDescription(it.name + " sticker");
        iv.setTag(it);
        iv.setClickable(true);
        iv.setFocusable(true);
        iv.setOnClickListener(cellClick);
        iv.setOnLongClickListener(cellLong);
        iv.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        iv.setAccessibilityDelegate(cellA11y);
        return iv;
    }

    // ================== sending ==================
    /** The picture types that the open text box says it accepts (empty: it does not say). */
    private static String[] acceptedTypes(EditorInfo ei) {
        if (ei == null) return new String[0];
        try {
            java.lang.reflect.Field f = EditorInfo.class.getField("contentMimeTypes");
            Object v = f.get(ei);
            if (v instanceof String[] && ((String[]) v).length > 0) return (String[]) v;
        } catch (Throwable t) { }
        try {
            if (ei.extras != null) {
                String[] a = ei.extras.getStringArray("androidx.core.view.inputmethod.EditorInfoCompat.CONTENT_MIME_TYPES");
                if (a == null) a = ei.extras.getStringArray("android.support.v13.view.inputmethod.EditorInfoCompat.CONTENT_MIME_TYPES");
                if (a != null) return a;
            }
        } catch (Throwable t) { }
        return new String[0];
    }

    private static boolean takesPng(String[] types) {
        if (types.length == 0) return true;               // it does not say: try, the answer of commitContent tells
        for (String t : types) {
            if (t == null) continue;
            if (t.equals("image/png") || t.equals("image/*") || t.equals("*/*")) return true;
        }
        return false;
    }

    /**
     * Sends a sticker to the text box or chat that is open. Stays in the panel (the keyboard is not closed).
     * asText: write the emoji of the sticker as text, not the picture.
     */
    private void send(StickerData.Item it, View from, boolean asText) {
        InputConnection ic = host.input();
        if (ic == null) {
            host.say("No text box is open");
            return;
        }
        boolean sent = false;
        if (!asText && android.os.Build.VERSION.SDK_INT >= 25 && takesPng(acceptedTypes(host.editor()))) {
            try {
                if (StickerData.export(ctx, it.id) != null) {
                    InputContentInfo info = new InputContentInfo(StickerProvider.uriFor(it.id),
                            new ClipDescription(it.name, new String[]{"image/png"}), null);
                    sent = ic.commitContent(info, InputConnection.INPUT_CONTENT_GRANT_READ_URI_PERMISSION, null);
                }
            } catch (Throwable t) {
                sent = false;
            }
        }
        if (sent) {
            host.say(it.name + " sticker sent");
        } else if (it.emoji != null && !it.emoji.isEmpty()) {
            ic.commitText(it.emoji, 1);
            host.say(asText ? it.name + " emoji written" : "This app does not take sticker pictures. " + it.name + " emoji written instead");
        } else {
            host.say("This app does not take sticker pictures");
            return;
        }
        StickerData.addRecent(ctx, it.id);
        if (from != null) from.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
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

    private void focusA11y(View v) {
        try { v.performAccessibilityAction(AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null); } catch (Exception e) { }
    }

    private View firstCell() {
        if (gridCol.getChildCount() == 0) return null;
        View r = gridCol.getChildAt(0);
        if (r instanceof LinearLayout && ((LinearLayout) r).getChildCount() > 0) {
            View c = ((LinearLayout) r).getChildAt(0);
            return c.getTag() instanceof StickerData.Item ? c : null;
        }
        return null;
    }

    /** Scrolls the list so that a focused sticker is fully on the screen (the reader moves the focus, the list follows). */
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

    // ================== accessibility node of one sticker ==================
    /**
     * One complete node for every sticker: its spoken English name as text and as description, the click action ("Insert sticker"),
     * the "Insert as emoji text" action, the focus actions, and movement by character and word over the name (for a reader that browses
     * character by character). When the reader puts its focus on a sticker, the list scrolls so that the sticker is fully visible.
     */
    private final class CellA11y extends View.AccessibilityDelegate {
        private final java.util.WeakHashMap<View, Integer> pos = new java.util.WeakHashMap<>();

        private String nameOf(View v) {
            CharSequence d = v.getContentDescription();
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
            info.addAction(new AccessibilityNodeInfo.AccessibilityAction(AccessibilityNodeInfo.ACTION_CLICK, "Insert sticker"));
            info.setLongClickable(true);
            info.addAction(new AccessibilityNodeInfo.AccessibilityAction(AccessibilityNodeInfo.ACTION_LONG_CLICK, "Insert as emoji text"));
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
