package com.railway.infrastructure;

import com.railway.domain.enums.Gender;
import com.railway.domain.enums.SeatType;
import com.railway.domain.enums.TravelClass;
import com.railway.domain.identifier.BookingId;
import com.railway.domain.model.Booking;
import com.railway.domain.model.Passenger;
import com.railway.domain.model.Train;
import com.railway.domain.valueobject.Money;
import com.railway.domain.valueobject.PNR;
import com.railway.domain.valueobject.SeatPreference;
import com.railway.exception.RailwayException;
import com.railway.infrastructure.monitoring.CorrelationContext;
import com.railway.infrastructure.monitoring.RailwayMetrics;
import com.railway.infrastructure.persistence.dto.TransactionHistoryDto;
import com.railway.infrastructure.persistence.jpa.OutboxEventJpaRepository;
import com.railway.infrastructure.persistence.repository.TransactionHistoryRepository;
import com.railway.infrastructure.transaction.TransactionalBookingOrchestrator;
import com.railway.payment.circuitbreaker.CircuitBreaker;
import com.railway.payment.domain.enums.PassengerCategory;
import com.railway.payment.domain.enums.PaymentMethod;
import com.railway.payment.domain.model.Payment;
import com.railway.payment.domain.model.Refund;
import com.railway.payment.domain.valueobject.FareBreakdown;
import com.railway.payment.domain.valueobject.FareClassCode;
import com.railway.payment.domain.valueobject.IdempotencyKey;
import com.railway.payment.domain.valueobject.PaymentId;
import com.railway.payment.domain.valueobject.PaymentRequest;
import com.railway.payment.domain.valueobject.PaymentResult;
import com.railway.payment.domain.valueobject.RefundRequest;
import com.railway.payment.failure.BusinessFailure;
import com.railway.payment.failure.RailwayPaymentFailure;
import com.railway.payment.failure.Result;
import com.railway.payment.payment.service.PaymentService;
import com.railway.payment.pricing.service.FareRequest;
import com.railway.payment.pricing.service.PricingService;
import com.railway.payment.refund.RefundService;
import com.railway.payment.repository.PaymentRepository;
import com.railway.payment.repository.RefundRepository;
import com.railway.repository.BookingRepository;
import com.railway.service.BookingRequest;
import com.railway.service.PassengerService;
import com.railway.service.TrainService;
import com.railway.ui.console.ConsolePrinter;
import com.railway.ui.console.InputReader;
import com.railway.validation.Validators;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

import javax.sql.DataSource;
import java.sql.Connection;
import java.time.LocalDate;
import java.util.List;
import java.util.Scanner;

/**
 * Single unified 19-option interactive console application integrating:
 * <ul>
 *     <li>Part 1: Core Domain, Train Management, Seat Allocation &amp; Booking Lifecycle</li>
 *     <li>Part 2: Pricing Strategies, Discounts, Payments, Verification, Refunds &amp; Resilience</li>
 *     <li>Part 3: PostgreSQL/H2 Persistence, ACID Coordination, Outbox &amp; Observability</li>
 * </ul>
 */
public class UnifiedRailwayConsoleApp {

    private final TrainService trainService;
    private final PassengerService passengerService;
    private final BookingRepository bookingRepository;
    private final PricingService pricingService;
    private final PaymentService paymentService;
    private final PaymentRepository paymentRepository;
    private final RefundService refundService;
    private final RefundRepository refundRepository;
    private final TransactionalBookingOrchestrator orchestrator;
    private final TransactionHistoryRepository transactionHistoryRepository;
    private final OutboxEventJpaRepository outboxJpa;
    private final RailwayMetrics metrics;
    private final CircuitBreaker circuitBreaker;
    private final DataSource dataSource;
    private final InputReader input;
    private final ConsolePrinter printer;

    private FareRequest lastFareRequest;
    private FareBreakdown lastFareBreakdown;

