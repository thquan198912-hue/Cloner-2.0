package app.clonex;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.os.Build;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.List;

/** Bước 4: cài các APK đã ký (base + split) bằng một PackageInstaller session. */
final class Installer {
    static final String ACTION = "app.clonex.INSTALL_RESULT";
    private static final String CHANNEL = "clonex_install";

    /** Màn hình đang chờ kết quả cài (chạy ở foreground nên mở được hộp thoại xác nhận). */
    interface Listener {
        void onPending(Intent confirm);
        void onResult(int status, String message);
    }

    static volatile Listener listener;

    private Installer() {}

    static boolean canInstall(Context c) {
        return Build.VERSION.SDK_INT < 26 || c.getPackageManager().canRequestPackageInstalls();
    }

    static void install(Context c, List<File> apks, String pkg) throws IOException {
        PackageInstaller pi = c.getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams sp = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        sp.setAppPackageName(pkg);
        long total = 0;
        for (File f : apks) total += f.length();
        sp.setSize(total);
        int id = pi.createSession(sp);
        PackageInstaller.Session s = pi.openSession(id);
        try {
            byte[] buf = new byte[1 << 16];
            for (File f : apks) {
                try (InputStream in = new FileInputStream(f);
                     OutputStream out = s.openWrite(f.getName(), 0, f.length())) {
                    int n;
                    while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                    s.fsync(out);
                }
            }
            // Intent tường minh tới InstallReceiver (an toàn với Android 14+ khi dùng PendingIntent mutable)
            Intent i = new Intent(c, InstallReceiver.class).setAction(ACTION);
            int flags = PendingIntent.FLAG_UPDATE_CURRENT | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
            s.commit(PendingIntent.getBroadcast(c, id, i, flags).getIntentSender());
        } catch (IOException | RuntimeException e) {
            s.abandon();
            throw e;
        } finally {
            s.close();
        }
    }

    /**
     * Dự phòng khi không có màn hình nào ở foreground: hệ điều hành (nhất là MIUI/Android 10+)
     * chặn mở Activity từ nền, nên đưa hộp thoại xác nhận vào thông báo để người dùng chạm vào.
     */
    static void notifyConfirm(Context c, Intent confirm) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Cài đặt bản sao", NotificationManager.IMPORTANCE_HIGH));
            b = new Notification.Builder(c, CHANNEL);
        } else {
            b = new Notification.Builder(c);
        }
        confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pi = PendingIntent.getActivity(c, 1, confirm, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        b.setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle("CloneX: chạm để cài bản sao")
                .setContentText("Cần bạn xác nhận cài đặt")
                .setContentIntent(pi)
                .setAutoCancel(true);
        nm.notify(1001, b.build());
    }
}
