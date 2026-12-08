package app.clonex;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.util.Log;
import android.view.Gravity;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.List;

/** Màn hình tùy chọn nhân bản: tên, số thứ tự bản sao, tùy chọn hiển thị, bắt đầu nhân bản. */
public class OptionsActivity extends Activity {
    private CloneOptions o;
    private boolean edit;
    private EditText name;
    private TextView indexView;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        edit = CloneOptions.current != null;
        if (!edit) {
            String pkg = getIntent().getStringExtra("pkg");
            if (pkg == null) { finish(); return; }
            CloneOptions n = new CloneOptions();
            n.pkg = pkg;
            n.index = CloneRegistry.nextIndex(this, pkg);
            n.label = appLabel(pkg) + " " + n.index;
            CloneOptions.current = n;
        }
        o = CloneOptions.current;

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(Ui.dp(this, 16), Ui.dp(this, 16), Ui.dp(this, 16), Ui.dp(this, 8));
        ImageView ic = new ImageView(this);
        try { ic.setImageDrawable(getPackageManager().getApplicationIcon(o.pkg)); } catch (PackageManager.NameNotFoundException ignored) { }
        head.addView(ic, new LinearLayout.LayoutParams(Ui.dp(this, 56), Ui.dp(this, 56)));
        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setPadding(Ui.dp(this, 16), 0, 0, 0);
        info.addView(Ui.text(this, appLabel(o.pkg), 18, Ui.TEXT));
        info.addView(Ui.text(this, o.pkg, 12, Ui.SUB));
        head.addView(info);
        col.addView(head);

        name = new EditText(this);
        name.setHint("Tên bản sao");
        name.setText(o.label);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(Ui.dp(this, 16), 0, Ui.dp(this, 16), Ui.dp(this, 8));
        col.addView(name, lp);

        Ui.Row idx = Ui.row(this, "#", "Số thứ tự bản sao", null, false);
        indexView = idx.summary;
        refreshIndex(idx);
        if (!edit) {
            idx.view.setOnClickListener(v -> {
                o.index = CloneRegistry.nextIndexAfter(this, o.pkg, o.index);
                refreshIndex(idx);
            });
        }
        col.addView(idx.view);

        Ui.Row disp = Ui.row(this, "🖥", "Tùy chọn hiển thị", "Khóa xoay, ngôn ngữ, cửa sổ nổi, đa cửa sổ, PiP…", false);
        disp.view.setOnClickListener(v -> startActivity(new Intent(this, DisplayOptionsActivity.class)));
        col.addView(disp.view);

        TextView note = Ui.text(this, "Bản sao dùng gói và dữ liệu riêng, độc lập hoàn toàn với ứng dụng gốc.", 13, Ui.SUB);
        note.setPadding(Ui.dp(this, 16), Ui.dp(this, 16), Ui.dp(this, 16), Ui.dp(this, 8));
        col.addView(note);

        android.widget.Button go = Ui.button(this, edit ? "CẬP NHẬT BẢN SAO" : "NHÂN BẢN", this::runClone);
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(-1, -2);
        glp.setMargins(Ui.dp(this, 16), Ui.dp(this, 8), Ui.dp(this, 16), Ui.dp(this, 24));
        col.addView(go, glp);

