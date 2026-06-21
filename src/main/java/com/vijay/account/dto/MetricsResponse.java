package com.vijay.account.dto;

public record MetricsResponse(
        String service,
        long totalTransactionCount,
        long creditTransactionCount,
        long debitTransactionCount,
        long uniqueAccountCount
) {
}
