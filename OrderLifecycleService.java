package com.ticketbox.mini.core;

import com.ticketbox.mini.model.CustomerTier;
import com.ticketbox.mini.model.Order;
import com.ticketbox.mini.model.PaymentResult;

/**
 * Contract điều phối vòng đời đơn (Hiếu chịu trách nhiệm chính).
 * Gateway (Quang) chỉ gọi confirmPayment, KHÔNG tự đổi trạng thái Order.
 *
 * <p>Trong khối Quang, interface này được giữ đúng chữ ký contract; production implementation
 * do Hiếu cung cấp. Test dùng fake trong src/test/java.</p>
 */
public interface OrderLifecycleService {

    /**
     * Xác thực thanh toán cho đơn. Core tự kiểm tra trạng thái, số tiền khớp đơn,
     * hết hạn, trùng transaction/fingerprint rồi trả PaymentResult.
     *
     * @param orderId            mã đơn TBXxxxxx
     * @param transactionId      id giao dịch từ webhook (SePay id)
     * @param amount             số tiền webhook khai báo (VND, long)
     * @param paymentFingerprint chuỗi fingerprint chuẩn hóa từ gateway
     */
    PaymentResult confirmPayment(String orderId, String transactionId, long amount, String paymentFingerprint);

    /** Giữ chỗ: tạo đơn PENDING_PAYMENT và trừ kho (Hiếu). */
    Order reserve(String eventId, String email, String phone, CustomerTier tier, int quantity);

    /** Quét đơn quá hạn, trả ghế; trả về số đơn vừa hết hạn (Hiếu). */
    int expireDueOrders();
}
