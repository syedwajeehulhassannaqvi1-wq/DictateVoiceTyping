package com.wajeeh.dictate;

import android.app.Activity;
import android.os.Bundle;
import android.text.InputType;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Search box for the favorites of the Clipboard panel. Own code. The person types the words (with any keyboard, or the screen reader),
 * presses Search, and the favorites list of the keyboard shows only the favorites that contain every word. Clear search shows all again.
 * The words are kept in FavStore until they are cleared. Not exported.
 */
public class FavSearchActivity extends Activity {

    private EditText box;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setTitle("Search favorites");
        LinearLayout root = Ui.col(this);

        TextView info = Ui.text(this, "Type one or more words. Only the favorites that contain all of them are shown. "
                + "Capital or small letters do not matter.");
        root.addView(info);

        box = new EditText(this);
        box.setHint("Search favorites");
        box.setContentDescription("Search favorites edit box");
        box.setSingleLine(true);
        box.setInputType(InputType.TYPE_CLASS_TEXT);
        box.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        box.setText(FavStore.getQuery());
        box.setSelection(box.getText().length());
        box.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override public boolean onEditorAction(TextView v, int actionId, KeyEvent e) {
                if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_DONE
                        || (e != null && e.getKeyCode() == KeyEvent.KEYCODE_ENTER && e.getAction() == KeyEvent.ACTION_DOWN)) {
                    doSearch();
                    return true;
                }
                return false;
            }
        });
        root.addView(box);

        Button go = Ui.button(this, "Search", new View.OnClickListener() {
            @Override public void onClick(View v) { doSearch(); }
        });
        go.setContentDescription("Search, show the favorites that contain these words");
        root.addView(go);

        Button clear = Ui.button(this, "Clear search", new View.OnClickListener() {
            @Override public void onClick(View v) {
                FavStore.setQuery("");
                Ui.say(FavSearchActivity.this, "Search cleared. All favorites are shown");
                finish();
            }
        });
        clear.setContentDescription("Clear search, show all favorites");
        root.addView(clear);

        Button cancel = Ui.button(this, "Cancel", new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        cancel.setContentDescription("Cancel, leave the search as it was");
        root.addView(cancel);

        setContentView(Ui.scroll(root));
    }

    private void doSearch() {
        String q = box.getText().toString().trim();
        FavStore.setQuery(q);
        Ui.say(this, q.isEmpty() ? "All favorites are shown" : "Searching for " + q);
        finish();
    }
}
