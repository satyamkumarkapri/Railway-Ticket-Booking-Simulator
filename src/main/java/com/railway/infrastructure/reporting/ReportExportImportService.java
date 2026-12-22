package com.railway.infrastructure.reporting;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railway.domain.enums.BookingStatus;
import com.railway.domain.enums.TravelClass;
import com.railway.domain.model.Booking;
import com.railway.domain.model.Passenger;
import com.railway.infrastructure.persistence.dto.TransactionHistoryDto;
import com.railway.infrastructure.security.PiiMaskingUtil;
import com.railway.payment.domain.model.Payment;
import com.railway.repository.BookingRepository;
import com.railway.repository.PassengerRepository;
import com.railway.payment.repository.PaymentRepository;
import com.railway.validation.Contract;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * File export &amp; import adapter for Booking, Passenger, Payment Transaction, and Daily Summary reports.
 * <p>
 * Explicitly uses {@link BufferedReader}, {@link BufferedWriter}, {@link InputStream},
 * {@link OutputStream}, {@link Files}, and {@code try-with-resources} with explicit CSV/JSON
 * schema versioning (never native Java object serialization).
 */
@Service
public class ReportExportImportService {

    public static final String SCHEMA_V1_0 = "1.0";
    public static final String SCHEMA_V1_1 = "1.1";

    private final BookingRepository bookingRepository;
    private final PassengerRepository passengerRepository;
    private final PaymentRepository paymentRepository;
    private final PiiMaskingUtil maskingUtil;
    private final ObjectMapper objectMapper;

    public ReportExportImportService(BookingRepository bookingRepository,
                                     PassengerRepository passengerRepository,
                                     PaymentRepository paymentRepository,
                                     PiiMaskingUtil maskingUtil,
                                     ObjectMapper objectMapper) {
        this.bookingRepository = bookingRepository;
        this.passengerRepository = passengerRepository;
        this.paymentRepository = paymentRepository;
        this.maskingUtil = maskingUtil;
        this.objectMapper = objectMapper;
    }

