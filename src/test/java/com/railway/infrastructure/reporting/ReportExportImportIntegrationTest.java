package com.railway.infrastructure.reporting;

import com.railway.domain.enums.BookingStatus;
import com.railway.domain.enums.TravelClass;
import com.railway.domain.model.Passenger;
import com.railway.infrastructure.support.AbstractPostgresIntegrationTest;
import com.railway.repository.PassengerRepository;
import com.railway.service.BookingRequest;
import com.railway.service.BookingService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class ReportExportImportIntegrationTest extends AbstractPostgresIntegrationTest {

    @Autowired private ReportExportImportService reportService;
    @Autowired private BookingService bookingService;
    @Autowired private PassengerRepository passengerRepository;

    @TempDir
    Path tempDir;

    @Test
    void exportsCsvAndJsonReportsAndSupportsBackwardCompatibleSchemaVersioning() throws Exception {
        Passenger pax = passengerRepository.findAll().getFirst();
        bookingService.bookTicket(new BookingRequest(
                "12952", TravelClass.THIRD_AC, 1, null, pax, LocalDate.now().plusDays(7)));

        Path bookingsCsv = reportService.exportBookingsCsv(tempDir.resolve("bookings.csv"));
        Path passengersCsv = reportService.exportPassengersCsv(tempDir.resolve("passengers.csv"));
        Path paymentsCsv = reportService.exportPaymentTransactionsCsv(tempDir.resolve("payments.csv"), java.util.List.of());
        Path summaryJson = reportService.exportDailyRailwaySummaryJson(tempDir.resolve("daily.json"), LocalDate.now());

        assertTrue(Files.exists(bookingsCsv));
        assertTrue(Files.exists(passengersCsv));
        assertTrue(Files.exists(paymentsCsv));
        assertTrue(Files.exists(summaryJson));

        String paxCsvText = Files.readString(passengersCsv);
        assertFalse(paxCsvText.contains("9876543210"), "Passenger mobile numbers must be masked in exports");

        var imported = reportService.importBookingsCsv(bookingsCsv);
        assertEquals(ReportExportImportService.SCHEMA_V1_1, imported.schemaVersion());
        assertFalse(imported.validRows().isEmpty());
        assertTrue(imported.invalidRows().isEmpty());

        // Test backward compatibility with v1.0 schema (7 columns without optional discount) + invalid row tolerance
        Path v1File = tempDir.resolve("v1_bookings.csv");
        Files.writeString(v1File, """
                # schema_version=1.0
                booking_id,pnr,train_number,travel_class,journey_date,total_fare_paise,status
                BKG-V1-001,ABCD123456,12952,THIRD_AC,2026-12-25,212550,CONFIRMED
                BKG-BAD-ROW,PNR,12952,THIRD_AC,2026-12-25,-500,CONFIRMED
                BAD_SHORT_ROW,123
                """);
        var v1Result = reportService.importBookingsCsv(v1File);
        assertEquals("1.0", v1Result.schemaVersion());
        assertEquals(1, v1Result.validRows().size());
        assertEquals(BookingStatus.CONFIRMED, v1Result.validRows().getFirst().status());
        assertEquals(0L, v1Result.validRows().getFirst().discountPaise());
        assertEquals(2, v1Result.invalidRows().size());
    }
}
