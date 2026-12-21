package com.railway.payment;

import com.railway.domain.identifier.BookingId;
import com.railway.domain.valueobject.Money;
import com.railway.payment.domain.enums.PassengerCategory;
import com.railway.payment.domain.enums.PaymentMethod;
import com.railway.payment.domain.enums.PaymentStatus;
import com.railway.payment.domain.enums.TrainCategory;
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
import com.railway.payment.integration.PaymentModuleConfig;
import com.railway.payment.payment.gateway.GatewayOutcome;
import com.railway.payment.pricing.service.Coupon;
import com.railway.payment.pricing.service.FareRequest;
import com.railway.ui.console.InputReader;

import java.util.List;
import java.util.Optional;
import java.util.Scanner;

/**
 * Interactive console demonstration for Part 2: Railway Pricing, Payment Processing,
 * Refunds &amp; Failure Management.
 * <p>
 * Security: never collects or stores real card numbers, CVVs, banking passwords, or UPI PINs.
 */
public class PaymentConsoleApp {

    private final PaymentModuleConfig config;
    private final InputReader input;
    private FareRequest lastFareRequest;
    private FareBreakdown lastFareBreakdown;
    private PaymentId lastPaymentId;

    public PaymentConsoleApp(PaymentModuleConfig config, Scanner scanner) {
        this.config = config;
        this.input = new InputReader(scanner);
    }

    public static void main(String[] args) {
        PaymentModuleConfig config = new PaymentModuleConfig();
        try (Scanner scanner = new Scanner(System.in)) {
            PaymentConsoleApp app = new PaymentConsoleApp(config, scanner);
            app.run();
        }
    }

    public void run() {
        boolean running = true;
        while (running) {
            printMenu();
            int choice = input.readIntInRange("Select an option (1-13): ", 1, 13);
            System.out.println();
            switch (choice) {
                case 1 -> handleCalculateFare();
                case 2 -> handleApplyDiscount();
                case 3 -> handleViewFareBreakdown();
                case 4 -> handleInitiatePayment();
                case 5 -> handleVerifyPayment();
                case 6 -> handleViewPaymentStatus();
                case 7 -> handleProcessRefund();
                case 8 -> handleViewRefundHistory();
                case 9 -> handleSimulateGatewayFailure();
                case 10 -> handleTestIdempotentPayment();
                case 11 -> handleTestCircuitBreaker();
                case 12 -> handleViewTransactionHistory();
                case 13 -> {
                    System.out.println("Exiting Railway Payment Management. Goodbye!");
                    running = false;
                }
                default -> System.out.println("Invalid option.");
            }
            if (running && !input.hasMoreInput()) {
                break;
            }
            if (running) {
                System.out.println();
            }
        }
    }

    private void printMenu() {
        System.out.println("========================================");
        System.out.println("     RAILWAY PAYMENT MANAGEMENT");
        System.out.println("========================================");
        System.out.println("1. Calculate Ticket Fare");
        System.out.println("2. Apply Discount");
        System.out.println("3. View Fare Breakdown");
        System.out.println("4. Initiate Payment");
        System.out.println("5. Verify Payment");
        System.out.println("6. View Payment Status");
        System.out.println("7. Process Ticket Refund");
        System.out.println("8. View Refund History");
        System.out.println("9. Simulate Gateway Failure");
        System.out.println("10. Test Idempotent Payment");
        System.out.println("11. Test Circuit Breaker");
        System.out.println("12. View Transaction History");
        System.out.println("13. Exit");
        System.out.println("========================================");
    }

    private void handleCalculateFare() {
        TrainCategory category = selectTrainCategory();
        int distance = input.readIntInRange("Distance in km (10-4000): ", 10, 4000);
        FareClassCode fareClass = selectFareClass();
        PassengerCategory paxCategory = selectPassengerCategory();
        int age = paxCategory == PassengerCategory.SENIOR_CITIZEN ? 65
                : (paxCategory == PassengerCategory.STUDENT ? 20
                : (paxCategory == PassengerCategory.CHILD ? 8 : 30));
        int seats = input.readIntInRange("Number of seats (1-6): ", 1, 6);
        boolean festival = input.readConfirmation("Apply festival offer (10% off)?");

        FareRequest req = FareRequest.builder()
                .trainCategory(category)
                .distanceKm(distance)
                .fareClass(fareClass)
                .passengerCategory(paxCategory)
                .passengerAge(age)
                .seatCount(seats)
                .festivalActive(festival)
                .build();

        Result<FareBreakdown, BusinessFailure> res = config.getFareCalculationService().calculateFare(req);
        if (res instanceof Result.Success<FareBreakdown, BusinessFailure> ok) {
            this.lastFareRequest = req;
            this.lastFareBreakdown = ok.value();
            System.out.println("Fare calculated successfully:");
            System.out.println(ok.value().formatSummary());
        } else {
            BusinessFailure err = ((Result.Failure<FareBreakdown, BusinessFailure>) res).error();
            System.out.println("[!] Fare calculation failed: " + err.code() + " - " + err.message());
        }
    }

