package com.vitube.online_learning.dto.sepay;

import com.vitube.online_learning.enums.PaymentStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class OrderStatusResponse {
    private String orderCode;
    private PaymentStatus status;
}
