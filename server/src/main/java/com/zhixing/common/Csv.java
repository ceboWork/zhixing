package com.zhixing.common;

import java.util.ArrayList;
import java.util.List;

public final class Csv {

    private Csv() {
    }

    public static List<Long> parse(String text) {
        List<Long> ids = new ArrayList<>();
        if (text == null || text.trim().isEmpty()) {
            return ids;
        }
        for (String part : text.split(",")) {
            if (!part.trim().isEmpty()) {
                ids.add(Long.valueOf(part.trim()));
            }
        }
        return ids;
    }

    public static String join(List<Long> ids) {
        StringBuilder sb = new StringBuilder();
        for (Long id : ids) {
            if (sb.length() > 0) {
                sb.append(',');
            }
            sb.append(id);
        }
        return sb.toString();
    }
}