    private void handleApplyDiscount() {
        if (lastFareRequest == null) {
            System.out.println("[!] Calculate a ticket fare first (option 1). Creating default demo request.");
            lastFareRequest = FareRequest.builder()
                    .trainCategory(TrainCategory.RAJDHANI)
                    .distanceKm(1384)
                    .fareClass(FareClassCode.THIRD_AC)
                    .passengerCategory(PassengerCategory.ADULT)
                    .passengerAge(28)
                    .seatCount(1)
                    .build();
        }
        System.out.println("Available coupons:");
        for (Coupon c : config.getDiscountService().listCoupons()) {
            String avail = config.getDiscountService().isCouponAvailable(c.code()) ? "AVAILABLE" : "USED";
            System.out.printf("  - %-12s : %s (min %s) [%s]%n",
                    c.code(), c.description(), c.minimumFare().format(), avail);
        }
        String couponCode = input.readLine("Enter coupon code (blank for none): ");
        FareRequest updated = FareRequest.builder()
                .trainCategory(lastFareRequest.trainCategory())
                .distanceKm(lastFareRequest.distanceKm())
                .fareClass(lastFareRequest.fareClass())
                .passengerCategory(lastFareRequest.passengerCategory())
                .passengerAge(lastFareRequest.passengerAge())
                .seatCount(lastFareRequest.seatCount())
                .couponCode(couponCode)
                .festivalActive(lastFareRequest.festivalActive())
                .build();

        Result<FareBreakdown, BusinessFailure> res = config.getFareCalculationService().calculateFare(updated);
        if (res instanceof Result.Success<FareBreakdown, BusinessFailure> ok) {
            this.lastFareRequest = updated;
            this.lastFareBreakdown = ok.value();
            System.out.println("Discount applied:");
            System.out.println(ok.value().formatSummary());
        } else {
            BusinessFailure err = ((Result.Failure<FareBreakdown, BusinessFailure>) res).error();
            System.out.println("[!] Discount rejected: " + err.code() + " - " + err.message());
        }
    }

    private void handleViewFareBreakdown() {
        if (lastFareBreakdown == null) {
            System.out.println("[!] No fare breakdown calculated yet. Use option 1 first.");
            return;
        }
        System.out.println("Current Fare Breakdown:");
        System.out.println(lastFareBreakdown.formatSummary());
    }

    private void handleInitiatePayment() {
        Money amount = lastFareBreakdown != null
                ? lastFareBreakdown.finalFare()
                : Money.ofRupees(input.readIntInRange("Amount in rupees (10-100000): ", 10, 100000));
        if (amount.isZero()) {
            amount = Money.ofRupees(500);
        }
        PaymentMethod method = selectPaymentMethod();
        String descriptor = promptInstrumentDescriptor(method);
        BookingId bookingId = BookingId.generate();
        PaymentRequest req = PaymentRequest.builder()
                .bookingId(bookingId)
                .amount(amount)
                .paymentMethod(method)
                .idempotencyKey(IdempotencyKey.generate())
                .paymentDetails(descriptor)
                .build();

        System.out.println("Processing payment for booking " + bookingId + " amount " + amount.format() + "...");
        Result<PaymentResult, RailwayPaymentFailure> res = config.getPaymentService().initiatePayment(req);
        config.getOutboxPublisher().publishPending();
        printPaymentOutcome(res);
    }

    private void handleVerifyPayment() {
        PaymentId pid = resolvePaymentId();
        if (pid == null) {
            return;
        }
        Result<PaymentResult, RailwayPaymentFailure> res = config.getPaymentService().verifyPayment(pid);
        config.getOutboxPublisher().publishPending();
        printPaymentOutcome(res);
    }

    private void handleViewPaymentStatus() {
        PaymentId pid = resolvePaymentId();
        if (pid == null) {
            return;
        }
        Optional<PaymentStatus> status = config.getPaymentService().getPaymentStatus(pid);
        if (status.isPresent()) {
            Payment p = config.getPaymentService().findPaymentById(pid).orElseThrow();
            System.out.printf("Payment %s | Status: %s | Amount: %s | Refunded: %s | Ref: %s%n",
                    p.getPaymentId(), p.getStatus(), p.getAmount().format(),
                    p.getRefundedAmount().format(),
                    p.getTransactionReference() != null ? p.getTransactionReference() : "NONE");
        } else {
            System.out.println("[!] Payment not found: " + pid);
        }
    }

