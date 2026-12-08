package app.clonex;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.Locale;

/** Lưu các APK bản sao đã ký ra thư mục Tải xuống để cài bằng ứng dụng cài đặt khác. */
final class ApkExport {
    static final class Result {
        final int count;
        final String where;

        Result(int count, String where) {
            this.count = count;
            this.where = where;
        }
    }

    private ApkExport() {}

    static Result save(Context c, String pkg) throws IOException {
        File src = new File(c.getCacheDir(), "build/" + pkg);
        File[] apks = src.listFiles((dir, name) -> name.endsWith(".apk"));
        if (apks == null || apks.length == 0) {
            throw new IOException("Không tìm thấy APK đã tạo. Hãy bấm Nhân bản lại rồi thử lưu.");
        }
        Arrays.sort(apks, (a, b) -> a.getName().compareTo(b.getName()));
        String sub = "CloneX/" + pkg + "-" + new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date());

        if (Build.VERSION.SDK_INT >= 29) {
            ContentResolver cr = c.getContentResolver();
            for (File f : apks) {
                ContentValues v = new ContentValues();
                v.put(MediaStore.MediaColumns.DISPLAY_NAME, f.getName());
                v.put(MediaStore.MediaColumns.MIME_TYPE, "application/vnd.android.package-archive");
                v.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/" + sub);
                v.put(MediaStore.MediaColumns.IS_PENDING, 1);
                Uri u = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v);
                if (u == null) throw new IOException("Không tạo được file trong thư mục Tải xuống");
                try (InputStream in = new FileInputStream(f); OutputStream out = cr.openOutputStream(u)) {
                    if (out == null) throw new IOException("Không ghi được " + f.getName());
                    copy(in, out);
                } catch (IOException e) {
                    cr.delete(u, null, null);
                    throw e;
                }
                ContentValues done = new ContentValues();
                done.put(MediaStore.MediaColumns.IS_PENDING, 0);
                cr.update(u, done, null, null);
            }
            return new Result(apks.length, "Tải xuống/" + sub);
        }

        // Android 7–9: không cần quyền, lưu vào thư mục riêng của app (Android/data/app.clonex/files/Download)
        File base = c.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
        if (base == null) throw new IOException("Bộ nhớ ngoài không khả dụng");
        File dest = new File(base, sub);
        if (!dest.mkdirs() && !dest.isDirectory()) throw new IOException("Không tạo được thư mục " + dest);
        for (File f : apks) {
            try (InputStream in = new FileInputStream(f); OutputStream out = new FileOutputStream(new File(dest, f.getName()))) {
                copy(in, out);
            }
        }
        return new Result(apks.length, dest.getAbsolutePath());
    }

    private static void copy(InputStream in, OutputStream out) throws IOException {
        byte[] buf = new byte[1 << 16];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        out.flush();
    }
}
