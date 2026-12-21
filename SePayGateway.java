package com.ticketbox.mini.gateway;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ticketbox.mini.core.OrderLifecycleService;
import com.ticketbox.mini.model.Order;
import com.ticketbox.mini.model.PaymentResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Adapter SePay mô phỏng (Quang). Trách nhiệm:
 * <ul>
 *   <li>Sinh URL VietQR giả lập từ dữ liệu đơn + cấu hình profile (không lấy giá từ khách nhập).</li>
 *   <li>Parse/validate JSON webhook: cú pháp, field, amount nguyên dương, hướng "in",
 *       tài khoản/ngân hàng khớp cấu hình, mã đơn lấy từ code hoặc token TBXddddd trong content.</li>
 *   <li>Tính paymentFingerprint rồi gọi {@link OrderLifecycleService#confirmPayment};
 *       không tự đổi trạng thái Order, không tự bắn sự kiện.</li>
 * </ul>
 */
public class SePayGateway implements PaymentGateway {

    private static final Logger log = LoggerFactory.getLogger(SePayGateway.class);

    /** Token TBX + đúng 5 chữ số, có biên giới ký tự (không dính vào chuỗi số/chữ liền kề). */
    private static final Pattern ORDER_TOKEN = Pattern.compile("(?<![A-Za-z0-9])(TBX\\d{5})(?![A-Za-z0-9])");
    private static final Pattern EXACT_ORDER_CODE = Pattern.compile("TBX\\d{5}");

    private final ObjectMapper objectMapper;
    private final SePaySdkClient sdk;
    private final OrderLifecycleService lifecycleService;

    public SePayGateway(ObjectMapper objectMapper, SePaySdkClient sdk, OrderLifecycleService lifecycleService) {
        this.objectMapper = objectMapper;
        this.sdk = sdk;
        this.lifecycleService = lifecycleService;
    }

    @Override
    public String generateVietQrUrl(Order order) {
        String des = URLEncoder.encode(order.getOrderId(), StandardCharsets.UTF_8);
        return "https://qr.sepay.vn/img"
                + "?acc=" + sdk.bankAccount()
                + "&bank=" + sdk.bankCode()
                + "&amount=" + order.getTotalAmount()
                + "&des=" + des;
    }

    @Override
    public PaymentResult processWebhook(String webhookJson) {
        PaymentWebhook webhook;
        try {
            webhook = objectMapper.readValue(webhookJson, PaymentWebhook.class);
        } catch (JsonProcessingException e) {
            log.warn("[WEBHOOK] JSON không hợp lệ: {}", e.getOriginalMessage());
            return PaymentResult.rejected("webhook.json.invalid", null);
        }

        PaymentResult shapeError = validateShape(webhook);
        if (shapeError != null) {
            return shapeError;
        }

        String orderId;
        try {
            orderId = resolveOrderId(webhook);
        } catch (RejectException e) {
            return PaymentResult.rejected(e.code, null);
        }
        if (orderId == null) {
            // không có token / nhiều token / code-content xung đột -> đối soát thủ công, KHÔNG phát vé
            return PaymentResult.review("webhook.order.unresolved", null);
        }

        String fingerprint = PaymentFingerprints.compute(
                webhook.getId(), orderId, webhook.getTransferAmount(),
                sdk.bankCode(), webhook.getAccountNumber(), webhook.getTransferType());

        log.info("[WEBHOOK] tx={} order={} amount={} -> gọi lifecycle.confirmPayment",
                webhook.getId(), orderId, webhook.getTransferAmount());
        return lifecycleService.confirmPayment(orderId, String.valueOf(webhook.getId()),
                webhook.getTransferAmount(), fingerprint);
    }

    private PaymentResult validateShape(PaymentWebhook wh) {
        if (wh.getId() == null) {
            return PaymentResult.rejected("webhook.id.missing", null);
        }
        if (wh.getTransferAmount() == null || wh.getTransferAmount() <= 0) {
            return PaymentResult.rejected("webhook.amount.invalid", null);
        }
        String type = wh.getTransferType();
        if (type == null || !"in".equalsIgnoreCase(type.trim())) {
            return PaymentResult.rejected("webhook.direction.invalid", null);
        }
        String acc = wh.getAccountNumber();
        if (acc == null || !sdk.bankAccount().equalsIgnoreCase(acc.trim())) {
            return PaymentResult.rejected("webhook.account.mismatch", null);
        }
        String bank = wh.getGateway();
        if (bank != null && !bank.isBlank() && !sdk.bankCode().equalsIgnoreCase(bank.trim())) {
            return PaymentResult.rejected("webhook.bank.mismatch", null);
        }
        return null;
    }

    /**
     * Ưu tiên {@code code} nếu khớp đúng {@code TBXddddd}; nếu không, trích đúng một token
     * {@code TBXddddd} từ content theo biên giới ký tự.
     *
     * @return {@code null} khi không suy ra được đơn (REVIEW); ném {@link RejectException}
     * khi code sai định dạng (REJECTED).
     */
    private String resolveOrderId(PaymentWebhook wh) throws RejectException {
        String contentToken = null;
        List<String> tokens = new ArrayList<>();
        Matcher matcher = ORDER_TOKEN.matcher(wh.getContent() == null ? "" : wh.getContent());
        while (matcher.find()) {
            tokens.add(matcher.group(1));
        }
        if (tokens.size() == 1) {
            contentToken = tokens.get(0);
        }
        if (tokens.size() > 1) {
            return null;
        }

        String code = wh.getCode() == null ? null : wh.getCode().trim();
        if (code != null && !code.isEmpty()) {
            if (!EXACT_ORDER_CODE.matcher(code).matches()) {
                throw new RejectException("webhook.code.invalid");
            }
            if (contentToken != null && !contentToken.equals(code)) {
                return null; // code và content nói khác nhau -> xung đột, REVIEW
            }
            return code;
        }
        return contentToken;
    }

    private static final class RejectException extends Exception {
        final String code;

        RejectException(String code) {
            this.code = code;
        }
    }
}