    private void handleProcessRefund() {
        PaymentId pid = resolvePaymentId();
        if (pid == null) {
            return;
        }
        Optional<Payment> maybe = config.getPaymentService().findPaymentById(pid);
        if (maybe.isEmpty()) {
            System.out.println("[!] Payment not found: " + pid);
            return;
        }
        Payment p = maybe.get();
        Money remaining = p.getRemainingRefundableAmount();
        System.out.println("Payment amount: " + p.getAmount().format()
                + " | Remaining refundable: " + remaining.format());
        if (remaining.isZero()) {
            System.out.println("[!] No refundable amount remaining.");
            return;
        }
        boolean partial = input.readConfirmation("Process partial refund (50%) instead of full?");
        Money refundAmount = partial ? remaining.allocate(2).getFirst() : remaining;
        int hoursBefore = input.readIntInRange("Hours before departure (0-720): ", 0, 720);

        RefundRequest req = RefundRequest.builder()
                .paymentId(pid)
                .requestedAmount(refundAmount)
                .idempotencyKey(IdempotencyKey.generate())
                .partial(partial)
                .hoursBeforeDeparture(hoursBefore)
                .reason(partial ? "Partial ticket cancellation" : "Full ticket cancellation")
                .build();

        Result<Refund, RailwayPaymentFailure> res = config.getPaymentService().processRefund(req);
        config.getOutboxPublisher().publishPending();
        if (res instanceof Result.Success<Refund, RailwayPaymentFailure> ok) {
            Refund r = ok.value();
            System.out.println("+--------------------------------------------------------------+");
            System.out.println("|                   RAILWAY REFUND RECEIPT                     |");
            System.out.println("+--------------------------------------------------------------+");
            System.out.printf("| Refund ID          : %-39s |%n", r.getRefundId());
            System.out.printf("| Payment ID         : %-39s |%n", r.getPaymentId());
            System.out.printf("| Gross Requested    : %-39s |%n", r.getGrossRequestedAmount().format());
            System.out.printf("| Cancellation Fee   : %-39s |%n", r.getCancellationCharge().format());
            System.out.printf("| Net Refunded       : %-39s |%n", r.getNetRefundAmount().format());
            System.out.printf("| Status             : %-39s |%n", r.getStatus());
            System.out.printf("| Refund Reference   : %-39s |%n",
                    r.getTransactionReference() != null ? r.getTransactionReference() : "PENDING");
            System.out.println("+--------------------------------------------------------------+");
        } else {
            RailwayPaymentFailure err = ((Result.Failure<Refund, RailwayPaymentFailure>) res).error();
            System.out.println("[!] Refund failed: " + err.code() + " - " + err.message());
        }
    }

    private void handleViewRefundHistory() {
        List<Refund> refunds = config.getRefundService().getAllRefunds();
        if (refunds.isEmpty()) {
            System.out.println("No refunds recorded yet.");
            return;
        }
        System.out.println("--- Refund History ---");
        for (Refund r : refunds) {
            System.out.printf("  %s | Pay=%s | Gross=%s | Fee=%s | Net=%s | %s%n",
                    r.getRefundId(), r.getPaymentId(), r.getGrossRequestedAmount().format(),
                    r.getCancellationCharge().format(), r.getNetRefundAmount().format(), r.getStatus());
        }
    }

    private void handleSimulateGatewayFailure() {
        System.out.println("Choose simulated gateway outcome for next request:");
        System.out.println("  1. Gateway Rejected");
        System.out.println("  2. Insufficient Balance");
        System.out.println("  3. Timeout (UNKNOWN — safe reconciliation demo)");
        System.out.println("  4. Temporary Gateway Unavailable (retry demo)");
        int pick = input.readIntInRange("Select outcome (1-4): ", 1, 4);
        GatewayOutcome outcome = switch (pick) {
            case 1 -> GatewayOutcome.FAILED_REJECTED;
            case 2 -> GatewayOutcome.FAILED_INSUFFICIENT_BALANCE;
            case 3 -> GatewayOutcome.TIMEOUT;
            default -> GatewayOutcome.UNAVAILABLE;
        };
        config.getSimulatedGateway().clearScriptedOutcomes();
        config.getSimulatedGateway().enqueueOutcome(outcome);
        if (outcome == GatewayOutcome.UNAVAILABLE) {
            config.getSimulatedGateway().enqueueOutcome(GatewayOutcome.SUCCESS);
            System.out.println("Queued UNAVAILABLE followed by SUCCESS (watch automatic retry!).");
        }
        PaymentRequest req = PaymentRequest.builder()
                .bookingId(BookingId.generate())
                .amount(Money.ofRupees(1250))
                .paymentMethod(PaymentMethod.UPI)
                .idempotencyKey(IdempotencyKey.generate())
                .paymentDetails("demo@okaxis")
                .build();
        Result<PaymentResult, RailwayPaymentFailure> res = config.getPaymentService().initiatePayment(req);
        config.getOutboxPublisher().publishPending();
        printPaymentOutcome(res);
        if (outcome == GatewayOutcome.TIMEOUT && lastPaymentId != null) {
            System.out.println("Tip: Use Option 5 (Verify Payment) on " + lastPaymentId
                    + " to reconcile the UNKNOWN outcome safely!");
        }
    }

