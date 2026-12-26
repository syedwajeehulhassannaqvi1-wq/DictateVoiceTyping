package com.wajeeh.dictate;

import android.content.ClipData;
import android.content.ClipDescription;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.util.DisplayMetrics;
import android.util.LruCache;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputContentInfo;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * The Recent Screenshots panel of the Dictate keyboard. Own code, own look.
 *
 *   top row:  ABC (close, back to the keys), Allow access (only while the phone has not given access to pictures),
 *             Choose photo (the Android photo picker, needs no permission), Refresh
 *   grid:     the screenshots of the last hour, newest first, plus the pictures picked by hand (also kept one hour only)
 *
 * A tap sends the picture to the open chat or text box: the keyboard makes ONE temporary copy in its private cache and hands it over with
 * InputConnection.commitContent (through ShotProvider). If the open app does not take pictures from a keyboard, the Android Share sheet
 * opens instead. The temporary copy is deleted when the hour of the screenshot is over; the original in the Gallery is never touched.
 * Nothing is uploaded, backed up or sent anywhere. The thumbnails are only in memory and are dropped when the panel closes.
 *
 * Screen reader (Jieshuo, TalkBack): every picture is ONE node ("Screenshot 2 of 5, taken at 14:32, deletes at 15:32. Double tap to send"),
 * swipe right / left goes to the next / previous picture, the actions menu has Send and Share, the sending is announced.
 */
final class ShotPanel {

    interface Chooser { void pick(int which); }

    interface Host {
        Context ctx();
        Handler handler();
        InputConnection input();
        EditorInfo editor();
        int px(int dp);
        GradientDrawable shape(int color, int radiusDp);
        Button button(String label, String desc, int color, int textColor, int textSp, View.OnClickListener l);
        void closeShots();
        void say(String msg);
        void pickList(String title, String[] names, Chooser c);
        void launch(Intent i);
    }

    private static final int PANEL_H = 300;     // dp
    private static final int ROW_H = 44;        // dp
    private static final int CELL_H = 104;      // dp
    private static final long REFRESH_MS = 20000;

    private final Host host;
    private final Context ctx;
    private final int cols;

    final LinearLayout view;
    private final LinearLayout.LayoutParams viewLp;
    private final Button abcBtn, allowBtn, pickBtn, refreshBtn;
    private final TextView note;
    private final ScrollView scroll;
    private final LinearLayout grid;
    private final LruCache<String, Bitmap> thumbs = new LruCache<>(30);
    private final java.text.DateFormat timeFmt;

    private boolean open = false;
    private int generation = 0;
    private List<ShotStore.Entry> entries = new ArrayList<>();

    private final Runnable reload = new Runnable() {
        @Override public void run() { if (open) load(); }
    };

    private final Runnable ticker = new Runnable() {
        @Override public void run() {
            if (!open) return;
            ShotStore.purgeExpired(ctx);
            load();
            host.handler().postDelayed(this, REFRESH_MS);
        }
    };