    /**
     * Schema-versioned CSV export for Bookings (v1.1 adds optional {@code discount_paise} and {@code schema_version}).
     */
    public Path exportBookingsCsv(Path outputFile) throws IOException {
        Contract.requireNonNull(outputFile, "outputFile");
        if (outputFile.getParent() != null) {
            Files.createDirectories(outputFile.getParent());
        }
        List<Booking> bookings = bookingRepository.findAll();
        try (OutputStream out = Files.newOutputStream(outputFile);
             BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(out, StandardCharsets.UTF_8))) {
            writer.write("# schema_version=" + SCHEMA_V1_1);
            writer.newLine();
            writer.write("booking_id,pnr,train_number,travel_class,journey_date,total_fare_paise,status,discount_paise");
            writer.newLine();
            for (Booking b : bookings) {
                writer.write(String.join(",",
                        escapeCsv(b.getBookingId().value()),
                        escapeCsv(b.getPnr().value()),
                        escapeCsv(b.getTrain().getTrainNumber()),
                        escapeCsv(b.getTravelClass().name()),
                        escapeCsv(b.getJourneyDate().toString()),
                        Long.toString(b.getTotalFare().getAmountInPaise()),
                        escapeCsv(b.getStatus().name()),
                        "0"
                ));
                writer.newLine();
            }
        }
        return outputFile;
    }

    /**
     * Backward-compatible CSV importer supporting both v1.0 (7 columns, no optional discount)
     * and v1.1 (8 columns, with optional {@code discount_paise}), collecting invalid rows gracefully.
     */
    public BookingCsvImportResult importBookingsCsv(Path inputFile) throws IOException {
        Contract.requireNonNull(inputFile, "inputFile");
        List<BookingCsvRow> validRows = new ArrayList<>();
        List<String> invalidRows = new ArrayList<>();
        String detectedVersion = SCHEMA_V1_0;

        try (InputStream in = Files.newInputStream(inputFile);
             BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            boolean headerSeen = false;
            int lineNum = 0;
            while ((line = reader.readLine()) != null) {
                lineNum++;
                String trimmed = line.trim();
                if (trimmed.isEmpty()) {
                    continue;
                }
                if (trimmed.startsWith("# schema_version=")) {
                    detectedVersion = trimmed.substring("# schema_version=".length()).trim();
                    continue;
                }
                if (!headerSeen && trimmed.startsWith("booking_id,")) {
                    headerSeen = true;
                    continue;
                }
                String[] parts = trimmed.split(",", -1);
                if (parts.length < 7) {
                    invalidRows.add("Line " + lineNum + ": expected >= 7 columns, found " + parts.length);
                    continue;
                }
                try {
                    String bookingId = parts[0].trim();
                    String pnr = parts[1].trim();
                    String trainNum = parts[2].trim();
                    TravelClass travelClass = TravelClass.valueOf(parts[3].trim());
                    LocalDate journeyDate = LocalDate.parse(parts[4].trim());
                    long farePaise = Long.parseLong(parts[5].trim());
                    if (farePaise < 0) {
                        throw new IllegalArgumentException("Negative farePaise: " + farePaise);
                    }
                    BookingStatus status = BookingStatus.valueOf(parts[6].trim());
                    long optionalDiscountPaise = (parts.length >= 8 && !parts[7].isBlank())
                            ? Long.parseLong(parts[7].trim())
                            : 0L;
                    validRows.add(new BookingCsvRow(
                            bookingId, pnr, trainNum, travelClass, journeyDate,
                            farePaise, status, optionalDiscountPaise));
                } catch (Exception parseEx) {
                    invalidRows.add("Line " + lineNum + ": " + parseEx.getMessage());
                }
            }
        }
        return new BookingCsvImportResult(detectedVersion, List.copyOf(validRows), List.copyOf(invalidRows));
    }

    public Path exportPassengersCsv(Path outputFile) throws IOException {
        Contract.requireNonNull(outputFile, "outputFile");
        if (outputFile.getParent() != null) {
            Files.createDirectories(outputFile.getParent());
        }
        List<Passenger> passengers = passengerRepository.findAll();
        try (OutputStream out = Files.newOutputStream(outputFile);
             BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(out, StandardCharsets.UTF_8))) {
            writer.write("# schema_version=" + SCHEMA_V1_1);
            writer.newLine();
            writer.write("passenger_id,masked_name,age,gender,masked_contact");
            writer.newLine();
            for (Passenger p : passengers) {
                writer.write(String.join(",",
                        escapeCsv(p.getPassengerId().value()),
                        escapeCsv(maskingUtil.maskName(p.getFullName())),
                        Integer.toString(p.getAge()),
                        escapeCsv(p.getGender().name()),
                        escapeCsv(maskingUtil.maskPhone(p.getContactNumber().value()))
                ));
                writer.newLine();
            }
        }
        return outputFile;
    }

    public Path exportPaymentTransactionsCsv(Path outputFile, List<TransactionHistoryDto> ledgerEntries) throws IOException {
        Contract.requireNonNull(outputFile, "outputFile");
        if (outputFile.getParent() != null) {
            Files.createDirectories(outputFile.getParent());
        }
        List<Payment> payments = paymentRepository.findAll();
        try (OutputStream out = Files.newOutputStream(outputFile);
             BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(out, StandardCharsets.UTF_8))) {
            writer.write("# schema_version=" + SCHEMA_V1_1);
            writer.newLine();
            writer.write("record_type,id,booking_id,amount_paise,status,reference");
            writer.newLine();
            for (Payment p : payments) {
                writer.write(String.join(",",
                        "PAYMENT",
                        escapeCsv(p.getPaymentId().value()),
                        escapeCsv(p.getBookingId().value()),
                        Long.toString(p.getAmount().getAmountInPaise()),
                        escapeCsv(p.getStatus().name()),
                        escapeCsv(p.getTransactionReference() != null ? p.getTransactionReference().value() : "")
                ));
                writer.newLine();
            }
            if (ledgerEntries != null) {
                for (TransactionHistoryDto t : ledgerEntries) {
                    writer.write(String.join(",",
                            escapeCsv(t.transactionType()),
                            escapeCsv(t.transactionId()),
                            escapeCsv(t.bookingId()),
                            Long.toString(t.amountPaise()),
                            escapeCsv(t.status()),
                            escapeCsv(Objects.toString(t.gatewayReference(), ""))
                    ));
                    writer.newLine();
                }
            }
        }
        return outputFile;
    }

    public Path exportDailyRailwaySummaryJson(Path outputFile, LocalDate summaryDate) throws IOException {
        Contract.requireNonNull(outputFile, "outputFile");
        Contract.requireNonNull(summaryDate, "summaryDate");
        if (outputFile.getParent() != null) {
            Files.createDirectories(outputFile.getParent());
        }
        List<Booking> all = bookingRepository.findAll();
        long confirmedCount = all.stream().filter(b -> b.getStatus() == BookingStatus.CONFIRMED).count();
        long cancelledCount = all.stream().filter(b -> b.getStatus() == BookingStatus.CANCELLED).count();
        long confirmedRevenuePaise = all.stream()
                .filter(b -> b.getStatus() == BookingStatus.CONFIRMED)
                .mapToLong(b -> b.getTotalFare().getAmountInPaise())
                .sum();

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("schemaVersion", SCHEMA_V1_1);
        summary.put("generatedAt", Instant.now().toString());
        summary.put("summaryDate", summaryDate.toString());
        summary.put("totalBookings", all.size());
        summary.put("confirmedBookings", confirmedCount);
        summary.put("cancelledBookings", cancelledCount);
        summary.put("confirmedRevenuePaise", confirmedRevenuePaise);

        try (OutputStream out = Files.newOutputStream(outputFile);
             BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(out, StandardCharsets.UTF_8))) {
            writer.write(objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(summary));
            writer.newLine();
        }
        return outputFile;
    }

    private String escapeCsv(String value) {
        if (value == null) {
            return "";
        }
        if (value.contains(",") || value.contains("\"") || value.contains("\n")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }

    public record BookingCsvRow(
            String bookingId,
            String pnr,
            String trainNumber,
            TravelClass travelClass,
            LocalDate journeyDate,
            long totalFarePaise,
            BookingStatus status,
            long discountPaise
    ) {
    }

    public record BookingCsvImportResult(
            String schemaVersion,
            List<BookingCsvRow> validRows,
            List<String> invalidRows
    ) {
    }
}