    public UnifiedRailwayConsoleApp(ConfigurableApplicationContext ctx, Scanner scanner) {
        this.trainService = ctx.getBean(TrainService.class);
        this.passengerService = ctx.getBean(PassengerService.class);
        this.bookingRepository = ctx.getBean(BookingRepository.class);
        this.pricingService = ctx.getBean(PricingService.class);
        this.paymentService = ctx.getBean(PaymentService.class);
        this.paymentRepository = ctx.getBean(PaymentRepository.class);
        this.refundService = ctx.getBean(RefundService.class);
        this.refundRepository = ctx.getBean(RefundRepository.class);
        this.orchestrator = ctx.getBean(TransactionalBookingOrchestrator.class);
        this.transactionHistoryRepository = ctx.getBean(TransactionHistoryRepository.class);
        this.outboxJpa = ctx.getBean(OutboxEventJpaRepository.class);
        this.metrics = ctx.getBean(RailwayMetrics.class);
        this.circuitBreaker = ctx.getBean(CircuitBreaker.class);
        this.dataSource = ctx.getBean(DataSource.class);
        this.input = new InputReader(scanner);
        this.printer = new ConsolePrinter();
    }

    public static void main(String[] args) {
        SpringApplicationBuilder builder = new SpringApplicationBuilder(RailwayInfrastructureApplication.class)
                .web(WebApplicationType.NONE);
        try (ConfigurableApplicationContext ctx = builder.run(args);
             Scanner scanner = new Scanner(System.in)) {
            new UnifiedRailwayConsoleApp(ctx, scanner).run();
        }
    }

    public void run() {
        CorrelationContext.init(null, null);
        try {
            boolean running = true;
            while (running) {
                printMenu();
                if (!input.hasMoreInput()) {
                    break;
                }
                int choice = input.readIntInRange("Select an option (1-19): ", 1, 19);
                try {
                    switch (choice) {
                        case 1 -> handleViewAllTrains();
                        case 2 -> handleSearchTrains();
                        case 3 -> handleViewTrainRouteSchedule();
                        case 4 -> handleCheckSeatAvailability();
                        case 5 -> handleViewTrainSeatLayout();
                        case 6 -> handleBookRailwayTicket();
                        case 7 -> handleCalculateTicketFare();
                        case 8 -> handleApplyDiscount();
                        case 9 -> handleMakePayment();
                        case 10 -> handleVerifyPayment();
                        case 11 -> handleViewBookingByPnr();
                        case 12 -> handleCancelTicket();
                        case 13 -> handleProcessRefund();
                        case 14 -> handleViewBookingHistory();
                        case 15 -> handleViewPaymentHistory();
                        case 16 -> handleViewRefundHistory();
                        case 17 -> handleViewTransactionHistory();
                        case 18 -> handleViewSystemInformation();
                        case 19 -> {
                            System.out.println("Thank you for using the Railway Ticket Booking System. Goodbye!");
                            running = false;
                        }
                        default -> System.out.println("  [!] Invalid option.");
                    }
                } catch (RailwayException | IllegalArgumentException | IllegalStateException ex) {
                    System.out.println("  [ERROR] " + ex.getMessage());
                } catch (Exception ex) {
                    System.out.println("  [ERROR] Unexpected error: " + ex.getMessage());
                }
            }
        } finally {
            CorrelationContext.clear();
        }
    }

    private void printMenu() {
        System.out.println();
        System.out.println("========================================");
        System.out.println("      RAILWAY TICKET BOOKING SYSTEM     ");
        System.out.println("========================================");
        System.out.println("1. View All Trains");
        System.out.println("2. Search Trains");
        System.out.println("3. View Train Routes and Schedules");
        System.out.println("4. Check Seat Availability");
        System.out.println("5. View Train Seat Layout");
        System.out.println("6. Book Railway Ticket");
        System.out.println("7. Calculate Ticket Fare");
        System.out.println("8. Apply Discount");
        System.out.println("9. Make Payment");
        System.out.println("10. Verify Payment");
        System.out.println("11. View Booking by PNR");
        System.out.println("12. Cancel Ticket");
        System.out.println("13. Process Refund");
        System.out.println("14. View Booking History");
        System.out.println("15. View Payment History");
        System.out.println("16. View Refund History");
        System.out.println("17. View Transaction History");
        System.out.println("18. View System Information");
        System.out.println("19. Exit");
        System.out.println("========================================");
    }

