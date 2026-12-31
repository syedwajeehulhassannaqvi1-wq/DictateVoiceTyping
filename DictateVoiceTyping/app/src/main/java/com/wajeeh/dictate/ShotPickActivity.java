package com.wajeeh.dictate;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.widget.Toast;

import java.io.File;

/**
 * A keyboard cannot show a permission question or a picker by itself, so this invisible helper does it, then closes at once.
 *   mode "grant": the normal Android question "allow Dictate Voice Typing to access photos?" (only the pictures permission, nothing else).
 *   mode "pick":  the Android photo picker (Android 13+: MediaStore.ACTION_PICK_IMAGES, which needs no permission at all; older phones:
 *                 the system file chooser for pictures). The picked picture is copied to the app's temporary folder for one hour and then
 *                 shows in the Screenshots panel. Nothing leaves the phone.
 * Not exported. Own code.
 */
public class ShotPickActivity extends Activity {

    private static final int REQ_PERM = 71, REQ_PICK = 72;

    /** Called on the main thread when the person's answer is in (permission result or a picked picture). */
    static Runnable listener;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (b != null) return;                       // after a rotation the system brings the answer back by itself
        String mode = getIntent().getStringExtra("mode");
        if ("grant".equals(mode)) {
            String perm = Build.VERSION.SDK_INT >= 33 ? "android.permission.READ_MEDIA_IMAGES" : "android.permission.READ_EXTERNAL_STORAGE";
            try {
                requestPermissions(new String[]{perm}, REQ_PERM);
            } catch (Throwable t) {
                done();
            }
            return;
        }
        Intent i;
        if (Build.VERSION.SDK_INT >= 33) {
            i = new Intent(MediaStore.ACTION_PICK_IMAGES);
        } else {
            i = new Intent(Intent.ACTION_GET_CONTENT);
            i.setType("image/*");
            i.addCategory(Intent.CATEGORY_OPENABLE);
        }
        try {
            startActivityForResult(i, REQ_PICK);
        } catch (Throwable t) {
            Toast.makeText(this, "No photo picker found on this phone", Toast.LENGTH_LONG).show();
            done();
        }
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        super.onRequestPermissionsResult(code, perms, res);
        done();
    }

    @Override
    protected void onActivityResult(int req, int result, Intent data) {
        super.onActivityResult(req, result, data);
        if (req != REQ_PICK || result != RESULT_OK || data == null || data.getData() == null) {
            done();
            return;
        }
        final Uri uri = data.getData();
        final android.content.Context app = getApplicationContext();
        final Activity self = this;
        ShotStore.IO.execute(new Runnable() {
            @Override public void run() {
                final File f = ShotStore.addPicked(app, uri);
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        Toast.makeText(app, f != null ? "Picture added to Recent Screenshots for one hour"
                                : "This picture could not be used", Toast.LENGTH_LONG).show();
                        if (!self.isFinishing()) done();
                        else notifyListener();
                    }
                });
            }
        });
    }

    private void notifyListener() {
        Runnable r = listener;
        if (r != null) r.run();
    }

    private void done() {
        notifyListener();
        finish();
    }
}
