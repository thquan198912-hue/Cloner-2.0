package app.clonex;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.os.Build;
import android.widget.Toast;

/** Nhận kết quả cài đặt từ PackageInstaller và chuyển cho màn hình đang chờ (hoặc báo bằng thông báo). */
public final class InstallReceiver extends BroadcastReceiver {
    @SuppressWarnings("deprecation")
    @Override
    public void onReceive(Context c, Intent i) {
        int status = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        String msg = i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE);
        Installer.Listener l = Installer.listener;

        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent confirm = Build.VERSION.SDK_INT >= 33
                    ? i.getParcelableExtra(Intent.EXTRA_INTENT, Intent.class)
                    : (Intent) i.getParcelableExtra(Intent.EXTRA_INTENT);
            if (confirm == null) return;
            if (l != null) l.onPending(confirm);          // foreground: mở popup xác nhận từ Activity
            else Installer.notifyConfirm(c, confirm);     // nền: dùng thông báo, vì Activity từ nền bị chặn
            return;
        }

        if (l != null) {
            l.onResult(status, msg);
        } else {
            Toast.makeText(c, status == PackageInstaller.STATUS_SUCCESS
                    ? "Đã cài bản sao thành công"
                    : "Cài đặt thất bại: " + (msg == null ? status : msg), Toast.LENGTH_LONG).show();
        }
    }
}
