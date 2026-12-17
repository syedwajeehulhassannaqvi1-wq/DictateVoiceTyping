package com.wajeeh.dictate;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;

/**
 * Hands one sticker picture (PNG) to the app that has the text box open, when the keyboard sends it with commitContent. Own code.
 * Read only, not exported: an app can read a picture only through the permission that the keyboard grants for that one sticker.
 * The picture comes from the app's own assets (copied to the private cache on first use): no internet.
 */
public final class StickerProvider extends ContentProvider {

    static final String AUTHORITY = "com.wajeeh.dictate.stickers";

    static Uri uriFor(String id) {
        return Uri.parse("content://" + AUTHORITY + "/" + id + ".png");
    }

    @Override public boolean onCreate() { return true; }

    private File fileOf(Uri uri) throws FileNotFoundException {
        String seg = uri.getLastPathSegment();
        if (seg == null || !seg.endsWith(".png")) throw new FileNotFoundException("bad sticker");
        String id = seg.substring(0, seg.length() - 4);
        if (getContext() == null || !id.matches("[a-z0-9_]+")) throw new FileNotFoundException("bad sticker");
        File f = StickerData.export(getContext(), id);
        if (f == null || !f.exists()) throw new FileNotFoundException("no sticker");
        return f;
    }

    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (mode != null && mode.contains("w")) throw new FileNotFoundException("read only");
        return ParcelFileDescriptor.open(fileOf(uri), ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override public String getType(Uri uri) { return "image/png"; }

    @Override public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        File f;
        try { f = fileOf(uri); } catch (FileNotFoundException e) { return null; }
        String[] cols = projection != null ? projection : new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        MatrixCursor c = new MatrixCursor(cols, 1);
        Object[] row = new Object[cols.length];
        for (int i = 0; i < cols.length; i++) {
            if (OpenableColumns.DISPLAY_NAME.equals(cols[i])) row[i] = f.getName();
            else if (OpenableColumns.SIZE.equals(cols[i])) row[i] = f.length();
        }
        c.addRow(row);
        return c;
    }

    @Override public Uri insert(Uri uri, ContentValues values) { return null; }
    @Override public int delete(Uri uri, String selection, String[] selectionArgs) { return 0; }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) { return 0; }
}
