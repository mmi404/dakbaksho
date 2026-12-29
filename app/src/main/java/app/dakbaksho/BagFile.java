package app.dakbaksho;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;

/** Lends the one locked file to the app picked in the share list, and nothing else. */
public final class BagFile extends ContentProvider {
    static final String NAME = "dakbaksho-letters.dakbaksho", TYPE = "application/octet-stream";

    private static File file(Context c) {
        return new File(c.getCacheDir(), NAME);
    }

    static Uri write(Context c, byte[] locked) throws IOException {
        try (FileOutputStream out = new FileOutputStream(file(c))) {
            out.write(locked);
        }
        return Uri.parse("content://" + c.getPackageName() + ".file/" + NAME);
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (!"r".equals(mode)) throw new FileNotFoundException("read only");
        return ParcelFileDescriptor.open(file(getContext()), ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public Cursor query(Uri uri, String[] want, String where, String[] args, String order) {
        if (want == null) want = new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        MatrixCursor m = new MatrixCursor(want);
        MatrixCursor.RowBuilder row = m.newRow();
        for (String w : want) row.add(OpenableColumns.DISPLAY_NAME.equals(w) ? NAME
                : OpenableColumns.SIZE.equals(w) ? file(getContext()).length() : null);
        return m;
    }

    @Override public boolean onCreate() { return true; }
    @Override public String getType(Uri uri) { return TYPE; }
    @Override public Uri insert(Uri uri, ContentValues v) { return null; }
    @Override public int delete(Uri uri, String where, String[] args) { return 0; }
    @Override public int update(Uri uri, ContentValues v, String where, String[] args) { return 0; }
}