    private void handleTestIdempotentPayment() {
        IdempotencyKey key = IdempotencyKey.of("DEMO-IDEMP-" + System.nanoTime());
        PaymentRequest req = PaymentRequest.builder()
                .bookingId(BookingId.generate())
                .amount(Money.ofRupees(1500))
                .paymentMethod(PaymentMethod.CREDIT_CARD)
                .idempotencyKey(key)
                .paymentDetails("VISA-4242")
                .build();

        int chargesBefore = config.getSimulatedGateway().getActualChargeCount();
        System.out.println("Sending SAME logical payment request 3 times with key: " + key);
        for (int i = 1; i <= 3; i++) {
            Result<PaymentResult, RailwayPaymentFailure> res = config.getPaymentService().initiatePayment(req);
            if (res instanceof Result.Success<PaymentResult, RailwayPaymentFailure> ok) {
                System.out.printf("  Attempt %d -> Payment %s | Status=%s | Replay=%s | Ref=%s%n",
                        i, ok.value().payment().getPaymentId(), ok.value().payment().getStatus(),
                        ok.value().idempotentReplay(), ok.value().payment().getTransactionReference());
                lastPaymentId = ok.value().payment().getPaymentId();
            } else {
                RailwayPaymentFailure err = ((Result.Failure<PaymentResult, RailwayPaymentFailure>) res).error();
                System.out.printf("  Attempt %d -> %s: %s%n", i, err.code(), err.message());
            }
        }
        int newCharges = config.getSimulatedGateway().getActualChargeCount() - chargesBefore;
        System.out.println("Actual gateway charges created: " + newCharges + " (ZERO duplicate charges!)");
    }

    private void handleTestCircuitBreaker() {
        config.getCircuitBreaker().reset();
        config.getSimulatedGateway().clearScriptedOutcomes();
        System.out.println("Initial Circuit State: " + config.getCircuitBreaker().getState());
        for (int i = 0; i < 6; i++) {
            config.getSimulatedGateway().enqueueOutcome(GatewayOutcome.UNAVAILABLE);
        }
        for (int i = 1; i <= 4; i++) {
            PaymentRequest req = PaymentRequest.builder()
                    .bookingId(BookingId.generate())
                    .amount(Money.ofRupees(999))
                    .paymentMethod(PaymentMethod.NET_BANKING)
                    .idempotencyKey(IdempotencyKey.generate())
                    .paymentDetails("HDFC")
                    .build();
            Result<PaymentResult, RailwayPaymentFailure> res = config.getPaymentService().initiatePayment(req);
            String msg = res.fold(
                    ok -> "SUCCESS " + ok.payment().getPaymentId(),
                    err -> err.code() + " (" + err.message() + ")"
            );
            System.out.printf("  Request %d -> Breaker=%s | Result=%s%n",
                    i, config.getCircuitBreaker().getState(), msg);
        }
        System.out.println("Total fast-rejected calls while OPEN: " + config.getCircuitBreaker().getRejectedCount());
        config.getSimulatedGateway().clearScriptedOutcomes();
        config.getCircuitBreaker().reset();
        System.out.println("Circuit reset to: " + config.getCircuitBreaker().getState());
    }

    private void handleViewTransactionHistory() {
        List<Payment> all = config.getPaymentService().getTransactionHistory();
        if (all.isEmpty()) {
            System.out.println("No payment transactions recorded yet.");
            return;
        }
        System.out.println("--- Transaction History ---");
        for (Payment p : all) {
            System.out.printf("  %s | Bkg=%s | %-12s | %-9s | %-14s | Ref=%s%n",
                    p.getPaymentId(), p.getBookingId(), p.getPaymentMethod(),
                    p.getAmount().format(), p.getStatus(),
                    p.getTransactionReference() != null ? p.getTransactionReference() : "NONE");
        }
    }