    private void handleViewAllTrains() {
        printer.printTrainsTable(trainService.getAllTrains());
    }

    private void handleSearchTrains() {
        System.out.println("\n1. Search by Source & Destination");
        System.out.println("2. Search by Keyword (name / number / station)");
        int mode = input.readIntInRange("Choose search mode (1-2): ", 1, 2);
        List<Train> results;
        if (mode == 1) {
            String src = input.readNonBlank("Source Station/City/Code: ");
            String dest = input.readNonBlank("Destination Station/City/Code: ");
            results = trainService.searchTrainsByRoute(src, dest);
        } else {
            String keyword = input.readNonBlank("Search keyword: ");
            results = trainService.searchTrains(keyword);
        }
        printer.printTrainsTable(results);
    }

    private void handleViewTrainRouteSchedule() {
        printer.printTrainsTable(trainService.getAllTrains());
        Train train = trainService.getTrainByNumber(input.readNonBlank("Enter Train Number: "));
        printer.printTrainRouteSchedule(train);
    }

    private void handleCheckSeatAvailability() {
        printer.printTrainsTable(trainService.getAllTrains());
        Train train = trainService.getTrainByNumber(input.readNonBlank("Enter Train Number: "));
        printer.printSeatAvailability(train);
    }

    private void handleViewTrainSeatLayout() {
        printer.printTrainsTable(trainService.getAllTrains());
        Train train = trainService.getTrainByNumber(input.readNonBlank("Enter Train Number: "));
        printer.printSeatLayout(train);
    }

    private void handleBookRailwayTicket() {
        printer.printTrainsTable(trainService.getAllTrains());
        Train train = trainService.getTrainByNumber(input.readNonBlank("Enter Train Number to book: "));
        printer.printSeatAvailability(train);

        List<TravelClass> availableClasses = train.getAvailableClasses().stream().sorted().toList();
        System.out.println("Select Travel Class:");
        for (int i = 0; i < availableClasses.size(); i++) {
            System.out.printf("  %d. %s%n", i + 1, availableClasses.get(i));
        }
        TravelClass travelClass = availableClasses.get(input.readIntInRange("Choice: ", 1, availableClasses.size()) - 1);
        int seatCount = input.readIntInRange("Number of seats (1-6): ", 1, 6);
        SeatPreference preference = readSeatPreference();
        Passenger passenger = readPassengerDetails();

        String coupon = input.readLine("Coupon code (RAIL10 / WELCOME100 / SUPER250 / DIWALI20, Enter to skip): ");
        boolean festival = input.readConfirmation("Apply festival discount if active?");

        Result<FareBreakdown, BusinessFailure> quote = pricingService.quoteForBooking(
                train, travelClass, passenger, seatCount, coupon.isBlank() ? null : coupon, festival);
        if (quote instanceof Result.Success<FareBreakdown, BusinessFailure> ok) {
            lastFareBreakdown = ok.value();
            System.out.println("\nFare Breakdown:");
            System.out.println(ok.value().formatSummary());
        } else if (quote instanceof Result.Failure<FareBreakdown, BusinessFailure> fail) {
            System.out.println("  [WARN] Pricing warning: " + fail.error().message());
        }

        PaymentMethod method = selectPaymentMethod();
        String maskedDetails = defaultMaskedDetailsPrompt(method);
        String rawKey = input.readLine("Idempotency Key (Enter to auto-generate): ");
        IdempotencyKey idempotencyKey = rawKey.isBlank() ? IdempotencyKey.generate() : IdempotencyKey.of(rawKey);

        BookingRequest request = new BookingRequest(
                train.getTrainNumber(), travelClass, seatCount, preference, passenger, LocalDate.now());

        TransactionalBookingOrchestrator.CoordinatedPaymentBookingOutcome outcome =
                orchestrator.bookWithCoordinatedPayment(request, paymentService, method, maskedDetails, idempotencyKey);

        System.out.println("\n  [" + (outcome.confirmed() ? "SUCCESS" : "INFO") + "] " + outcome.message());
        printer.printBookingDetails(outcome.booking());
        if (outcome.payment() != null) {
            System.out.println("  Payment ID : " + outcome.payment().getPaymentId());
            System.out.println("  PaymentRef : " + outcome.payment().getTransactionReference());
            System.out.println("  Status     : " + outcome.payment().getStatus());
        }
    }

