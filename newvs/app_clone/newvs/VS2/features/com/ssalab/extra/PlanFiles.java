package com.ssalab.extra;

import java.io.*;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

final class PlanFiles {
    interface Receiver {
        void accept(String name, String text);
    }

    static void read(InputStream source, String filename, Receiver receiver) throws IOException {
        if (source == null) throw new IOException("Không mở được tệp");
        try (BufferedInputStream input = new BufferedInputStream(source)) {
            input.mark(4);
            boolean archive = input.read() == 'P' && input.read() == 'K';
            input.reset();
            if (!archive) {
                receiver.accept(filename, readText(input, new Budget()));
                return;
            }
            Budget budget = new Budget();
            boolean found = false;
            int entries = 0;
            try (ZipInputStream zip = new ZipInputStream(input)) {
                ZipEntry entry;
                while ((entry = zip.getNextEntry()) != null) {
                    if (++entries > 10000) throw new IOException("ZIP có quá nhiều mục");
                    String path = entry.getName().replace('\\', '/');
                    String name = path.substring(path.lastIndexOf('/') + 1);
                    if (entry.isDirectory() || name.startsWith(".") || path.startsWith("__MACOSX/")
                            || !(name.toLowerCase(Locale.ROOT).endsWith(".json") || name.toLowerCase(Locale.ROOT).endsWith(".csv"))) {
                        while (budget.read(zip) != -1) { /* Count skipped data too. */ }
                        continue;
                    }
                    receiver.accept(name, readText(zip, budget));
                    found = true;
                }
            }
            if (!found) throw new IOException("ZIP không chứa JSON hoặc CSV");
        }
    }

    private static String readText(InputStream input, Budget budget) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        int count;
        while ((count = budget.read(input)) != -1) {
            if (bytes.size() + count > 4 * 1024 * 1024)
                throw new IOException("Tệp kịch bản vượt 4 MB");
            bytes.write(budget.buffer, 0, count);
        }
        String text = bytes.toString("UTF-8");
        return text.startsWith("\uFEFF") ? text.substring(1) : text;
    }

    private static final class Budget {
        final byte[] buffer = new byte[8192];
        int remaining = 64 * 1024 * 1024;

        int read(InputStream input) throws IOException {
            int count = input.read(buffer);
            if (count > 0 && (remaining -= count) < 0)
                throw new IOException("Dữ liệu giải nén vượt 64 MB");
            return count;
        }
    }
}