    ShotPanel(Host h) {
        host = h;
        ctx = h.ctx();
        timeFmt = android.text.format.DateFormat.getTimeFormat(ctx);
        DisplayMetrics dm = ctx.getResources().getDisplayMetrics();
        float availDp = (dm.widthPixels - h.px(10)) / dm.density;
        cols = Math.max(3, Math.min(6, (int) (availDp / 110f)));

        view = new LinearLayout(ctx);
        view.setOrientation(LinearLayout.VERTICAL);
        view.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);
        view.setVisibility(View.GONE);
        if (android.os.Build.VERSION.SDK_INT >= 28) view.setAccessibilityPaneTitle("Recent screenshots panel");
        viewLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, h.px(PANEL_H));

        int dark = Color.parseColor("#102027");
        int gray = Color.parseColor("#B8C4CC");

        LinearLayout top = new LinearLayout(ctx);
        top.setOrientation(LinearLayout.HORIZONTAL);
        abcBtn = h.button("ABC", "Close screenshots. Double tap to go back to the keys", gray, dark, 15, new View.OnClickListener() {
            @Override public void onClick(View v) { host.closeShots(); }
        });
        allowBtn = h.button("Allow access", "Allow access to photos, to show your recent screenshots", Color.parseColor("#FFE082"), dark, 14,
                new View.OnClickListener() {
                    @Override public void onClick(View v) { askAccess(); }
                });
        pickBtn = h.button("Choose photo", "Choose a photo with the Android photo picker", gray, dark, 14, new View.OnClickListener() {
            @Override public void onClick(View v) { choosePhoto(); }
        });
        refreshBtn = h.button("Refresh", "Refresh the list of screenshots", gray, dark, 14, new View.OnClickListener() {
            @Override public void onClick(View v) {
                load();
                host.say("Refreshed");
            }
        });
        top.addView(abcBtn, cell(1.2f));
        top.addView(allowBtn, cell(2f));
        top.addView(pickBtn, cell(2f));
        top.addView(refreshBtn, cell(1.5f));
        view.addView(top, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        note = new TextView(ctx);
        note.setTextSize(14);
        note.setTextColor(Color.parseColor("#37474F"));
        note.setPadding(h.px(8), h.px(4), h.px(8), h.px(4));
        note.setVisibility(View.GONE);
        view.addView(note, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        scroll = new ScrollView(ctx);
        grid = new LinearLayout(ctx);
        grid.setOrientation(LinearLayout.VERTICAL);
        grid.setPadding(h.px(2), h.px(2), h.px(2), h.px(2));
        scroll.addView(grid, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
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
        ShotPickActivity.listener = reload;
        ShotStore.purgeExpired(ctx);
        load();
        host.handler().removeCallbacks(ticker);
        host.handler().postDelayed(ticker, REFRESH_MS);
    }

    void close() {
        open = false;
        generation++;
        host.handler().removeCallbacks(ticker);
        if (ShotPickActivity.listener == reload) ShotPickActivity.listener = null;
        grid.removeAllViews();
        thumbs.evictAll();                      // no picture stays in memory
        entries = new ArrayList<>();
    }

    void onKeyboardShown() {
        if (open) load();
    }

    // ================== the list ==================
    private void load() {
        final int gen = ++generation;
        final boolean access = ShotStore.hasAccess(ctx);
        allowBtn.setVisibility(access ? View.GONE : View.VISIBLE);
        ShotStore.IO.execute(new Runnable() {
            @Override public void run() {
                final List<ShotStore.Entry> list = ShotStore.recent(ctx);
                host.handler().post(new Runnable() {
                    @Override public void run() {
                        if (!open || gen != generation) return;
                        entries = list;
                        build(access);
                    }
                });
            }
        });
    }

    private void build(boolean access) {
        grid.removeAllViews();
        String msg = null;
        if (entries.isEmpty()) {
            msg = access
                    ? "No screenshots in the last hour. Take a screenshot, then open this panel again. Or tap Choose photo."
                    : "To show your recent screenshots, tap Allow access. Or tap Choose photo: it needs no permission.";
        } else if (!access) {
            msg = "Only the photos you chose are shown. Tap Allow access to also show your recent screenshots.";
        }
        if (msg == null) {
            note.setVisibility(View.GONE);
        } else {
            note.setText(msg);
            note.setContentDescription(msg);
            note.setFocusable(true);
            note.setVisibility(View.VISIBLE);
        }
        LinearLayout row = null;
        for (int i = 0; i < entries.size(); i++) {
            if (i % cols == 0) {
                row = new LinearLayout(ctx);
                row.setOrientation(LinearLayout.HORIZONTAL);
                grid.addView(row, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }
            row.addView(makeCell(entries.get(i), i, entries.size()), new LinearLayout.LayoutParams(0, host.px(CELL_H), 1f));
        }
        final View first = firstCell();
        if (first != null && lastAnnounced != generation) {
            lastAnnounced = generation;
            host.say(entries.size() == 1 ? "1 recent screenshot" : entries.size() + " recent screenshots");
        }
    }

    private int lastAnnounced = -1;

    private View firstCell() {
        if (grid.getChildCount() == 0) return null;
        View r = grid.getChildAt(0);
        if (r instanceof LinearLayout && ((LinearLayout) r).getChildCount() > 0) return ((LinearLayout) r).getChildAt(0);
        return null;
    }

    private View makeCell(final ShotStore.Entry e, final int index, int total) {
        final ImageView iv = new ImageView(ctx);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setBackground(host.shape(Color.parseColor("#CFD8DC"), 8));
        iv.setClipToOutline(true);
        iv.setClickable(true);
        iv.setLongClickable(true);
        iv.setFocusable(true);
        iv.setTag(e.key);
        String kind = e.src == null ? "Picked photo" : "Screenshot";
        String taken = timeFmt.format(new java.util.Date(e.addedAt));
        String ends = timeFmt.format(new java.util.Date(e.expiresAt()));
        iv.setContentDescription(kind + " " + (index + 1) + " of " + total + ", " + (e.src == null ? "added" : "taken") + " at "
                + taken + ", deletes at " + ends);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, host.px(CELL_H), 1f);
        int m = host.px(3);
        lp.setMargins(m, m, m, m);
        iv.setLayoutParams(lp);

        PanelA11y a = new PanelA11y()
                .click("Send picture to the chat")
                .longClick("Picture options")
                .focus(new Runnable() { @Override public void run() { keepInSight(iv); } })
                .action("Share with another app", new Runnable() { @Override public void run() { send(e, true, iv); } });
        iv.setAccessibilityDelegate(a);
        iv.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);

        iv.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { send(e, false, v); }
        });
        iv.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) {
                host.pickList("Picture options", new String[]{"Send to the chat", "Share with another app"}, new Chooser() {
                    @Override public void pick(int which) {
                        if (which == 0) send(e, false, null);
                        else if (which == 1) send(e, true, null);
                    }
                });
                return true;
            }
        });

        Bitmap cached = thumbs.get(e.key);
        if (cached != null) {
            iv.setImageBitmap(cached);
        } else {
            final int gen = generation;
            final int px = host.px(CELL_H);
            ShotStore.IO.execute(new Runnable() {
                @Override public void run() {
                    final Bitmap b = ShotStore.thumb(ctx, e, px);
                    if (b == null) return;
                    host.handler().post(new Runnable() {
                        @Override public void run() {
                            if (!open || gen != generation) return;
                            thumbs.put(e.key, b);
                            if (e.key.equals(iv.getTag())) iv.setImageBitmap(b);
                        }
                    });
                }
            });
        }
        return iv;
    }

    // ================== access and picker ==================
    private void askAccess() {
        Intent i = new Intent(ctx, ShotPickActivity.class);
        i.putExtra("mode", "grant");
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION);
        host.say("Opening the Android question about photo access");
        host.launch(i);
    }

    private void choosePhoto() {
        Intent i = new Intent(ctx, ShotPickActivity.class);
        i.putExtra("mode", "pick");
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_NO_ANIMATION);
        host.say("Opening the photo picker");
        host.launch(i);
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

    private static boolean takes(String[] types, String mime) {
        if (types.length == 0) return true;               // it does not say: try, the answer of commitContent tells
        for (String t : types) {
            if (t == null) continue;
            if (t.equals(mime) || t.equals("image/*") || t.equals("*/*")) return true;
        }
        return false;
    }

    /** Makes the temporary copy (off the main thread), then sends it with commitContent, or opens the Share sheet. */
    private void send(final ShotStore.Entry e, final boolean shareOnly, final View from) {
        if (!shareOnly && host.input() == null) {
            host.say("No text box is open");
            return;
        }
        host.say("Preparing the picture");
        ShotStore.IO.execute(new Runnable() {
            @Override public void run() {
                final File f = ShotStore.stage(ctx, e);
                host.handler().post(new Runnable() {
                    @Override public void run() {
                        if (!open) return;
                        if (f == null) {
                            host.say("This picture is no longer available");
                            load();
                            return;
                        }
                        if (shareOnly) {
                            share(f);
                        } else {
                            commit(f, from);
                        }
                    }
                });
            }
        });
    }

    private void commit(File f, View from) {
        InputConnection ic = host.input();
        if (ic == null) {
            host.say("No text box is open");
            return;
        }
        boolean sent = false;
        String mime = ShotStore.mimeOfName(f.getName());
        if (android.os.Build.VERSION.SDK_INT >= 25 && takes(acceptedTypes(host.editor()), mime)) {
            try {
                InputContentInfo info = new InputContentInfo(ShotProvider.uriFor(f),
                        new ClipDescription("Screenshot", new String[]{mime}), null);
                sent = ic.commitContent(info, InputConnection.INPUT_CONTENT_GRANT_READ_URI_PERMISSION, null);
            } catch (Throwable t) {
                sent = false;
            }
        }
        if (sent) {
            if (from != null) from.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            host.say("Picture sent");
        } else {
            host.say("This app does not take pictures from the keyboard. Opening the Android Share sheet instead");
            share(f);
        }
    }

    private void share(File f) {
        try {
            android.net.Uri u = ShotProvider.uriFor(f);
            Intent s = new Intent(Intent.ACTION_SEND);
            s.setType(ShotStore.mimeOfName(f.getName()));
            s.putExtra(Intent.EXTRA_STREAM, u);
            s.setClipData(ClipData.newRawUri("Picture", u));
            s.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            Intent chooser = Intent.createChooser(s, "Share picture");
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_GRANT_READ_URI_PERMISSION);
            host.launch(chooser);
        } catch (Throwable t) {
            host.say("Could not open the Share sheet");
        }
    }

    // ================== screen reader helpers ==================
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
