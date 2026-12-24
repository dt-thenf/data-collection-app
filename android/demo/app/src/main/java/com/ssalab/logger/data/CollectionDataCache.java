package com.ssalab.logger.data;

import android.content.Context;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.IOException;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;

public final class CollectionDataCache {
    private final File dir;

    private BufferedWriter writer;
    private File tempFile;
    private File finalFile;

    public CollectionDataCache(Context context) {
        dir = new File(
                context.getApplicationContext().getFilesDir(),
                "collection_txt_cache"
        );

        if (!dir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        }
    }

    public synchronized void begin(String remoteName) {
        abort();

        try {
            finalFile = fileFor(remoteName);
            tempFile = new File(
                    dir,
                    finalFile.getName() + ".part"
            );

            writer = new BufferedWriter(
                    new OutputStreamWriter(
                            new FileOutputStream(tempFile, false),
                            StandardCharsets.UTF_8
                    )
            );
        } catch (Exception e) {
            writer = null;
            tempFile = null;
            finalFile = null;
        }
    }

    public synchronized void appendLine(String line) {
        if (writer == null) return;

        try {
            writer.write(line == null ? "" : line);
            writer.newLine();
        } catch (Exception ignored) {}
    }

    public synchronized void finish() {
        if (writer == null) return;

        try {
            writer.flush();
            writer.close();

            if (finalFile != null && tempFile != null) {
                if (finalFile.exists()) {
                    //noinspection ResultOfMethodCallIgnored
                    finalFile.delete();
                }

                if (!tempFile.renameTo(finalFile)) {
                    copyFile(tempFile, finalFile);
                    //noinspection ResultOfMethodCallIgnored
                    tempFile.delete();
                }
            }
        } catch (Exception ignored) {
        } finally {
            writer = null;
            tempFile = null;
            finalFile = null;
        }
    }

    public synchronized void abort() {
        try {
            if (writer != null) {
                writer.close();
            }
        } catch (Exception ignored) {}

        if (tempFile != null && tempFile.exists()) {
            //noinspection ResultOfMethodCallIgnored
            tempFile.delete();
        }

        writer = null;
        tempFile = null;
        finalFile = null;
    }

    /** Read all rows for the action summary, independently of the limited raw preview. */
    public synchronized String mergedSummary(Context context, String remoteName) {
        java.util.LinkedHashMap<String,Long> counts=new java.util.LinkedHashMap<>();
        try (BufferedReader reader=new BufferedReader(new InputStreamReader(new FileInputStream(fileFor(remoteName)),StandardCharsets.UTF_8))) {
            String line;
            while((line=reader.readLine())!=null) {
                String[] columns=line.trim().split(",");
                if(columns.length<8) continue;
                try { Double.parseDouble(columns[0].trim()); Double.parseDouble(columns[1].trim()); }
                catch(NumberFormatException e){continue;}
                String label=columns[7].trim().replaceFirst(";+$", "").trim();
                if(label.isEmpty())continue;
                counts.put(label,counts.getOrDefault(label,0L)+1L);
            }
        } catch(IOException e){return "";}
        StringBuilder result=new StringBuilder(context.getString(com.ssalab.logger.R.string.history_merged_actions));
        for(java.util.Map.Entry<String,Long> entry:counts.entrySet()) result.append("\n• ").append(CollectionActions.title(context,entry.getKey())).append(": ").append(entry.getValue()).append(context.getString(com.ssalab.logger.R.string.history_samples_suffix));
        return counts.isEmpty()?"":result.toString();
    }

    public synchronized java.io.InputStream openRead(String remoteName) throws IOException {
        return new FileInputStream(fileFor(remoteName));
    }

    public synchronized boolean has(String remoteName) {
        return fileFor(remoteName).exists();
    }

    public synchronized String readPreview(
            String remoteName,
            int maxLines
    ) {
        File file = fileFor(remoteName);

        if (!file.exists()) {
            return "";
        }

        StringBuilder out = new StringBuilder();
        int count = 0;
        boolean truncated = false;

        try (
                BufferedReader reader =
                        new BufferedReader(
                                new InputStreamReader(
                                        new FileInputStream(file),
                                        StandardCharsets.UTF_8
                                )
                        )
        ) {
            String line;

            while ((line = reader.readLine()) != null) {
                if (count >= maxLines) {
                    truncated = true;
                    break;
                }

                if (out.length() > 0) out.append('\n');
                out.append(line);
                count++;
            }
        } catch (Exception e) {
            return "";
        }

        if (truncated) {
            out.append(
                    com.ssalab.logger.ui.AppText.t("\n\n--- Chỉ hiển thị ")
                            + maxLines
                            + com.ssalab.logger.ui.AppText.t(" dòng đầu để tránh app bị chậm. ---")
            );
        }

        return out.toString();
    }

    private File fileFor(String remoteName) {
        String safe = remoteName == null
                ? "unknown.TXT"
                : remoteName
                .replace('\\', '_')
                .replace('/', '_')
                .replaceAll("[^A-Za-z0-9._-]", "_");

        if (safe.trim().isEmpty()) {
            safe = "unknown.TXT";
        }

        return new File(dir, safe);
    }

    private void copyFile(
            File source,
            File target
    ) throws Exception {
        try (
                FileInputStream in =
                        new FileInputStream(source);
                FileOutputStream out =
                        new FileOutputStream(target)
        ) {
            byte[] buffer = new byte[8192];
            int n;

            while ((n = in.read(buffer)) > 0) {
                out.write(buffer, 0, n);
            }
        }
    }
}
