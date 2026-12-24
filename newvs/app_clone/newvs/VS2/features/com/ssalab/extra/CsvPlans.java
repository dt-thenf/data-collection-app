package com.ssalab.extra;

import java.io.*;
import java.text.Normalizer;
import java.util.*;

final class CsvPlans {
    private static String key(String value) {
        return Normalizer.normalize(value.trim().toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replace('đ','d').replaceAll("\\p{M}+","").replaceAll("[ _()]+","");
    }

    private static int column(List<String> headers, String... aliases) throws IOException {
        int result = -1;
        for (int i = 0; i < headers.size(); i++) {
            if (!Arrays.asList(aliases).contains(key(headers.get(i)))) continue;
            if (result >= 0) throw new IOException("Trùng cột " + headers.get(i));
            result = i;
        }
        return result;
    }

    // A record is one action per line. Excel escapes quotes by doubling them.
    private static List<String> fields(String line, char separator) throws IOException {
        List<String> row = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false, closed = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (quoted && c == '"') {
                if (i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    field.append('"');
                    i++;
                } else {
                    quoted = false;
                    closed = true;
                }
            } else if (quoted) {
                field.append(c);
            } else if (c == separator) {
                row.add(field.toString().trim());
                field.setLength(0);
                closed = false;
            } else if (closed) {
                if (!Character.isWhitespace(c)) throw new IOException("Sai dấu ngoặc kép");
            } else if (c == '"') {
                if (!field.toString().trim().isEmpty()) throw new IOException("Sai dấu ngoặc kép");
                quoted = true;
            } else {
                field.append(c);
            }
        }
        if (quoted) throw new IOException("Thiếu dấu ngoặc kép cuối ô");
        row.add(field.toString().trim());
        return row;
    }

    static List<Plan> parse(String text, String filename, Map<String,String> actions) throws IOException {
        Map<String,String> codes = new HashMap<>();
        for (Map.Entry<String,String> item : actions.entrySet()) {
            String alias = key(item.getValue());
            if (codes.containsKey(alias)) codes.put(alias, "");
            else codes.put(alias, item.getKey());
        }
        for (String code : actions.keySet()) codes.put(code.toLowerCase(Locale.ROOT), code);

        String fallback = filename.replaceFirst("(?i)\\.csv$", "").trim();
        if (fallback.isEmpty()) fallback = "Kịch bản CSV";
        Map<String,Plan> plans = new LinkedHashMap<>();
        BufferedReader reader = new BufferedReader(new StringReader(text));
        String header = reader.readLine();
        int number = 1;
        if (header != null && header.matches("(?i)sep=[,;\\t]")) {
            header = reader.readLine();
            number++;
        }
        if (header == null) throw new IOException("CSV trống");
        char separator = header.contains("\t") ? '\t' : header.contains(";") ? ';' : ',';
        List<String> headers = fields(header, separator);
        int name = column(headers, "name","plan","planname","scenario","kichban","tenkichban");
        int hz = column(headers, "hz","tanso","tansohz","frequency");
        int action = column(headers, "action","code","hanhdong","mahanhdong","dongtac");
        int seconds = column(headers, "seconds","duration","durationseconds","giay",
                "thoigian","thoigians","thoigiangiay","thoiluong","thoiluongs","thoiluonggiay");
        if (action < 0 || seconds < 0)
            throw new IOException("CSV cần cột action và seconds (Hành động và Thời lượng)");
        String line;
        String title = fallback;
        while ((line = reader.readLine()) != null) {
            number++;
            if (line.trim().isEmpty()) continue;
            try {
                List<String> row = fields(line, separator);
                if (row.size() != headers.size())
                    throw new IOException("Sai số cột. Nếu dùng dấu phẩy thập phân, hãy đặt số trong ngoặc kép");
                if (name >= 0 && !row.get(name).isEmpty()) title = row.get(name);
                Plan plan = plans.get(title);
                if (plan == null) {
                    plan = new Plan();
                    plan.name = title;
                    plan.hz = 100;
                    plans.put(title, plan);
                }
                if (hz >= 0 && !row.get(hz).isEmpty()) {
                    String rate = row.get(hz);
                    if (!rate.equals("50") && !rate.equals("100")) throw new IOException("Chọn 50 hoặc 100 Hz");
                    int value = Integer.parseInt(rate);
                    if (!plan.items.isEmpty() && plan.hz != value) throw new IOException("Tần số thay đổi trong cùng kịch bản");
                    plan.hz = value;
                }
                String label = row.get(action);
                String code = actions.containsKey(label) ? label : codes.get(label.toLowerCase(Locale.ROOT));
                if (code == null) code = codes.get(key(label));
                if (code == null || code.isEmpty()) throw new IOException("Kiểm tra tên hoặc mã hành động " + label);
                String value = row.get(seconds).replace(',', '.');
                if (!value.matches("[0-9]+(\\.[0-9]{1,3})?") || Double.parseDouble(value) < 0.1)
                    throw new IOException("Nhập từ 0,1 giây, tối đa 3 chữ số thập phân");
                plan.items.add(new Sequence.Step(code, actions.get(code), Double.parseDouble(value)));
            } catch (IOException | IllegalArgumentException e) {
                throw new IOException("Dòng " + number + " • " + e.getMessage(), e);
            }
        }
        if (plans.isEmpty()) throw new IOException("CSV chưa có hành động");
        return new ArrayList<>(plans.values());
    }
}
