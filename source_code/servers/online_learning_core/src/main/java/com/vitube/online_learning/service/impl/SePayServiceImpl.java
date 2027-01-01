package com.vitube.online_learning.service.impl;

import com.vitube.online_learning.dto.RegisterDTO;
import com.vitube.online_learning.dto.response.ApiResponse;
import com.vitube.online_learning.dto.sepay.CreateOrderResponse;
import com.vitube.online_learning.dto.sepay.OrderStatusResponse;
import com.vitube.online_learning.dto.sepay.SePayWebhookPayload;
import com.vitube.online_learning.entity.Course;
import com.vitube.online_learning.entity.PendingOrder;
import com.vitube.online_learning.entity.User;
import com.vitube.online_learning.enums.ErrorCode;
import com.vitube.online_learning.enums.PaymentStatus;
import com.vitube.online_learning.exception.AppException;
import com.vitube.online_learning.repository.CourseRepository;
import com.vitube.online_learning.repository.PendingOrderRepository;
import com.vitube.online_learning.service.RegisterService;
import com.vitube.online_learning.service.SePayService;
import com.vitube.online_learning.service.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriComponentsBuilder;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Lớp triển khai các phương thức liên quan đến thanh toán SePay (chuyển khoản qua VietQR).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SePayServiceImpl implements SePayService {

    private final CourseRepository courseRepository;
    private final UserService userService;
    private final RegisterService registerService;
    private final PendingOrderRepository pendingOrderRepository;
    private final SimpMessagingTemplate messagingTemplate;

    @Value("${sepay.account-number}")
    private String ACCOUNT_NUMBER;

    @Value("${sepay.bank-code}")
    private String BANK_CODE;

    @Value("${sepay.qr-base-url}")
    private String QR_BASE_URL;

    @Value("${sepay.order-code-prefix}")
    private String PREFIX;

    @Override
    public ApiResponse<?> createOrder(String courseId) {
        User currentUser = userService.getCurrentUser();
        Course course = courseRepository.findById(courseId)
                .orElseThrow(() -> new AppException(ErrorCode.NOT_FOUND));

        String orderCode = PREFIX + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        BigDecimal amount = BigDecimal.valueOf(course.getNewPrice());

        PendingOrder order = PendingOrder.builder()
                .orderCode(orderCode)
                .courseId(courseId)
                .userEmail(currentUser.getEmail())
                .amount(amount)
                .status(PaymentStatus.PENDING)
                .createdAt(LocalDateTime.now())
                .build();
        pendingOrderRepository.save(order);

        String qrUrl = UriComponentsBuilder.fromHttpUrl(QR_BASE_URL)
                .queryParam("acc", ACCOUNT_NUMBER)
                .queryParam("bank", BANK_CODE)
                .queryParam("amount", amount.toBigInteger())
                .queryParam("des", orderCode)
                .queryParam("template", "compact")
                .build()
                .toUriString();

        log.info("SePay order created: orderCode={}, courseId={}, amount={}", orderCode, courseId, amount);

        CreateOrderResponse response = CreateOrderResponse.builder()
                .orderCode(orderCode)
                .qrUrl(qrUrl)
                .amount(amount)
                .accountNumber(ACCOUNT_NUMBER)
                .bankCode(BANK_CODE)
                .build();

        return ApiResponse.builder()
                .status(1000)
                .data(response)
                .build();
    }

    @Override
    public boolean handleIncomingTransfer(SePayWebhookPayload payload) {
        if (!"in".equals(payload.getTransferType())) {
            return true;
        }

        if (payload.getReferenceCode() != null
                && pendingOrderRepository.existsByReferenceCode(payload.getReferenceCode())) {
            log.info("SePay webhook: giao dịch đã xử lý trước đó, referenceCode={}", payload.getReferenceCode());
            return true;
        }

        String orderCode = extractOrderCode(payload);
        if (orderCode == null) {
            log.warn("SePay webhook: không tách được orderCode từ payload, content={}", payload.getContent());
            return true;
        }

        PendingOrder order = pendingOrderRepository.findByOrderCodeAndStatus(orderCode, PaymentStatus.PENDING)
                .orElse(null);

        if (order == null) {
            log.warn("SePay webhook: không tìm thấy đơn hàng PENDING khớp orderCode={}", orderCode);
            return true;
        }

        if (order.getAmount().longValue() != Math.round(payload.getTransferAmount())) {
            log.warn("SePay webhook: sai số tiền. orderCode={}, expected={}, actual={}",
                    orderCode, order.getAmount(), payload.getTransferAmount());
            return true;
        }

        order.setStatus(PaymentStatus.PAID);
        order.setReferenceCode(payload.getReferenceCode());
        order.setPaidAt(LocalDateTime.now());
        pendingOrderRepository.save(order);

        registerService.createRegisterData(RegisterDTO.builder()
                .courseId(order.getCourseId())
                .studentEmail(order.getUserEmail())
                .price(order.getAmount())
                .build());

        messagingTemplate.convertAndSend("/topic/order-status/" + orderCode, PaymentStatus.PAID.name());

        log.info("SePay webhook: đơn hàng {} đã thanh toán thành công", orderCode);
        return true;
    }

    @Override
    public ApiResponse<?> getOrderStatus(String orderCode) {
        PendingOrder order = pendingOrderRepository.findByOrderCode(orderCode)
                .orElseThrow(() -> new AppException(ErrorCode.ORDER_NOT_FOUND));

        OrderStatusResponse response = OrderStatusResponse.builder()
                .orderCode(order.getOrderCode())
                .status(order.getStatus())
                .build();

        return ApiResponse.builder()
                .status(1000)
                .data(response)
                .build();
    }

    private String extractOrderCode(SePayWebhookPayload payload) {
        if (payload.getCode() != null && !payload.getCode().isBlank()) {
            return payload.getCode();
        }
        if (payload.getContent() == null) {
            return null;
        }
        Matcher matcher = Pattern.compile(PREFIX + "[A-Za-z0-9]+").matcher(payload.getContent());
        return matcher.find() ? matcher.group() : null;
    }
}
