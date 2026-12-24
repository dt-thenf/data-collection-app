package com.ssalab.logger.ui.update;
import android.os.*;
import android.content.*;
import android.net.Uri;
import android.provider.Settings;
import android.view.View;
import android.widget.*;
import androidx.appcompat.app.AppCompatActivity;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.content.FileProvider;
import com.ssalab.logger.R;
import com.ssalab.logger.data.UpdateLock;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.io.File;

/** Updates are explicitly initiated; Android's system installer makes the final installation decision. */
public final class UpdateActivity extends AppCompatActivity {
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ApkUpdater apk = ApkUpdater.get();
    private WearableUpdater wearable;
    private BleOtaTransfer bleOta;
    private boolean bleMethod = true;
    private TextView status, credentials;
    private ProgressBar progress;
    private boolean deviceMode, foreground;
    private final ActivityResultLauncher<String[]> pickFirmware = registerForActivityResult(
            new ActivityResultContracts.OpenDocument(), uri -> { if (uri != null) bleOta.start(uri); });
    private final ActivityResultLauncher<String[]> pick = registerForActivityResult(
            new ActivityResultContracts.OpenDocument(), uri -> { if (uri != null) apk.select(this, uri); });
    private final ActivityResultLauncher<Intent> permission = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                if (Build.VERSION.SDK_INT < 26 || getPackageManager().canRequestPackageInstalls()) install();
                else Toast.makeText(this,com.ssalab.logger.ui.AppText.t("Chưa cấp quyền cài bản cập nhật."),Toast.LENGTH_LONG).show();
            });
    private final Runnable render = new Runnable() {
        @Override public void run() {
            if (!foreground) return;
            if (deviceMode) {
                status.setText(bleMethod ? bleOta.status : wearable.status);
                findViewById(R.id.otaBleChoose).setEnabled(!UpdateLock.deviceBusy && !bleOta.busy);
                findViewById(R.id.otaBleCancel).setVisibility(bleOta.busy ? View.VISIBLE : View.GONE);
                credentials.setText(wearable.active ? "Wi-Fi: " + wearable.ssid + com.ssalab.logger.ui.AppText.t("\nMật khẩu: ") + wearable.password : "");
                credentials.setVisibility(wearable.active ? View.VISIBLE : View.GONE);
                findViewById(R.id.otaStart).setEnabled(!wearable.active && !wearable.pending && !UpdateLock.deviceBusy);
                findViewById(R.id.otaStop).setEnabled(UpdateLock.deviceBusy);
                findViewById(R.id.otaWifi).setEnabled(wearable.active);
                findViewById(R.id.otaPage).setEnabled(wearable.active);
                findViewById(R.id.otaCopy).setEnabled(wearable.active);
                progress.setVisibility(bleMethod ? (bleOta.busy ? View.VISIBLE : View.GONE) : (wearable.pending ? View.VISIBLE : View.GONE));
                progress.setIndeterminate(!bleMethod || bleOta.progress == 0);
                if (bleMethod) progress.setProgress(bleOta.progress);
            } else {
                status.setText(apk.status);
                progress.setVisibility(apk.busy ? View.VISIBLE : View.GONE);
                progress.setIndeterminate(apk.progress < 0);
                if (apk.progress >= 0) progress.setProgress(apk.progress);
                findViewById(R.id.apkLink).setEnabled(!apk.busy);
                findViewById(R.id.apkFile).setEnabled(!apk.busy);
                findViewById(R.id.apkInstall).setEnabled(!apk.busy && apk.ready != null);
                findViewById(R.id.apkCancel).setVisibility(apk.busy ? View.VISIBLE : View.GONE);
            }
            main.postDelayed(this, 350);
        }
    };
    @Override public void onCreate(Bundle state) {
        super.onCreate(state); setContentView(R.layout.activity_update);
        View root = findViewById(android.R.id.content);
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            androidx.core.graphics.Insets bars = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.systemBars());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom); return insets;
        });
        deviceMode = getIntent().getBooleanExtra("wearable", false);
        if (deviceMode) getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        wearable = WearableUpdater.get(this);
        bleOta = BleOtaTransfer.get(this);
        status = findViewById(R.id.updateStatus); credentials = findViewById(R.id.otaCredentials);
        progress = findViewById(R.id.updateProgress);
        ((TextView)findViewById(R.id.updateTitle)).setText(deviceMode ? com.ssalab.logger.ui.AppText.t("Cập nhật thiết bị") : com.ssalab.logger.ui.AppText.t("Cập nhật ứng dụng"));
        findViewById(R.id.appUpdatePanel).setVisibility(deviceMode ? View.GONE : View.VISIBLE);
        findViewById(R.id.deviceUpdatePanel).setVisibility(deviceMode ? View.VISIBLE : View.GONE);
        findViewById(R.id.updateBack).setOnClickListener(v -> finish());
        findViewById(R.id.apkLink).setOnClickListener(v -> askUrl());
        findViewById(R.id.apkFile).setOnClickListener(v -> pick.launch(new String[]{"application/vnd.android.package-archive", "application/octet-stream"}));
        findViewById(R.id.apkInstall).setOnClickListener(v -> install());
        findViewById(R.id.apkCancel).setOnClickListener(v -> apk.cancel());
        ((android.widget.RadioButton)findViewById(R.id.otaBleOption)).setChecked(true);
        findViewById(R.id.otaBleOption).setOnClickListener(v -> selectMethod(true));
        findViewById(R.id.otaWifiOption).setOnClickListener(v -> selectMethod(false));
        findViewById(R.id.otaBleChoose).setOnClickListener(v -> pickFirmware.launch(new String[]{"*/*"}));
        findViewById(R.id.otaBleCancel).setOnClickListener(v -> bleOta.cancel());
        findViewById(R.id.otaStart).setOnClickListener(v -> wearable.start());
        findViewById(R.id.otaStop).setOnClickListener(v -> wearable.stop());
        findViewById(R.id.otaWifi).setOnClickListener(v -> launch(new Intent(Settings.ACTION_WIFI_SETTINGS)));
        findViewById(R.id.otaPage).setOnClickListener(v -> launch(new Intent(Intent.ACTION_VIEW, Uri.parse("http://192.168.4.1/"))));
        findViewById(R.id.otaCopy).setOnClickListener(v -> {
            ClipboardManager clipboard = (ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
            if (clipboard != null) clipboard.setPrimaryClip(ClipData.newPlainText(com.ssalab.logger.ui.AppText.t("Mật khẩu Wi-Fi cập nhật"), wearable.password));
            Toast.makeText(this,com.ssalab.logger.ui.AppText.t("Đã sao chép mật khẩu"),Toast.LENGTH_SHORT).show();
        });
    }
    private void selectMethod(boolean bluetooth) {
        if (bleOta.busy || wearable.active || wearable.pending) {
            ((com.ssalab.logger.ui.PillSelector)findViewById(R.id.otaMethods)).check(
                    bleMethod ? R.id.otaBleOption : R.id.otaWifiOption);
            return;
        }
        bleMethod = bluetooth;
        ((android.widget.RadioButton)findViewById(R.id.otaBleOption)).setChecked(bluetooth);
        ((android.widget.RadioButton)findViewById(R.id.otaWifiOption)).setChecked(!bluetooth);
        findViewById(R.id.otaBlePanel).setVisibility(bluetooth ? View.VISIBLE : View.GONE);
        findViewById(R.id.otaWifiPanel).setVisibility(bluetooth ? View.GONE : View.VISIBLE);
    }
    @Override protected void onStart() { super.onStart(); foreground = true; main.post(render); if (deviceMode) wearable.query(); }
    @Override protected void onStop() { foreground = false; main.removeCallbacks(render); super.onStop(); }
    private void askUrl() {
        EditText input = new EditText(this);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_URI);
        input.setHint("https://…/activityhuman.apk"); input.setSingleLine(true);
        new MaterialAlertDialogBuilder(this).setTitle(com.ssalab.logger.ui.AppText.t("Liên kết bản cập nhật"))
                .setMessage(com.ssalab.logger.ui.AppText.t("Dán liên kết HTTPS trực tiếp tới APK do bạn phát hành."))
                .setView(input).setNegativeButton(com.ssalab.logger.ui.AppText.t("Đóng"), null)
                .setPositiveButton(com.ssalab.logger.ui.AppText.t("Tải APK"), (dialog, which) -> apk.download(this, input.getText().toString())).show();
    }
    private void install() {
        File file = apk.ready;
        if (file == null || apk.busy) return;
        try {
            ApkUpdater.validate(this, file);
            if (Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) {
                permission.launch(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName()))); return;
            }
            Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".updates", file);
            Intent intent = new Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/vnd.android.package-archive");
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            intent.setClipData(ClipData.newRawUri(com.ssalab.logger.ui.AppText.t("APK cập nhật"), uri));
            startActivity(intent);
        } catch (Exception e) { apk.status = com.ssalab.logger.ui.AppText.t("Không mở được cài đặt: ") + e.getMessage(); }
    }
    private void launch(Intent intent) {
        try { startActivity(intent); }
        catch (ActivityNotFoundException e) { Toast.makeText(this,com.ssalab.logger.ui.AppText.t("Không có ứng dụng xử lý thao tác này."),Toast.LENGTH_LONG).show(); }
    }
}
