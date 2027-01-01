package com.vitube.online_learning.service;

import com.vitube.online_learning.dto.response.ApiResponse;
import com.vitube.online_learning.dto.sepay.SePayWebhookPayload;

/**
 * Interface cung cấp các phương thức liên quan đến dịch vụ thanh toán SePay (VietQR).
 */
public interface SePayService {

    /**
     * Tạo đơn hàng PENDING và sinh mã VietQR cho một khóa học.
     *
     * @param courseId ID của khóa học.
     * @return Thông tin đơn hàng kèm ảnh QR.
     */
    ApiResponse<?> createOrder(String courseId);

    /**
     * Xử lý giao dịch tiền vào do SePay báo qua webhook.
     *
     * @param payload Payload webhook từ SePay.
     * @return true nếu đã xử lý xong (kể cả không khớp đơn), false nếu lỗi hệ thống cần retry.
     */
    boolean handleIncomingTransfer(SePayWebhookPayload payload);

    /**
     * Lấy trạng thái hiện tại của một đơn hàng.
     *
     * @param orderCode Mã đơn hàng.
     * @return Thông tin trạng thái đơn hàng.
     */
    ApiResponse<?> getOrderStatus(String orderCode);
}
