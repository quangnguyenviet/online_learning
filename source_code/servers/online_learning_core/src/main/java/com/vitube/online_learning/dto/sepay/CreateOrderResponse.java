package com.vitube.online_learning.dto.sepay;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Getter
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class CreateOrderResponse {
    private String orderCode;
    private String qrUrl;
    private BigDecimal amount;
    private String accountNumber;
    private String bankCode;
}
