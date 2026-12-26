package com.wajeeh.dictate;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.Spinner;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;

/** The AI typing logs: filter by feature and result, summary, copy, share, save, clear. */
public class LogActivity extends Activity {

    private Spinner featureSp, statusSp;
    private ListView list;
    private TextView summary;
    private ArrayList<String> shown = new ArrayList<>();

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setTitle("AI typing logs");
        LinearLayout root = Ui.col(this);

        ArrayList<String> features = new ArrayList<>();
        features.add("All features");
        features.addAll(Arrays.asList(AiLog.FEATURES));
        featureSp = Ui.spinner(this, features, 0);
        featureSp.setContentDescription("Feature filter");
        root.addView(featureSp);
        statusSp = Ui.spinner(this, Arrays.asList("All results", "Only problems (FAIL and WARN)", "Only FAIL"), 0);
        statusSp.setContentDescription("Result filter");
        root.addView(statusSp);

        LinearLayout r1 = row();
        add(r1, "Summary", new View.OnClickListener() {
            @Override public void onClick(View v) { showSummary(); }
        });
        add(r1, "Refresh", new View.OnClickListener() {
            @Override public void onClick(View v) { load(); Ui.say(LogActivity.this, shown.size() + " lines"); }
        });
        root.addView(r1);
        LinearLayout r2 = row();
        add(r2, "Last text was correct", new View.OnClickListener() {
            @Override public void onClick(View v) { mark(true); }
        });
        add(r2, "Last text was wrong", new View.OnClickListener() {
            @Override public void onClick(View v) { mark(false); }
        });
        root.addView(r2);
        LinearLayout r3 = row();
        add(r3, "Copy", new View.OnClickListener() {
            @Override public void onClick(View v) { copy(); }
        });
        add(r3, "Share", new View.OnClickListener() {
            @Override public void onClick(View v) { share(); }
        });
        add(r3, "Save file", new View.OnClickListener() {
            @Override public void onClick(View v) { saveFile(); }
        });
        add(r3, "Clear", new View.OnClickListener() {
            @Override public void onClick(View v) { askClear(); }
        });
        root.addView(r3);

        summary = Ui.text(this, "");
        root.addView(summary);
        list = new ListView(this);
        root.addView(list, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);

        AdapterView.OnItemSelectedListener changed = new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) { load(); }
            @Override public void onNothingSelected(AdapterView<?> p) { }
        };
        featureSp.setOnItemSelectedListener(changed);
        statusSp.setOnItemSelectedListener(changed);
    }

    @Override
    protected void onResume() {
        super.onResume();
        load();
    }

    private LinearLayout row() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        return l;
    }

    private void add(LinearLayout row, String label, View.OnClickListener l) {
        row.addView(Ui.button(this, label, l), new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
    }

    /** Newest first. */
    private void load() {
        String feature = featureSp.getSelectedItemPosition() <= 0 ? "" : AiLog.FEATURES[featureSp.getSelectedItemPosition() - 1];
        int status = statusSp.getSelectedItemPosition();
        shown = new ArrayList<>();
        ArrayList<String> all = AiLog.read(this);
        for (int i = all.size() - 1; i >= 0; i--) {
            String[] p = all.get(i).split(" \\| ", 5);
            if (p.length < 5) continue;
            if (!feature.isEmpty() && !p[2].equals(feature)) continue;
            if (status == 1 && !(p[3].equals(AiLog.FAIL) || p[3].equals(AiLog.WARN))) continue;
            if (status == 2 && !p[3].equals(AiLog.FAIL)) continue;
            shown.add(all.get(i));
        }
        list.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, shown));
        summary.setText(shown.isEmpty() ? "No log lines" : shown.size() + " lines, newest first");
    }

    /** For every feature: how many OK, warnings and failures. */
    private void showSummary() {
        ArrayList<String> all = AiLog.read(this);
        StringBuilder sb = new StringBuilder();
        for (String f : AiLog.FEATURES) {
            int ok = 0, warn = 0, fail = 0;
            String lastFail = "";
            for (String line : all) {
                String[] p = line.split(" \\| ", 5);
                if (p.length < 5 || !p[2].equals(f)) continue;
                if (p[3].equals(AiLog.OK)) ok++;
                else if (p[3].equals(AiLog.WARN)) warn++;
                else if (p[3].equals(AiLog.FAIL)) {
                    fail++;
                    lastFail = p[0] + " " + p[4];
                }
            }
            sb.append(f).append(":  OK ").append(ok).append(",  WARN ").append(warn).append(",  FAIL ").append(fail).append('\n');
            if (!lastFail.isEmpty()) sb.append("Last failure: ").append(lastFail).append('\n');
            sb.append('\n');
        }
        new AlertDialog.Builder(this).setTitle("Summary of each feature").setMessage(sb.toString().trim())
                .setPositiveButton("Close", null).show();
    }

    private void mark(boolean right) {
        AiLog.Session s = AiLog.last();
        String id = "";
        ArrayList<String> all = AiLog.read(this);
        for (int i = all.size() - 1; i >= 0 && id.isEmpty(); i--) {
            String[] p = all.get(i).split(" \\| ", 5);
            if (p.length == 5 && p[2].equals("OUTPUT")) id = p[1];
        }
        if (id.isEmpty() || !AiLog.enabled(this)) {
            Ui.say(this, "There is no typed text in the log to mark");
            return;
        }
        if (s == null) s = AiLog.start(this);
        s.add("USER", right ? AiLog.OK : AiLog.FAIL, "صارف نے بتایا: ریکارڈنگ " + id + " کا متن " + (right ? "درست تھا" : "غلط تھا"));
        load();
        Ui.say(this, right ? "Marked as correct" : "Marked as wrong");
    }

    /** The filtered lines, oldest first. */
    private String text(int maxLines) {
        ArrayList<String> l = new ArrayList<>(shown.subList(0, Math.min(maxLines, shown.size())));
        Collections.reverse(l);
        StringBuilder sb = new StringBuilder();
        for (String s : l) sb.append(s).append('\n');
        return sb.toString();
    }

    private void copy() {
        try {
            ((ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE))
                    .setPrimaryClip(ClipData.newPlainText("AI typing logs", text(400)));
            Ui.say(this, "Copied the newest " + Math.min(400, shown.size()) + " lines");
        } catch (Exception e) {
            Ui.say(this, "Could not copy: " + e.getMessage());
        }
    }

    private void share() {
        try {
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("text/plain");
            i.putExtra(Intent.EXTRA_TEXT, text(400));
            startActivity(Intent.createChooser(i, "Share the logs"));
        } catch (Exception e) {
            Ui.say(this, "Could not share: " + e.getMessage());
        }
    }

    /** A .log name, so that it is never taken for a dictionary TXT file. */
    private void saveFile() {
        try {
            File f = new File(Dict.dir(this), "DictateVoiceTyping_ai_logs.log");
            File parent = f.getParentFile();
            if (parent != null) parent.mkdirs();
            FileOutputStream os = new FileOutputStream(f, false);
            try {
                os.write(text(shown.size()).getBytes("UTF-8"));
            } finally {
                os.close();
            }
            Ui.say(this, "Saved: " + f.getAbsolutePath());
        } catch (Exception e) {
            Ui.say(this, "Could not save the file: " + e.getMessage());
        }
    }

    private void askClear() {
        new AlertDialog.Builder(this).setTitle("Delete all AI typing logs?")
                .setPositiveButton("Delete", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        AiLog.clear(LogActivity.this);
                        load();
                    }
                })
                .setNegativeButton("Cancel", null).show();
    }
}
