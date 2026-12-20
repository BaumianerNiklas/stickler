package me.baumian.stickler.fixtures;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import java.io.*;

// Only bundled test inputs can be shared, including when started by adb.
public class MediaProvider extends ContentProvider {
    @Override public boolean onCreate() { return true; }
    @Override public String getType(Uri uri) {
        String name = uri.getLastPathSegment();
        if ("motion.gif".equals(name)) return "image/gif";
        if ("flower.mp4".equals(name)) return "video/mp4";
        return "image/png";
    }
    @Override public synchronized ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        String name=uri.getLastPathSegment();
        if (!"r".equals(mode) || !("motion.gif".equals(name) || "flower.mp4".equals(name) ||
            "still.png".equals(name) || "wide.png".equals(name))) throw new FileNotFoundException();
        File file = new File(getContext().getCacheDir(), name);
        if (!file.exists()) {
            try (InputStream input=getContext().getAssets().open(name); OutputStream out=new FileOutputStream(file)) {
                byte[] buf=new byte[8192]; int n; while ((n=input.read(buf))!=-1) out.write(buf,0,n);
            } catch (IOException e) { throw new FileNotFoundException(e.toString()); }
        }
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public Cursor query(Uri uri, String[] p, String s, String[] a, String o) {return null;}
    @Override public Uri insert(Uri uri, ContentValues cv) {throw new UnsupportedOperationException();}
    @Override public int delete(Uri uri, String s, String[] a) {throw new UnsupportedOperationException();}
    @Override public int update(Uri uri, ContentValues cv, String s, String[] a) {throw new UnsupportedOperationException();}
}
