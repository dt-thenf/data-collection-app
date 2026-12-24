package com.ssalab.logger.ui.device;

import android.bluetooth.le.ScanResult;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.BitmapFactory;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.Editable;
import android.text.Layout;
import android.text.TextUtils;
import android.text.method.ScrollingMovementMethod;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.activity.result.ActivityResult;
import androidx.activity.result.ActivityResultCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.core.content.pm.PackageInfoCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.LifecycleOwner;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.Observer;
import androidx.recyclerview.widget.LinearLayoutManager;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.ssalab.logger.MainActivity;
import com.ssalab.logger.R;
import com.ssalab.logger.ble.BleManager;
import com.ssalab.logger.data.AppState;
import com.ssalab.logger.data.CollectionActions;
import com.ssalab.logger.data.CollectionDataCache;
import com.ssalab.logger.data.CollectionDuration;
import com.ssalab.logger.data.ImuChartStore;
import com.ssalab.logger.data.ImuSample;
import com.ssalab.logger.data.LocalSessionStore;
import com.ssalab.logger.data.MergedCollection;
import com.ssalab.logger.databinding.FragmentDeviceBinding;
import com.ssalab.logger.model.HistoryItem;
import com.ssalab.logger.ui.ActionGifView;
import com.ssalab.logger.ui.ActivityPresentation;
import com.ssalab.logger.ui.AnimatedActionIcon;
import com.ssalab.logger.ui.AppText;
import com.ssalab.logger.ui.PillSelector;
import com.ssalab.logger.ui.help.UserGuide;
import com.ssalab.logger.ui.theme.ThemePreferences;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/* JADX INFO: loaded from: classes3.dex */
public class DeviceFragment extends Fragment implements BleManager.Listener {
    private BleDeviceAdapter adapter;
    private FragmentDeviceBinding binding;
    private BleManager ble;
    private CollectionDataCache collectionDataCache;
    private boolean collectionMode;
    private ImuChartStore.StreamCollector downloadChartCollector;
    private TextView gifSelectionLabel;
    private ImuChartStore imuChartStore;
    private LocalSessionStore localStore;
    private MergedCollection merged;
    private AlertDialog mergedSwitchDialog;
    private File pendingActionGif;
    private AlertDialog txtDialog;
    private TextView txtDialogContent;
    private final ActivityResultLauncher<String[]> actionGifLauncher = registerForActivityResult(new ActivityResultContracts.OpenDocument(), new ActivityResultCallback() { // from class: com.ssalab.logger.ui.device.DeviceFragment$$ExternalSyntheticLambda21
        @Override // androidx.activity.result.ActivityResultCallback
        public final void onActivityResult(Object obj) {
            DeviceFragment.this.lambda$new$0((Uri) obj);
        }
    });
    private final Handler handler = new Handler(Looper.getMainLooper());
    private long lastResponseUiAt = -1000;
    private String lockedLabel = "";
    private String selectedActionCode = "Walking";
    private int lockedFrequencyHz = 100;
    private int selectedDurationSeconds = 3600;
    private long chartExpectedBytes = 0;
    private long chartReceivedBytes = 0;
    private final StringBuilder txtBuffer = new StringBuilder();
    private boolean waitingTxtFile = false;
    private boolean waitingTxtList = false;
    private boolean downloadingTxt = false;
    private boolean autoChartDownloadPending = false;
    private boolean autoChartDownloadActive = false;
    private String lastRecordingRemoteFile = "";
    private OutputStream downloadStream = null;
    private String downloadFileName = "ActivityData.TXT";
    private int selectedDownloadIndex = -1;
    private boolean waitingDownloadList = false;
    private final StringBuilder downloadListBuffer = new StringBuilder();
    private long downloadExpectedBytes = 0;
    private long downloadReceivedBytes = 0;
    private boolean downloadCancelled = false;
    private final SimpleDateFormat clockFormat = new SimpleDateFormat("HH:mm:ss", Locale.getDefault());
    private final Runnable autoStopRunnable = new Runnable() { // from class: com.ssalab.logger.ui.device.DeviceFragment$$ExternalSyntheticLambda23
        @Override // java.lang.Runnable
        public final void run() {
            DeviceFragment.this.lambda$new$1();
        }
    };
    private final Runnable timer = new Runnable() { // from class: com.ssalab.logger.ui.device.DeviceFragment.1
        @Override // java.lang.Runnable
        public void run() {
            if (DeviceFragment.this.binding == null || !Boolean.TRUE.equals(AppState.get().recording().getValue())) {
                return;
            }
            if (DeviceFragment.this.merged == null || !DeviceFragment.this.merged.isBusy()) {
                if (DeviceFragment.this.ble != null && DeviceFragment.this.ble.isConnected()) {
                    DeviceFragment.this.ble.send("STATUS");
                }
                DeviceFragment.this.handler.postDelayed(this, 500L);
            }
        }
    };
    private final ActivityResultLauncher<Intent> createTxtLauncher = registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), new ActivityResultCallback() { // from class: com.ssalab.logger.ui.device.DeviceFragment$$ExternalSyntheticLambda24
        @Override // androidx.activity.result.ActivityResultCallback
        public final void onActivityResult(Object obj) {
            DeviceFragment.this.lambda$new$2((ActivityResult) obj);
        }
    });
    private final ActivityResultLauncher<String[]> permissionLauncher = registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), new ActivityResultCallback() { // from class: com.ssalab.logger.ui.device.DeviceFragment$$ExternalSyntheticLambda25
        @Override // androidx.activity.result.ActivityResultCallback
        public final void onActivityResult(Object obj) {
            DeviceFragment.this.lambda$new$3((Map) obj);
        }
    });
    private final StringBuilder bleRawBuffer = new StringBuilder();

    private void appendTxtDialog(String str) {
        if (str == null || str.isEmpty()) {
            return;
        }
        if (this.txtBuffer.length() > 0) {
            this.txtBuffer.append('\n');
        }
        this.txtBuffer.append(str);
        updateTxtDialog(this.txtBuffer.toString());
    }

    private void beginDownloadProgress(String str, long j) {
        this.downloadExpectedBytes = Math.max(0L, j);
        this.downloadReceivedBytes = 0L;
        this.downloadCancelled = false;
        setDownloadProgressVisible(true);
        this.binding.downloadProgress.setProgress(0);
        this.binding.tvDownloadPercent.setText("0%");
        this.binding.tvDownloadStatus.setText(AppText.t("Đang tải: ") + str);
        this.binding.tvDownloadBytes.setText("0 B / " + formatBytes(this.downloadExpectedBytes));
        this.binding.btnCancelDownload.setVisibility(0);
    }

    private void cancelDownload() {
        if (this.downloadingTxt) {
            this.downloadCancelled = true;
            if (this.ble != null && this.ble.isConnected()) {
                this.ble.send("DOWNLOAD_CANCEL");
            }
            closeDownloadStream();
            if (this.binding != null) {
                this.binding.tvDownloadStatus.setText(AppText.t("Đã hủy tải file"));
                this.binding.btnCancelDownload.setVisibility(8);
            }
            toast(AppText.t("Đã hủy tải file"));
            this.handler.postDelayed(new Runnable() { // from class: com.ssalab.logger.ui.device.DeviceFragment$$ExternalSyntheticLambda17
                @Override // java.lang.Runnable
                public final void run() {
                    DeviceFragment.this.lambda$cancelDownload$41();
                }
            }, 1500L);
        }
    }

    private void chooseDownloadLocation(int i, String str) {
        this.selectedDownloadIndex = i;
        String strSubstring = str;
        int iMax = Math.max(strSubstring.lastIndexOf(47), strSubstring.lastIndexOf(92));
        if (iMax >= 0) {
            strSubstring = strSubstring.substring(iMax + 1);
        }
        if (!strSubstring.toUpperCase(Locale.ROOT).endsWith(".TXT")) {
            strSubstring = strSubstring + ".TXT";
        }
        this.downloadFileName = strSubstring;
        Intent intent = new Intent("android.intent.action.CREATE_DOCUMENT");
        intent.addCategory("android.intent.category.OPENABLE");
        intent.setType("text/plain");
        intent.putExtra("android.intent.extra.TITLE", this.downloadFileName);
        this.createTxtLauncher.launch(intent);
    }

    private void closeDownloadStream() {
        this.downloadingTxt = false;
        if (this.downloadStream != null) {
            try {
                this.downloadStream.close();
            } catch (IOException e) {
            }
        }
        this.downloadStream = null;
    }

    /* JADX INFO: Access modifiers changed from: private */
    public void connect(ScanResult scanResult) {
        this.ble.connect(scanResult);
    }

    private View createSwitchConfirmationContent(String str) {
        View actionGifView;
        Context contextRequireContext = requireContext();
        float f = getResources().getDisplayMetrics().density;
        LinearLayout linearLayout = new LinearLayout(contextRequireContext);
        linearLayout.setOrientation(1);
        linearLayout.setGravity(1);
        linearLayout.setPadding(Math.round(f * 24.0f), Math.round(f * 12.0f), Math.round(f * 24.0f), Math.round(24.0f * f));
        String string = contextRequireContext.getSharedPreferences("collection_actions", 0).getString("gif_" + str, "");
        if (string.isEmpty() || !new File(string).isFile()) {
            ImageView imageView = new ImageView(contextRequireContext);
            imageView.setScaleType(ImageView.ScaleType.FIT_CENTER);
            AnimatedActionIcon.show(imageView, ActivityPresentation.forLabel(str).icon);
            actionGifView = imageView;
        } else {
            actionGifView = new ActionGifView(contextRequireContext, string);
        }
        actionGifView.setContentDescription(displayLabelForInternal(str));
        linearLayout.addView(actionGifView, new LinearLayout.LayoutParams(Math.round(f * 112.0f), Math.round(112.0f * f)));
        TextView textView = new TextView(contextRequireContext);
        textView.setText(getString(R.string.merged_switch_confirmed_message, displayLabelForInternal(str)));
        textView.setTextSize(16.0f);
        textView.setGravity(17);
        textView.setTextColor(ContextCompat.getColor(contextRequireContext, R.color.text_primary));
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(-1, -2);
        layoutParams.topMargin = Math.round(12.0f * f);
        linearLayout.addView(textView, layoutParams);
        return linearLayout;
    }

    private String displayLabelForInternal(String str) {
        return CollectionActions.title(requireContext(), str == null ? "Walking" : str);
    }

    private void finishDownload() {
        if (this.downloadingTxt) {
            try {
                if (this.downloadStream != null) {
                    this.downloadStream.flush();
                }
            } catch (IOException e) {
            }
            this.downloadingTxt = false;
            if (this.downloadStream != null) {
                try {
                    this.downloadStream.close();
                } catch (IOException e2) {
                }
            }
            this.downloadStream = null;
            if (this.binding != null) {
                this.binding.downloadProgress.setProgress(100);
                this.binding.tvDownloadPercent.setText("100%");
                this.binding.tvDownloadStatus.setText(AppText.t("Tải xuống hoàn tất: ") + this.downloadFileName);
                this.binding.tvDownloadBytes.setText(formatBytes(this.downloadReceivedBytes) + " / " + formatBytes(this.downloadExpectedBytes));
                this.binding.btnCancelDownload.setVisibility(8);
            }
            toast(AppText.t("Đã tải ") + this.downloadFileName + AppText.t(" về điện thoại"));
            this.handler.postDelayed(new Runnable() { // from class: com.ssalab.logger.ui.device.DeviceFragment$$ExternalSyntheticLambda10
                @Override // java.lang.Runnable
                public final void run() {
                    DeviceFragment.this.lambda$finishDownload$40();
                }
            }, 2500L);
        }
    }

    private String formatBytes(long j) {
        if (j < 1024) {
            return j + " B";
        }
        return j < 1048576 ? String.format(Locale.getDefault(), "%.1f KB", Float.valueOf(j / 1024.0f)) : String.format(Locale.getDefault(), "%.2f MB", Float.valueOf(j / 1048576.0f));
    }

    private String formatDuration(long j) {
        long jMax = Math.max(0L, j) / 1000;
        long j2 = jMax / 3600;
        long j3 = (jMax / 60) % 60;
        long j4 = jMax % 60;
        long jMax2 = (Math.max(0L, j) % 1000) / 10;
        return j2 > 0 ? String.format(Locale.getDefault(), "%02d:%02d:%02d.%02d", Long.valueOf(j2), Long.valueOf(j3), Long.valueOf(j4), Long.valueOf(jMax2)) : String.format(Locale.getDefault(), "%02d:%02d.%02d", Long.valueOf(j3), Long.valueOf(j4), Long.valueOf(jMax2));
    }

    private String installedVersion() {
        try {
            PackageInfo packageInfo = Build.VERSION.SDK_INT >= 33 ? requireContext().getPackageManager().getPackageInfo(requireContext().getPackageName(), PackageManager.PackageInfoFlags.of(0L)) : requireContext().getPackageManager().getPackageInfo(requireContext().getPackageName(), 0);
            return packageInfo.versionName + " (" + PackageInfoCompat.getLongVersionCode(packageInfo) + ")";
        } catch (Throwable th) {
            return AppText.t("Chưa xác định");
        }
    }

    private String internalLabelForDisplay(String str) {
        if (str == null) {
            return "Walking";
        }
        for (CollectionActions.Action action : CollectionActions.all(requireContext())) {
            if (str.equals(action.title()) || str.equals(action.vi) || str.equals(action.en) || str.equals(action.code)) {
                return action.code;
            }
        }
        return "";
    }

    private boolean isMergedMode() {
        return this.binding != null && this.binding.captureModeOptions.getCheckedButtonId() == R.id.captureMerged;
    }

    private boolean isValidGif(File file) {
        if (file == null || !file.exists()) {
            return false;
        }
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(file.getAbsolutePath(), options);
        return options.outWidth > 0 && options.outHeight > 0 && "image/gif".equalsIgnoreCase(options.outMimeType);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$cancelDownload$41() {
        if (this.binding != null) {
            setDownloadProgressVisible(false);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$finishDownload$40() {
        if (this.binding != null) {
            setDownloadProgressVisible(false);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$new$0(Uri uri) {
        if (uri == null) {
            return;
        }
        File fileCreateTempFile = null;
        try {
            fileCreateTempFile = File.createTempFile("action_", ".gif", requireContext().getCacheDir());
            InputStream inputStreamOpenInputStream = requireContext().getContentResolver().openInputStream(uri);
            try {
                FileOutputStream fileOutputStream = new FileOutputStream(fileCreateTempFile);
                try {
                    if (inputStreamOpenInputStream == null) {
                        throw new IOException();
                    }
                    byte[] bArr = new byte[8192];
                    long j = 0;
                    while (true) {
                        int i = inputStreamOpenInputStream.read(bArr);
                        if (i == -1) {
                            fileOutputStream.close();
                            if (inputStreamOpenInputStream != null) {
                                inputStreamOpenInputStream.close();
                            }
                            if (!isValidGif(fileCreateTempFile)) {
                                throw new IOException();
                            }
                            if (this.pendingActionGif != null) {
                                this.pendingActionGif.delete();
                            }
                            this.pendingActionGif = fileCreateTempFile;
                            if (this.gifSelectionLabel != null) {
                                this.gifSelectionLabel.setText(R.string.action_gif_selected);
                            }
                            return;
                        }
                        j += (long) i;
                        if (j > 10485760) {
                            throw new IOException();
                        }
                        fileOutputStream.write(bArr, 0, i);
                    }
                } catch (Throwable th) {
                    try {
                        fileOutputStream.close();
                    } catch (Throwable th2) {
                        th.addSuppressed(th2);
                    }
                    throw th;
                }
            } catch (Throwable th3) {
                if (inputStreamOpenInputStream != null) {
                    try {
                        inputStreamOpenInputStream.close();
                    } catch (Throwable th4) {
                        th3.addSuppressed(th4);
                    }
                }
                throw th3;
            }
        } catch (Exception e) {
            if (fileCreateTempFile != null) {
                fileCreateTempFile.delete();
            }
            toast(getString(R.string.action_gif_invalid));
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$new$1() {
        if (Boolean.TRUE.equals(AppState.get().recording().getValue())) {
            toast(AppText.t("Đã đủ thời gian thu ") + this.selectedDurationSeconds + AppText.t(" giây"));
            stopCollection();
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$new$2(ActivityResult activityResult) {
        if (activityResult.getResultCode() != -1 || activityResult.getData() == null || activityResult.getData().getData() == null) {
            this.downloadingTxt = false;
            return;
        }
        try {
            this.downloadStream = requireContext().getContentResolver().openOutputStream(activityResult.getData().getData(), "w");
            if (this.downloadStream == null) {
                throw new IOException(AppText.t("Không mở được file đích"));
            }
            this.downloadingTxt = true;
            this.downloadCancelled = false;
            this.downloadExpectedBytes = 0L;
            this.downloadReceivedBytes = 0L;
            setDownloadProgressVisible(true);
            this.binding.downloadProgress.setProgress(0);
            this.binding.tvDownloadPercent.setText("0%");
            this.binding.tvDownloadStatus.setText(AppText.t("Đang yêu cầu file ") + this.downloadFileName + "…");
            this.binding.tvDownloadBytes.setText(AppText.t("Đang chờ kích thước file"));
            this.binding.btnCancelDownload.setVisibility(0);
            toast(AppText.t("Đang tải file TXT từ ESP32…"));
            if (this.selectedDownloadIndex < 0 || !this.ble.send("DOWNLOAD," + this.selectedDownloadIndex)) {
                closeDownloadStream();
                toast(AppText.t("Không gửi được lệnh tải file"));
            }
        } catch (Exception e) {
            closeDownloadStream();
            toast(AppText.t("Không thể tạo file: ") + e.getMessage());
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$new$3(Map map) {
        boolean zEquals = true;
        Iterator it = map.values().iterator();
        while (it.hasNext()) {
            zEquals &= Boolean.TRUE.equals((Boolean) it.next());
        }
        if (zEquals) {
            this.ble.startScan();
        } else {
            toast(AppText.t("Cần quyền Bluetooth để tìm thiết bị"));
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreateView$10(View view) {
        this.binding.updateCard.setVisibility(this.binding.updateCard.getVisibility() == 0 ? 8 : 0);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreateView$11(View view) {
        openUpdates(false);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreateView$12(View view) {
        openUpdates(true);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreateView$13(View view) {
        scan();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreateView$14(View view) {
        this.ble.disconnect();
        onStatus(AppText.t("Đã ngắt kết nối"));
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreateView$15(PillSelector pillSelector, int i, boolean z) {
        if (z) {
            requireContext().getSharedPreferences("collection_ui", 0).edit().putInt("mode", i).apply();
            updateRecording(Boolean.TRUE.equals(AppState.get().recording().getValue()));
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreateView$16(View view) {
        startSelectedCollection();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreateView$17(View view) {
        stopCollection();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreateView$18(View view) {
        openTxtFileList();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreateView$19(View view) {
        requestDownloadFileList();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreateView$20(View view) {
        cancelDownload();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreateView$21(DialogInterface dialogInterface, int i) {
        if (this.ble.send("CLEAR")) {
            return;
        }
        toast(AppText.t("Không gửi được lệnh. Hãy kiểm tra kết nối."));
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreateView$22(View view) {
        if (this.ble.isConnected()) {
            new MaterialAlertDialogBuilder(requireContext()).setTitle((CharSequence) AppText.t("Xóa toàn bộ file TXT?")).setMessage((CharSequence) AppText.t("Các file trên thiết bị sẽ bị xóa. Hãy chắc chắn bạn đã tải về những file cần giữ.")).setNegativeButton((CharSequence) AppText.t("Giữ lại"), (DialogInterface.OnClickListener) null).setPositiveButton((CharSequence) AppText.t("Xóa file"), new DialogInterface.OnClickListener() { // from class: com.ssalab.logger.ui.device.DeviceFragment$$ExternalSyntheticLambda45
                @Override // android.content.DialogInterface.OnClickListener
                public final void onClick(DialogInterface dialogInterface, int i) {
                    DeviceFragment.this.lambda$onCreateView$21(dialogInterface, i);
                }
            }).show();
        } else {
            toast(AppText.t("Hãy kết nối thiết bị trước khi quản lý file"));
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreateView$4(View view) {
        showAddAction();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreateView$5(View view) {
        if (this.collectionMode) {
            UserGuide.collection(requireContext());
        } else {
            UserGuide.center(requireContext());
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreateView$6(View view) {
        if (getActivity() instanceof MainActivity) {
            ((MainActivity) getActivity()).chooseWorkspace();
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreateView$7(View view) {
        UserGuide.center(requireContext());
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreateView$8(View view) {
        UserGuide.actions(requireContext());
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onCreateView$9(View view) {
        showDeviceInformation();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onMessage$53() {
        if (this.binding != null) {
            this.binding.chartProgressContainer.setVisibility(8);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onViewCreated$23(View view) {
        this.bleRawBuffer.setLength(0);
        this.binding.tvBleRawData.setText("Chờ dữ liệu BLE...");
        this.binding.tvBleRawData.scrollTo(0, 0);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onViewCreated$24(CompoundButton compoundButton, boolean z) {
        if (getActivity() instanceof MainActivity) {
            ((MainActivity) requireActivity()).requestLanguage(z);
            this.binding.themeHint.setText(AppText.t("Ngôn ngữ được lưu; áp dụng khi phiên hoặc thao tác file kết thúc."));
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onViewCreated$25(PillSelector pillSelector, int i, boolean z) {
        int i2;
        String strT;
        if (z && (getActivity() instanceof MainActivity)) {
            if (i == R.id.themeDark) {
                i2 = 2;
            } else {
                i2 = i == R.id.themeLight ? 1 : -1;
            }
            boolean zRequestAppearance = ((MainActivity) requireActivity()).requestAppearance(i2);
            TextView textView = this.binding.themeHint;
            if (zRequestAppearance) {
                strT = AppText.t("Đã lưu lựa chọn. Giao diện sẽ đổi sau khi phiên hoặc thao tác file hiện tại kết thúc.");
            } else {
                strT = i2 == -1 ? AppText.t("Tự chuyển sáng/tối theo cài đặt của điện thoại.") : AppText.t("Lựa chọn được lưu tự động cho lần mở app tiếp theo.");
            }
            textView.setText(strT);
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onViewCreated$26(Boolean bool) {
        updateConnection(Boolean.TRUE.equals(bool));
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onViewCreated$27(String str) {
        if (this.mergedSwitchDialog != null) {
            this.mergedSwitchDialog.dismiss();
            this.mergedSwitchDialog = null;
        }
        if (this.binding == null) {
            return;
        }
        updateRecording(Boolean.TRUE.equals(AppState.get().recording().getValue()));
        if (str != null) {
            this.mergedSwitchDialog = new MaterialAlertDialogBuilder(requireContext()).setTitle(R.string.merged_switch_confirmed_title).setView(createSwitchConfirmationContent(str)).setCancelable(false).show();
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onViewCreated$28(String str) {
        if (this.binding != null) {
            this.binding.mergedStatus.setText(AppText.t(str));
            if (this.merged.isActive() && !this.merged.isAwaiting()) {
                this.selectedActionCode = this.merged.getLabel();
            }
            updateActionSelection();
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onViewCreated$29(Boolean bool) {
        updateRecording(Boolean.TRUE.equals(bool));
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onViewCreated$30(Boolean bool) {
        renderInformation();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onViewCreated$31(Long l) {
        this.binding.tvSampleCount.setText(String.valueOf(l));
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onViewCreated$32(Long l) {
        this.binding.tvDuration.setText(formatDuration(l == null ? 0L : l.longValue()));
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onViewCreated$33(Float f) {
        this.binding.tvActualHz.setText(String.format(Locale.getDefault(), "%.2f Hz", Float.valueOf(f == null ? 0.0f : f.floatValue())));
        updateSamplingHealth();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onViewCreated$34(Long l) {
        updateSamplingHealth();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onViewCreated$35(Long l) {
        updateSamplingHealth();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onViewCreated$36(Boolean bool) {
        renderBackgroundChartProgress();
        renderInformation();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onViewCreated$37(Integer num) {
        renderBackgroundChartProgress();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$onViewCreated$38(String str) {
        renderBackgroundChartProgress();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$refreshActionChoices$46(CollectionActions.Action action, View view) {
        if (this.merged.isSwitchBlocked()) {
            return;
        }
        this.selectedActionCode = action.code;
        this.binding.actionDropdown.setText((CharSequence) action.title(), false);
        if (this.merged.isActive() && !this.merged.switchLabel(action.code)) {
            this.selectedActionCode = this.merged.getLabel();
        }
        updateActionSelection();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$refreshActionChoices$47(List list, AdapterView adapterView, View view, int i, long j) {
        if (this.merged.isSwitchBlocked()) {
            return;
        }
        String str = ((CollectionActions.Action) list.get(i)).code;
        this.selectedActionCode = (!this.merged.isActive() || this.merged.switchLabel(str)) ? str : this.merged.getLabel();
        refreshActionChoices();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$showAddAction$48(View view) {
        this.actionGifLauncher.launch(new String[]{"image/gif"});
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$showAddAction$49(EditText editText, EditText editText2, EditText editText3, AlertDialog alertDialog, View view) {
        String strTrim = editText.getText().toString().trim();
        if (!CollectionActions.add(requireContext(), strTrim, editText2.getText().toString().trim(), editText3.getText().toString().trim())) {
            editText.setError(AppText.t("Mã 1–32 ký tự, bắt đầu bằng chữ; tên và mã không được trùng hoặc để trống."));
            return;
        }
        if (this.pendingActionGif != null) {
            File file = new File(requireContext().getFilesDir(), "action_gifs");
            File file2 = new File(file, strTrim + ".gif");
            if ((file.isDirectory() || file.mkdirs()) && this.pendingActionGif.renameTo(file2)) {
                requireContext().getSharedPreferences("collection_actions", 0).edit().putString("gif_" + strTrim, file2.getAbsolutePath()).apply();
                this.pendingActionGif = null;
            } else {
                toast(getString(R.string.action_gif_save_failed));
            }
        }
        this.selectedActionCode = strTrim;
        refreshActionChoices();
        alertDialog.dismiss();
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$showAddAction$50(final AlertDialog alertDialog, final EditText editText, final EditText editText2, final EditText editText3, DialogInterface dialogInterface) {
        alertDialog.getButton(-1).setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.ui.device.DeviceFragment$$ExternalSyntheticLambda18
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                DeviceFragment.this.lambda$showAddAction$49(editText, editText2, editText3, alertDialog, view);
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$showAddAction$51(DialogInterface dialogInterface) {
        this.gifSelectionLabel = null;
        if (this.pendingActionGif != null) {
            this.pendingActionGif.delete();
            this.pendingActionGif = null;
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$showDownloadFilePicker$39(ArrayList arrayList, ArrayList arrayList2, DialogInterface dialogInterface, int i) {
        chooseDownloadLocation(((Integer) arrayList.get(i)).intValue(), (String) arrayList2.get(i));
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$showTxtDialog$42(View view) {
        if (this.waitingTxtList) {
            this.txtBuffer.setLength(0);
            updateTxtDialog(AppText.t("Đang tải lại danh sách file…"));
            this.ble.send("LOAD");
        } else {
            this.waitingTxtFile = true;
            this.txtBuffer.setLength(0);
            updateTxtDialog(AppText.t("Đang tải lại file gần nhất…"));
            this.ble.send("FILE,0");
        }
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$showTxtDialog$43(DialogInterface dialogInterface) {
        this.txtDialog.getButton(-1).setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.ui.device.DeviceFragment$$ExternalSyntheticLambda50
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                DeviceFragment.this.lambda$showTxtDialog$42(view);
            }
        });
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$showTxtDialog$44(DialogInterface dialogInterface) {
        this.waitingTxtFile = false;
        this.waitingTxtList = false;
        this.txtDialogContent = null;
        this.txtDialog = null;
        this.txtBuffer.setLength(0);
    }

    /* JADX INFO: Access modifiers changed from: private */
    public /* synthetic */ void lambda$updateBleRawDataView$52(String str) {
        Layout layout;
        int iIndexOf;
        if (this.binding == null) {
            return;
        }
        if (this.bleRawBuffer.length() > 4000 && (iIndexOf = this.bleRawBuffer.indexOf("\n")) >= 0) {
            this.bleRawBuffer.delete(0, iIndexOf + 1);
        }
        if (this.bleRawBuffer.length() > 0) {
            this.bleRawBuffer.append("\n");
        }
        this.bleRawBuffer.append(str);
        this.binding.tvBleRawData.setText(this.bleRawBuffer.toString());
        if (this.binding.chkAutoScroll == null || !this.binding.chkAutoScroll.isChecked() || (layout = this.binding.tvBleRawData.getLayout()) == null) {
            return;
        }
        int lineTop = layout.getLineTop(this.binding.tvBleRawData.getLineCount()) - this.binding.tvBleRawData.getHeight();
        if (lineTop > 0) {
            this.binding.tvBleRawData.scrollTo(0, lineTop);
        } else {
            this.binding.tvBleRawData.scrollTo(0, 0);
        }
    }

    private void openTxtFileList() {
        if (!this.ble.isConnected()) {
            toast(AppText.t("Hãy kết nối thiết bị trong Cài đặt trước"));
            return;
        }
        this.waitingTxtList = true;
        this.waitingTxtFile = false;
        this.txtBuffer.setLength(0);
        showTxtDialog(AppText.t("Danh sách file TXT"), AppText.t("Đang đọc danh sách file trên thẻ SD…"));
        if (this.ble.send("LOAD")) {
            return;
        }
        this.waitingTxtList = false;
        updateTxtDialog(AppText.t("Không gửi được lệnh tải danh sách file."));
    }

    private void openUpdates(boolean z) {
        if (isFileOperationActive() || this.merged.isBusy() || Boolean.TRUE.equals(AppState.get().recording().getValue()) || Boolean.TRUE.equals(AppState.get().recognizing().getValue()) || Boolean.TRUE.equals(AppState.get().chartPreparing().getValue())) {
            toast(AppText.t("Hãy dừng phiên và chờ thao tác file hoàn tất trước khi cập nhật"));
        } else {
            Toast.makeText(requireContext(), "Tính năng cập nhật đã bị vô hiệu hóa.", 0).show();
        }
    }

    private int parseDurationSeconds(String str) {
        if (str == null) {
            return 60;
        }
        String lowerCase = str.trim().toLowerCase(Locale.ROOT);
        try {
            int i = Integer.parseInt(lowerCase.replaceAll("[^0-9]", ""));
            if (!lowerCase.contains("phút") && !lowerCase.contains("min")) {
                return Math.max(10, i);
            }
            return Math.max(1, i) * 60;
        } catch (Exception e) {
            return 60;
        }
    }

    private void parseSamplingStatus(String str, boolean z) {
        String[] strArrSplit = str.split(",");
        if (strArrSplit.length < 2) {
            return;
        }
        try {
            AppState.get().setSampleCount(Long.parseLong(strArrSplit[1].trim()));
        } catch (NumberFormatException e) {
        }
        if (strArrSplit.length >= 3) {
            try {
                AppState.get().setDeviceElapsedMs(Long.parseLong(strArrSplit[2].trim()));
            } catch (NumberFormatException e2) {
            }
        }
        if (strArrSplit.length >= 4) {
            try {
                AppState.get().setActualSampleRateHz(Float.parseFloat(strArrSplit[3].trim()));
            } catch (NumberFormatException e3) {
            }
        }
        if (strArrSplit.length >= 5) {
            try {
                AppState.get().setMissedSamples(Long.parseLong(strArrSplit[4].trim()));
            } catch (NumberFormatException e4) {
            }
        }
        if (strArrSplit.length >= 6) {
            try {
                AppState.get().setDuplicateSamples(Long.parseLong(strArrSplit[5].trim()));
            } catch (NumberFormatException e5) {
            }
        }
        if (strArrSplit.length >= 7) {
            try {
                AppState.get().setTargetSampleRateHz(Integer.parseInt(strArrSplit[6].trim()));
            } catch (NumberFormatException e6) {
            }
        }
        if (z) {
            String strTrim = strArrSplit[0].trim();
            if (this.merged != null && (this.merged.isBusy() || "dataset all.txt".equals(AppState.get().fileName().getValue()))) {
                this.binding.tvCollectionState.setText(this.merged.status.getValue());
                return;
            }
            saveCollectionSession();
            AppState.get().setRecording(false);
            AppState.get().setRecognizing(false);
            AppState.get().setAction(strTrim);
            this.handler.removeCallbacks(this.timer);
            showSamplingSummary();
            showLastCollectionResult(strTrim);
            AppState.get().setLockedLabel("");
        }
    }

    /* JADX WARN: Multi-variable type inference failed */
    /* JADX WARN: Type inference failed for: r11v3, types: [android.view.View, android.widget.LinearLayout] */
    /* JADX WARN: Type inference failed for: r13v10, types: [android.widget.ImageView] */
    /* JADX WARN: Type inference failed for: r13v11, types: [android.view.View] */
    /* JADX WARN: Type inference failed for: r13v14, types: [com.ssalab.logger.ui.ActionGifView] */
    /* JADX WARN: Type inference failed for: r6v10, types: [android.widget.GridLayout] */
    /* JADX WARN: Type inference failed for: r7v0, types: [android.view.View, com.google.android.material.card.MaterialCardView] */
    /* JADX WARN: Type inference failed for: r9v17, types: [android.view.View, android.widget.FrameLayout] */
    private void refreshActionChoices() {
        View iconView;
        final List<CollectionActions.Action> listAll = CollectionActions.all(requireContext());
        ArrayList arrayList = new ArrayList();
        this.binding.actionChoices.removeAllViews();
        this.binding.actionChoices.setColumnCount(4);
        Iterator<CollectionActions.Action> it = listAll.iterator();
        while (it.hasNext()) {
            final CollectionActions.Action next = it.next();
            arrayList.add(next.title());
            float f = getResources().getDisplayMetrics().density;
            MaterialCardView materialCardView = new MaterialCardView(requireContext());
            GridLayout.LayoutParams layoutParams = new GridLayout.LayoutParams();
            layoutParams.width = 0;
            layoutParams.height = Math.round(44.0f * f);
            layoutParams.columnSpec = GridLayout.spec(Integer.MIN_VALUE, 1.0f);
            layoutParams.setMargins(Math.round(f * 2.0f), Math.round(f * 2.0f), Math.round(f * 2.0f), Math.round(2.0f * f));
            materialCardView.setLayoutParams(layoutParams);
            materialCardView.setRadius(6.0f * f);
            materialCardView.setCardElevation(0.0f);
            materialCardView.setTag(next.code);
            materialCardView.setClickable(true);
            materialCardView.setFocusable(true);
            materialCardView.setContentDescription(next.title());
            LinearLayout linearLayout = new LinearLayout(requireContext());
            linearLayout.setOrientation(1);
            linearLayout.setGravity(17);
            linearLayout.setPadding(Math.round(f * 1.0f), Math.round(f * 1.0f), Math.round(f * 1.0f), Math.round(f * 1.0f));
            String string = requireContext().getSharedPreferences("collection_actions", 0).getString("gif_" + next.code, "");
            if (string.isEmpty() || !new File(string).isFile()) {
                ImageView imageView = new ImageView(requireContext());
                imageView.setScaleType(ImageView.ScaleType.FIT_CENTER);
                AnimatedActionIcon.show(imageView, ActivityPresentation.forLabel(next.code).icon);
                iconView = imageView;
            } else {
                iconView = new ActionGifView(requireContext(), string);
            }
            linearLayout.addView(iconView, new LinearLayout.LayoutParams(-1, Math.round(f * 20.0f)));
            TextView textView = new TextView(requireContext());
            textView.setTag("actionTitle");
            textView.setText(next.title());
            textView.setTextSize(10.0f);
            textView.setTypeface(null, 1);
            textView.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_primary));
            textView.setGravity(17);
            textView.setMaxLines(2);
            textView.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams layoutParams2 = new LinearLayout.LayoutParams(-1, Math.round(20.0f * f));
            layoutParams2.gravity = 17;
            linearLayout.addView(textView, layoutParams2);
            FrameLayout frameLayout = new FrameLayout(requireContext());
            frameLayout.addView(linearLayout, new FrameLayout.LayoutParams(-1, -1));
            TextView textView2 = new TextView(requireContext());
            textView2.setTag("selectionMark");
            textView2.setText("✓");
            textView2.setTextSize(8.0f);
            textView2.setGravity(17);
            Iterator<CollectionActions.Action> it2 = it;
            textView2.setTextColor(ContextCompat.getColor(requireContext(), R.color.on_primary));
            textView2.setBackgroundResource(R.drawable.bg_collection_check);
            textView2.setImportantForAccessibility(2);
            FrameLayout.LayoutParams layoutParams3 = new FrameLayout.LayoutParams(Math.round(f * 12.0f), Math.round(f * 12.0f), 8388661);
            layoutParams3.setMargins(0, Math.round(f * 1.0f), Math.round(f * 1.0f), 0);
            frameLayout.addView(textView2, layoutParams3);
            materialCardView.addView(frameLayout);
            materialCardView.setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.ui.device.DeviceFragment$$ExternalSyntheticLambda48
                @Override // android.view.View.OnClickListener
                public final void onClick(View view) {
                    DeviceFragment.this.lambda$refreshActionChoices$46(next, view);
                }
            });
            this.binding.actionChoices.addView(materialCardView);
            it = it2;
        }
        updateActionSelection();
        this.binding.actionDropdown.setAdapter(new ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line, arrayList));
        this.binding.actionDropdown.setText((CharSequence) displayLabelForInternal(this.selectedActionCode), false);
        this.binding.actionDropdown.setOnItemClickListener(new AdapterView.OnItemClickListener() { // from class: com.ssalab.logger.ui.device.DeviceFragment$$ExternalSyntheticLambda49
            @Override // android.widget.AdapterView.OnItemClickListener
            public final void onItemClick(AdapterView adapterView, View view, int i, long j) {
                DeviceFragment.this.lambda$refreshActionChoices$47(listAll, adapterView, view, i, j);
            }
        });
    }

    private void renderBackgroundChartProgress() {
        if (this.binding == null) {
            return;
        }
        AppState appState = AppState.get();
        Boolean value = appState.chartPreparing().getValue();
        Integer value2 = appState.chartProgress().getValue();
        String value3 = appState.chartProgressStatus().getValue();
        int iMax = value2 == null ? 0 : Math.max(0, Math.min(100, value2.intValue()));
        boolean z = Boolean.TRUE.equals(value) || iMax > 0;
        this.binding.chartProgressContainer.setVisibility(z ? 0 : 8);
        if (z) {
            this.binding.chartProgress.setProgressCompat(iMax, true);
            this.binding.tvChartProgressPercent.setText(iMax + "%");
            this.binding.tvChartProgressStatus.setText((value3 == null || value3.trim().isEmpty()) ? AppText.t("Đang chuẩn bị biểu đồ…") : value3);
        }
    }

    private void renderInformation() {
        if (this.binding == null || this.ble == null) {
            return;
        }
        AppState appState = AppState.get();
        boolean zEquals = Boolean.TRUE.equals(appState.connected().getValue());
        String savedDeviceName = this.ble.getSavedDeviceName();
        boolean z = !this.ble.getSavedDeviceAddress().trim().isEmpty();
        this.binding.tvAboutDeviceName.setText((!z || savedDeviceName == null || savedDeviceName.trim().isEmpty()) ? AppText.t("Chưa chọn thiết bị") : savedDeviceName);
        String strT;
        if (zEquals) {
            strT = AppText.t("Đã kết nối");
        } else if (z) {
            strT = AppText.t("Đã lưu · Chưa kết nối");
        } else {
            strT = AppText.t("Chưa kết nối");
        }
        this.binding.tvAboutDeviceConnection.setText(strT);
        this.binding.tvAboutDeviceConnection.setTextColor(ContextCompat.getColor(requireContext(), zEquals ? R.color.primary : R.color.text_secondary));
        String strT2;
        if (!zEquals) {
            strT2 = AppText.t("Chưa kết nối");
        } else if (Boolean.TRUE.equals(appState.recording().getValue())) {
            strT2 = AppText.t("Đang thu dữ liệu");
        } else if (Boolean.TRUE.equals(appState.recognizing().getValue())) {
            strT2 = AppText.t("Đang nhận diện");
        } else if (Boolean.TRUE.equals(appState.chartPreparing().getValue())) {
            strT2 = AppText.t("Đang xử lý dữ liệu");
        } else {
            strT2 = AppText.t("Sẵn sàng");
        }
        this.binding.tvInfoOperation.setText(strT2);
    }

    private void renderScreenMode() {
        if (this.binding == null) {
            return;
        }
        this.binding.screenTitle.setText(AppText.t(this.collectionMode ? "Thu dữ liệu" : "Cài đặt"));
        this.binding.screenSubtitle.setText(AppText.t(this.collectionMode ? "Chọn hành động và quản lý phiên thu" : "Giao diện, Bluetooth và quản lý thiết bị"));
        this.binding.collectionSection.setVisibility(this.collectionMode ? 0 : 8);
        this.binding.stickyBottomBar.setVisibility(this.collectionMode ? 0 : 8);
        this.binding.deviceIdentity.setVisibility(this.collectionMode ? 8 : 0);
        this.binding.deviceStatus.setVisibility(this.collectionMode ? 8 : 0);
        this.binding.bluetoothCard.setVisibility(this.collectionMode ? 8 : 0);
        this.binding.filesCard.setVisibility(this.collectionMode ? 8 : 0);
        this.binding.appearanceCard.setVisibility(this.collectionMode ? 8 : 0);
        this.binding.authorFooter.setVisibility(this.collectionMode ? 8 : 0);
        this.binding.updateCard.setVisibility(8);
        this.binding.informationSection.setVisibility(this.collectionMode ? 8 : 0);
        this.binding.aboutDeviceSection.setVisibility(this.collectionMode ? 8 : 0);
        this.binding.aboutAppSection.setVisibility(this.collectionMode ? 8 : 0);
    }

    private void requestDownloadFileList() {
        if (!this.ble.isConnected()) {
            toast(AppText.t("Hãy kết nối thiết bị trong Cài đặt trước"));
            return;
        }
        if (Boolean.TRUE.equals(AppState.get().recording().getValue())) {
            toast(AppText.t("Hãy dừng thu trước khi tải file"));
            return;
        }
        this.waitingDownloadList = true;
        this.downloadListBuffer.setLength(0);
        if (this.ble.send("LOAD")) {
            toast(AppText.t("Đang đọc danh sách file TXT…"));
        } else {
            this.waitingDownloadList = false;
            toast(AppText.t("Không gửi được lệnh đọc danh sách file"));
        }
    }

    private void saveCollectionSession() {
        if (this.localStore == null) {
            return;
        }
        HistoryItem historyItem = new HistoryItem();
        historyItem.label = this.lockedLabel.isEmpty() ? AppState.get().getLockedLabelValue() : this.lockedLabel;
        long collectionStartEpochMs = AppState.get().getCollectionStartEpochMs();
        long jCurrentTimeMillis = System.currentTimeMillis();
        SimpleDateFormat simpleDateFormat = new SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault());
        historyItem.startTime = collectionStartEpochMs > 0 ? simpleDateFormat.format(new Date(collectionStartEpochMs)) : "—";
        historyItem.endTime = simpleDateFormat.format(new Date(jCurrentTimeMillis));
        historyItem.samples = valueOf(AppState.get().sampleCount().getValue());
        String value = this.lastRecordingRemoteFile;
        if (value == null || value.trim().isEmpty()) {
            value = AppState.get().fileName().getValue();
        }
        historyItem.fileName = (value == null || value.trim().isEmpty()) ? historyItem.label + ".TXT" : value.trim();
        historyItem.targetHz = AppState.get().getTargetSampleRateHzValue();
        historyItem.actualHz = AppState.get().actualSampleRateHz().getValue() == null ? 0.0f : AppState.get().actualSampleRateHz().getValue().floatValue();
        historyItem.missedSamples = valueOf(AppState.get().missedSamples().getValue());
        historyItem.duplicateSamples = valueOf(AppState.get().duplicateSamples().getValue());
        if (historyItem.fileName.toLowerCase(Locale.ROOT).endsWith("dataset all.txt")) {
            return;
        }
        this.localStore.addCollection(historyItem);
    }

    private void scan() {
        ArrayList arrayList = new ArrayList();
        if (Build.VERSION.SDK_INT >= 31) {
            if (requireContext().checkSelfPermission("android.permission.BLUETOOTH_SCAN") != 0) {
                arrayList.add("android.permission.BLUETOOTH_SCAN");
            }
            if (requireContext().checkSelfPermission("android.permission.BLUETOOTH_CONNECT") != 0) {
                arrayList.add("android.permission.BLUETOOTH_CONNECT");
            }
        }
        if (requireContext().checkSelfPermission("android.permission.ACCESS_FINE_LOCATION") != 0) {
            arrayList.add("android.permission.ACCESS_FINE_LOCATION");
        }
        if (arrayList.isEmpty()) {
            this.ble.startScan();
        } else {
            this.permissionLauncher.launch((String[]) arrayList.toArray(new String[0]));
        }
    }

    private void setChartProgress(int i, String str) {
        if (this.binding == null) {
            return;
        }
        int iMax = Math.max(0, Math.min(100, i));
        this.binding.chartProgressContainer.setVisibility(0);
        this.binding.chartProgress.setProgressCompat(iMax, true);
        this.binding.tvChartProgressPercent.setText(iMax + "%");
        this.binding.tvChartProgressStatus.setText(str);
    }

    private void setDownloadProgressVisible(boolean z) {
        if (this.binding == null) {
            return;
        }
        this.binding.downloadProgressContainer.setVisibility(z ? 0 : 8);
    }

    private void showAddAction() {
        LinearLayout linearLayout = new LinearLayout(requireContext());
        linearLayout.setOrientation(1);
        int iRound = Math.round(getResources().getDisplayMetrics().density * 20.0f);
        linearLayout.setPadding(iRound, 0, iRound, 0);
        final EditText editText = new EditText(requireContext());
        editText.setHint(AppText.t("Mã hành động (ví dụ: Cycling)"));
        editText.setInputType(524289);
        final EditText editText2 = new EditText(requireContext());
        editText2.setHint(AppText.t("Tên tiếng Việt"));
        final EditText editText3 = new EditText(requireContext());
        editText3.setHint(AppText.t("Tên tiếng Anh"));
        editText.setSingleLine(true);
        editText2.setSingleLine(true);
        editText3.setSingleLine(true);
        linearLayout.addView(editText);
        linearLayout.addView(editText2);
        linearLayout.addView(editText3);
        if (this.pendingActionGif != null) {
            this.pendingActionGif.delete();
            this.pendingActionGif = null;
        }
        MaterialButton materialButton = new MaterialButton(requireContext());
        materialButton.setText(R.string.action_gif_pick);
        materialButton.setAllCaps(false);
        this.gifSelectionLabel = new TextView(requireContext());
        this.gifSelectionLabel.setText(R.string.action_gif_optional);
        linearLayout.addView(materialButton);
        linearLayout.addView(this.gifSelectionLabel);
        materialButton.setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.ui.device.DeviceFragment$$ExternalSyntheticLambda12
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                DeviceFragment.this.lambda$showAddAction$48(view);
            }
        });
        final AlertDialog alertDialogCreate = new MaterialAlertDialogBuilder(requireContext()).setTitle((CharSequence) AppText.t("Thêm hành động mới")).setView((View) linearLayout).setNegativeButton((CharSequence) AppText.t("Hủy"), (DialogInterface.OnClickListener) null).setPositiveButton((CharSequence) AppText.t("Lưu"), (DialogInterface.OnClickListener) null).create();
        alertDialogCreate.setOnShowListener(new DialogInterface.OnShowListener() { // from class: com.ssalab.logger.ui.device.DeviceFragment$$ExternalSyntheticLambda13
            @Override // android.content.DialogInterface.OnShowListener
            public final void onShow(DialogInterface dialogInterface) {
                DeviceFragment.this.lambda$showAddAction$50(alertDialogCreate, editText, editText2, editText3, dialogInterface);
            }
        });
        alertDialogCreate.setOnDismissListener(new DialogInterface.OnDismissListener() { // from class: com.ssalab.logger.ui.device.DeviceFragment$$ExternalSyntheticLambda14
            @Override // android.content.DialogInterface.OnDismissListener
            public final void onDismiss(DialogInterface dialogInterface) {
                DeviceFragment.this.lambda$showAddAction$51(dialogInterface);
            }
        });
        alertDialogCreate.show();
    }

    private void showDeviceInformation() {
        boolean zEquals = Boolean.TRUE.equals(AppState.get().connected().getValue());
        String savedDeviceAddress = this.ble.getSavedDeviceAddress();
        UserGuide.information(requireContext(), AppText.t("Về thiết bị"), AppText.t("Tên thiết bị\n") + (savedDeviceAddress.trim().isEmpty() ? AppText.t("Chưa chọn thiết bị") : this.ble.getSavedDeviceName()) + "\n\n" + AppText.t("Kết nối\n") + AppText.t(zEquals ? "Đã kết nối và sẵn sàng nhận dữ liệu" : "Chưa kết nối") + "\n\n" + AppText.t("Địa chỉ Bluetooth đã lưu\n") + (savedDeviceAddress.trim().isEmpty() ? AppText.t("Chưa có") : savedDeviceAddress) + "\n\n" + AppText.t("Loại kết nối\nBluetooth Low Energy (BLE)\n\n") + AppText.t("Phiên bản thiết bị\n") + ((Object) this.binding.tvDeviceVersion.getText()) + "\n\n" + AppText.t("Dữ liệu hỗ trợ\nGia tốc, con quay và kết quả nhận diện từ thiết bị đeo."));
    }

    private void showDownloadFilePicker(String str) {
        String[] strArrSplit = str.split("\\r?\\n");
        final ArrayList arrayList = new ArrayList();
        final ArrayList arrayList2 = new ArrayList();
        for (String str2 : strArrSplit) {
            String strTrim = str2.trim();
            if (!strTrim.isEmpty() && !strTrim.matches("\\d+\\s+Files?")) {
                Matcher matcher = Pattern.compile("^(\\d+)\\s+(.+?\\.TXT)(?:\\s+\\d+)?$", 2).matcher(strTrim);
                if (matcher.find() && matcher.group(1) != null && matcher.group(2) != null) {
                    arrayList2.add(Integer.valueOf(Integer.parseInt(matcher.group(1))));
                    arrayList.add(matcher.group(2));
                }
            }
        }
        if (arrayList.isEmpty()) {
            toast(AppText.t("Không tìm thấy file TXT trên thẻ SD"));
        } else {
            new AlertDialog.Builder(requireContext()).setTitle(AppText.t("Chọn file TXT để tải")).setItems((CharSequence[]) arrayList.toArray(new String[0]), new DialogInterface.OnClickListener() { // from class: com.ssalab.logger.ui.device.DeviceFragment$$ExternalSyntheticLambda47
                @Override // android.content.DialogInterface.OnClickListener
                public final void onClick(DialogInterface dialogInterface, int i) {
                    DeviceFragment.this.lambda$showDownloadFilePicker$39(arrayList2, arrayList, dialogInterface, i);
                }
            }).setNegativeButton(AppText.t("Hủy"), (DialogInterface.OnClickListener) null).show();
        }
    }

    private void showLastCollectionResult(String str) {
        if (this.binding == null) {
            return;
        }
        Long value = AppState.get().deviceElapsedMs().getValue();
        Long value2 = AppState.get().sampleCount().getValue();
        Float value3 = AppState.get().actualSampleRateHz().getValue();
        String value4 = AppState.get().fileName().getValue();
        this.binding.cardLastCollection.setVisibility(0);
        this.binding.tvLastCollectionLabel.setText(AppText.t("Trạng thái: ") + str);
        this.binding.tvLastCollectionDuration.setText(AppText.t("Thời gian: ") + formatDuration(value == null ? 0L : value.longValue()));
        this.binding.tvLastCollectionSamples.setText(AppText.t("Số mẫu: ") + (value2 != null ? value2.longValue() : 0L));
        this.binding.tvLastCollectionHz.setText(String.format(Locale.getDefault(), AppText.t("Tần số thực tế: %.2f Hz"), Float.valueOf(value3 == null ? 0.0f : value3.floatValue())));
        this.binding.tvLastCollectionFile.setText("File: " + (value4 == null ? "—" : value4));
    }

    private void showSamplingSummary() {
        if (isAdded()) {
            new AlertDialog.Builder(requireContext()).setTitle(AppText.t("Kết quả kiểm chứng thu dữ liệu")).setMessage(AppText.t("Trạng thái: ") + (this.lockedLabel.isEmpty() ? AppState.get().getLockedLabelValue() : this.lockedLabel) + "\n" + AppText.t("Tần số cài đặt: ") + AppState.get().getTargetSampleRateHzValue() + " Hz\n" + AppText.t("Thời gian: ") + formatDuration(valueOf(AppState.get().deviceElapsedMs().getValue())) + "\n" + AppText.t("Số mẫu thực tế: ") + valueOf(AppState.get().sampleCount().getValue()) + "\n" + String.format(Locale.getDefault(), AppText.t("Tần số thực tế: %.2f Hz"), Float.valueOf(AppState.get().actualSampleRateHz().getValue() == null ? 0.0f : AppState.get().actualSampleRateHz().getValue().floatValue()))).setPositiveButton(AppText.t("Đóng"), (DialogInterface.OnClickListener) null).show();
        }
    }

    private void showTxtDialog(String str, String str2) {
        if (this.txtDialog != null) {
            this.txtDialog.dismiss();
        }
        int iRound = Math.round(getResources().getDisplayMetrics().density * 20.0f);
        this.txtDialogContent = new TextView(requireContext());
        this.txtDialogContent.setText(str2);
        this.txtDialogContent.setTextIsSelectable(true);
        this.txtDialogContent.setTextSize(13.0f);
        this.txtDialogContent.setTypeface(Typeface.MONOSPACE);
        this.txtDialogContent.setPadding(iRound, iRound, iRound, iRound);
        ScrollView scrollView = new ScrollView(requireContext());
        scrollView.setFillViewport(true);
        scrollView.addView(this.txtDialogContent, new FrameLayout.LayoutParams(-1, -2));
        this.txtDialog = new AlertDialog.Builder(requireContext()).setTitle(str).setView(scrollView).setNegativeButton(AppText.t("Đóng"), (DialogInterface.OnClickListener) null).setPositiveButton(AppText.t("Tải lại"), (DialogInterface.OnClickListener) null).create();
        this.txtDialog.setOnShowListener(new DialogInterface.OnShowListener() { // from class: com.ssalab.logger.ui.device.DeviceFragment$$ExternalSyntheticLambda19
            @Override // android.content.DialogInterface.OnShowListener
            public final void onShow(DialogInterface dialogInterface) {
                DeviceFragment.this.lambda$showTxtDialog$43(dialogInterface);
            }
        });
        this.txtDialog.setOnDismissListener(new DialogInterface.OnDismissListener() { // from class: com.ssalab.logger.ui.device.DeviceFragment$$ExternalSyntheticLambda20
            @Override // android.content.DialogInterface.OnDismissListener
            public final void onDismiss(DialogInterface dialogInterface) {
                DeviceFragment.this.lambda$showTxtDialog$44(dialogInterface);
            }
        });
        this.txtDialog.show();
        if (this.txtDialog.getWindow() != null) {
            this.txtDialog.getWindow().setLayout(Math.min(getResources().getDisplayMetrics().widthPixels - iRound, Math.round(getResources().getDisplayMetrics().density * 620.0f)), Math.round(getResources().getDisplayMetrics().heightPixels * 0.75f));
        }
    }

    private void startCollection(String str, int i) {
        if (!CollectionActions.contains(requireContext(), str)) {
            toast(AppText.t("Hãy chọn một hoạt động trong danh sách thu dữ liệu"));
            return;
        }
        if (!this.ble.isConnected()) {
            toast(AppText.t("Hãy kết nối thiết bị trong Cài đặt trước"));
            return;
        }
        this.lockedLabel = str;
        this.lockedFrequencyHz = i != 50 ? 100 : 50;
        this.lastRecordingRemoteFile = "";
        AppState.get().setLockedLabel(str);
        AppState.get().setTargetSampleRateHz(this.lockedFrequencyHz);
        AppState.get().setAction(str);
        AppState.get().setFileName(str + ".TXT");
        AppState.get().setCollectionStartEpochMs(System.currentTimeMillis());
        AppState.get().resetSamplingDiagnostics();
        if (this.ble.send("START," + str + "," + this.lockedFrequencyHz)) {
            AppState.get().setRecording(true);
            AppState.get().setRecognizing(false);
            this.handler.removeCallbacks(this.timer);
            this.handler.post(this.timer);
            this.handler.removeCallbacks(this.autoStopRunnable);
            this.handler.postDelayed(this.autoStopRunnable, ((long) this.selectedDurationSeconds) * 1000);
            this.binding.cardLastCollection.setVisibility(8);
            this.binding.chartProgressContainer.setVisibility(8);
            toast(AppText.t("Bắt đầu thu ") + str + " • " + this.lockedFrequencyHz + " Hz • " + this.selectedDurationSeconds + AppText.t(" giây"));
        }
    }

    private void startSelectedCollection() {
        if (Boolean.TRUE.equals(AppState.get().recognizing().getValue())) {
            toast(AppText.t("Hãy dừng nhận diện ở Tổng quan trước khi thu dữ liệu"));
            return;
        }
        if (!this.ble.isConnected()) {
            toast(AppText.t("Hãy kết nối thiết bị trong Cài đặt trước"));
            return;
        }
        String str = this.selectedActionCode;
        int i = (this.binding.frequencyDropdown.getText() == null ? "100 Hz" : this.binding.frequencyDropdown.getText().toString()).startsWith("50") ? 50 : 100;
        this.binding.durationMinutesField.setError(null);
        this.binding.durationSecondsField.setError(null);
        try {
            this.selectedDurationSeconds = CollectionDuration.parse(((Editable) Objects.requireNonNull(this.binding.durationMinutes.getText())).toString(), ((Editable) Objects.requireNonNull(this.binding.durationSeconds.getText())).toString());
            if (!isMergedMode() && !this.merged.isActive()) {
                startCollection(str, i);
                return;
            }
            if (this.merged.isActive()) {
                this.merged.switchLabel(str);
            } else if (Boolean.TRUE.equals(AppState.get().recording().getValue())) {
                toast(AppText.t("Hãy dừng phiên thu riêng trước"));
                return;
            } else if (this.merged.start(str, i)) {
                this.handler.removeCallbacks(this.autoStopRunnable);
                this.handler.postDelayed(this.autoStopRunnable, ((long) this.selectedDurationSeconds) * 1000);
            } else {
                toast(AppText.t("Chưa bắt đầu được thu gộp; kiểm tra kết nối và tư thế"));
            }
            updateRecording(Boolean.TRUE.equals(AppState.get().recording().getValue()));
        } catch (IllegalArgumentException e) {
            this.binding.durationSecondsField.setError(getString(R.string.collection_duration_error));
            this.binding.durationSeconds.requestFocus();
        }
    }

    private void stopCollection() {
        if (this.merged != null && this.merged.isActive()) {
            this.merged.finish();
            this.handler.removeCallbacks(this.timer);
            this.handler.removeCallbacks(this.autoStopRunnable);
        } else {
            if (this.ble.send("STOP")) {
                AppState.get().setRecording(false);
                AppState.get().setRecognizing(false);
                AppState.get().setLockedLabel("");
            }
            this.handler.removeCallbacks(this.timer);
            this.handler.removeCallbacks(this.autoStopRunnable);
        }
    }

    private void toast(String str) {
        Toast.makeText(requireContext(), str, 0).show();
    }

    private void updateActionSelection() {
        this.binding.selectedActionSummary.setText(getString(R.string.collection_selected_action, displayLabelForInternal(this.selectedActionCode)));
        if (this.merged != null) {
            updateRecording(Boolean.TRUE.equals(AppState.get().recording().getValue()));
        }
        for (int i = 0; i < this.binding.actionChoices.getChildCount(); i++) {
            MaterialCardView materialCardView = (MaterialCardView) this.binding.actionChoices.getChildAt(i);
            boolean zEquals = this.selectedActionCode.equals(materialCardView.getTag());
            materialCardView.setStrokeWidth(Math.round((zEquals ? 2 : 1) * getResources().getDisplayMetrics().density));
            materialCardView.setStrokeColor(ContextCompat.getColor(requireContext(), zEquals ? R.color.primary : R.color.glass_stroke));
            materialCardView.setCardBackgroundColor(ContextCompat.getColor(requireContext(), zEquals ? R.color.collection_selected : R.color.glass_surface));
            materialCardView.setSelected(zEquals);
            View viewFindViewWithTag = materialCardView.findViewWithTag("selectionMark");
            if (viewFindViewWithTag != null) {
                viewFindViewWithTag.setVisibility(zEquals ? 0 : 8);
            }
            TextView textView = (TextView) materialCardView.findViewWithTag("actionTitle");
            if (textView != null) {
                textView.setTypeface(null, zEquals ? 1 : 0);
                textView.setTextColor(ContextCompat.getColor(requireContext(), zEquals ? R.color.primary : R.color.text_primary));
            }
            materialCardView.setContentDescription((zEquals ? getString(R.string.action_selected_prefix) : "") + displayLabelForInternal((String) materialCardView.getTag()));
        }
    }

    private void updateBleRawDataView(String str) {
        if (this.binding == null || str == null) {
            return;
        }
        final String strTrim = str.trim();
        if (strTrim.isEmpty()) {
            return;
        }
        this.binding.tvBleRawData.post(new Runnable() { // from class: com.ssalab.logger.ui.device.DeviceFragment$$ExternalSyntheticLambda46
            @Override // java.lang.Runnable
            public final void run() {
                DeviceFragment.this.lambda$updateBleRawDataView$52(strTrim);
            }
        });
    }

    private void updateConnection(boolean z) {
        if (this.binding == null) {
            return;
        }
        this.binding.tvConnection.setText(AppText.t(z ? "Đã kết nối BLE" : "Chưa kết nối"));
        this.binding.tvBleSignal.setText(AppText.t(z ? "Đã kết nối" : "Chưa có dữ liệu"));
        this.binding.btnDisconnect.setEnabled(z);
        renderInformation();
    }

    private void updateDownloadProgress() {
        if (this.binding == null) {
            return;
        }
        int iMin = this.downloadExpectedBytes > 0 ? (int) Math.min(100L, (this.downloadReceivedBytes * 100) / this.downloadExpectedBytes) : 0;
        this.binding.downloadProgress.setProgress(iMin);
        this.binding.tvDownloadPercent.setText(iMin + "%");
        this.binding.tvDownloadBytes.setText(formatBytes(this.downloadReceivedBytes) + " / " + formatBytes(this.downloadExpectedBytes));
    }

    private void updateLastResponseTime() {
        long jElapsedRealtime = SystemClock.elapsedRealtime();
        if (this.binding == null || jElapsedRealtime - this.lastResponseUiAt < 1000) {
            return;
        }
        this.lastResponseUiAt = jElapsedRealtime;
        this.binding.tvLastResponse.setText(this.clockFormat.format(new Date()));
    }

    /* JADX WARN: Code duplicated, block: B:138:0x029a  */
    private void updateRecording(boolean z) {
        String value;
        String strT;
        if (this.binding == null) {
            return;
        }
        boolean z2 = this.merged != null && (isMergedMode() || this.merged.isBusy());
        this.binding.captureModeOptions.setEnabled(!z && (this.merged == null || !this.merged.isBusy()));
        for (int i = 0; i < this.binding.captureModeOptions.getChildCount(); i++) {
            this.binding.captureModeOptions.getChildAt(i).setEnabled(!z && (this.merged == null || !this.merged.isBusy()));
        }
        this.binding.captureModeHint.setText(z2 ? R.string.capture_merged_help : R.string.capture_single_help);
        boolean z3 = !this.merged.isSwitchBlocked() && (!z || this.merged.isActive()) && (!this.merged.isBusy() || this.merged.isActive());
        this.binding.actionDropdown.setEnabled(z3);
        this.binding.actionField.setVisibility(8);
        this.binding.actionChoices.setVisibility(0);
        int i2 = 0;
        while (true) {
            float f = 1.0f;
            if (i2 >= this.binding.actionChoices.getChildCount()) {
                break;
            }
            View childAt = this.binding.actionChoices.getChildAt(i2);
            childAt.setEnabled(z3);
            if (!z3) {
                f = 0.6f;
            }
            childAt.setAlpha(f);
            i2++;
        }
        this.binding.btnAddAction.setEnabled((z || this.merged.isBusy()) ? false : true);
        this.binding.frequencyDropdown.setEnabled((z || this.merged.isBusy()) ? false : true);
        this.binding.durationMinutes.setEnabled((z || this.merged.isBusy()) ? false : true);
        this.binding.durationSeconds.setEnabled((z || this.merged.isBusy()) ? false : true);
        this.binding.durationField.setVisibility(0);
        this.binding.mergedStatus.setVisibility(z2 ? 0 : 8);
        this.binding.actionField.setHelperText(z2 ? AppText.t("Chạm hành động khác để chuyển; nghỉ 1 giây trước khi ghi tiếp.") : AppText.t("Mỗi tư thế được lưu thành một file riêng."));
        this.binding.btnStart.setEnabled((z || this.merged.isBusy()) ? false : true);
        this.binding.btnStart.setVisibility(this.merged.isActive() ? 8 : 0);
        this.binding.btnStart.setText(getString(R.string.ui_text_122));
        this.binding.btnStop.setText(getString(z2 ? R.string.collection_finish_session : R.string.ui_text_123));
        this.binding.btnStart.setStateListAnimator(null);
        this.binding.btnStart.setAlpha(1.0f);
        this.binding.btnStart.setStrokeWidth(z ? Math.round(getResources().getDisplayMetrics().density) : 0);
        this.binding.btnStart.setStrokeColor(ColorStateList.valueOf(ContextCompat.getColor(requireContext(), R.color.stroke)));
        this.binding.btnStart.setTranslationY(z ? getResources().getDisplayMetrics().density * 2.0f : 0.0f);
        this.binding.btnStart.setElevation(z ? 0.0f : getResources().getDisplayMetrics().density * 2.0f);
        int color = ContextCompat.getColor(requireContext(), z ? R.color.surface_variant : R.color.primary);
        int color2 = ContextCompat.getColor(requireContext(), z ? R.color.text_secondary : R.color.on_primary);
        this.binding.btnStart.setBackgroundTintList(ColorStateList.valueOf(color));
        this.binding.btnStart.setTextColor(color2);
        this.binding.btnStart.setIconTint(ColorStateList.valueOf(color2));
        this.binding.btnStop.setEnabled(z);
        if (z && this.lockedLabel.isEmpty()) {
            this.lockedLabel = AppState.get().getLockedLabelValue();
        }
        if (this.merged.isActive()) {
            this.lockedLabel = this.merged.getLabel();
        }
        if (this.merged.isBusy()) {
            strT = AppText.t(this.merged.status.getValue());
        } else if (z) {
            strT = AppText.t("Đang thu: ") + displayLabelForInternal(this.lockedLabel);
        } else {
            strT = AppText.t("Sẵn sàng thu dữ liệu");
        }
        this.binding.tvCollectionState.setText(strT);
        if (!z) {
            this.handler.removeCallbacks(this.timer);
        }
        renderInformation();
    }

    private void updateSamplingHealth() {
        if (this.binding == null) {
            return;
        }
        if (this.merged != null && this.merged.isBusy()) {
            this.binding.tvSamplingHealth.setText(AppText.t("Thu gộp: số mẫu và nhịp BLE thực nhận"));
            return;
        }
        Float value = AppState.get().actualSampleRateHz().getValue();
        Long value2 = AppState.get().missedSamples().getValue();
        Long value3 = AppState.get().duplicateSamples().getValue();
        float fFloatValue = value == null ? 0.0f : value.floatValue();
        long jLongValue = value2 == null ? 0L : value2.longValue();
        long jLongValue2 = value3 == null ? 0L : value3.longValue();
        if (fFloatValue <= 0.0f) {
            this.binding.tvSamplingHealth.setText(AppText.t("Chưa có dữ liệu kiểm chứng"));
            return;
        }
        int targetSampleRateHzValue = AppState.get().getTargetSampleRateHzValue();
        float f = targetSampleRateHzValue * 0.03f;
        if (jLongValue == 0 && jLongValue2 == 0 && Math.abs(fFloatValue - targetSampleRateHzValue) <= f) {
            this.binding.tvSamplingHealth.setText(AppText.t("✓ Thu dữ liệu ổn định ở ") + targetSampleRateHzValue + " Hz");
        } else {
            this.binding.tvSamplingHealth.setText(AppText.t("⚠ Kiểm tra lại: Hz/mất mẫu/trùng mẫu chưa đạt"));
        }
    }

    private void updateTxtDialog(String str) {
        if (this.txtDialogContent == null) {
            return;
        }
        this.txtDialogContent.setText(str);
        final View view = (View) this.txtDialogContent.getParent();
        if (view instanceof ScrollView) {
            view.post(new Runnable() { // from class: com.ssalab.logger.ui.device.DeviceFragment$$ExternalSyntheticLambda16
                @Override // java.lang.Runnable
                public final void run() {
                    ((ScrollView) view).fullScroll(130);
                }
            });
        }
    }

    private long valueOf(Long l) {
        if (l == null) {
            return 0L;
        }
        return l.longValue();
    }

    private void writeDownloadLine(String str) {
        if (!this.downloadingTxt || this.downloadStream == null || this.downloadCancelled) {
            return;
        }
        try {
            byte[] bytes = (str + "\n").getBytes(StandardCharsets.UTF_8);
            this.downloadStream.write(bytes);
            this.downloadReceivedBytes += (long) bytes.length;
            updateDownloadProgress();
        } catch (IOException e) {
            closeDownloadStream();
            toast(AppText.t("Lỗi lưu file: ") + e.getMessage());
        }
    }

    public boolean isFileOperationActive() {
        return this.downloadingTxt || this.waitingDownloadList || this.waitingTxtFile || this.waitingTxtList || this.autoChartDownloadActive || this.autoChartDownloadPending;
    }

    @Override // androidx.fragment.app.Fragment
    public View onCreateView(LayoutInflater layoutInflater, ViewGroup viewGroup, Bundle bundle) {
        this.binding = FragmentDeviceBinding.inflate(layoutInflater, viewGroup, false);
        this.ble = BleManager.get(requireContext());
        this.localStore = new LocalSessionStore(requireContext());
        this.imuChartStore = new ImuChartStore(requireContext());
        this.collectionDataCache = new CollectionDataCache(requireContext());
        this.merged = MergedCollection.get(requireContext());
        this.ble.setListener(this);
        this.adapter = new BleDeviceAdapter(new BleDeviceAdapter.ClickListener() { // from class: com.ssalab.logger.ui.device.DeviceFragment$$ExternalSyntheticLambda0
            @Override // com.ssalab.logger.ui.device.BleDeviceAdapter.ClickListener
            public final void onClick(ScanResult scanResult) {
                DeviceFragment.this.connect(scanResult);
            }
        });
        this.binding.bleList.setLayoutManager(new LinearLayoutManager(requireContext()));
        this.binding.bleList.setAdapter(this.adapter);
        this.binding.bleList.setNestedScrollingEnabled(true);
        String lockedLabelValue = AppState.get().getLockedLabelValue();
        this.selectedActionCode = CollectionActions.contains(requireContext(), lockedLabelValue) ? lockedLabelValue : "Walking";
        if (!lockedLabelValue.isEmpty()) {
            this.lockedLabel = lockedLabelValue;
        }
        refreshActionChoices();
        this.binding.btnAddAction.setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.ui.device.DeviceFragment$$ExternalSyntheticLambda1
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                DeviceFragment.this.lambda$onCreateView$4(view);
            }
        });
        this.binding.frequencyDropdown.setAdapter(new ArrayAdapter(requireContext(), android.R.layout.simple_dropdown_item_1line, new String[]{"50 Hz", "100 Hz"}));
        this.binding.frequencyDropdown.setText((CharSequence) (AppState.get().getTargetSampleRateHzValue() + " Hz"), false);
        this.binding.durationMinutes.setText("60");
        this.binding.durationSeconds.setText("0");
        this.binding.btnScreenHelp.setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.ui.device.DeviceFragment$$ExternalSyntheticLambda2
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                DeviceFragment.this.lambda$onCreateView$5(view);
            }
        });
        LinearLayout linearLayout = new LinearLayout(requireContext());
        linearLayout.setOrientation(1);
        MaterialButton materialButton = new MaterialButton(requireContext());
        materialButton.setText("en".equals(requireContext().getSharedPreferences("language_ui", 0).getString("language", "vi")) ? "Switch workspace" : "Đổi chế độ Nhận diện / Thu dữ liệu");
        materialButton.setAllCaps(false);
        materialButton.setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.ui.device.DeviceFragment$$ExternalSyntheticLambda3
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                DeviceFragment.this.lambda$onCreateView$6(view);
            }
        });
        linearLayout.addView(materialButton);
        ((ViewGroup) this.binding.appearanceCard.getChildAt(0)).addView(linearLayout);
        this.binding.btnInfoGuide.setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.ui.device.DeviceFragment$$ExternalSyntheticLambda4
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                DeviceFragment.this.lambda$onCreateView$7(view);
            }
        });
        this.binding.btnInfoActions.setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.ui.device.DeviceFragment$$ExternalSyntheticLambda5
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                DeviceFragment.this.lambda$onCreateView$8(view);
            }
        });
        this.binding.btnDeviceInfo.setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.ui.device.DeviceFragment$$ExternalSyntheticLambda6
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                DeviceFragment.this.lambda$onCreateView$9(view);
            }
        });
        this.binding.workspaceUpdates.setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.ui.device.DeviceFragment$$ExternalSyntheticLambda7
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                DeviceFragment.this.lambda$onCreateView$10(view);
            }
        });
        this.binding.btnAppUpdate.setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.ui.device.DeviceFragment$$ExternalSyntheticLambda8
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                DeviceFragment.this.lambda$onCreateView$11(view);
            }
        });
        this.binding.btnDeviceUpdate.setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.ui.device.DeviceFragment$$ExternalSyntheticLambda9
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                DeviceFragment.this.lambda$onCreateView$12(view);
            }
        });
        this.binding.tvAppVersion.setText(installedVersion());
        renderInformation();
        this.binding.btnScan.setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.ui.device.DeviceFragment$$ExternalSyntheticLambda11
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                DeviceFragment.this.lambda$onCreateView$13(view);
            }
        });
        this.binding.btnDisconnect.setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.ui.device.DeviceFragment$$ExternalSyntheticLambda22
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                DeviceFragment.this.lambda$onCreateView$14(view);
            }
        });
        this.binding.captureModeOptions.check(this.merged.isBusy() ? R.id.captureMerged : requireContext().getSharedPreferences("collection_ui", 0).getInt("mode", R.id.captureSingle));
        this.binding.captureModeOptions.addOnButtonCheckedListener(new PillSelector.Listener() { // from class: com.ssalab.logger.ui.device.DeviceFragment$$ExternalSyntheticLambda33
            @Override // com.ssalab.logger.ui.PillSelector.Listener
            public final void onChecked(PillSelector pillSelector, int i, boolean z) {
                DeviceFragment.this.lambda$onCreateView$15(pillSelector, i, z);
            }
        });
        this.binding.btnStart.setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.ui.device.DeviceFragment$$ExternalSyntheticLambda44
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                DeviceFragment.this.lambda$onCreateView$16(view);
            }
        });
        this.binding.btnStop.setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.ui.device.DeviceFragment$$ExternalSyntheticLambda51
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                DeviceFragment.this.lambda$onCreateView$17(view);
            }
        });
        this.binding.btnLoadFiles.setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.ui.device.DeviceFragment$$ExternalSyntheticLambda52
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                DeviceFragment.this.lambda$onCreateView$18(view);
            }
        });
        this.binding.btnDownloadTxt.setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.ui.device.DeviceFragment$$ExternalSyntheticLambda53
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                DeviceFragment.this.lambda$onCreateView$19(view);
            }
        });
        this.binding.btnCancelDownload.setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.ui.device.DeviceFragment$$ExternalSyntheticLambda54
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                DeviceFragment.this.lambda$onCreateView$20(view);
            }
        });
        setDownloadProgressVisible(false);
        this.binding.btnClearTxt.setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.ui.device.DeviceFragment$$ExternalSyntheticLambda55
            @Override // android.view.View.OnClickListener
            public final void onClick(View view) {
                DeviceFragment.this.lambda$onCreateView$22(view);
            }
        });
        this.binding.tvSdStatus.setText(AppText.t("Chưa kiểm tra"));
        this.binding.tvBleSignal.setText(AppText.t("Chưa có dữ liệu"));
        this.binding.tvLastResponse.setText("—");
        if (bundle != null) {
            String string = bundle.getString("formAction", this.binding.actionDropdown.getText().toString());
            if (!internalLabelForDisplay(string).isEmpty()) {
                this.selectedActionCode = internalLabelForDisplay(string);
                refreshActionChoices();
            }
            this.binding.frequencyDropdown.setText((CharSequence) bundle.getString("formFrequency", this.binding.frequencyDropdown.getText().toString()), false);
            int durationSeconds = parseDurationSeconds(bundle.getString("formDuration", "60 phút"));
            this.binding.durationMinutes.setText(bundle.getString("formDurationMinutes", String.valueOf(durationSeconds / 60)));
            this.binding.durationSeconds.setText(bundle.getString("formDurationSeconds", String.valueOf(durationSeconds % 60)));
            this.selectedDurationSeconds = bundle.getInt("durationSeconds", durationSeconds);
            this.lockedFrequencyHz = bundle.getInt("lockedFrequencyHz", 100);
            this.lastRecordingRemoteFile = bundle.getString("lastRecordingRemoteFile", "");
        }
        this.collectionMode = getArguments() != null && getArguments().getBoolean("collectionMode");
        renderScreenMode();
        return this.binding.getRoot();
    }

    @Override // androidx.fragment.app.Fragment
    public void onDestroyView() {
        if (this.mergedSwitchDialog != null) {
            this.mergedSwitchDialog.dismiss();
            this.mergedSwitchDialog = null;
        }
        this.handler.removeCallbacksAndMessages(null);
        closeDownloadStream();
        if (this.txtDialog != null) {
            this.txtDialog.dismiss();
        }
        if (this.ble != null) {
            this.ble.stopScan();
            this.ble.removeListener(this);
        }
        super.onDestroyView();
        this.binding = null;
    }

    @Override // com.ssalab.logger.ble.BleManager.Listener
    public void onImuSample(ImuSample imuSample, long j) {
        if (imuSample != null) {
            updateBleRawDataView(imuSample.message != null ? imuSample.message : "IMU: " + imuSample.ax + ", " + imuSample.ay + ", " + imuSample.az);
            if (isFileOperationActive()) {
                onMessage(imuSample.message);
            } else {
                updateLastResponseTime();
            }
        }
    }

    @Override // com.ssalab.logger.ble.BleManager.Listener
    public void onMessage(String str) {
        if (this.binding == null) {
            return;
        }
        updateLastResponseTime();
        updateBleRawDataView(str);
        if (str.startsWith("OTA:OFF,")) {
            this.binding.tvDeviceVersion.setText(str.substring(8));
        }
        if (str.startsWith("OTA:READY,")) {
            String[] strArrSplit = str.split(",");
            if (strArrSplit.length > 1) {
                this.binding.tvDeviceVersion.setText(strArrSplit[1]);
            }
        }
        if (str.equals("DOWNLOAD_CANCELLED")) {
            if (this.binding != null) {
                this.binding.tvDownloadStatus.setText(AppText.t("Đã hủy tải file"));
                this.binding.btnCancelDownload.setVisibility(8);
                return;
            }
            return;
        }
        if (this.downloadingTxt || this.autoChartDownloadActive) {
            if (str.startsWith("DOWNLOAD_BEGIN:")) {
                if (this.downloadingTxt) {
                    String strTrim = str.substring("DOWNLOAD_BEGIN:".length()).trim();
                    int iLastIndexOf = strTrim.lastIndexOf(44);
                    String strTrim2 = iLastIndexOf >= 0 ? strTrim.substring(0, iLastIndexOf).trim() : strTrim;
                    long j = 0;
                    if (iLastIndexOf >= 0) {
                        try {
                            j = Long.parseLong(strTrim.substring(iLastIndexOf + 1).trim());
                        } catch (NumberFormatException e) {
                        }
                    }
                    int iMax = Math.max(strTrim2.lastIndexOf(47), strTrim2.lastIndexOf(92));
                    String strSubstring = iMax >= 0 ? strTrim2.substring(iMax + 1) : strTrim2;
                    if (!strSubstring.isEmpty()) {
                        this.downloadFileName = strSubstring;
                    }
                    this.downloadChartCollector = new ImuChartStore.StreamCollector(strTrim2);
                    if (this.downloadingTxt) {
                        beginDownloadProgress(this.downloadFileName, j);
                        return;
                    }
                    return;
                }
                return;
            }
            if (str.startsWith("DOWNLOAD_DATA:")) {
                String strSubstring2 = str.substring("DOWNLOAD_DATA:".length());
                if (this.downloadChartCollector != null) {
                    this.downloadChartCollector.accept(strSubstring2);
                }
                if (this.downloadingTxt) {
                    writeDownloadLine(strSubstring2);
                    return;
                }
                return;
            }
            if (str.equals("DOWNLOAD_END")) {
                boolean z = false;
                String str2 = "";
                if (this.downloadChartCollector != null && this.imuChartStore != null) {
                    ImuChartStore.Series seriesFinish = this.downloadChartCollector.finish();
                    str2 = seriesFinish.label;
                    if (seriesFinish.points != null && seriesFinish.points.size() >= 2) {
                        this.imuChartStore.saveSeries(seriesFinish);
                        z = true;
                    }
                    this.downloadChartCollector = null;
                }
                if (this.downloadingTxt) {
                    finishDownload();
                    return;
                }
                if (this.autoChartDownloadActive) {
                    this.autoChartDownloadActive = false;
                    if (!z) {
                        setChartProgress(0, AppText.t("Không tạo được biểu đồ"));
                        toast(AppText.t("Không tạo được biểu đồ: file không có dữ liệu IMU hợp lệ"));
                        return;
                    } else {
                        setChartProgress(100, AppText.t("Biểu đồ đã sẵn sàng: ") + str2);
                        toast(AppText.t("Đã tạo biểu đồ ") + str2);
                        this.handler.postDelayed(new Runnable() { // from class: com.ssalab.logger.ui.device.DeviceFragment$$ExternalSyntheticLambda15
                            @Override // java.lang.Runnable
                            public final void run() {
                                DeviceFragment.this.lambda$onMessage$53();
                            }
                        }, 2500L);
                        return;
                    }
                }
                return;
            }
            if (str.startsWith("DOWNLOAD_ERROR") || str.startsWith("ERR_")) {
                this.downloadChartCollector = null;
                this.autoChartDownloadActive = false;
                if (this.collectionDataCache != null) {
                    this.collectionDataCache.abort();
                }
                closeDownloadStream();
                toast(AppText.t("Tải file thất bại: ") + str);
                return;
            }
        }
        if (this.waitingTxtFile) {
            if (str.startsWith("FILE:")) {
                String strTrim3 = str.substring(5).trim();
                this.txtBuffer.setLength(0);
                appendTxtDialog("File: " + strTrim3);
                return;
            }
            if (str.startsWith("SIZE:")) {
                appendTxtDialog(AppText.t("Dung lượng: ") + str.substring(5).trim() + " byte");
                appendTxtDialog("--------------------------------");
                return;
            }
            if (str.startsWith("DATA:")) {
                appendTxtDialog(str.substring(5));
                return;
            }
            if (str.equals("END_FILE")) {
                this.waitingTxtFile = false;
                if (this.txtBuffer.length() == 0) {
                    updateTxtDialog(AppText.t("File không có dữ liệu."));
                    return;
                }
                return;
            }
            if (str.equals("0 File") || str.startsWith("ERR_") || str.toLowerCase(Locale.ROOT).contains("not ready")) {
                this.waitingTxtFile = false;
                updateTxtDialog(str);
                return;
            }
        }
        if (this.waitingDownloadList) {
            if (this.downloadListBuffer.length() > 0) {
                this.downloadListBuffer.append('\n');
            }
            this.downloadListBuffer.append(str);
            if (str.matches("\\d+\\s+Files?")) {
                this.waitingDownloadList = false;
                String string = this.downloadListBuffer.toString();
                this.downloadListBuffer.setLength(0);
                showDownloadFilePicker(string);
                return;
            }
            if (str.equals("0 File") || str.startsWith("ERR_")) {
                this.waitingDownloadList = false;
                this.downloadListBuffer.setLength(0);
                toast(str);
                return;
            }
            return;
        }
        if (this.waitingTxtList) {
            appendTxtDialog(str);
            if (str.matches("\\d+\\s+Files?") || str.equals("0 File") || str.startsWith("ERR_")) {
                this.waitingTxtList = false;
                return;
            }
            return;
        }
        if (str.contains("SD_OK") || str.contains("SD initialized") || str.startsWith("FILE:") || str.startsWith("STARTED")) {
            this.binding.tvSdStatus.setText(AppText.t("Sẵn sàng"));
        } else if (str.contains("SD_NOT_READY") || str.contains("SD not ready") || str.contains("ERR_SD")) {
            this.binding.tvSdStatus.setText(AppText.t("Lỗi thẻ SD"));
        }
        String lowerCase = str.toLowerCase(Locale.ROOT);
        if (str.startsWith("FILE:") || lowerCase.startsWith("writing to file:")) {
            String strTrim4 = str.substring(str.indexOf(58) + 1).trim();
            if (lowerCase.startsWith("writing to file:") && !strTrim4.isEmpty()) {
                this.lastRecordingRemoteFile = strTrim4;
            }
            if (!strTrim4.isEmpty()) {
                AppState.get().setFileName(strTrim4);
            }
        }
        if (lowerCase.startsWith("stop:")) {
            AppState.get().setRecording(false);
            AppState.get().setRecognizing(false);
        }
        if (str.startsWith("RECORD:")) {
            parseSamplingStatus(str.substring("RECORD:".length()), false);
        }
        if (str.startsWith("RESULT:")) {
            parseSamplingStatus(str.substring("RESULT:".length()), true);
        }
    }

    @Override // androidx.fragment.app.Fragment
    public void onResume() {
        super.onResume();
        renderInformation();
        if (this.ble != null) {
            this.ble.setListener(this);
        }
    }

    @Override // androidx.fragment.app.Fragment
    /* JADX INFO: renamed from: onSaveInstanceState */
    public void onSaveInstanceState(Bundle bundle) {
        super.onSaveInstanceState(bundle);
        if (this.binding == null) {
            return;
        }
        bundle.putString("formAction", this.selectedActionCode);
        bundle.putString("formFrequency", this.binding.frequencyDropdown.getText().toString());
        bundle.putString("formDurationMinutes", this.binding.durationMinutes.getText().toString());
        bundle.putString("formDurationSeconds", this.binding.durationSeconds.getText().toString());
        bundle.putInt("durationSeconds", this.selectedDurationSeconds);
        bundle.putInt("lockedFrequencyHz", this.lockedFrequencyHz);
        bundle.putString("lastRecordingRemoteFile", this.lastRecordingRemoteFile);
    }

    @Override // com.ssalab.logger.ble.BleManager.Listener
    public void onScanResults(List<ScanResult> list) {
        if (this.binding == null) {
            return;
        }
        this.adapter.submit(list);
        this.binding.tvBleEmpty.setVisibility(list.isEmpty() ? 0 : 8);
    }

    @Override // com.ssalab.logger.ble.BleManager.Listener
    public void onStatus(String str) {
        if (this.binding == null) {
            return;
        }
        renderInformation();
        if ("BLE_DISCONNECTED".equals(str)) {
            updateConnection(false);
        } else {
            this.binding.tvConnection.setText(str);
        }
    }

    @Override // androidx.fragment.app.Fragment
    public void onViewCreated(View view, Bundle bundle) {
        int i;
        this.binding.tvBleRawData.setMovementMethod(new ScrollingMovementMethod());
        this.binding.btnClearBleData.setOnClickListener(new View.OnClickListener() { // from class: com.ssalab.logger.ui.device.DeviceFragment$$ExternalSyntheticLambda26
            @Override // android.view.View.OnClickListener
            public final void onClick(View view2) {
                DeviceFragment.this.lambda$onViewCreated$23(view2);
            }
        });
        this.binding.languageSwitch.setChecked("en".equals(requireContext().getSharedPreferences("language_ui", 0).getString("language", "vi")));
        this.binding.languageSwitch.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() { // from class: com.ssalab.logger.ui.device.DeviceFragment$$ExternalSyntheticLambda35
            @Override // android.widget.CompoundButton.OnCheckedChangeListener
            public final void onCheckedChanged(CompoundButton compoundButton, boolean z) {
                DeviceFragment.this.lambda$onViewCreated$24(compoundButton, z);
            }
        });
        int mode = ThemePreferences.getMode(requireContext());
        PillSelector pillSelector = this.binding.themeOptions;
        if (mode == 2) {
            i = R.id.themeDark;
        } else {
            i = mode == 1 ? R.id.themeLight : R.id.themeSystem;
        }
        pillSelector.check(i);
        this.binding.themeOptions.addOnButtonCheckedListener(new PillSelector.Listener() { // from class: com.ssalab.logger.ui.device.DeviceFragment$$ExternalSyntheticLambda36
            @Override // com.ssalab.logger.ui.PillSelector.Listener
            public final void onChecked(PillSelector pillSelector2, int i2, boolean z) {
                DeviceFragment.this.lambda$onViewCreated$25(pillSelector2, i2, z);
            }
        });
        AppState.get().connected().observe(getViewLifecycleOwner(), new Observer() { // from class: com.ssalab.logger.ui.device.DeviceFragment$$ExternalSyntheticLambda37
            @Override // androidx.lifecycle.Observer
            public final void onChanged(Object obj) {
                DeviceFragment.this.lambda$onViewCreated$26((Boolean) obj);
            }
        });
        this.merged.switchConfirmation.observe(getViewLifecycleOwner(), new Observer() { // from class: com.ssalab.logger.ui.device.DeviceFragment$$ExternalSyntheticLambda38
            @Override // androidx.lifecycle.Observer
            public final void onChanged(Object obj) {
                DeviceFragment.this.lambda$onViewCreated$27((String) obj);
            }
        });
        this.merged.status.observe(getViewLifecycleOwner(), new Observer() { // from class: com.ssalab.logger.ui.device.DeviceFragment$$ExternalSyntheticLambda39
            @Override // androidx.lifecycle.Observer
            public final void onChanged(Object obj) {
                DeviceFragment.this.lambda$onViewCreated$28((String) obj);
            }
        });
        AppState.get().recording().observe(getViewLifecycleOwner(), new Observer() { // from class: com.ssalab.logger.ui.device.DeviceFragment$$ExternalSyntheticLambda40
            @Override // androidx.lifecycle.Observer
            public final void onChanged(Object obj) {
                DeviceFragment.this.lambda$onViewCreated$29((Boolean) obj);
            }
        });
        AppState.get().recognizing().observe(getViewLifecycleOwner(), new Observer() { // from class: com.ssalab.logger.ui.device.DeviceFragment$$ExternalSyntheticLambda41
            @Override // androidx.lifecycle.Observer
            public final void onChanged(Object obj) {
                DeviceFragment.this.lambda$onViewCreated$30((Boolean) obj);
            }
        });
        LiveData<String> liveDataFileName = AppState.get().fileName();
        LifecycleOwner viewLifecycleOwner = getViewLifecycleOwner();
        final TextView textView = this.binding.tvCurrentFile;
        Objects.requireNonNull(textView);
        liveDataFileName.observe(viewLifecycleOwner, new Observer() { // from class: com.ssalab.logger.ui.device.DeviceFragment$$ExternalSyntheticLambda42
            @Override // androidx.lifecycle.Observer
            public final void onChanged(Object obj) {
                textView.setText((String) obj);
            }
        });
        AppState.get().sampleCount().observe(getViewLifecycleOwner(), new Observer() { // from class: com.ssalab.logger.ui.device.DeviceFragment$$ExternalSyntheticLambda43
            @Override // androidx.lifecycle.Observer
            public final void onChanged(Object obj) {
                DeviceFragment.this.lambda$onViewCreated$31((Long) obj);
            }
        });
        AppState.get().deviceElapsedMs().observe(getViewLifecycleOwner(), new Observer() { // from class: com.ssalab.logger.ui.device.DeviceFragment$$ExternalSyntheticLambda27
            @Override // androidx.lifecycle.Observer
            public final void onChanged(Object obj) {
                DeviceFragment.this.lambda$onViewCreated$32((Long) obj);
            }
        });
        AppState.get().actualSampleRateHz().observe(getViewLifecycleOwner(), new Observer() { // from class: com.ssalab.logger.ui.device.DeviceFragment$$ExternalSyntheticLambda28
            @Override // androidx.lifecycle.Observer
            public final void onChanged(Object obj) {
                DeviceFragment.this.lambda$onViewCreated$33((Float) obj);
            }
        });
        AppState.get().missedSamples().observe(getViewLifecycleOwner(), new Observer() { // from class: com.ssalab.logger.ui.device.DeviceFragment$$ExternalSyntheticLambda29
            @Override // androidx.lifecycle.Observer
            public final void onChanged(Object obj) {
                DeviceFragment.this.lambda$onViewCreated$34((Long) obj);
            }
        });
        AppState.get().duplicateSamples().observe(getViewLifecycleOwner(), new Observer() { // from class: com.ssalab.logger.ui.device.DeviceFragment$$ExternalSyntheticLambda30
            @Override // androidx.lifecycle.Observer
            public final void onChanged(Object obj) {
                DeviceFragment.this.lambda$onViewCreated$35((Long) obj);
            }
        });
        AppState.get().chartPreparing().observe(getViewLifecycleOwner(), new Observer() { // from class: com.ssalab.logger.ui.device.DeviceFragment$$ExternalSyntheticLambda31
            @Override // androidx.lifecycle.Observer
            public final void onChanged(Object obj) {
                DeviceFragment.this.lambda$onViewCreated$36((Boolean) obj);
            }
        });
        AppState.get().chartProgress().observe(getViewLifecycleOwner(), new Observer() { // from class: com.ssalab.logger.ui.device.DeviceFragment$$ExternalSyntheticLambda32
            @Override // androidx.lifecycle.Observer
            public final void onChanged(Object obj) {
                DeviceFragment.this.lambda$onViewCreated$37((Integer) obj);
            }
        });
        AppState.get().chartProgressStatus().observe(getViewLifecycleOwner(), new Observer() { // from class: com.ssalab.logger.ui.device.DeviceFragment$$ExternalSyntheticLambda34
            @Override // androidx.lifecycle.Observer
            public final void onChanged(Object obj) {
                DeviceFragment.this.lambda$onViewCreated$38((String) obj);
            }
        });
        renderBackgroundChartProgress();
        if (this.merged.isBusy() || !Boolean.TRUE.equals(AppState.get().recording().getValue())) {
            return;
        }
        this.handler.removeCallbacks(this.timer);
        this.handler.post(this.timer);
        long collectionStartEpochMs = AppState.get().getCollectionStartEpochMs();
        if (collectionStartEpochMs > 0) {
            long jMax = Math.max(0L, ((((long) this.selectedDurationSeconds) * 1000) + collectionStartEpochMs) - System.currentTimeMillis());
            this.handler.removeCallbacks(this.autoStopRunnable);
            this.handler.postDelayed(this.autoStopRunnable, jMax);
        }
    }

    public void setCollectionMode(boolean z) {
        this.collectionMode = z;
        Bundle arguments = getArguments();
        if (arguments == null) {
            arguments = new Bundle();
            setArguments(arguments);
        }
        arguments.putBoolean("collectionMode", z);
        renderScreenMode();
    }
}