    private void handleCalculateTicketFare() {
        printer.printTrainsTable(trainService.getAllTrains());
        Train train = trainService.getTrainByNumber(input.readNonBlank("Enter Train Number: "));
        List<TravelClass> classes = train.getAvailableClasses().stream().sorted().toList();
        System.out.println("Select Travel Class:");
        for (int i = 0; i < classes.size(); i++) {
            System.out.printf("  %d. %s%n", i + 1, classes.get(i));
        }
        TravelClass tc = classes.get(input.readIntInRange("Choice: ", 1, classes.size()) - 1);
        PassengerCategory paxCat = selectPassengerCategory();
        int age = paxCat == PassengerCategory.SENIOR_CITIZEN ? 65
                : (paxCat == PassengerCategory.STUDENT ? 20
                : (paxCat == PassengerCategory.CHILD ? 8 : 30));
        int seats = input.readIntInRange("Number of seats (1-6): ", 1, 6);

        FareRequest req = FareRequest.builder()
                .distanceKm(train.getRoute().getTotalDistanceKm())
                .fareClass(FareClassCode.fromTravelClass(tc))
                .passengerCategory(paxCat)
                .passengerAge(age)
                .seatCount(seats)
                .build();
        Result<FareBreakdown, BusinessFailure> res = pricingService.quoteFare(req);
        if (res instanceof Result.Success<FareBreakdown, BusinessFailure> ok) {
            lastFareRequest = req;
            lastFareBreakdown = ok.value();
            System.out.println(ok.value().formatSummary());
        } else {
            BusinessFailure err = ((Result.Failure<FareBreakdown, BusinessFailure>) res).error();
            System.out.println("  [ERROR] " + err.message());
        }
    }

    private void handleApplyDiscount() {
        if (lastFareRequest == null) {
            System.out.println("  [INFO] No previous fare quote found. Calculate a fare first (option 7).");
            return;
        }
        String coupon = input.readLine("Coupon code (RAIL10 / WELCOME100 / SUPER250 / DIWALI20, Enter to skip): ");
        boolean festival = input.readConfirmation("Apply festival discount?");
        FareRequest updated = FareRequest.builder()
                .trainCategory(lastFareRequest.trainCategory())
                .distanceKm(lastFareRequest.distanceKm())
                .fareClass(lastFareRequest.fareClass())
                .passengerCategory(lastFareRequest.passengerCategory())
                .passengerAge(lastFareRequest.passengerAge())
                .seatCount(lastFareRequest.seatCount())
                .couponCode(coupon.isBlank() ? null : coupon)
                .festivalActive(festival)
                .build();
        Result<FareBreakdown, BusinessFailure> res = pricingService.quoteFare(updated);
        if (res instanceof Result.Success<FareBreakdown, BusinessFailure> ok) {
            lastFareRequest = updated;
            lastFareBreakdown = ok.value();
            System.out.println(ok.value().formatSummary());
        } else {
            BusinessFailure err = ((Result.Failure<FareBreakdown, BusinessFailure>) res).error();
            System.out.println("  [ERROR] " + err.message());
        }
    }

