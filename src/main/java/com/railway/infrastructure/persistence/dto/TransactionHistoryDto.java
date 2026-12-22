package com.railway.infrastructure.persistence.dto;

import java.time.Instant;

/**
 * Read-only application DTO representing a durable financial ledger entry.
 */
public record TransactionHistoryDto(
        String transactionId,
        String bookingId,
        String paymentId,
        String refundId,
        String transactionType,
        long amountPaise,
        String currency,
        String gatewayReference,
        String status,
        String correlationId,
        Instant occurredAt
) {
}
