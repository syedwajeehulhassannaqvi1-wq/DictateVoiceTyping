package com.wajeeh.dictate;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.ShapeDrawable;
import android.graphics.drawable.shapes.PathShape;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;

/** The look of the app screens only (cards, colours, spacing). It changes no setting and no action. */
final class Style {
    private Style() {}

    private static final int BG = 0xFFF2F4FB, ACCENT = 0xFF3D4DB7, INK = 0xFF1C2033, SOFT = 0xFF555C75,
            LINE = 0xFFCDD2EC, FILL = 0xFFF7F8FE;
    private static final String KEEP = "styled";

    static void window(Activity a) {
        a.getWindow().setBackgroundDrawable(new ColorDrawable(BG));
    }

    /** A white rounded box with a heading; the screen reader can jump from heading to heading. */
    static LinearLayout card(Context c, String title) {
        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackground(shape(c, Color.WHITE, 18, 0));
        int p = Ui.dp(c, 14);
        box.setPadding(p, p, p, p);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, Ui.dp(c, 6), 0, Ui.dp(c, 8));
        box.setLayoutParams(lp);
        if (title != null) box.addView(heading(c, title));
        return box;
    }

    static TextView heading(Context c, String title) {
        TextView t = new TextView(c);
        t.setText(title);
        t.setTextSize(19);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(ACCENT);
        t.setPadding(0, 0, 0, Ui.dp(c, 6));
        t.setTag(KEEP);
        if (android.os.Build.VERSION.SDK_INT >= 28) t.setAccessibilityHeading(true);
        return t;
    }

    /** The one main button of a screen (Save). */
    static void primary(Button b) {
        Context c = b.getContext();
        b.setBackground(ripple(shape(c, ACCENT, 14, 0)));
        b.setTextColor(Color.WHITE);
        b.setTypeface(Typeface.DEFAULT_BOLD);
    }

    /** Styles every control below this view. Safe to call again after buttons were added. */
    static void apply(View v) {
        if (KEEP.equals(v.getTag())) return;
        Context c = v.getContext();
        if (v instanceof CheckBox) {
            CheckBox b = (CheckBox) v;
            b.setButtonTintList(new ColorStateList(new int[][]{{android.R.attr.state_checked}, {}}, new int[]{ACCENT, SOFT}));
            b.setTextColor(INK);
            b.setTextSize(16);
            b.setMinHeight(Ui.dp(c, 52));
            b.setPadding(Ui.dp(c, 8), Ui.dp(c, 6), 0, Ui.dp(c, 6));
            twoLines(b);
            margins(b, 3);
        } else if (v instanceof Button) {
            Button b = (Button) v;
            b.setBackground(ripple(shape(c, FILL, 14, LINE)));
            b.setTextColor(INK);
            b.setTextSize(16);
            b.setAllCaps(false);
            b.setStateListAnimator(null);
            b.setMinHeight(Ui.dp(c, 52));
            b.setPadding(Ui.dp(c, 14), Ui.dp(c, 10), Ui.dp(c, 14), Ui.dp(c, 10));
            twoLines(b);
            margins(b, 4);
        } else if (v instanceof EditText) {
            EditText e = (EditText) v;
            e.setBackground(shape(c, FILL, 12, LINE));
            e.setTextColor(INK);
            e.setHintTextColor(0xFF767C93);
            e.setTextSize(16);
            e.setMinHeight(Ui.dp(c, 48));
            e.setPadding(Ui.dp(c, 12), Ui.dp(c, 10), Ui.dp(c, 12), Ui.dp(c, 10));
            margins(e, 4);
        } else if (v instanceof Spinner) {
            Spinner s = (Spinner) v;
            s.setBackground(ripple(comboShape(c)));
            s.setMinimumHeight(Ui.dp(c, 52));
            s.setPadding(Ui.dp(c, 6), 0, Ui.dp(c, 34), 0);
            margins(s, 4);
        } else if (v instanceof TextView) {
            TextView t = (TextView) v;
            t.setTextColor(SOFT);
            t.setTextSize(15);
        } else if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) apply(g.getChildAt(i));
        }
    }

    /** Text after the first line break is the explanation: smaller and lighter. */
    private static void twoLines(TextView t) {
        String s = t.getText().toString();
        int at = s.indexOf('\n');
        if (at < 0) return;
        SpannableString out = new SpannableString(s);
        out.setSpan(new RelativeSizeSpan(0.85f), at + 1, s.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        out.setSpan(new ForegroundColorSpan(SOFT), at + 1, s.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        t.setText(out);
    }

    private static void margins(View v, int dp) {
        if (v.getLayoutParams() instanceof LinearLayout.LayoutParams) {
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) v.getLayoutParams();
            lp.topMargin = lp.bottomMargin = Ui.dp(v.getContext(), dp);
            v.setLayoutParams(lp);
        }
    }

    private static GradientDrawable shape(Context c, int fill, int radius, int stroke) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(Ui.dp(c, radius));
        if (stroke != 0) d.setStroke(Ui.dp(c, 1), stroke);
        return d;
    }

    private static Drawable ripple(Drawable d) {
        return new RippleDrawable(ColorStateList.valueOf(0x333D4DB7), d, null);
    }

    /** A combo box: a rounded box with a small down arrow. */
    private static Drawable comboShape(Context c) {
        android.graphics.Path p = new android.graphics.Path();
        p.moveTo(0, 0);
        p.lineTo(10, 0);
        p.lineTo(5, 6);
        p.close();
        ShapeDrawable arrow = new ShapeDrawable(new PathShape(p, 10, 6));
        arrow.getPaint().setColor(ACCENT);
        LayerDrawable l = new LayerDrawable(new Drawable[]{shape(c, FILL, 12, LINE), arrow});
        l.setLayerGravity(1, Gravity.END | Gravity.CENTER_VERTICAL);
        l.setLayerSize(1, Ui.dp(c, 12), Ui.dp(c, 8));
        l.setLayerInsetEnd(1, Ui.dp(c, 14));
        return l;
    }
}