    private void handleMakePayment() {
        String bookingIdRaw = input.readNonBlank("Enter Booking ID: ");
        Booking booking = bookingRepository.findById(BookingId.of(bookingIdRaw))
                .orElseThrow(() -> new IllegalArgumentException("Booking not found: " + bookingIdRaw));
        PaymentMethod method = selectPaymentMethod();
        String maskedDetails = defaultMaskedDetailsPrompt(method);
        String keyRaw = input.readLine("Idempotency Key (Enter to auto-generate): ");
        IdempotencyKey key = keyRaw.isBlank() ? IdempotencyKey.generate() : IdempotencyKey.of(keyRaw);

        PaymentRequest req = PaymentRequest.builder()
                .bookingId(booking.getBookingId())
                .amount(booking.getTotalFare())
                .paymentMethod(method)
                .idempotencyKey(key)
                .paymentDetails(maskedDetails)
                .build();
        Result<PaymentResult, RailwayPaymentFailure> res = paymentService.initiatePayment(req);
        if (res instanceof Result.Success<PaymentResult, RailwayPaymentFailure> ok) {
            Payment p = ok.value().payment();
            System.out.printf("  [SUCCESS] Payment %s -> %s (replay=%s, ref=%s)%n",
                    p.getPaymentId(), p.getStatus(), ok.value().idempotentReplay(), p.getTransactionReference());
        } else {
            RailwayPaymentFailure fail = ((Result.Failure<PaymentResult, RailwayPaymentFailure>) res).error();
            System.out.printf("  [FAILED] %s: %s (unknownOutcome=%s)%n",
                    fail.code(), fail.message(), fail.isOutcomeUnknown());
        }
    }

    private void handleVerifyPayment() {
        String idRaw = input.readNonBlank("Enter Payment ID: ");
        Result<PaymentResult, RailwayPaymentFailure> res = paymentService.verifyPayment(PaymentId.of(idRaw));
        if (res instanceof Result.Success<PaymentResult, RailwayPaymentFailure> ok) {
            Payment p = ok.value().payment();
            System.out.printf("  [VERIFIED] Payment %s | Status: %s | Amount: %s | Ref: %s%n",
                    p.getPaymentId(), p.getStatus(), p.getAmount().format(), p.getTransactionReference());
        } else {
            RailwayPaymentFailure fail = ((Result.Failure<PaymentResult, RailwayPaymentFailure>) res).error();
            System.out.printf("  [VERIFY FAILED] %s: %s%n", fail.code(), fail.message());
        }
    }

    private void handleViewBookingByPnr() {
        PNR pnr = PNR.of(input.readNonBlank("Enter 10-character PNR: "));
        Booking booking = bookingRepository.findByPnr(pnr)
                .orElseThrow(() -> new IllegalArgumentException("No booking found for PNR: " + pnr));
        printer.printBookingDetails(booking);
    }

    private void handleCancelTicket() {
        PNR pnr = PNR.of(input.readNonBlank("Enter PNR to cancel: "));
        Booking booking = bookingRepository.findByPnr(pnr)
                .orElseThrow(() -> new IllegalArgumentException("No booking found for PNR: " + pnr));
        printer.printBookingDetails(booking);
        if (!input.readConfirmation("Confirm cancellation?")) {
            System.out.println("  [INFO] Cancellation aborted.");
            return;
        }
        Booking cancelled = orchestrator.cancelBookingAtomically(pnr);
        System.out.println("  [SUCCESS] Booking " + cancelled.getPnr() + " cancelled and seats released.");
    }

