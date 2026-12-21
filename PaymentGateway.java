package com.ticketbox.mini.gateway;

import com.ticketbox.mini.model.Order;
import com.ticketbox.mini.model.PaymentResult;

/**
 * Contract cổng thanh toán (Quang). Gateway chỉ validate/ánh xạ webhook và gọi
 * {@code OrderLifecycleService}; KHÔNG tự đổi trạng thái Order.
 */
public interface PaymentGateway {

    /** Sinh URL VietQR mô phỏng (chỉ là chuỗi URL thử nghiệm, không quét để chuyển tiền thật). */
    String generateVietQrUrl(Order order);

    /** Nhận JSON webhook mô phỏng SePay qua CLI, trả kết quả đối soát. */
    PaymentResult processWebhook(String webhookJson);
}
