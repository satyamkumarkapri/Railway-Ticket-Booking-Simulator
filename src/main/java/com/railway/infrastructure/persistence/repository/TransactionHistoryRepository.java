package com.railway.infrastructure.persistence.repository;

import com.railway.domain.identifier.BookingId;
import com.railway.infrastructure.persistence.dto.TransactionHistoryDto;
import com.railway.payment.domain.valueobject.PaymentId;

import java.util.List;

/**
 * Port for persisting and querying durable financial transaction ledger records.
 */
public interface TransactionHistoryRepository {

    TransactionHistoryDto record(TransactionHistoryDto entry);

    List<TransactionHistoryDto> findByBookingId(BookingId bookingId);

    List<TransactionHistoryDto> findByPaymentId(PaymentId paymentId);

    List<TransactionHistoryDto> findAll();
}
