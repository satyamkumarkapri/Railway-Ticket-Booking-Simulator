package com.railway.infrastructure.api;

import com.railway.domain.enums.TravelClass;
import com.railway.domain.model.Train;
import com.railway.domain.valueobject.PNR;
import com.railway.infrastructure.monitoring.RailwayMetrics;
import com.railway.infrastructure.persistence.dto.BookingSummaryDto;
import com.railway.infrastructure.persistence.dto.SeatInventoryDto;
import com.railway.infrastructure.persistence.repository.SeatInventoryRepository;
import com.railway.infrastructure.reporting.ReportExportImportService;
import com.railway.infrastructure.transaction.TransactionalBookingOrchestrator;
import com.railway.service.TrainService;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

/**
 * REST adapter exposing safe DTO views (never JPA entities) with input validation and RBAC boundaries.
 */
@RestController
@RequestMapping("/api/v1")
@Validated
public class InfrastructureController {

    private final TrainService trainService;
    private final SeatInventoryRepository seatInventoryRepository;
    private final TransactionalBookingOrchestrator bookingOrchestrator;
    private final ReportExportImportService reportService;
    private final RailwayMetrics metrics;

    public InfrastructureController(TrainService trainService,
                                    SeatInventoryRepository seatInventoryRepository,
                                    TransactionalBookingOrchestrator bookingOrchestrator,
                                    ReportExportImportService reportService,
                                    RailwayMetrics metrics) {
        this.trainService = trainService;
        this.seatInventoryRepository = seatInventoryRepository;
        this.bookingOrchestrator = bookingOrchestrator;
        this.reportService = reportService;
        this.metrics = metrics;
    }

    @GetMapping("/trains")
    public List<TrainSummaryDto> listTrains(
            @RequestParam(name = "source", required = false) String source,
            @RequestParam(name = "destination", required = false) String destination) {
        List<Train> trains = (source != null && !source.isBlank() && destination != null && !destination.isBlank())
                ? trainService.searchTrainsByRoute(source, destination)
                : trainService.getAllTrains();
        return trains.stream()
                .map(t -> new TrainSummaryDto(
                        t.getTrainId().value(),
                        t.getTrainNumber(),
                        t.getTrainName(),
                        t.getSource().code(),
                        t.getDestination().code(),
                        t.countTotalAvailableSeats(),
                        t.getTotalSeatCount()))
                .toList();
    }

    @GetMapping("/trains/{trainNumber}/seats")
    public List<SeatInventoryDto> getSeatInventory(
            @PathVariable("trainNumber") @Pattern(regexp = "^[0-9]{4,6}$", message = "Invalid train number") String trainNumber,
            @RequestParam(name = "travelClass", required = false) TravelClass travelClass) {
        Train train = trainService.getTrainByNumber(trainNumber);
        return travelClass != null
                ? seatInventoryRepository.findAvailableSeats(train.getTrainId(), travelClass)
                : seatInventoryRepository.findSeatInventory(train.getTrainId());
    }

    @GetMapping("/bookings")
    @PreAuthorize("hasAnyRole('ADMIN', 'OPERATOR')")
    public List<BookingSummaryDto> listBookings() {
        return bookingOrchestrator.getAllBookingSummaries();
    }

    @GetMapping("/bookings/{pnr}")
    public ResponseEntity<BookingSummaryDto> getBookingByPnr(
            @PathVariable("pnr") @NotBlank @Pattern(regexp = "^[A-Z0-9]{10}$", message = "PNR must be 10 alphanumeric chars") String pnr) {
        return bookingOrchestrator.findBookingSummaryByPnr(PNR.of(pnr))
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/reports/bookings/export")
    @PreAuthorize("hasAnyRole('ADMIN', 'OPERATOR')")
    public ResponseEntity<String> exportBookingsReport() throws IOException {
        Path path = Path.of("target", "reports", "bookings-report.csv");
        reportService.exportBookingsCsv(path);
        return ResponseEntity.ok("Exported bookings report to " + path.toAbsolutePath());
    }

    @GetMapping("/metrics/summary")
    @PreAuthorize("hasRole('ADMIN')")
    public RailwayMetrics.MetricsSnapshot metricsSummary() {
        return metrics.snapshot();
    }

    public record TrainSummaryDto(
            String trainId,
            String trainNumber,
            String trainName,
            String sourceCode,
            String destinationCode,
            long availableSeats,
            int totalSeats
    ) {
    }
}