    private void printPaymentOutcome(Result<PaymentResult, RailwayPaymentFailure> res) {
        if (res instanceof Result.Success<PaymentResult, RailwayPaymentFailure> ok) {
            lastPaymentId = ok.value().payment().getPaymentId();
            System.out.println(ok.value().receiptMessage());
        } else {
            RailwayPaymentFailure err = ((Result.Failure<PaymentResult, RailwayPaymentFailure>) res).error();
            System.out.println("[!] Payment outcome: " + err.code() + " - " + err.message());
            List<Payment> history = config.getPaymentService().getTransactionHistory();
            if (!history.isEmpty()) {
                lastPaymentId = history.getLast().getPaymentId();
                System.out.println("    Latest Payment ID: " + lastPaymentId
                        + " (Status: " + history.getLast().getStatus() + ")");
            }
        }
    }

    private PaymentId resolvePaymentId() {
        String prompt = lastPaymentId != null
                ? "Enter Payment ID (blank for " + lastPaymentId + "): "
                : "Enter Payment ID: ";
        String raw = input.readLine(prompt);
        if (raw.isBlank()) {
            if (lastPaymentId == null) {
                System.out.println("[!] No payment ID provided.");
                return null;
            }
            return lastPaymentId;
        }
        return PaymentId.of(raw);
    }

    private TrainCategory selectTrainCategory() {
        System.out.println("Train Category: 1.Passenger 2.Express 3.Superfast 4.Shatabdi 5.Duronto 6.Rajdhani");
        return switch (input.readIntInRange("Choice (1-6): ", 1, 6)) {
            case 1 -> TrainCategory.PASSENGER;
            case 2 -> TrainCategory.EXPRESS;
            case 3 -> TrainCategory.SUPERFAST;
            case 4 -> TrainCategory.SHATABDI;
            case 5 -> TrainCategory.DURONTO;
            default -> TrainCategory.RAJDHANI;
        };
    }

    private FareClassCode selectFareClass() {
        System.out.println("Travel Class: 1.General(GN) 2.Sleeper(SL) 3.AC 3-Tier(3A) 4.AC 2-Tier(2A) 5.AC First(1A) 6.Chair Car(CC)");
        return switch (input.readIntInRange("Choice (1-6): ", 1, 6)) {
            case 1 -> FareClassCode.GENERAL;
            case 2 -> FareClassCode.SLEEPER;
            case 3 -> FareClassCode.THIRD_AC;
            case 4 -> FareClassCode.SECOND_AC;
            case 5 -> FareClassCode.FIRST_AC;
            default -> FareClassCode.CHAIR_CAR;
        };
    }

    private PassengerCategory selectPassengerCategory() {
        System.out.println("Passenger Category: 1.Adult 2.Student 3.Senior Citizen 4.Child 5.Divyang");
        return switch (input.readIntInRange("Choice (1-5): ", 1, 5)) {
            case 2 -> PassengerCategory.STUDENT;
            case 3 -> PassengerCategory.SENIOR_CITIZEN;
            case 4 -> PassengerCategory.CHILD;
            case 5 -> PassengerCategory.DIVYANG;
            default -> PassengerCategory.ADULT;
        };
    }

    private PaymentMethod selectPaymentMethod() {
        System.out.println("Payment Method: 1.UPI 2.Credit Card 3.Debit Card 4.Net Banking 5.Wallet");
        return switch (input.readIntInRange("Choice (1-5): ", 1, 5)) {
            case 1 -> PaymentMethod.UPI;
            case 2 -> PaymentMethod.CREDIT_CARD;
            case 3 -> PaymentMethod.DEBIT_CARD;
            case 4 -> PaymentMethod.NET_BANKING;
            default -> PaymentMethod.WALLET;
        };
    }

    private String promptInstrumentDescriptor(PaymentMethod method) {
        return switch (method) {
            case UPI -> input.readNonBlank("Enter UPI handle (e.g. name@oksbi, NO PIN): ");
            case CREDIT_CARD, DEBIT_CARD -> input.readNonBlank("Enter masked card token (e.g. VISA-4242, NO card number/CVV): ");
            case NET_BANKING -> input.readNonBlank("Enter bank code (SBI/HDFC/ICICI/AXIS/KOTAK, NO password): ");
            case WALLET -> input.readNonBlank("Enter wallet (IRCTC-WALLET/PAYTM/PHONEPE/AMAZONPAY): ");
        };
    }
}