    private void handleProcessRefund() {
        String paymentIdRaw = input.readNonBlank("Enter Payment ID to refund: ");
        Payment payment = paymentRepository.findById(PaymentId.of(paymentIdRaw))
                .orElseThrow(() -> new IllegalArgumentException("Payment not found: " + paymentIdRaw));
        System.out.println("  Remaining refundable amount: " + payment.getRemainingRefundableAmount().format());
        boolean partial = input.readConfirmation("Partial refund?");
        Money amount = payment.getRemainingRefundableAmount();
        if (partial) {
            int rupees = input.readIntInRange("Refund amount in whole rupees: ", 1,
                    (int) (payment.getRemainingRefundableAmount().getAmountInPaise() / 100L));
            amount = Money.ofRupees(rupees);
        }
        int hours = input.readIntInRange("Hours before departure (0-720): ", 0, 720);
        String reason = input.readLine("Reason (Enter for default): ");

        RefundRequest req = RefundRequest.builder()
                .paymentId(payment.getPaymentId())
                .requestedAmount(amount)
                .partial(partial)
                .hoursBeforeDeparture(hours)
                .reason(reason.isBlank() ? "Ticket cancellation" : reason)
                .build();
        Result<Refund, RailwayPaymentFailure> res = orchestrator.registerRefundTransactionally(refundService, req);
        if (res instanceof Result.Success<Refund, RailwayPaymentFailure> ok) {
            Refund r = ok.value();
            System.out.printf("  [SUCCESS] Refund %s | Status: %s | Charge: %s | Net Refund: %s%n",
                    r.getRefundId(), r.getStatus(), r.getCancellationCharge().format(), r.getNetRefundAmount().format());
        } else {
            RailwayPaymentFailure fail = ((Result.Failure<Refund, RailwayPaymentFailure>) res).error();
            System.out.printf("  [REFUND FAILED] %s: %s%n", fail.code(), fail.message());
        }
    }

    private void handleViewBookingHistory() {
        printer.printBookingHistory(bookingRepository.findAll());
    }

    private void handleViewPaymentHistory() {
        List<Payment> payments = paymentRepository.findAll();
        if (payments.isEmpty()) {
            System.out.println("  No payments recorded yet.");
            return;
        }
        System.out.printf("%-16s %-14s %-12s %-12s %-12s %-14s%n",
                "PAYMENT ID", "BOOKING ID", "AMOUNT", "METHOD", "STATUS", "REFUNDED");
        System.out.println("-".repeat(84));
        for (Payment p : payments) {
            System.out.printf("%-16s %-14s %-12s %-12s %-12s %-14s%n",
                    p.getPaymentId(), p.getBookingId(), p.getAmount().format(),
                    p.getPaymentMethod(), p.getStatus(), p.getRefundedAmount().format());
        }
    }

    private void handleViewRefundHistory() {
        List<Refund> refunds = refundRepository.findAll();
        if (refunds.isEmpty()) {
            System.out.println("  No refunds recorded yet.");
            return;
        }
        System.out.printf("%-16s %-16s %-12s %-12s %-12s%n",
                "REFUND ID", "PAYMENT ID", "CHARGE", "NET REFUND", "STATUS");
        System.out.println("-".repeat(72));
        for (Refund r : refunds) {
            System.out.printf("%-16s %-16s %-12s %-12s %-12s%n",
                    r.getRefundId(), r.getPaymentId(), r.getCancellationCharge().format(),
                    r.getNetRefundAmount().format(), r.getStatus());
        }
    }

    private void handleViewTransactionHistory() {
        List<TransactionHistoryDto> txns = transactionHistoryRepository.findAll();
        if (txns.isEmpty()) {
            System.out.println("  No transactions recorded yet.");
            return;
        }
        System.out.printf("%-16s %-14s %-18s %-12s %-10s%n",
                "TXN ID", "BOOKING ID", "TYPE", "AMOUNT", "STATUS");
        System.out.println("-".repeat(74));
        for (TransactionHistoryDto t : txns) {
            System.out.printf("%-16s %-14s %-18s %-12s %-10s%n",
                    t.transactionId(), t.bookingId(), t.transactionType(),
                    Money.ofPaise(t.amountPaise()).format(), t.status());
        }
    }

