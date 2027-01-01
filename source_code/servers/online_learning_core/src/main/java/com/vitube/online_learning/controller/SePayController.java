package com.vitube.online_learning.controller;

import com.vitube.online_learning.dto.sepay.SePayWebhookPayload;
import com.vitube.online_learning.service.SePayService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * Lớp điều khiển xử lý các yêu cầu liên quan đến thanh toán qua SePay (VietQR).
 * Bao gồm các API để tạo đơn hàng, nhận webhook đối soát và tra cứu trạng thái đơn hàng.
 */
@Slf4j
@RestController
@RequestMapping("/sepay")
@RequiredArgsConstructor
public class SePayController {

    private final SePayService sePayService;

    @Value("${sepay.api-key}")
    private String API_KEY;

    @PostMapping("/create-order")
    public ResponseEntity<?> createOrder(@RequestParam String courseId) {
        log.info("Inside createOrder of SePayController");
        return ResponseEntity.ok(sePayService.createOrder(courseId));
    }

    @PostMapping("/callback")
    public ResponseEntity<Map<String, Object>> handleCallback(
            @RequestHeader("Authorization") String authHeader,
            @RequestBody SePayWebhookPayload payload) {

        log.info("SePay callback received: {}", payload.getContent());

        if (!("Apikey " + API_KEY).equals(authHeader)) {
            log.warn("SePay callback: Authorization header không hợp lệ");
            return ResponseEntity.status(401).body(Map.of("success", false));
        }

        boolean handled = sePayService.handleIncomingTransfer(payload);
        return ResponseEntity.ok(Map.of("success", handled));
    }

    @GetMapping("/status/{orderCode}")
    public ResponseEntity<?> getStatus(@PathVariable String orderCode) {
        return ResponseEntity.ok(sePayService.getOrderStatus(orderCode));
    }
}
