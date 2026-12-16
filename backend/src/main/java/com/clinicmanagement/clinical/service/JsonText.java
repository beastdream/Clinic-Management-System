package com.clinicmanagement.clinical.service;

/**
 * Tạo chuỗi JSON một trường ({"key":"value"}) có thoát ký tự đúng chuẩn,
 * dùng khi ghi nội dung mô tả vào cột JSON của audit_logs.
 */
final class JsonText {

    private JsonText() {
    }

    static String wrap(String key, String value) {
        return "{" + quote(key) + ":" + (value == null ? "null" : quote(value)) + "}";
    }

    private static String quote(String s) {
        StringBuilder sb = new StringBuilder(s.length() + 2).append('"');
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.append('"').toString();
    }
}