        ScrollView sv = new ScrollView(this);
        sv.addView(col);
        setContentView(Ui.screen(this, edit ? "Sửa bản sao" : "Tùy chọn nhân bản", true, sv));
    }

    private void refreshIndex(Ui.Row r) {
        indexView.setText(o.index + "  →  " + o.newPackage() + (edit ? "" : "   (chạm để đổi số)"));
        indexView.setVisibility(android.view.View.VISIBLE);
    }

    private String appLabel(String pkg) {
        try {
            PackageManager pm = getPackageManager();
            return String.valueOf(pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)));
        } catch (PackageManager.NameNotFoundException e) {
            return pkg;
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        Installer.listener = null;
        if (isFinishing()) CloneOptions.current = null;
    }

    private void runClone() {
        if (!Installer.canInstall(this)) {
            new AlertDialog.Builder(this)
                    .setMessage("Cần cho phép CloneX cài ứng dụng không rõ nguồn để cài bản sao.")
                    .setPositiveButton("Mở cài đặt", (d, w) -> startActivity(new Intent(
                            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName()))))
                    .setNegativeButton("Hủy", null).show();
            return;
        }
        String n = name.getText().toString().trim();
        o.label = n.isEmpty() ? appLabel(o.pkg) + " " + o.index : n;
        CloneRegistry.save(this, o);

        TextView msg = Ui.text(this, "Bắt đầu…", 15, Ui.TEXT);
        msg.setPadding(Ui.dp(this, 24), Ui.dp(this, 16), Ui.dp(this, 24), Ui.dp(this, 8));
        AlertDialog dlg = new AlertDialog.Builder(this).setTitle("Đang nhân bản…").setView(msg).setCancelable(true).create();
        dlg.show();
        final CloneOptions opts = o;

        // Nhận kết quả cài đặt khi màn hình đang ở foreground
        Installer.listener = new Installer.Listener() {
            @Override public void onPending(Intent confirm) {
                msg.setText("Hãy xác nhận cài đặt trong hộp thoại của hệ thống…");
                try {
                    startActivity(confirm);
                } catch (Throwable t) {
                    Installer.notifyConfirm(OptionsActivity.this, confirm);
                    Toast.makeText(OptionsActivity.this, "Hãy chạm vào thông báo CloneX để cài", Toast.LENGTH_LONG).show();
                }
            }

            @Override public void onResult(int status, String m) {
                Installer.listener = null;
                dlg.dismiss();
                if (status == PackageInstaller.STATUS_SUCCESS) {
                    AlertDialog.Builder b = new AlertDialog.Builder(OptionsActivity.this)
                            .setTitle("Đã cài bản sao")
                            .setMessage(opts.label + " (" + opts.newPackage() + ") đã được cài thành công.")
                            .setNegativeButton("Đóng", null);
                    final Intent li = getPackageManager().getLaunchIntentForPackage(opts.newPackage());
                    if (li != null) b.setPositiveButton("Mở", (d, w) -> startActivity(li));
                    b.show();
                } else {
                    String why = status == PackageInstaller.STATUS_FAILURE_ABORTED
                            ? "Cài đặt bị hủy (bạn bấm Hủy hoặc hệ thống/MIUI chặn).\n\nChi tiết: " + (m == null ? "không có" : m)
                            : "Mã " + status + ": " + (m == null ? "không rõ" : m);
                    new AlertDialog.Builder(OptionsActivity.this).setTitle("Cài đặt thất bại")
                            .setMessage(why)
                            .setPositiveButton("Đóng", null)
                            .setNeutralButton("Lưu APK ra Tải xuống", (d, w) -> exportApks(opts.newPackage()))
                            .show();
                }
            }
        };
        dlg.setOnCancelListener(d -> Installer.listener = null);

        new Thread(() -> {
            try {
                List<File> apks = CloneEngine.build(this, opts, s -> runOnUiThread(() -> msg.setText(s)));
                runOnUiThread(() -> msg.setText("Đang cài đặt…"));
                Installer.install(this, apks, opts.newPackage());
                // Không đóng hộp thoại ở đây: chờ InstallReceiver báo kết quả/popup xác nhận.
            } catch (Throwable t) {
                Log.e("CloneX", "clone failed", t);
                Installer.listener = null;
                runOnUiThread(() -> {
                    dlg.dismiss();
                    new AlertDialog.Builder(this).setTitle("Nhân bản thất bại")
                            .setMessage(t.getClass().getSimpleName() + ": " + t.getMessage())
                            .setPositiveButton("Đóng", null).show();
                });
            }
        }).start();
    }

    /** Lưu APK đã ký ra thư mục Tải xuống (dự phòng khi trình cài đặt của máy từ chối). */
    private void exportApks(String pkg) {
        Toast.makeText(this, "Đang lưu APK…", Toast.LENGTH_SHORT).show();
        new Thread(() -> {
            try {
                ApkExport.Result r = ApkExport.save(this, pkg);
                runOnUiThread(() -> showExported(r));
            } catch (Throwable t) {
                Log.e("CloneX", "export failed", t);
                final String why = t.getMessage() == null ? t.toString() : t.getMessage();
                runOnUiThread(() -> new AlertDialog.Builder(this).setTitle("Không lưu được APK")
                        .setMessage(why).setPositiveButton("Đóng", null).show());
            }
        }).start();
    }

    private void showExported(ApkExport.Result r) {
        String how = r.count == 1
                ? "Mở file base.apk bằng Trình quản lý file để cài."
                : "Bản này gồm " + r.count + " file (base + split). Hãy dùng ứng dụng cài split như "
                + "SAI (Split APKs Installer), chọn tất cả file trong thư mục này rồi cài.";
        new AlertDialog.Builder(this).setTitle("Đã lưu " + r.count + " file APK")
                .setMessage("Vị trí: " + r.where + "\n\n" + how)
                .setPositiveButton("Mở Tải xuống", (d, w) -> {
                    try {
                        startActivity(new Intent(DownloadManager.ACTION_VIEW_DOWNLOADS));
                    } catch (Throwable ignored) {
                        Toast.makeText(this, "Hãy mở thư mục Tải xuống bằng Trình quản lý file", Toast.LENGTH_LONG).show();
                    }
                })
                .setNegativeButton("Đóng", null).show();
    }
}
