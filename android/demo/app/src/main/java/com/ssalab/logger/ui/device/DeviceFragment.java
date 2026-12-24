package com.ssalab.logger.ui.device;

import android.Manifest;
import android.bluetooth.le.ScanResult;
import android.content.pm.PackageManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.*;
import android.widget.ArrayAdapter;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.ProgressBar;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.*;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.appcompat.app.AlertDialog;
import androidx.recyclerview.widget.LinearLayoutManager;
import com.ssalab.logger.ble.BleManager;
import com.ssalab.logger.data.AppState;
import com.ssalab.logger.data.ImuSample;
import com.ssalab.logger.data.CollectionDataCache;
import com.ssalab.logger.data.LocalSessionStore;
import com.ssalab.logger.R;
import com.ssalab.logger.data.ImuChartStore;
import com.ssalab.logger.model.HistoryItem;
import com.ssalab.logger.databinding.FragmentDeviceBinding;
import java.util.*;
import java.text.SimpleDateFormat;
import java.io.OutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

public class DeviceFragment extends Fragment implements BleManager.Listener {
    private java.io.File pendingActionGif;
    private TextView gifSelectionLabel;
    private final ActivityResultLauncher<String[]> actionGifLauncher = registerForActivityResult(
            new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri == null) return;
                java.io.File temporary = null;
                try {
                    temporary = java.io.File.createTempFile("action_", ".gif", requireContext().getCacheDir());
                    try (java.io.InputStream input = requireContext().getContentResolver().openInputStream(uri);
                         java.io.OutputStream output = new java.io.FileOutputStream(temporary)) {
                        if (input == null) throw new IOException();
                        byte[] buffer = new byte[8192]; int count; long total=0;
                        while ((count=input.read(buffer))!=-1) {
                            total+=count; if(total>10*1024*1024) throw new IOException();
                            output.write(buffer,0,count);
                        }
                    }
                    android.graphics.Movie gif = android.graphics.Movie.decodeFile(temporary.getAbsolutePath());
                    if (gif == null || gif.duration() <= 0) throw new IOException();
                    if (pendingActionGif != null) pendingActionGif.delete();
                    pendingActionGif = temporary;
                    if (gifSelectionLabel != null) gifSelectionLabel.setText(R.string.action_gif_selected);
                } catch (Exception error) {
                    if (temporary != null) temporary.delete();
                    toast(getString(R.string.action_gif_invalid));
                }
            });
    private FragmentDeviceBinding binding;
    private boolean collectionMode;

    public void setCollectionMode(boolean enabled) {
        collectionMode = enabled;
        Bundle args = getArguments();
        if (args == null) { args = new Bundle(); setArguments(args); }
        args.putBoolean("collectionMode", enabled);
        renderScreenMode();
    }

    private void renderScreenMode() {
        if (binding == null) return;
        binding.screenTitle.setText(collectionMode ? com.ssalab.logger.ui.AppText.t("Thu dữ liệu") : com.ssalab.logger.ui.AppText.t("Cài đặt"));
        binding.screenSubtitle.setText(collectionMode ? com.ssalab.logger.ui.AppText.t("Chọn hành động và quản lý phiên thu") : com.ssalab.logger.ui.AppText.t("Giao diện, Bluetooth và quản lý thiết bị"));
        binding.collectionSection.setVisibility(collectionMode ? View.VISIBLE : View.GONE);
        binding.deviceHero.setVisibility(View.GONE);
        binding.deviceIdentity.setVisibility(collectionMode ? View.GONE : View.VISIBLE);
        binding.deviceStatus.setVisibility(collectionMode ? View.GONE : View.VISIBLE);
        binding.bluetoothCard.setVisibility(collectionMode ? View.GONE : View.VISIBLE);
        binding.filesCard.setVisibility(collectionMode ? View.GONE : View.VISIBLE);
        binding.appearanceCard.setVisibility(collectionMode ? View.GONE : View.VISIBLE);
        binding.authorFooter.setVisibility(collectionMode ? View.GONE : View.VISIBLE);
        binding.updateCard.setVisibility(View.GONE);
        binding.informationSection.setVisibility(collectionMode ? View.GONE : View.VISIBLE);
        binding.aboutDeviceSection.setVisibility(collectionMode ? View.GONE : View.VISIBLE);
        binding.aboutAppSection.setVisibility(collectionMode ? View.GONE : View.VISIBLE);
    }
    public boolean isFileOperationActive() {
        return downloadingTxt || waitingDownloadList || waitingTxtFile || waitingTxtList ||
                autoChartDownloadActive || autoChartDownloadPending;
    }

    private com.ssalab.logger.data.MergedCollection merged;
    private BleManager ble;
    private BleDeviceAdapter adapter;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private long startedAt;
    private long lastResponseUiAt = -1000;
    private String lockedLabel = "";
    private String selectedActionCode = "Walking";
    private int lockedFrequencyHz = 100;
    private int selectedDurationSeconds = 60;
    private long chartExpectedBytes = 0L;
    private long chartReceivedBytes = 0L;
    private LocalSessionStore localStore;
    private ImuChartStore imuChartStore;
    private CollectionDataCache collectionDataCache;
    private ImuChartStore.StreamCollector downloadChartCollector;
    private AlertDialog txtDialog;
    private AlertDialog mergedSwitchDialog;
    private TextView txtDialogContent;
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
    private long downloadExpectedBytes = 0L;
    private long downloadReceivedBytes = 0L;
    private boolean downloadCancelled = false;
    private final SimpleDateFormat clockFormat = new SimpleDateFormat("HH:mm:ss", Locale.getDefault());
    private final Runnable autoStopRunnable = () -> {
        if (Boolean.TRUE.equals(AppState.get().recording().getValue())) {
            toast(com.ssalab.logger.ui.AppText.t("Đã đủ thời gian thu ") + selectedDurationSeconds + com.ssalab.logger.ui.AppText.t(" giây"));
            stopCollection();
        }
    };

    private final Runnable timer = new Runnable() {
        @Override public void run() {
            if (binding == null || !Boolean.TRUE.equals(AppState.get().recording().getValue())) return;
            if (merged!=null && merged.isBusy()) return;
            // Không tự tính số mẫu hay Hz trên điện thoại.
            // Mọi số liệu kiểm chứng phải lấy trực tiếp từ ESP32.
            if (ble != null && ble.isConnected()) ble.send("STATUS");
            handler.postDelayed(this, 500);
        }
    };

    private final ActivityResultLauncher<Intent> createTxtLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() != android.app.Activity.RESULT_OK ||
                        result.getData() == null || result.getData().getData() == null) {
                    downloadingTxt = false;
                    return;
                }
                try {
                    downloadStream = requireContext().getContentResolver()
                            .openOutputStream(result.getData().getData(), "w");
                    if (downloadStream == null) throw new IOException(com.ssalab.logger.ui.AppText.t("Không mở được file đích"));
                    downloadingTxt = true;
                    downloadCancelled = false;
                    downloadExpectedBytes = 0L;
                    downloadReceivedBytes = 0L;
                    setDownloadProgressVisible(true);
                    binding.downloadProgress.setProgress(0);
                    binding.tvDownloadPercent.setText("0%");
                    binding.tvDownloadStatus.setText(com.ssalab.logger.ui.AppText.t("Đang yêu cầu file ") + downloadFileName + "…");
                    binding.tvDownloadBytes.setText(com.ssalab.logger.ui.AppText.t("Đang chờ kích thước file"));
                    binding.btnCancelDownload.setVisibility(View.VISIBLE);
                    toast(com.ssalab.logger.ui.AppText.t("Đang tải file TXT từ ESP32…"));
                    if (selectedDownloadIndex < 0 || !ble.send("DOWNLOAD," + selectedDownloadIndex)) {
                        closeDownloadStream();
                        toast(com.ssalab.logger.ui.AppText.t("Không gửi được lệnh tải file"));
                    }
                } catch (Exception e) {
                    closeDownloadStream();
                    toast(com.ssalab.logger.ui.AppText.t("Không thể tạo file: ") + e.getMessage());
                }
            });

    private final ActivityResultLauncher<String[]> permissionLauncher = registerForActivityResult(
            new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                boolean granted = true;
                for (Boolean value : result.values()) granted &= Boolean.TRUE.equals(value);
                if (granted) ble.startScan(); else toast(com.ssalab.logger.ui.AppText.t("Cần quyền Bluetooth để tìm thiết bị"));
            });

    @Nullable @Override public View onCreateView(@NonNull LayoutInflater i, @Nullable ViewGroup c, @Nullable Bundle b) {
        binding = FragmentDeviceBinding.inflate(i, c, false);
        ble = BleManager.get(requireContext());
        localStore = new LocalSessionStore(requireContext());
        imuChartStore = new ImuChartStore(requireContext());
        collectionDataCache = new CollectionDataCache(requireContext());
        merged=com.ssalab.logger.data.MergedCollection.get(requireContext());
        ble.setListener(this);
        adapter = new BleDeviceAdapter(this::connect);
        binding.bleList.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.bleList.setAdapter(adapter);
        binding.bleList.setNestedScrollingEnabled(true);
        String savedLockedLabel = AppState.get().getLockedLabelValue();
        selectedActionCode = com.ssalab.logger.data.CollectionActions.contains(requireContext(), savedLockedLabel)
                ? savedLockedLabel : "Walking";
        if (!savedLockedLabel.isEmpty()) lockedLabel = savedLockedLabel;
        refreshActionChoices();
        binding.btnAddAction.setOnClickListener(v -> showAddAction());

        String[] frequencies = {"50 Hz", "100 Hz"};
        binding.frequencyDropdown.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_dropdown_item_1line, frequencies));
        int savedHz = AppState.get().getTargetSampleRateHzValue();
        binding.frequencyDropdown.setText(savedHz + " Hz", false);

        binding.durationMinutes.setText("1");
        binding.durationSeconds.setText("0");

        binding.btnScreenHelp.setOnClickListener(v -> {
            if (collectionMode) com.ssalab.logger.ui.help.UserGuide.collection(requireContext());
            else com.ssalab.logger.ui.help.UserGuide.center(requireContext());
        });
        android.widget.LinearLayout modeRow = new android.widget.LinearLayout(requireContext());
        modeRow.setOrientation(android.widget.LinearLayout.VERTICAL);
        com.google.android.material.button.MaterialButton modeButton = new com.google.android.material.button.MaterialButton(requireContext());
        boolean englishMode = "en".equals(requireContext().getSharedPreferences("language_ui", Context.MODE_PRIVATE).getString("language", "vi"));
        modeButton.setText(englishMode ? "Switch workspace" : "Đổi chế độ Nhận diện / Thu dữ liệu"); modeButton.setAllCaps(false);
        modeButton.setOnClickListener(v -> { if (getActivity() instanceof com.ssalab.logger.MainActivity) ((com.ssalab.logger.MainActivity)getActivity()).chooseWorkspace(); });
        modeRow.addView(modeButton); ((android.view.ViewGroup)binding.appearanceCard.getChildAt(0)).addView(modeRow);
        binding.btnInfoGuide.setOnClickListener(v -> com.ssalab.logger.ui.help.UserGuide.center(requireContext()));
        binding.btnInfoActions.setOnClickListener(v -> com.ssalab.logger.ui.help.UserGuide.actions(requireContext()));
        binding.btnDeviceInfo.setOnClickListener(v -> showDeviceInformation());
        binding.workspaceUpdates.setOnClickListener(v -> binding.updateCard.setVisibility(binding.updateCard.getVisibility() == View.VISIBLE ? View.GONE : View.VISIBLE));
        binding.btnAppUpdate.setOnClickListener(v -> openUpdates(false));
        binding.btnDeviceUpdate.setOnClickListener(v -> openUpdates(true));
        binding.tvAppVersion.setText(installedVersion());
        renderInformation();
        binding.btnScan.setOnClickListener(v -> scan());
        binding.btnDisconnect.setOnClickListener(v -> { ble.disconnect(); onStatus(com.ssalab.logger.ui.AppText.t("Đã ngắt kết nối")); });
        int savedMode = requireContext().getSharedPreferences("collection_ui", Context.MODE_PRIVATE).getInt("mode", R.id.captureSingle);
        binding.captureModeOptions.check(merged.isBusy() ? R.id.captureMerged : savedMode);
        binding.captureModeOptions.addOnButtonCheckedListener((group, checked, isChecked) -> {
            if (isChecked) {
                requireContext().getSharedPreferences("collection_ui", Context.MODE_PRIVATE).edit().putInt("mode", checked).apply();
                updateRecording(Boolean.TRUE.equals(AppState.get().recording().getValue()));
            }
        });
        binding.btnStart.setOnClickListener(v -> startSelectedCollection());
        binding.btnStop.setOnClickListener(v -> stopCollection());
        binding.btnLoadFiles.setOnClickListener(v -> openTxtFileList());
        binding.btnDownloadTxt.setOnClickListener(v -> requestDownloadFileList());
        binding.btnCancelDownload.setOnClickListener(v -> cancelDownload());
        setDownloadProgressVisible(false);
        binding.btnClearTxt.setOnClickListener(v -> {
            if (!ble.isConnected()) { toast(com.ssalab.logger.ui.AppText.t("Hãy kết nối thiết bị trước khi quản lý file")); return; }
            new com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
                    .setTitle(com.ssalab.logger.ui.AppText.t("Xóa toàn bộ file TXT?"))
                    .setMessage(com.ssalab.logger.ui.AppText.t("Các file trên thiết bị sẽ bị xóa. Hãy chắc chắn bạn đã tải về những file cần giữ."))
                    .setNegativeButton(com.ssalab.logger.ui.AppText.t("Giữ lại"), null)
                    .setPositiveButton(com.ssalab.logger.ui.AppText.t("Xóa file"), (dialog, which) -> {
                        if (!ble.send("CLEAR")) toast(com.ssalab.logger.ui.AppText.t("Không gửi được lệnh. Hãy kiểm tra kết nối."));
                    }).show();
        });
        binding.tvSdStatus.setText(com.ssalab.logger.ui.AppText.t("Chưa kiểm tra"));
        binding.tvBleSignal.setText(com.ssalab.logger.ui.AppText.t("Chưa có dữ liệu"));
        binding.tvLastResponse.setText("—");

        if (b != null) {
            String restoredAction = b.getString("formAction", binding.actionDropdown.getText().toString());
            if (!internalLabelForDisplay(restoredAction).isEmpty())
                { selectedActionCode = internalLabelForDisplay(restoredAction); refreshActionChoices(); }
            binding.frequencyDropdown.setText(b.getString("formFrequency", binding.frequencyDropdown.getText().toString()), false);
            int restoredSeconds = parseDurationSeconds(b.getString("formDuration", "60 giây"));
            binding.durationMinutes.setText(b.getString("formDurationMinutes", String.valueOf(restoredSeconds / 60)));
            binding.durationSeconds.setText(b.getString("formDurationSeconds", String.valueOf(restoredSeconds % 60)));
            selectedDurationSeconds = b.getInt("durationSeconds", 60);
            lockedFrequencyHz = b.getInt("lockedFrequencyHz", 100);
            lastRecordingRemoteFile = b.getString("lastRecordingRemoteFile", "");
        }
        collectionMode = getArguments() != null && getArguments().getBoolean("collectionMode");
        renderScreenMode();
        return binding.getRoot();
    }

    @Override public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        binding.languageSwitch.setChecked("en".equals(requireContext().getSharedPreferences("language_ui", 0).getString("language", "vi")));
        binding.languageSwitch.setOnCheckedChangeListener((button, english) -> {
            if (getActivity() instanceof com.ssalab.logger.MainActivity) {
                ((com.ssalab.logger.MainActivity) requireActivity()).requestLanguage(english);
                binding.themeHint.setText(com.ssalab.logger.ui.AppText.t("Ngôn ngữ được lưu; áp dụng khi phiên hoặc thao tác file kết thúc."));
            }
        });
        int theme = com.ssalab.logger.ui.theme.ThemePreferences.getMode(requireContext());
        binding.themeOptions.check(theme == androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES
                ? com.ssalab.logger.R.id.themeDark
                : theme == androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_NO
                ? com.ssalab.logger.R.id.themeLight : com.ssalab.logger.R.id.themeSystem);
        binding.themeOptions.addOnButtonCheckedListener((group, checked, isChecked) -> {
            if (!isChecked || !(getActivity() instanceof com.ssalab.logger.MainActivity)) return;
            int selected = checked == com.ssalab.logger.R.id.themeDark
                    ? androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_YES
                    : checked == com.ssalab.logger.R.id.themeLight
                    ? androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_NO
                    : androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
            boolean deferred = ((com.ssalab.logger.MainActivity)requireActivity()).requestAppearance(selected);
            binding.themeHint.setText(deferred
                    ? com.ssalab.logger.ui.AppText.t("Đã lưu lựa chọn. Giao diện sẽ đổi sau khi phiên hoặc thao tác file hiện tại kết thúc.")
                    : selected == androidx.appcompat.app.AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
                    ? com.ssalab.logger.ui.AppText.t("Tự chuyển sáng/tối theo cài đặt của điện thoại.")
                    : com.ssalab.logger.ui.AppText.t("Lựa chọn được lưu tự động cho lần mở app tiếp theo."));
        });
        AppState.get().connected().observe(getViewLifecycleOwner(), connected -> updateConnection(Boolean.TRUE.equals(connected)));
        merged.switchConfirmation.observe(getViewLifecycleOwner(), confirmed -> {
            if (mergedSwitchDialog != null) {
                mergedSwitchDialog.dismiss();
                mergedSwitchDialog = null;
            }
            if (binding == null) return;
            updateRecording(Boolean.TRUE.equals(AppState.get().recording().getValue()));
            if (confirmed != null) {
                mergedSwitchDialog = new com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
                        .setTitle(R.string.merged_switch_confirmed_title)
                        .setView(createSwitchConfirmationContent(confirmed))
                        .setCancelable(false)
                        .show();
            }
        });
        merged.status.observe(getViewLifecycleOwner(), text->{
            if(binding!=null){
                binding.mergedStatus.setText(com.ssalab.logger.ui.AppText.t(text));
                if (merged.isActive() && !merged.isAwaiting()) selectedActionCode=merged.getLabel();
                updateActionSelection();
            }
        });
        AppState.get().recording().observe(getViewLifecycleOwner(), active -> updateRecording(Boolean.TRUE.equals(active)));
        AppState.get().recognizing().observe(getViewLifecycleOwner(), active -> renderInformation());
        AppState.get().fileName().observe(getViewLifecycleOwner(), binding.tvCurrentFile::setText);
        AppState.get().sampleCount().observe(getViewLifecycleOwner(), n -> binding.tvSampleCount.setText(String.valueOf(n)));
        AppState.get().deviceElapsedMs().observe(getViewLifecycleOwner(), ms -> binding.tvDuration.setText(formatDuration(ms == null ? 0L : ms)));
        AppState.get().actualSampleRateHz().observe(getViewLifecycleOwner(), hz -> {
            float value = hz == null ? 0f : hz;
            binding.tvActualHz.setText(String.format(Locale.getDefault(), "%.2f Hz", value));
            updateSamplingHealth();
        });
        AppState.get().missedSamples().observe(getViewLifecycleOwner(), n -> {
            updateSamplingHealth();
        });
        AppState.get().duplicateSamples().observe(getViewLifecycleOwner(), n -> {
            updateSamplingHealth();
        });
        AppState.get().chartPreparing().observe(
                getViewLifecycleOwner(),
                value -> { renderBackgroundChartProgress(); renderInformation(); }
        );

        AppState.get().chartProgress().observe(
                getViewLifecycleOwner(),
                value -> renderBackgroundChartProgress()
        );

        AppState.get().chartProgressStatus().observe(
                getViewLifecycleOwner(),
                value -> renderBackgroundChartProgress()
        );

        renderBackgroundChartProgress();
        if (!merged.isBusy() && Boolean.TRUE.equals(AppState.get().recording().getValue())) {
            handler.removeCallbacks(timer);
            handler.post(timer);
            long start = AppState.get().getCollectionStartEpochMs();
            if (start > 0) {
                long remaining = Math.max(0, start + selectedDurationSeconds * 1000L - System.currentTimeMillis());
                handler.removeCallbacks(autoStopRunnable);
                handler.postDelayed(autoStopRunnable, remaining);
            }
        }
    }


    private void scan() {
        List<String> needed = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 31) {
            if (requireContext().checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED)
                needed.add(Manifest.permission.BLUETOOTH_SCAN);
            if (requireContext().checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED)
                needed.add(Manifest.permission.BLUETOOTH_CONNECT);
        }
        // Một số máy Samsung vẫn cần quyền/vị trí bật để trả kết quả quét ổn định.
        if (requireContext().checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED)
            needed.add(Manifest.permission.ACCESS_FINE_LOCATION);
        if (needed.isEmpty()) ble.startScan(); else permissionLauncher.launch(needed.toArray(new String[0]));
    }

    private void connect(ScanResult result) { ble.connect(result); }

    private void openLatestTxtFile() {
        if (!ble.isConnected()) {
            toast(com.ssalab.logger.ui.AppText.t("Hãy kết nối thiết bị trong Cài đặt trước"));
            return;
        }

        waitingTxtFile = true;
        waitingTxtList = false;
        txtBuffer.setLength(0);
        showTxtDialog(com.ssalab.logger.ui.AppText.t("Nội dung file TXT"), com.ssalab.logger.ui.AppText.t("Đang tải file gần nhất từ thẻ SD…"));

        // Firmware dùng FILE,0 để gửi 20 dòng cuối của file TXT mới nhất.
        if (!ble.send("FILE,0")) {
            waitingTxtFile = false;
            updateTxtDialog(com.ssalab.logger.ui.AppText.t("Không gửi được lệnh đọc file."));
        }
    }

    private void openTxtFileList() {
        if (!ble.isConnected()) {
            toast(com.ssalab.logger.ui.AppText.t("Hãy kết nối thiết bị trong Cài đặt trước"));
            return;
        }

        waitingTxtList = true;
        waitingTxtFile = false;
        txtBuffer.setLength(0);
        showTxtDialog(com.ssalab.logger.ui.AppText.t("Danh sách file TXT"), com.ssalab.logger.ui.AppText.t("Đang đọc danh sách file trên thẻ SD…"));

        if (!ble.send("LOAD")) {
            waitingTxtList = false;
            updateTxtDialog(com.ssalab.logger.ui.AppText.t("Không gửi được lệnh tải danh sách file."));
        }
    }

    private void requestDownloadFileList() {
        if (!ble.isConnected()) { toast(com.ssalab.logger.ui.AppText.t("Hãy kết nối thiết bị trong Cài đặt trước")); return; }
        if (Boolean.TRUE.equals(AppState.get().recording().getValue())) {
            toast(com.ssalab.logger.ui.AppText.t("Hãy dừng thu trước khi tải file")); return;
        }
        waitingDownloadList = true;
        downloadListBuffer.setLength(0);
        if (!ble.send("LOAD")) {
            waitingDownloadList = false;
            toast(com.ssalab.logger.ui.AppText.t("Không gửi được lệnh đọc danh sách file"));
        } else {
            toast(com.ssalab.logger.ui.AppText.t("Đang đọc danh sách file TXT…"));
        }
    }

    private void showDownloadFilePicker(String listMessage) {
        String[] rawLines = listMessage.split("\\r?\\n");
        java.util.ArrayList<String> names = new java.util.ArrayList<>();
        java.util.ArrayList<Integer> indexes = new java.util.ArrayList<>();

        for (String raw : rawLines) {
            String line = raw.trim();
            if (line.isEmpty() || line.matches("\\d+\\s+Files?")) continue;
            java.util.regex.Matcher m = java.util.regex.Pattern
                    .compile("^(\\d+)\\s+(.+?\\.TXT)(?:\\s+\\d+)?$", java.util.regex.Pattern.CASE_INSENSITIVE)
                    .matcher(line);
            if (m.find()) {
                indexes.add(Integer.parseInt(m.group(1)));
                names.add(m.group(2));
            }
        }

        if (names.isEmpty()) {
            toast(com.ssalab.logger.ui.AppText.t("Không tìm thấy file TXT trên thẻ SD"));
            return;
        }

        new AlertDialog.Builder(requireContext())
                .setTitle(com.ssalab.logger.ui.AppText.t("Chọn file TXT để tải"))
                .setItems(names.toArray(new String[0]), (dialog, which) ->
                        chooseDownloadLocation(indexes.get(which), names.get(which)))
                .setNegativeButton(com.ssalab.logger.ui.AppText.t("Hủy"), null)
                .show();
    }

    private void chooseDownloadLocation(int fileIndex, String remoteName) {
        selectedDownloadIndex = fileIndex;
        String current = remoteName;
        int slash = Math.max(current.lastIndexOf('/'), current.lastIndexOf('\\'));
        if (slash >= 0) current = current.substring(slash + 1);
        if (!current.toUpperCase(Locale.ROOT).endsWith(".TXT")) current += ".TXT";
        downloadFileName = current;

        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("text/plain");
        intent.putExtra(Intent.EXTRA_TITLE, downloadFileName);
        createTxtLauncher.launch(intent);
    }

    private void writeDownloadLine(String line) {
        if (!downloadingTxt || downloadStream == null || downloadCancelled) return;
        try {
            byte[] bytes = (line + "\n").getBytes(StandardCharsets.UTF_8);
            downloadStream.write(bytes);
            downloadReceivedBytes += bytes.length;
            updateDownloadProgress();
        } catch (IOException e) {
            closeDownloadStream();
            toast(com.ssalab.logger.ui.AppText.t("Lỗi lưu file: ") + e.getMessage());
        }
    }

    private void finishDownload() {
        if (!downloadingTxt) return;
        try { if (downloadStream != null) downloadStream.flush(); } catch (IOException ignored) {}
        downloadingTxt = false;
        if (downloadStream != null) {
            try { downloadStream.close(); } catch (IOException ignored) {}
        }
        downloadStream = null;
        if (binding != null) {
            binding.downloadProgress.setProgress(100);
            binding.tvDownloadPercent.setText("100%");
            binding.tvDownloadStatus.setText(com.ssalab.logger.ui.AppText.t("Tải xuống hoàn tất: ") + downloadFileName);
            binding.tvDownloadBytes.setText(formatBytes(downloadReceivedBytes) + " / " + formatBytes(downloadExpectedBytes));
            binding.btnCancelDownload.setVisibility(View.GONE);
        }
        toast(com.ssalab.logger.ui.AppText.t("Đã tải ") + downloadFileName + com.ssalab.logger.ui.AppText.t(" về điện thoại"));
        handler.postDelayed(() -> { if (binding != null) setDownloadProgressVisible(false); }, 2500);
    }

    private void cancelDownload() {
        if (!downloadingTxt) return;
        downloadCancelled = true;
        // Firmware hỗ trợ DOWNLOAD_CANCEL; nếu gói đang trên đường thì app vẫn bỏ qua.
        if (ble != null && ble.isConnected()) ble.send("DOWNLOAD_CANCEL");
        closeDownloadStream();
        if (binding != null) {
            binding.tvDownloadStatus.setText(com.ssalab.logger.ui.AppText.t("Đã hủy tải file"));
            binding.btnCancelDownload.setVisibility(View.GONE);
        }
        toast(com.ssalab.logger.ui.AppText.t("Đã hủy tải file"));
        handler.postDelayed(() -> { if (binding != null) setDownloadProgressVisible(false); }, 1500);
    }

    private void closeDownloadStream() {
        downloadingTxt = false;
        if (downloadStream != null) {
            try { downloadStream.close(); } catch (IOException ignored) {}
        }
        downloadStream = null;
    }

    private void setDownloadProgressVisible(boolean visible) {
        if (binding == null) return;
        binding.downloadProgressContainer.setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    private void beginDownloadProgress(String remoteName, long totalBytes) {
        downloadExpectedBytes = Math.max(0L, totalBytes);
        downloadReceivedBytes = 0L;
        downloadCancelled = false;
        setDownloadProgressVisible(true);
        binding.downloadProgress.setProgress(0);
        binding.tvDownloadPercent.setText("0%");
        binding.tvDownloadStatus.setText(com.ssalab.logger.ui.AppText.t("Đang tải: ") + remoteName);
        binding.tvDownloadBytes.setText("0 B / " + formatBytes(downloadExpectedBytes));
        binding.btnCancelDownload.setVisibility(View.VISIBLE);
    }

    private void updateDownloadProgress() {
        if (binding == null) return;
        int percent = downloadExpectedBytes > 0
                ? (int)Math.min(100L, downloadReceivedBytes * 100L / downloadExpectedBytes)
                : 0;
        binding.downloadProgress.setProgress(percent);
        binding.tvDownloadPercent.setText(percent + "%");
        binding.tvDownloadBytes.setText(formatBytes(downloadReceivedBytes) + " / " + formatBytes(downloadExpectedBytes));
    }

    private String formatBytes(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024L * 1024L) return String.format(Locale.getDefault(), "%.1f KB", bytes / 1024f);
        return String.format(Locale.getDefault(), "%.2f MB", bytes / (1024f * 1024f));
    }

    private void startAutoChartDownload() {
        // Auto chart đã chuyển sang BackgroundChartManager.
        // Giữ method rỗng để tương thích code cũ.
    }

    private void showTxtDialog(String title, String initialText) {
        if (txtDialog != null) {
            txtDialog.dismiss();
        }

        int padding = Math.round(20 * getResources().getDisplayMetrics().density);

        txtDialogContent = new TextView(requireContext());
        txtDialogContent.setText(initialText);
        txtDialogContent.setTextIsSelectable(true);
        txtDialogContent.setTextSize(13);
        txtDialogContent.setTypeface(android.graphics.Typeface.MONOSPACE);
        txtDialogContent.setPadding(padding, padding, padding, padding);

        ScrollView scrollView = new ScrollView(requireContext());
        scrollView.setFillViewport(true);
        scrollView.addView(txtDialogContent,
                new ScrollView.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT));

        txtDialog = new AlertDialog.Builder(requireContext())
                .setTitle(title)
                .setView(scrollView)
                .setNegativeButton(com.ssalab.logger.ui.AppText.t("Đóng"), null)
                .setPositiveButton(com.ssalab.logger.ui.AppText.t("Tải lại"), null)
                .create();

        txtDialog.setOnShowListener(dialog -> {
            txtDialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                if (waitingTxtList) {
                    txtBuffer.setLength(0);
                    updateTxtDialog(com.ssalab.logger.ui.AppText.t("Đang tải lại danh sách file…"));
                    ble.send("LOAD");
                } else {
                    waitingTxtFile = true;
                    txtBuffer.setLength(0);
                    updateTxtDialog(com.ssalab.logger.ui.AppText.t("Đang tải lại file gần nhất…"));
                    ble.send("FILE,0");
                }
            });
        });

        txtDialog.setOnDismissListener(dialog -> {
            waitingTxtFile = false;
            waitingTxtList = false;
            txtDialogContent = null;
            txtDialog = null;
            txtBuffer.setLength(0);
        });

        txtDialog.show();

        if (txtDialog.getWindow() != null) {
            txtDialog.getWindow().setLayout(
                    Math.min(getResources().getDisplayMetrics().widthPixels - padding,
                            Math.round(620 * getResources().getDisplayMetrics().density)),
                    Math.round(getResources().getDisplayMetrics().heightPixels * 0.75f));
        }
    }

    private void appendTxtDialog(String text) {
        if (text == null || text.isEmpty()) return;

        if (txtBuffer.length() > 0) {
            txtBuffer.append('\n');
        }
        txtBuffer.append(text);
        updateTxtDialog(txtBuffer.toString());
    }

    private void updateTxtDialog(String text) {
        if (txtDialogContent == null) return;
        txtDialogContent.setText(text);

        View parent = (View) txtDialogContent.getParent();
        if (parent instanceof ScrollView) {
            parent.post(() -> ((ScrollView) parent).fullScroll(View.FOCUS_DOWN));
        }
    }

    private void openUpdates(boolean wearable) {
        if (isFileOperationActive() || merged.isBusy() ||
                Boolean.TRUE.equals(AppState.get().recording().getValue()) ||
                Boolean.TRUE.equals(AppState.get().recognizing().getValue()) ||
                Boolean.TRUE.equals(AppState.get().chartPreparing().getValue())) {
            toast(com.ssalab.logger.ui.AppText.t("Hãy dừng phiên và chờ thao tác file hoàn tất trước khi cập nhật")); return;
        }
        Intent intent = new Intent(requireContext(), com.ssalab.logger.ui.update.UpdateActivity.class);
        intent.putExtra("wearable", wearable);
        startActivity(intent);
    }

    private boolean isMergedMode() {
        return binding != null && binding.captureModeOptions.getCheckedButtonId() == R.id.captureMerged;
    }

    private void startSelectedCollection() {
        if (Boolean.TRUE.equals(AppState.get().recognizing().getValue())) {
            toast(com.ssalab.logger.ui.AppText.t("Hãy dừng nhận diện ở Tổng quan trước khi thu dữ liệu"));
            return;
        }
        if (!ble.isConnected()) {
            toast(com.ssalab.logger.ui.AppText.t("Hãy kết nối thiết bị trong Cài đặt trước"));
            return;
        }

        String label = selectedActionCode;

        String frequencyText = binding.frequencyDropdown.getText() == null
                ? "100 Hz"
                : binding.frequencyDropdown.getText().toString();

        int hz = frequencyText.startsWith("50") ? 50 : 100;

        if (!isMergedMode()) {
            binding.durationMinutesField.setError(null);
            binding.durationSecondsField.setError(null);
            try {
                selectedDurationSeconds = com.ssalab.logger.data.CollectionDuration.parse(
                        binding.durationMinutes.getText().toString(), binding.durationSeconds.getText().toString());
            } catch (IllegalArgumentException e) {
                binding.durationSecondsField.setError(getString(R.string.collection_duration_error));
                binding.durationSeconds.requestFocus();
                return;
            }
        }

        if(isMergedMode() || merged.isActive()){
            if(merged.isActive())merged.switchLabel(label);
            else if(Boolean.TRUE.equals(AppState.get().recording().getValue())){toast(com.ssalab.logger.ui.AppText.t("Hãy dừng phiên thu riêng trước"));return;}
            else if(!merged.start(label,hz))toast(com.ssalab.logger.ui.AppText.t("Chưa bắt đầu được thu gộp; kiểm tra kết nối và tư thế"));
            else binding.getRoot().post(() -> { if (binding != null) ((android.widget.ScrollView)binding.getRoot()).smoothScrollTo(0,0); });
            updateRecording(Boolean.TRUE.equals(AppState.get().recording().getValue()));
            return;
        }
        startCollection(label, hz);
        binding.getRoot().post(() -> { if (binding != null) ((android.widget.ScrollView)binding.getRoot()).smoothScrollTo(0,0); });
    }


    private String internalLabelForDisplay(String display) {
        if (display == null) return "Walking";
        for (com.ssalab.logger.data.CollectionActions.Action a : com.ssalab.logger.data.CollectionActions.all(requireContext()))
            if (display.equals(a.title()) || display.equals(a.vi) || display.equals(a.en) || display.equals(a.code)) return a.code;
        return "";
    }

    private View createSwitchConfirmationContent(String action) {
        Context context = requireContext();
        float density = getResources().getDisplayMetrics().density;
        android.widget.LinearLayout content = new android.widget.LinearLayout(context);
        content.setOrientation(android.widget.LinearLayout.VERTICAL);
        content.setGravity(Gravity.CENTER_HORIZONTAL);
        content.setPadding(Math.round(24*density), Math.round(12*density),
                Math.round(24*density), Math.round(24*density));
        String gifPath = context.getSharedPreferences("collection_actions", 0).getString("gif_" + action, "");
        View illustration;
        if (!gifPath.isEmpty() && new java.io.File(gifPath).isFile()) {
            illustration = new com.ssalab.logger.ui.ActionGifView(context, gifPath);
        } else {
            android.widget.ImageView image = new android.widget.ImageView(context);
            image.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
            com.ssalab.logger.ui.AnimatedActionIcon.show(image,
                    com.ssalab.logger.ui.ActivityPresentation.forLabel(action).icon);
            illustration = image;
        }
        illustration.setContentDescription(displayLabelForInternal(action));
        content.addView(illustration, new android.widget.LinearLayout.LayoutParams(
                Math.round(112*density), Math.round(112*density)));
        TextView message = new TextView(context);
        message.setText(getString(R.string.merged_switch_confirmed_message, displayLabelForInternal(action)));
        message.setTextSize(16);
        message.setGravity(Gravity.CENTER);
        message.setTextColor(ContextCompat.getColor(context, R.color.text_primary));
        android.widget.LinearLayout.LayoutParams textParams = new android.widget.LinearLayout.LayoutParams(-1, -2);
        textParams.topMargin = Math.round(12*density);
        content.addView(message, textParams);
        return content;
    }

    private String displayLabelForInternal(String internal) {
        return com.ssalab.logger.data.CollectionActions.title(requireContext(), internal == null ? "Walking" : internal);
    }

    private void refreshActionChoices() {
        java.util.List<com.ssalab.logger.data.CollectionActions.Action> actions = com.ssalab.logger.data.CollectionActions.all(requireContext());
        java.util.List<String> titles = new java.util.ArrayList<>();
        binding.actionChoices.removeAllViews();
        for (com.ssalab.logger.data.CollectionActions.Action a : actions) {
            titles.add(a.title());
            float density = getResources().getDisplayMetrics().density;
            com.google.android.material.card.MaterialCardView card = new com.google.android.material.card.MaterialCardView(requireContext());
            android.widget.GridLayout.LayoutParams grid = new android.widget.GridLayout.LayoutParams();
            grid.width = 0; grid.height = Math.round(88 * density);
            grid.columnSpec = android.widget.GridLayout.spec(android.widget.GridLayout.UNDEFINED, 1f);
            grid.setMargins(Math.round(3*density), Math.round(3*density), Math.round(3*density), Math.round(3*density));
            card.setLayoutParams(grid); card.setRadius(12*density); card.setCardElevation(0);
            card.setTag(a.code); card.setClickable(true); card.setFocusable(true);
            card.setContentDescription(a.title());
            android.widget.LinearLayout content = new android.widget.LinearLayout(requireContext());
            content.setOrientation(android.widget.LinearLayout.VERTICAL); content.setGravity(android.view.Gravity.CENTER);
            content.setPadding(Math.round(4*density),Math.round(6*density),Math.round(4*density),Math.round(6*density));
            String gifPath = requireContext().getSharedPreferences("collection_actions",0).getString("gif_"+a.code, "");
            android.view.View illustration;
            if (!gifPath.isEmpty() && new java.io.File(gifPath).isFile()) {
                illustration = new com.ssalab.logger.ui.ActionGifView(requireContext(), gifPath);
            } else {
                android.widget.ImageView icon = new android.widget.ImageView(requireContext());
                icon.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
                com.ssalab.logger.ui.AnimatedActionIcon.show(icon, com.ssalab.logger.ui.ActivityPresentation.forLabel(a.code).icon);
                illustration = icon;
            }
            content.addView(illustration, new android.widget.LinearLayout.LayoutParams(-1, Math.round(44*density)));
            TextView title = new TextView(requireContext()); title.setTag("actionTitle"); title.setText(a.title()); title.setTextSize(13);
            title.setTextColor(ContextCompat.getColor(requireContext(),R.color.text_primary));
            title.setGravity(android.view.Gravity.CENTER); title.setMaxLines(2);
            title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            content.addView(title,new android.widget.LinearLayout.LayoutParams(-1,Math.round(32*density)));
            android.widget.FrameLayout frame = new android.widget.FrameLayout(requireContext());
            frame.addView(content, new android.widget.FrameLayout.LayoutParams(-1,-1));
            TextView mark = new TextView(requireContext()); mark.setTag("selectionMark");
            mark.setText("✓"); mark.setTextSize(12); mark.setGravity(android.view.Gravity.CENTER);
            mark.setTextColor(ContextCompat.getColor(requireContext(),R.color.on_primary));
            mark.setBackgroundResource(R.drawable.bg_collection_check);
            mark.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            android.widget.FrameLayout.LayoutParams badge = new android.widget.FrameLayout.LayoutParams(
                    Math.round(20*density),Math.round(20*density),android.view.Gravity.TOP|android.view.Gravity.END);
            badge.setMargins(0,Math.round(5*density),Math.round(5*density),0);
            frame.addView(mark,badge); card.addView(frame);

            card.setOnClickListener(v -> {
                if (merged.isSwitchBlocked()) return;
                selectedActionCode=a.code;
                binding.actionDropdown.setText(a.title(), false);
                if (merged.isActive() && !merged.switchLabel(a.code)) selectedActionCode=merged.getLabel();
                updateActionSelection();
            });
            binding.actionChoices.addView(card);
        }
        updateActionSelection();
        binding.actionDropdown.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_dropdown_item_1line, titles));
        binding.actionDropdown.setText(displayLabelForInternal(selectedActionCode), false);
        binding.actionDropdown.setOnItemClickListener((parent, view, position, id) -> {
            if (merged.isSwitchBlocked()) return;
            String next = actions.get(position).code;
            selectedActionCode = merged.isActive() && !merged.switchLabel(next) ? merged.getLabel() : next;
            refreshActionChoices();
        });
    }

    private void updateActionSelection() {
        binding.selectedActionSummary.setText(getString(R.string.collection_selected_action, displayLabelForInternal(selectedActionCode)));
        if (merged != null) updateRecording(Boolean.TRUE.equals(AppState.get().recording().getValue()));
        for (int i=0;i<binding.actionChoices.getChildCount();i++) {
            com.google.android.material.card.MaterialCardView card = (com.google.android.material.card.MaterialCardView)binding.actionChoices.getChildAt(i);
            boolean selected = selectedActionCode.equals(card.getTag());
            card.setStrokeWidth(Math.round((selected ? 2 : 1)*getResources().getDisplayMetrics().density));
            card.setStrokeColor(ContextCompat.getColor(requireContext(), selected ? R.color.primary : R.color.glass_stroke));
            card.setCardBackgroundColor(ContextCompat.getColor(requireContext(),selected ? R.color.collection_selected : R.color.glass_surface));
            card.setSelected(selected);
            View mark=card.findViewWithTag("selectionMark");
            if (mark != null) mark.setVisibility(selected ? View.VISIBLE : View.GONE);
            TextView actionTitle=card.findViewWithTag("actionTitle");
            if (actionTitle != null) {
                actionTitle.setTypeface(null, selected ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
                actionTitle.setTextColor(ContextCompat.getColor(requireContext(),selected ? R.color.primary : R.color.text_primary));
            }
            card.setContentDescription((selected ? getString(R.string.action_selected_prefix) : "") + displayLabelForInternal((String)card.getTag()));
        }
    }

    private void showAddAction() {
        android.widget.LinearLayout fields=new android.widget.LinearLayout(requireContext());
        fields.setOrientation(android.widget.LinearLayout.VERTICAL);
        int padding=Math.round(20*getResources().getDisplayMetrics().density);fields.setPadding(padding,0,padding,0);
        android.widget.EditText code=new android.widget.EditText(requireContext()); code.setHint(com.ssalab.logger.ui.AppText.t("Mã hành động (ví dụ: Cycling)"));
        code.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        android.widget.EditText vi=new android.widget.EditText(requireContext());vi.setHint(com.ssalab.logger.ui.AppText.t("Tên tiếng Việt"));
        android.widget.EditText en=new android.widget.EditText(requireContext());en.setHint(com.ssalab.logger.ui.AppText.t("Tên tiếng Anh"));
        code.setSingleLine(true);vi.setSingleLine(true);en.setSingleLine(true);
        fields.addView(code);fields.addView(vi);fields.addView(en);
        if (pendingActionGif != null) { pendingActionGif.delete(); pendingActionGif=null; }
        com.google.android.material.button.MaterialButton pickGif = new com.google.android.material.button.MaterialButton(requireContext());
        pickGif.setText(R.string.action_gif_pick); pickGif.setAllCaps(false);
        gifSelectionLabel = new TextView(requireContext()); gifSelectionLabel.setText(R.string.action_gif_optional);
        fields.addView(pickGif); fields.addView(gifSelectionLabel);
        pickGif.setOnClickListener(v -> actionGifLauncher.launch(new String[]{"image/gif"}));
        androidx.appcompat.app.AlertDialog dialog=new com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
                .setTitle(com.ssalab.logger.ui.AppText.t("Thêm hành động mới")).setView(fields)
                .setNegativeButton(com.ssalab.logger.ui.AppText.t("Hủy"), null).setPositiveButton(com.ssalab.logger.ui.AppText.t("Lưu"), null).create();
        dialog.setOnShowListener(d -> dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String value=code.getText().toString().trim();
            if (!com.ssalab.logger.data.CollectionActions.add(requireContext(),value,vi.getText().toString().trim(),en.getText().toString().trim())) {
                code.setError(com.ssalab.logger.ui.AppText.t("Mã 1–32 ký tự, bắt đầu bằng chữ; tên và mã không được trùng hoặc để trống."));return;
            }
            if (pendingActionGif != null) {
                java.io.File folder = new java.io.File(requireContext().getFilesDir(), "action_gifs");
                java.io.File target = new java.io.File(folder, value+".gif");
                if ((folder.isDirectory() || folder.mkdirs()) && pendingActionGif.renameTo(target)) {
                    requireContext().getSharedPreferences("collection_actions",0).edit().putString("gif_"+value,target.getAbsolutePath()).commit();
                    pendingActionGif=null;
                } else toast(getString(R.string.action_gif_save_failed));
            }
            selectedActionCode=value;refreshActionChoices();dialog.dismiss();
        }));
        dialog.setOnDismissListener(d -> { gifSelectionLabel=null; if(pendingActionGif!=null){pendingActionGif.delete();pendingActionGif=null;} });
        dialog.show();
    }

    private int parseDurationSeconds(String text) {
        if (text == null) return 60;

        String s = text.trim().toLowerCase(Locale.ROOT);

        try {
            int value = Integer.parseInt(s.replaceAll("[^0-9]", ""));
            if ((s.contains("phút") || s.contains("min"))) return Math.max(1, value) * 60;
            return Math.max(10, value);
        } catch (Exception e) {
            return 60;
        }
    }

    private void startCollection(String label, int frequencyHz) {
        if (!com.ssalab.logger.data.CollectionActions.contains(requireContext(), label)) {
            toast(com.ssalab.logger.ui.AppText.t("Hãy chọn một hoạt động trong danh sách thu dữ liệu"));
            return;
        }
        if (!ble.isConnected()) { toast(com.ssalab.logger.ui.AppText.t("Hãy kết nối thiết bị trong Cài đặt trước")); return; }
        lockedLabel = label;
        lockedFrequencyHz = frequencyHz == 50 ? 50 : 100;
        lastRecordingRemoteFile = "";
        AppState.get().setLockedLabel(label);
        AppState.get().setTargetSampleRateHz(lockedFrequencyHz);
        AppState.get().setAction(label);
        AppState.get().setFileName(label + ".TXT");
        AppState.get().setCollectionStartEpochMs(System.currentTimeMillis());
        AppState.get().resetSamplingDiagnostics();
        if (ble.send("START," + label + "," + lockedFrequencyHz)) {
            AppState.get().setRecording(true);
            AppState.get().setRecognizing(false);

            handler.removeCallbacks(timer);
            handler.post(timer);

            handler.removeCallbacks(autoStopRunnable);
            handler.postDelayed(
                    autoStopRunnable,
                    selectedDurationSeconds * 1000L
            );

            binding.cardLastCollection.setVisibility(View.GONE);
            binding.chartProgressContainer.setVisibility(View.GONE);

            toast(
                    com.ssalab.logger.ui.AppText.t("Bắt đầu thu ") + label +
                    " • " + lockedFrequencyHz + " Hz" +
                    " • " + selectedDurationSeconds + com.ssalab.logger.ui.AppText.t(" giây")
            );
        }
    }

    private void stopCollection() {
        if(merged!=null&&merged.isActive()){
            merged.finish();handler.removeCallbacks(timer);handler.removeCallbacks(autoStopRunnable);return;
        }
        if (ble.send("STOP")) {
            AppState.get().setRecording(false);
            AppState.get().setRecognizing(false);
            AppState.get().setLockedLabel("");
        }
        handler.removeCallbacks(timer);
        handler.removeCallbacks(autoStopRunnable);
    }

    private void updateConnection(boolean connected) {
        if (binding == null) return;
        binding.tvConnection.setText(connected ? com.ssalab.logger.ui.AppText.t("Đã kết nối BLE") : com.ssalab.logger.ui.AppText.t("Chưa kết nối"));
        binding.tvBleSignal.setText(connected ? com.ssalab.logger.ui.AppText.t("Đã kết nối") : com.ssalab.logger.ui.AppText.t("Chưa có dữ liệu"));
        binding.btnDisconnect.setEnabled(connected);
        renderInformation();
    }

    private void updateRecording(boolean active) {
        if (binding == null) return;
        boolean grouped=merged!=null&&(isMergedMode()||merged.isBusy());
        binding.captureModeOptions.setEnabled(!active&&!merged.isBusy());
        for (int i=0;i<binding.captureModeOptions.getChildCount();i++) binding.captureModeOptions.getChildAt(i).setEnabled(!active&&!merged.isBusy());
        binding.captureModeHint.setText(grouped ? R.string.capture_merged_help : R.string.capture_single_help);
        
        boolean canSelect = !merged.isSwitchBlocked() && (!active || merged.isActive()) && !(merged.isBusy() && !merged.isActive());
        binding.actionDropdown.setEnabled(canSelect);
        binding.actionField.setVisibility(View.GONE);
        binding.actionChoices.setVisibility(View.VISIBLE);
        for (int i=0; i<binding.actionChoices.getChildCount(); i++) {
            View choice=binding.actionChoices.getChildAt(i);
            choice.setEnabled(canSelect); choice.setAlpha(canSelect ? 1f : 0.6f);
        }
        binding.btnAddAction.setEnabled(!active && !merged.isBusy());
        binding.frequencyDropdown.setEnabled(!active && !merged.isBusy());
        binding.durationMinutes.setEnabled(!active && !grouped);
        binding.durationSeconds.setEnabled(!active && !grouped);
        binding.durationField.setVisibility(grouped ? View.GONE : View.VISIBLE);
        binding.mergedStatus.setVisibility(grouped ? View.VISIBLE : View.GONE);
        binding.actionField.setHelperText(grouped
                ? com.ssalab.logger.ui.AppText.t("Chạm hành động khác để chuyển; nghỉ 1 giây trước khi ghi tiếp.")
                : com.ssalab.logger.ui.AppText.t("Mỗi tư thế được lưu thành một file riêng."));
        binding.btnStart.setEnabled(!active && !merged.isBusy());
        
        binding.btnStart.setVisibility(merged.isActive() ? View.GONE : View.VISIBLE);
        binding.btnStart.setText(getString(R.string.ui_text_122));
        binding.btnStop.setText(grouped ? getString(R.string.collection_finish_session) : getString(R.string.ui_text_123));
        binding.btnStart.setStateListAnimator(null);
        binding.btnStart.setAlpha(1f);
        binding.btnStart.setStrokeWidth(active ? Math.round(getResources().getDisplayMetrics().density) : 0);
        binding.btnStart.setStrokeColor(android.content.res.ColorStateList.valueOf(
                ContextCompat.getColor(requireContext(), R.color.stroke)));
        binding.btnStart.setTranslationY(active ? 2f * getResources().getDisplayMetrics().density : 0f);
        binding.btnStart.setElevation(active ? 0f : 2f * getResources().getDisplayMetrics().density);
        int startTint = ContextCompat.getColor(requireContext(), active ? R.color.surface_variant : R.color.primary);
        int startText = ContextCompat.getColor(requireContext(), active ? R.color.text_secondary : R.color.on_primary);
        binding.btnStart.setBackgroundTintList(android.content.res.ColorStateList.valueOf(startTint));
        binding.btnStart.setTextColor(startText);
        binding.btnStart.setIconTint(android.content.res.ColorStateList.valueOf(startText));
        binding.btnStop.setEnabled(active);
        if (active && lockedLabel.isEmpty()) {
            lockedLabel = AppState.get().getLockedLabelValue();
        }
        if(merged.isActive())lockedLabel=merged.getLabel();
        binding.tvCollectionState.setText(merged.isBusy() ? com.ssalab.logger.ui.AppText.t(merged.status.getValue()) : active ? com.ssalab.logger.ui.AppText.t("Đang thu: ") + displayLabelForInternal(lockedLabel) : com.ssalab.logger.ui.AppText.t("Sẵn sàng thu dữ liệu"));
        if (!active) handler.removeCallbacks(timer);
        renderInformation();
    }

    private String installedVersion() {
        try {
            android.content.pm.PackageInfo info = requireContext().getPackageManager()
                    .getPackageInfo(requireContext().getPackageName(), 0);
            return info.versionName + " (" + androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(info) + ")";
        } catch (android.content.pm.PackageManager.NameNotFoundException ignored) {
            return com.ssalab.logger.ui.AppText.t("Chưa xác định");
        }
    }

    private void renderInformation() {
        if (binding == null || ble == null) return;
        AppState state = AppState.get();
        boolean connected = Boolean.TRUE.equals(state.connected().getValue());
        String name = ble.getSavedDeviceName();
        boolean saved = !ble.getSavedDeviceAddress().trim().isEmpty();
        binding.tvAboutDeviceName.setText(saved && name != null && !name.trim().isEmpty() ? name : com.ssalab.logger.ui.AppText.t("Chưa chọn thiết bị"));
        binding.tvAboutDeviceConnection.setText(connected ? com.ssalab.logger.ui.AppText.t("Đã kết nối") : saved ? com.ssalab.logger.ui.AppText.t("Đã lưu · Chưa kết nối") : com.ssalab.logger.ui.AppText.t("Chưa kết nối"));
        binding.tvAboutDeviceConnection.setTextColor(androidx.core.content.ContextCompat.getColor(requireContext(),
                connected ? R.color.primary : R.color.text_secondary));
        String operation = !connected ? com.ssalab.logger.ui.AppText.t("Chưa kết nối")
                : Boolean.TRUE.equals(state.recording().getValue()) ? com.ssalab.logger.ui.AppText.t("Đang thu dữ liệu")
                : Boolean.TRUE.equals(state.recognizing().getValue()) ? com.ssalab.logger.ui.AppText.t("Đang nhận diện")
                : Boolean.TRUE.equals(state.chartPreparing().getValue()) ? com.ssalab.logger.ui.AppText.t("Đang xử lý dữ liệu") : com.ssalab.logger.ui.AppText.t("Sẵn sàng");
        binding.tvInfoOperation.setText(operation);
    }

    private void showDeviceInformation() {
        boolean connected = Boolean.TRUE.equals(AppState.get().connected().getValue());
        String address = ble.getSavedDeviceAddress();
        String name = address.trim().isEmpty() ? com.ssalab.logger.ui.AppText.t("Chưa chọn thiết bị") : ble.getSavedDeviceName();
        String message = com.ssalab.logger.ui.AppText.t("Tên thiết bị\n") + name + "\n\n"
                + com.ssalab.logger.ui.AppText.t("Kết nối\n") + (connected ? com.ssalab.logger.ui.AppText.t("Đã kết nối và sẵn sàng nhận dữ liệu") : com.ssalab.logger.ui.AppText.t("Chưa kết nối")) + "\n\n"
                + com.ssalab.logger.ui.AppText.t("Địa chỉ Bluetooth đã lưu\n") + (address.trim().isEmpty() ? com.ssalab.logger.ui.AppText.t("Chưa có") : address) + "\n\n"
                + com.ssalab.logger.ui.AppText.t("Loại kết nối\nBluetooth Low Energy (BLE)\n\n")
                + com.ssalab.logger.ui.AppText.t("Phiên bản thiết bị\n") + binding.tvDeviceVersion.getText() + "\n\n"
                + com.ssalab.logger.ui.AppText.t("Dữ liệu hỗ trợ\nGia tốc, con quay và kết quả nhận diện từ thiết bị đeo.");
        com.ssalab.logger.ui.help.UserGuide.information(requireContext(), com.ssalab.logger.ui.AppText.t("Về thiết bị"), message);
    }

    @Override public void onScanResults(List<ScanResult> results) {
        if (binding == null) return;
        adapter.submit(results);
        binding.tvBleEmpty.setVisibility(results.isEmpty() ? View.VISIBLE : View.GONE);
    }
    @Override public void onStatus(String message) {
        if (binding == null) return;
        renderInformation();
        if ("BLE_DISCONNECTED".equals(message)) updateConnection(false);
        else binding.tvConnection.setText(message);
        // Local scan/connect status is not a device response; only onMessage updates its timestamp.
    }
    @Override public void onMessage(String message) {
        if (binding == null) return;
        updateLastResponseTime();
        if (message.startsWith("OTA:OFF,")) binding.tvDeviceVersion.setText(message.substring(8));
        if (message.startsWith("OTA:READY,")) {
            String[] otaFields = message.split(",");
            if (otaFields.length > 1) binding.tvDeviceVersion.setText(otaFields[1]);
        }

        if (message.equals("DOWNLOAD_CANCELLED")) {
            if (binding != null) {
                binding.tvDownloadStatus.setText(com.ssalab.logger.ui.AppText.t("Đã hủy tải file"));
                binding.btnCancelDownload.setVisibility(View.GONE);
            }
            return;
        }

        // DOWNLOAD: ghi trực tiếp xuống file đã chọn trên điện thoại.
        if (downloadingTxt || autoChartDownloadActive) {
            if (message.startsWith("DOWNLOAD_BEGIN:")) {
                // Nếu không phải tải file thủ công từ tab Thiết bị,
                // BackgroundChartManager sẽ xử lý toàn bộ ở nền.
                if (!downloadingTxt) {
                    return;
                }

                String info = message.substring("DOWNLOAD_BEGIN:".length()).trim();
                int comma = info.lastIndexOf(',');
                String remoteName = comma >= 0 ? info.substring(0, comma).trim() : info;
                long total = 0L;
                if (comma >= 0) {
                    try { total = Long.parseLong(info.substring(comma + 1).trim()); } catch (NumberFormatException ignored) {}
                }
                int slash = Math.max(remoteName.lastIndexOf('/'), remoteName.lastIndexOf('\\'));
                String shortName = slash >= 0 ? remoteName.substring(slash + 1) : remoteName;
                if (!shortName.isEmpty()) downloadFileName = shortName;
                downloadChartCollector =
                        new ImuChartStore.StreamCollector(remoteName);

                if (false && autoChartDownloadActive &&
                        collectionDataCache != null) {
                    collectionDataCache.begin(remoteName);
                }

                if (false && autoChartDownloadActive) {
                    chartExpectedBytes = total;
                    chartReceivedBytes = 0L;
                    setChartProgress(0, com.ssalab.logger.ui.AppText.t("Đang tải TXT để tạo biểu đồ…"));
                }

                if (downloadingTxt) {
                    beginDownloadProgress(downloadFileName, total);
                }
                return;
            }
            if (message.startsWith("DOWNLOAD_DATA:")) {
                String line = message.substring("DOWNLOAD_DATA:".length());

                if (downloadChartCollector != null) {
                    downloadChartCollector.accept(line);
                }

                if (false && autoChartDownloadActive &&
                        collectionDataCache != null) {
                    collectionDataCache.appendLine(line);
                }

                if (false && autoChartDownloadActive) {
                    chartReceivedBytes +=
                            line.getBytes(StandardCharsets.UTF_8).length + 1L;

                    int percent = 0;
                    if (chartExpectedBytes > 0) {
                        percent = (int) Math.min(
                                95L,
                                chartReceivedBytes * 95L / chartExpectedBytes
                        );
                    }

                    setChartProgress(
                            percent,
                            com.ssalab.logger.ui.AppText.t("Đang tải TXT để tạo biểu đồ…")
                    );
                }

                if (downloadingTxt) writeDownloadLine(line);
                return;
            }
            if (message.equals("DOWNLOAD_END")) {
                boolean chartSaved = false;
                String chartLabel = "";

                if (downloadChartCollector != null && imuChartStore != null) {
                    ImuChartStore.Series series = downloadChartCollector.finish();
                    chartLabel = series.label;

                    if (series.points != null && series.points.size() >= 2) {
                        imuChartStore.saveSeries(series);
                        chartSaved = true;
                    }

                    downloadChartCollector = null;
                }

                if (downloadingTxt) {
                    finishDownload();
                } else if (autoChartDownloadActive) {
                    autoChartDownloadActive = false;

                    if (chartSaved) {
                        setChartProgress(100, com.ssalab.logger.ui.AppText.t("Biểu đồ đã sẵn sàng: ") + chartLabel);
                        toast(com.ssalab.logger.ui.AppText.t("Đã tạo biểu đồ ") + chartLabel);

                        handler.postDelayed(() -> {
                            if (binding != null) {
                                binding.chartProgressContainer.setVisibility(View.GONE);
                            }
                        }, 2500);
                    } else {
                        setChartProgress(0, com.ssalab.logger.ui.AppText.t("Không tạo được biểu đồ"));
                        toast(com.ssalab.logger.ui.AppText.t("Không tạo được biểu đồ: file không có dữ liệu IMU hợp lệ"));
                    }
                }
                return;
            }
            if (message.startsWith("DOWNLOAD_ERROR") || message.startsWith("ERR_")) {
                downloadChartCollector = null;
                autoChartDownloadActive = false;

                if (collectionDataCache != null) {
                    collectionDataCache.abort();
                }

                closeDownloadStream();
                toast(com.ssalab.logger.ui.AppText.t("Tải file thất bại: ") + message);
                return;
            }
        }

        // Dữ liệu file TXT được hiển thị trong popup riêng, không ghi vào vùng kết nối BLE.
        if (waitingTxtFile) {
            if (message.startsWith("FILE:")) {
                String fileName = message.substring(5).trim();
                txtBuffer.setLength(0);
                appendTxtDialog("File: " + fileName);
                return;
            }
            if (message.startsWith("SIZE:")) {
                appendTxtDialog(com.ssalab.logger.ui.AppText.t("Dung lượng: ") + message.substring(5).trim() + " byte");
                appendTxtDialog("--------------------------------");
                return;
            }
            if (message.startsWith("DATA:")) {
                appendTxtDialog(message.substring(5));
                return;
            }
            if (message.equals("END_FILE")) {
                waitingTxtFile = false;
                if (txtBuffer.length() == 0) {
                    updateTxtDialog(com.ssalab.logger.ui.AppText.t("File không có dữ liệu."));
                }
                return;
            }
            if (message.equals("0 File") || message.startsWith("ERR_") ||
                    message.toLowerCase(Locale.ROOT).contains("not ready")) {
                waitingTxtFile = false;
                updateTxtDialog(message);
                return;
            }
        }

        if (waitingDownloadList) {
            if (downloadListBuffer.length() > 0) downloadListBuffer.append('\n');
            downloadListBuffer.append(message);
            if (message.matches("\\d+\\s+Files?")) {
                waitingDownloadList = false;
                String completeList = downloadListBuffer.toString();
                downloadListBuffer.setLength(0);
                showDownloadFilePicker(completeList);
            } else if (message.equals("0 File") || message.startsWith("ERR_")) {
                waitingDownloadList = false;
                downloadListBuffer.setLength(0);
                toast(message);
            }
            return;
        }

        if (waitingTxtList) {
            appendTxtDialog(message);
            if (message.matches("\\d+\\s+Files?") || message.equals("0 File") || message.startsWith("ERR_")) {
                waitingTxtList = false;
            }
            return;
        }
        if (message.contains("SD_OK") || message.contains("SD initialized") || message.startsWith("FILE:") || message.startsWith("STARTED")) {
            binding.tvSdStatus.setText(com.ssalab.logger.ui.AppText.t("Sẵn sàng"));
        } else if (message.contains("SD_NOT_READY") || message.contains("SD not ready") || message.contains("ERR_SD")) {
            binding.tvSdStatus.setText(com.ssalab.logger.ui.AppText.t("Lỗi thẻ SD"));
        }
        String lower = message.toLowerCase(Locale.ROOT);

        // FILE:/writing to file: có thể là phản hồi cũ hoặc dữ liệu khi xem danh sách file.
        // Khi đang thu, không cho các gói này đổi tên file sang nhãn khác.
        if (message.startsWith("FILE:") || lower.startsWith("writing to file:")) {
            String receivedFile = message.substring(message.indexOf(':') + 1).trim();
            boolean recordingNow = Boolean.TRUE.equals(AppState.get().recording().getValue());
            String sessionLabel = AppState.get().getLockedLabelValue();

            // Giữ đường dẫn thật do ESP32 trả về để tự tải CHÍNH XÁC file vừa thu.
            if (lower.startsWith("writing to file:") && !receivedFile.isEmpty()) {
                lastRecordingRemoteFile = receivedFile;
            }

            if (!receivedFile.isEmpty()) {
                AppState.get().setFileName(receivedFile);
            }
        }
        if (lower.startsWith("stop:")) {
            AppState.get().setRecording(false);
            AppState.get().setRecognizing(false);
        }
        if (message.startsWith("RECORD:")) {
            parseSamplingStatus(message.substring("RECORD:".length()), false);
        }
        if (message.startsWith("RESULT:")) {
            parseSamplingStatus(message.substring("RESULT:".length()), true);
        }
    }

    @Override public void onImuSample(ImuSample sample, long receivedAtMs) {
        // DATA: can also be a TXT preview line; keep the original file flow intact.
        if (isFileOperationActive()) onMessage(sample.message);
        else updateLastResponseTime();
    }

    private void updateLastResponseTime() {
        long now = SystemClock.elapsedRealtime();
        if (binding == null || now - lastResponseUiAt < 1000) return;
        lastResponseUiAt = now;
        binding.tvLastResponse.setText(clockFormat.format(new Date()));
    }
    private void showLastCollectionResult(String label) {
        if (binding == null) return;

        Long elapsed = AppState.get().deviceElapsedMs().getValue();
        Long samples = AppState.get().sampleCount().getValue();
        Float actualHz = AppState.get().actualSampleRateHz().getValue();
        Long missed = AppState.get().missedSamples().getValue();
        Long duplicated = AppState.get().duplicateSamples().getValue();
        String file = AppState.get().fileName().getValue();

        binding.cardLastCollection.setVisibility(View.VISIBLE);
        binding.tvLastCollectionLabel.setText(com.ssalab.logger.ui.AppText.t("Trạng thái: ") + label);
        binding.tvLastCollectionDuration.setText(
                com.ssalab.logger.ui.AppText.t("Thời gian: ") + formatDuration(elapsed == null ? 0L : elapsed)
        );
        binding.tvLastCollectionSamples.setText(
                com.ssalab.logger.ui.AppText.t("Số mẫu: ") + (samples == null ? 0L : samples)
        );
        binding.tvLastCollectionHz.setText(
                String.format(
                        Locale.getDefault(),
                        com.ssalab.logger.ui.AppText.t("Tần số thực tế: %.2f Hz"),
                        actualHz == null ? 0f : actualHz
                )
        );
        binding.tvLastCollectionFile.setText(
                "File: " + (file == null ? "—" : file)
        );
    }

    private void renderBackgroundChartProgress() {
        if (binding == null) return;

        AppState state = AppState.get();

        Boolean preparing =
                state.chartPreparing().getValue();

        Integer progress =
                state.chartProgress().getValue();

        String status =
                state.chartProgressStatus().getValue();

        int p =
                progress == null
                        ? 0
                        : Math.max(
                                0,
                                Math.min(100, progress)
                        );

        boolean visible =
                Boolean.TRUE.equals(preparing)
                        || p > 0;

        binding.chartProgressContainer.setVisibility(
                visible
                        ? View.VISIBLE
                        : View.GONE
        );

        if (!visible) return;

        binding.chartProgress.setProgressCompat(
                p,
                true
        );

        binding.tvChartProgressPercent.setText(
                p + "%"
        );

        binding.tvChartProgressStatus.setText(
                status == null
                        || status.trim().isEmpty()
                        ? com.ssalab.logger.ui.AppText.t("Đang chuẩn bị biểu đồ…")
                        : status
        );
    }

    private void setChartProgress(int percent, String status) {
        if (binding == null) return;

        int p = Math.max(0, Math.min(100, percent));
        binding.chartProgressContainer.setVisibility(View.VISIBLE);
        binding.chartProgress.setProgressCompat(p, true);
        binding.tvChartProgressPercent.setText(p + "%");
        binding.tvChartProgressStatus.setText(status);
    }

    private void parseSamplingStatus(String payload, boolean finalResult) {
        // Firmware mới: label,count,elapsedMs,actualHz,missed,duplicates
        // Tương thích firmware cũ: label,count
        String[] p = payload.split(",");
        if (p.length < 2) return;

        try { AppState.get().setSampleCount(Long.parseLong(p[1].trim())); } catch (NumberFormatException ignored) {}
        if (p.length >= 3) try { AppState.get().setDeviceElapsedMs(Long.parseLong(p[2].trim())); } catch (NumberFormatException ignored) {}
        if (p.length >= 4) try { AppState.get().setActualSampleRateHz(Float.parseFloat(p[3].trim())); } catch (NumberFormatException ignored) {}
        if (p.length >= 5) try { AppState.get().setMissedSamples(Long.parseLong(p[4].trim())); } catch (NumberFormatException ignored) {}
        if (p.length >= 6) try { AppState.get().setDuplicateSamples(Long.parseLong(p[5].trim())); } catch (NumberFormatException ignored) {}
        if (p.length >= 7) try { AppState.get().setTargetSampleRateHz(Integer.parseInt(p[6].trim())); } catch (NumberFormatException ignored) {}

        if (finalResult) {
            final String finishedLabel = p[0].trim();
            if (merged != null && (merged.isBusy() || "dataset all.txt".equals(AppState.get().fileName().getValue()))) {
                binding.tvCollectionState.setText(merged.status.getValue());
                return;
            }

            saveCollectionSession();
            AppState.get().setRecording(false);
            AppState.get().setRecognizing(false);
            AppState.get().setAction(finishedLabel);
            handler.removeCallbacks(timer);
            showSamplingSummary();
            showLastCollectionResult(finishedLabel);

            AppState.get().setLockedLabel("");
        }
    }

    private String formatDuration(long ms) {
        long totalSeconds = Math.max(0L, ms) / 1000L;
        long hours = totalSeconds / 3600L;
        long minutes = (totalSeconds / 60L) % 60L;
        long seconds = totalSeconds % 60L;
        long centiseconds = (Math.max(0L, ms) % 1000L) / 10L;
        if (hours > 0) {
            return String.format(Locale.getDefault(), "%02d:%02d:%02d.%02d", hours, minutes, seconds, centiseconds);
        }
        return String.format(Locale.getDefault(), "%02d:%02d.%02d", minutes, seconds, centiseconds);
    }

    private void updateSamplingHealth() {
        if (binding == null) return;
        if(merged!=null&&merged.isBusy()){binding.tvSamplingHealth.setText(com.ssalab.logger.ui.AppText.t("Thu gộp: số mẫu và nhịp BLE thực nhận"));return;}
        Float hzObj = AppState.get().actualSampleRateHz().getValue();
        Long missedObj = AppState.get().missedSamples().getValue();
        Long dupObj = AppState.get().duplicateSamples().getValue();
        float hz = hzObj == null ? 0f : hzObj;
        long missed = missedObj == null ? 0L : missedObj;
        long dup = dupObj == null ? 0L : dupObj;

        if (hz <= 0f) {
            binding.tvSamplingHealth.setText(com.ssalab.logger.ui.AppText.t("Chưa có dữ liệu kiểm chứng"));
        } else {
            int target = AppState.get().getTargetSampleRateHzValue();
            float tolerance = target * 0.03f;
            if (missed == 0 && dup == 0 && Math.abs(hz - target) <= tolerance) {
                binding.tvSamplingHealth.setText(com.ssalab.logger.ui.AppText.t("✓ Thu dữ liệu ổn định ở ") + target + " Hz");
            } else {
                binding.tvSamplingHealth.setText(com.ssalab.logger.ui.AppText.t("⚠ Kiểm tra lại: Hz/mất mẫu/trùng mẫu chưa đạt"));
            }
        }
    }


    private void saveCollectionSession() {
        if (localStore == null) return;
        HistoryItem item = new HistoryItem();
        item.label = lockedLabel.isEmpty() ? AppState.get().getLockedLabelValue() : lockedLabel;
        long start = AppState.get().getCollectionStartEpochMs();
        long end = System.currentTimeMillis();
        SimpleDateFormat df = new SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault());
        item.startTime = start > 0 ? df.format(new Date(start)) : "—";
        item.endTime = df.format(new Date(end));
        item.samples = valueOf(AppState.get().sampleCount().getValue());
        String exactFile = lastRecordingRemoteFile;

        if (exactFile == null || exactFile.trim().isEmpty()) {
            exactFile = AppState.get().fileName().getValue();
        }

        item.fileName =
                exactFile == null || exactFile.trim().isEmpty()
                        ? item.label + ".TXT"
                        : exactFile.trim();
        item.targetHz = AppState.get().getTargetSampleRateHzValue();
        item.actualHz = AppState.get().actualSampleRateHz().getValue() == null ? 0f : AppState.get().actualSampleRateHz().getValue();
        item.missedSamples = valueOf(AppState.get().missedSamples().getValue());
        item.duplicateSamples = valueOf(AppState.get().duplicateSamples().getValue());
        if (!item.fileName.toLowerCase(Locale.ROOT).endsWith("dataset all.txt")) localStore.addCollection(item);
    }

    private void showSamplingSummary() {
        if (!isAdded()) return;
        long count = valueOf(AppState.get().sampleCount().getValue());
        long elapsed = valueOf(AppState.get().deviceElapsedMs().getValue());
        float hz = AppState.get().actualSampleRateHz().getValue() == null ? 0f : AppState.get().actualSampleRateHz().getValue();
        String label = lockedLabel.isEmpty() ? AppState.get().getLockedLabelValue() : lockedLabel;

        int targetHz = AppState.get().getTargetSampleRateHzValue();
        String message = com.ssalab.logger.ui.AppText.t("Trạng thái: ") + label + "\n"
                + com.ssalab.logger.ui.AppText.t("Tần số cài đặt: ") + targetHz + " Hz\n"
                + com.ssalab.logger.ui.AppText.t("Thời gian: ") + formatDuration(elapsed) + "\n"
                + com.ssalab.logger.ui.AppText.t("Số mẫu thực tế: ") + count + "\n"
                + String.format(
                        Locale.getDefault(),
                        com.ssalab.logger.ui.AppText.t("Tần số thực tế: %.2f Hz"),
                        hz
                );

        new AlertDialog.Builder(requireContext())
                .setTitle(com.ssalab.logger.ui.AppText.t("Kết quả kiểm chứng thu dữ liệu"))
                .setMessage(message)
                .setPositiveButton(com.ssalab.logger.ui.AppText.t("Đóng"), null)
                .show();
    }

    private long valueOf(Long value) { return value == null ? 0L : value; }

    private void toast(String s) { Toast.makeText(requireContext(), s, Toast.LENGTH_SHORT).show(); }

    @Override
    public void onResume() {
        super.onResume();
        renderInformation();
        if (ble != null) {
            ble.setListener(this);
            handler.postDelayed(() -> {
                if (binding != null && !collectionMode && !isFileOperationActive() &&
                    !Boolean.TRUE.equals(AppState.get().recording().getValue()) &&
                    !Boolean.TRUE.equals(AppState.get().recognizing().getValue()))
                    com.ssalab.logger.ui.update.WearableUpdater.get(requireContext()).query();
            }, 700);
        }
    }

    @Override public void onSaveInstanceState(@NonNull Bundle out) {
        super.onSaveInstanceState(out);
        if (binding == null) return;
        out.putString("formAction", selectedActionCode);
        out.putString("formFrequency", binding.frequencyDropdown.getText().toString());
        out.putString("formDurationMinutes", binding.durationMinutes.getText().toString());
        out.putString("formDurationSeconds", binding.durationSeconds.getText().toString());
        out.putInt("durationSeconds", selectedDurationSeconds);
        out.putInt("lockedFrequencyHz", lockedFrequencyHz);
        out.putString("lastRecordingRemoteFile", lastRecordingRemoteFile);
    }

    @Override
    public void onDestroyView() {
        if (mergedSwitchDialog != null) {
            mergedSwitchDialog.dismiss();
            mergedSwitchDialog = null;
        }
        handler.removeCallbacksAndMessages(null);
        closeDownloadStream();
        if (txtDialog != null) {
            txtDialog.dismiss();
        }
        if (ble != null) {
            ble.stopScan();
            ble.removeListener(this);
        }
        super.onDestroyView();
        binding = null;
    }
}
