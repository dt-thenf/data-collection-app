package com.ssalab.logger.data;

import android.content.Context;
import com.ssalab.logger.R;
import com.ssalab.logger.ui.AppText;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/* JADX INFO: loaded from: classes8.dex */
public final class CollectionDataCache {
    private final File dir;
    private File finalFile;
    private File tempFile;
    private BufferedWriter writer;

    public CollectionDataCache(Context context) {
        this.dir = new File(context.getApplicationContext().getFilesDir(), "collection_txt_cache");
        if (this.dir.exists()) {
            return;
        }
        this.dir.mkdirs();
    }

    private void copyFile(File file, File file2) throws Exception {
        try (FileInputStream fileInputStream = new FileInputStream(file);
             FileOutputStream fileOutputStream = new FileOutputStream(file2)) {
            byte[] bArr = new byte[8192];
            int i;
            while ((i = fileInputStream.read(bArr)) > 0) {
                fileOutputStream.write(bArr, 0, i);
            }
        }
    }

    private File fileFor(String str) {
        String strReplaceAll = str == null ? "unknown.TXT" : str.replace('\\', '_').replace('/', '_').replaceAll("[^A-Za-z0-9._-]", "_");
        if (strReplaceAll.trim().isEmpty()) {
            strReplaceAll = "unknown.TXT";
        }
        return new File(this.dir, strReplaceAll);
    }

    public synchronized void abort() {
        try {
            if (this.writer != null) {
                this.writer.close();
            }
        } catch (Exception e) {
        }
        if (this.tempFile != null && this.tempFile.exists()) {
            this.tempFile.delete();
        }
        this.writer = null;
        this.tempFile = null;
        this.finalFile = null;
    }

    public synchronized void appendLine(String str) {
        if (this.writer == null) {
            return;
        }
        try {
            this.writer.write(str == null ? "" : str);
            this.writer.newLine();
        } catch (Exception e) {
        }
    }

    public synchronized void begin(String str) {
        abort();
        try {
            this.finalFile = fileFor(str);
            this.tempFile = new File(this.dir, this.finalFile.getName() + ".part");
            this.writer = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(this.tempFile, false), StandardCharsets.UTF_8));
        } catch (Exception e) {
            this.writer = null;
            this.tempFile = null;
            this.finalFile = null;
        }
    }

    public synchronized long fileSize(String str) {
        File fileFileFor;
        fileFileFor = fileFor(str);
        return fileFileFor.exists() ? fileFileFor.length() : 0L;
    }

    public synchronized void finish() {
        if (this.writer == null) {
            return;
        }
        try {
            this.writer.flush();
            this.writer.close();
            if (this.finalFile != null && this.tempFile != null) {
                if (this.finalFile.exists()) {
                    this.finalFile.delete();
                }
                if (!this.tempFile.renameTo(this.finalFile)) {
                    copyFile(this.tempFile, this.finalFile);
                    this.tempFile.delete();
                }
            }
        } catch (Exception e) {
        } finally {
            this.writer = null;
            this.tempFile = null;
            this.finalFile = null;
        }
    }

    public synchronized boolean has(String str) {
        return fileFor(str).exists();
    }

    public synchronized String mergedSummary(Context context, String str) {
        LinkedHashMap<String, Long> linkedHashMap = new LinkedHashMap<>();
        StringBuilder sb;
        try {
            try (BufferedReader bufferedReader = new BufferedReader(new InputStreamReader(new FileInputStream(fileFor(str)), StandardCharsets.UTF_8))) {
                String line;
                while ((line = bufferedReader.readLine()) != null) {
                    String[] strArrSplit = line.trim().split(",");
                    if (strArrSplit.length >= 8) {
                        try {
                            Double.parseDouble(strArrSplit[0].trim());
                            Double.parseDouble(strArrSplit[1].trim());
                            String strTrim = strArrSplit[7].trim().replaceFirst(";+$", "").trim();
                            if (!strTrim.isEmpty()) {
                                linkedHashMap.put(strTrim, linkedHashMap.getOrDefault(strTrim, 0L) + 1L);
                            }
                        } catch (NumberFormatException e) {
                        }
                    }
                }
            }
            sb = new StringBuilder(context.getString(R.string.history_merged_actions));
            for (Map.Entry<String, Long> entry : linkedHashMap.entrySet()) {
                sb.append("\n• ").append(CollectionActions.title(context, entry.getKey())).append(": ").append(entry.getValue()).append(context.getString(R.string.history_samples_suffix));
            }
        } catch (IOException e2) {
            return "";
        }
        return linkedHashMap.isEmpty() ? "" : sb.toString();
    }

    public synchronized InputStream openRead(String str) throws IOException {
        return new FileInputStream(fileFor(str));
    }

    public synchronized String readPreview(String str, int i) {
        File fileFileFor = fileFor(str);
        if (!fileFileFor.exists()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        int i2 = 0;
        boolean z = false;
        try {
            BufferedReader bufferedReader = new BufferedReader(new InputStreamReader(new FileInputStream(fileFileFor), StandardCharsets.UTF_8));
            while (true) {
                try {
                    String line = bufferedReader.readLine();
                    if (line == null) {
                        break;
                    }
                    if (i2 >= i) {
                        z = true;
                        break;
                    }
                    if (sb.length() > 0) {
                        sb.append('\n');
                    }
                    sb.append(line);
                    i2++;
                } catch (Throwable th) {
                    try {
                        bufferedReader.close();
                    } catch (Throwable th2) {
                        th.addSuppressed(th2);
                    }
                    throw th;
                }
            }
            bufferedReader.close();
            if (z) {
                sb.append(AppText.t("\n\n--- Chỉ hiển thị ") + i + AppText.t(" dòng đầu để tránh app bị chậm. ---"));
            }
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }
}
