package com.ticketbox.mini.gateway;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Sinh fingerprint đối soát ổn định từ các trường chuẩn hóa:
 * id, orderId, amount, bank, account, direction. Lưu cùng đơn PAID để phân biệt
 * replay (cùng id + cùng fingerprint -> DUPLICATE) với payload xung đột
 * (cùng id nhưng khác fingerprint -> REVIEW), không cần lưu toàn bộ JSON.
 */
public final class PaymentFingerprints {

    private PaymentFingerprints() {
    }

    public static String compute(Long transactionId, String orderId, long amount,
                                 String bank, String account, String direction) {
        String canonical = String.join("|",
                "id=" + transactionId,
                "order=" + orderId,
                "amount=" + amount,
                "bank=" + normalize(bank),
                "acc=" + normalize(account),
                "dir=" + normalize(direction));
        return sha256Hex(canonical);
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase();
    }

    private static String sha256Hex(String raw) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(raw.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 không khả dụng trên JVM", e);
        }
    }
}
