package com.vitube.online_learning.dto.sepay;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Getter;
import lombok.Setter;

/**
 * Payload SePay gửi tới webhook khi có giao dịch ngân hàng phát sinh.
 */
@Getter
@Setter
@JsonIgnoreProperties(ignoreUnknown = true)
public class SePayWebhookPayload {
    private Long id;
    private String gateway;
    private String transactionDate;
    private String accountNumber;
    private String subAccount;
    private String code;
    private String content;
    private String transferType;
    private String description;
    private Double transferAmount;
    private String referenceCode;
    private Double accumulated;
}