    private void handleViewSystemInformation() {
        String dbProduct = "UNKNOWN";
        try (Connection conn = dataSource.getConnection()) {
            dbProduct = conn.getMetaData().getDatabaseProductName() + " " + conn.getMetaData().getDatabaseProductVersion();
        } catch (Exception ex) {
            dbProduct = "UNAVAILABLE (" + ex.getMessage() + ")";
        }
        RailwayMetrics.MetricsSnapshot snap = metrics.snapshot();
        System.out.println("------------------- SYSTEM INFORMATION -------------------");
        System.out.println("Database             : " + dbProduct);
        System.out.println("Circuit Breaker      : " + circuitBreaker.getState());
        System.out.println("Pending Outbox Events: " + outboxJpa.findPendingOrRetryable().size());
        System.out.println("Hikari Active / Total: " + snap.activeDbConnections() + " / " + snap.totalDbConnections());
        System.out.println("Booking Success Rate : " + String.format("%.2f%%", snap.bookingSuccessRate() * 100.0));
        System.out.println("Payment Failure Rate : " + String.format("%.2f%%", snap.paymentFailureRate() * 100.0));
        System.out.println("Seat Alloc Failures  : " + (long) snap.seatAllocationFailureCount());
        System.out.println("Concurrent Conflicts : " + (long) snap.concurrentConflictCount());
        System.out.println("----------------------------------------------------------");
    }

    private SeatPreference readSeatPreference() {
        if (!input.readConfirmation("Specify seat preference?")) {
            return SeatPreference.any();
        }
        SeatType[] types = SeatType.values();
        System.out.println("  0. No preference");
        for (int i = 0; i < types.length; i++) {
            System.out.printf("  %d. %s (%s)%n", i + 1, types[i].getDisplayName(), types[i].getShortCode());
        }
        int c = input.readIntInRange("Choice (0-" + types.length + "): ", 0, types.length);
        SeatType type = c == 0 ? null : types[c - 1];
        String coach = input.readLine("Preferred Coach (Enter to skip): ");
        return SeatPreference.of(type, coach);
    }

    private Passenger readPassengerDetails() {
        System.out.println("\n--- Passenger Details ---");
        String name = input.readNonBlank("Full Name: ");
        int age = input.readIntInRange("Age (" + Validators.MIN_PASSENGER_AGE + "-" + Validators.MAX_PASSENGER_AGE + "): ",
                Validators.MIN_PASSENGER_AGE, Validators.MAX_PASSENGER_AGE);
        Gender[] genders = Gender.values();
        for (int i = 0; i < genders.length; i++) {
            System.out.printf("  %d. %s%n", i + 1, genders[i].getDisplayName());
        }
        Gender gender = genders[input.readIntInRange("Gender (1-" + genders.length + "): ", 1, genders.length) - 1];
        String phone = input.readNonBlank("Contact Number (10-digit Indian mobile): ");
        return passengerService.registerPassenger(name, age, gender, phone);
    }

    private PassengerCategory selectPassengerCategory() {
        PassengerCategory[] cats = PassengerCategory.values();
        System.out.println("Passenger Category:");
        for (int i = 0; i < cats.length; i++) {
            System.out.printf("  %d. %s%n", i + 1, cats[i]);
        }
        return cats[input.readIntInRange("Choice: ", 1, cats.length) - 1];
    }

    private PaymentMethod selectPaymentMethod() {
        PaymentMethod[] methods = PaymentMethod.values();
        System.out.println("Select Payment Method:");
        for (int i = 0; i < methods.length; i++) {
            System.out.printf("  %d. %s%n", i + 1, methods[i]);
        }
        return methods[input.readIntInRange("Choice: ", 1, methods.length) - 1];
    }

    private String defaultMaskedDetailsPrompt(PaymentMethod method) {
        String hint = switch (method) {
            case UPI -> "alice@upi";
            case CREDIT_CARD, DEBIT_CARD -> "VISA-4242";
            case NET_BANKING -> "HDFC";
            case WALLET -> "PAYTM-WALLET";
        };
        String val = input.readLine("Masked payment descriptor (Enter for '" + hint + "'): ");
        return val.isBlank() ? hint : val;
    }
}
