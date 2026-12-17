package com.wajeeh.dictate;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * The edit box for one item of the clipboard history. Own code. It is an ordinary full edit box of the system, so the person can read,
 * select, cut, copy, paste, add, delete and change words with the keyboard, the screen reader (Jieshuo, TalkBack) or the explicit buttons.
 *
 *  - Save writes the text back to the SAME item: its copy time, and so its one hour, does not change.
 *  - Cancel (and Back) leaves without saving; when something was changed the person is asked first.
 *  - The text is saved exactly as written: no trimming, no formatting, line breaks stay.
 *  - A sensitive item is shown only because the person chose Edit; the screen cannot be captured while it is open.
 * Not exported. Gets only the id of the item, reads the text from the encrypted history.
 */
public class ClipEditActivity extends Activity {

    private EditText box;
    private TextView info;
    private long id;
    private String original = "";
    private boolean gone = false;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        id = getIntent().getLongExtra("id", -1);
        ClipStore.Item item = ClipStore.get(this, id);
        if (item == null) {
            Ui.say(this, "This item has already ended and was deleted");
            finish();
            return;
        }
        original = item.text;
        if (item.sensitive) getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        setTitle("Edit clipboard item");

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(this, 12);
        root.setPadding(p, p, p, p);

        info = new TextView(this);
        info.setTextSize(14);
        info.setTextColor(Color.parseColor("#37474F"));
        java.text.DateFormat tf = android.text.format.DateFormat.getTimeFormat(this);
        info.setText("Copied at " + tf.format(new java.util.Date(item.copiedAt)) + ". It will be deleted at "
                + tf.format(new java.util.Date(item.expiresAt())) + ". Saving does not change this time.");
        root.addView(info);

        box = new EditText(this);
        box.setContentDescription("Clipboard text edit box");
        box.setHint("Clipboard text");
        box.setText(original);
        box.setSelection(box.getText().length());
        box.setGravity(Gravity.TOP | Gravity.START);
        box.setHorizontallyScrolling(false);
        box.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        box.setMinLines(6);
        if (Build.VERSION.SDK_INT >= 26) box.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        LinearLayout.LayoutParams boxLp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        root.addView(box, boxLp);

        // explicit buttons for the text commands (the same as the long press menu of the box, but easy to find with a screen reader)
        LinearLayout tools = new LinearLayout(this);
        tools.setOrientation(LinearLayout.HORIZONTAL);
        tools.addView(tool("Select all", android.R.id.selectAll), toolLp());
        tools.addView(tool("Cut", android.R.id.cut), toolLp());
        tools.addView(tool("Copy", android.R.id.copy), toolLp());
        tools.addView(tool("Paste", android.R.id.paste), toolLp());
        root.addView(tools, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        Button save = Ui.button(this, "Save", new View.OnClickListener() {
            @Override public void onClick(View v) { save(); }
        });
        save.setContentDescription("Save changes");
        Button cancel = Ui.button(this, "Cancel", new View.OnClickListener() {
            @Override public void onClick(View v) { cancel(); }
        });
        cancel.setContentDescription("Cancel, do not save");
        actions.addView(cancel, toolLp());
        actions.addView(save, toolLp());
        root.addView(actions, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        setContentView(root);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
    }

    private LinearLayout.LayoutParams toolLp() {
        return new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
    }

    private Button tool(final String label, final int command) {
        Button t = Ui.button(this, label, new View.OnClickListener() {
            @Override public void onClick(View v) {
                box.requestFocus();
                try { box.onTextContextMenuItem(command); } catch (Throwable e) { }
            }
        });
        t.setContentDescription(label);
        return t;
    }

    private boolean changed() {
        return box != null && !box.getText().toString().equals(original);
    }

    private void save() {
        String t = box.getText().toString();
        if (t.length() == 0) {
            Ui.say(this, "The text is empty. Write something, or cancel and use Delete");
            return;
        }
        if (t.length() > ClipStore.MAX_CHARS) {
            Ui.say(this, "The text is too long to keep in the history");
            return;
        }
        boolean ok = ClipStore.update(this, id, t);
        if (ok) {
            Ui.say(this, "Saved");
            finish();
        } else {
            gone = true;
            new AlertDialog.Builder(this)
                    .setTitle("This item has ended")
                    .setMessage("The one hour of this item is over and it was deleted, so the change could not be saved. "
                            + "Your text is still in the box: select all and copy it if you still need it.")
                    .setPositiveButton("OK", null)
                    .show();
        }
    }

    private void cancel() {
        if (!changed() || gone) {
            finish();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Discard changes?")
                .setMessage("The changes are not saved.")
                .setPositiveButton("Discard", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { finish(); }
                })
                .setNegativeButton("Keep editing", null)
                .show();
    }

    @Override
    public void onBackPressed() {
        cancel();
    }
}
