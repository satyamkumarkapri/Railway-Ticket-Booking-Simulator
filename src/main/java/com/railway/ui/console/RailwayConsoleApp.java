package com.railway.ui.console;

import com.railway.config.AppConfig;
import com.railway.domain.enums.Gender;
import com.railway.domain.enums.SeatType;
import com.railway.domain.enums.TravelClass;
import com.railway.domain.model.Booking;
import com.railway.domain.model.Passenger;
import com.railway.domain.model.Train;
import com.railway.domain.valueobject.PNR;
import com.railway.domain.valueobject.SeatPreference;
import com.railway.exception.RailwayException;
import com.railway.service.BookingConfirmation;
import com.railway.service.BookingRequest;
import com.railway.service.BookingService;
import com.railway.service.PassengerService;
import com.railway.service.TrainService;
import com.railway.validation.Validators;

import java.time.LocalDate;
import java.util.List;
import java.util.Scanner;

/**
 * Interactive console application driving all Railway Ticket Booking Simulator Part 1 features.
 * Business logic resides strictly in domain and service layers.
 */
public class RailwayConsoleApp {

    private final TrainService trainService;
    private final PassengerService passengerService;
    private final BookingService bookingService;
    private final InputReader input;
    private final ConsolePrinter printer;

    public RailwayConsoleApp(AppConfig config, Scanner scanner) {
        this.trainService = config.getTrainService();
        this.passengerService = config.getPassengerService();
        this.bookingService = config.getBookingService();
        this.input = new InputReader(scanner);
        this.printer = new ConsolePrinter();
    }

    public void run() {
        System.out.println("Welcome to the Railway Ticket Booking Simulator (Part 1)");
        System.out.println("Active Seat Allocation Strategy: " + bookingService.getSeatAllocator().name());

        boolean running = true;
        while (running) {
            printer.printMenu();
            if (!input.hasMoreInput()) {
                break;
            }
            int choice = input.readIntInRange("Select an option (1-9): ", 1, 9);

            try {
                switch (choice) {
                    case 1 -> handleViewAllTrains();
                    case 2 -> handleSearchTrains();
                    case 3 -> handleCheckSeatAvailability();
                    case 4 -> handleBookTicket();
                    case 5 -> handleViewBookingByPnr();
                    case 6 -> handleCancelTicket();
                    case 7 -> handleViewBookingHistory();
                    case 8 -> handleViewTrainSeatLayout();
                    case 9 -> {
                        System.out.println("Thank you for using the Railway Ticket Booking System. Goodbye!");
                        running = false;
                    }
                    default -> System.out.println("  [!] Invalid selection.");
                }
            } catch (RailwayException | IllegalArgumentException | IllegalStateException ex) {
                System.out.println("  [ERROR] " + ex.getMessage());
            } catch (Exception ex) {
                System.out.println("  [ERROR] Unexpected error: " + ex.getMessage());
            }
        }
    }

    private void handleViewAllTrains() {
        List<Train> trains = trainService.getAllTrains();
        printer.printTrainsTable(trains);
        if (!trains.isEmpty() && input.readConfirmation("View full route schedule for a train?")) {
            String trainNumber = input.readNonBlank("Enter Train Number: ");
            Train train = trainService.getTrainByNumber(trainNumber);
            printer.printTrainRouteSchedule(train);
        }
    }

    private void handleSearchTrains() {
        System.out.println("\n1. Search by Source & Destination");
        System.out.println("2. Search by Keyword (name / number / station)");
        int mode = input.readIntInRange("Choose search mode (1-2): ", 1, 2);

        List<Train> results;
        if (mode == 1) {
            String src = input.readNonBlank("Enter Source Station/City/Code: ");
            String dest = input.readNonBlank("Enter Destination Station/City/Code: ");
            results = trainService.searchTrainsByRoute(src, dest);
        } else {
            String keyword = input.readNonBlank("Enter search keyword: ");
            results = trainService.searchTrains(keyword);
        }
        printer.printTrainsTable(results);
    }

    private void handleCheckSeatAvailability() {
        printer.printTrainsTable(trainService.getAllTrains());
        String trainNumber = input.readNonBlank("Enter Train Number: ");
        Train train = trainService.getTrainByNumber(trainNumber);
        printer.printSeatAvailability(train);
    }

    private void handleBookTicket() {
        List<Train> trains = trainService.getAllTrains();
        printer.printTrainsTable(trains);

        String trainNumber = input.readNonBlank("Enter Train Number to book: ");
        Train train = trainService.getTrainByNumber(trainNumber);
        printer.printSeatAvailability(train);

        // Select travel class
        List<TravelClass> availableClasses = train.getAvailableClasses().stream().sorted().toList();
        System.out.println("Select Travel Class:");
        for (int i = 0; i < availableClasses.size(); i++) {
            System.out.printf("  %d. %s%n", i + 1, availableClasses.get(i));
        }
        int classIdx = input.readIntInRange("Choice: ", 1, availableClasses.size());
        TravelClass travelClass = availableClasses.get(classIdx - 1);

        int seatCount = input.readIntInRange("Number of seats to book (1-6): ", 1, 6);

        // Optional seat preference
        SeatPreference preference = readSeatPreference();

        // Passenger details
        Passenger passenger = readPassengerDetails();

        BookingRequest request = new BookingRequest(
                train.getTrainNumber(),
                travelClass,
                seatCount,
                preference,
                passenger,
                LocalDate.now()
        );

        BookingConfirmation confirmation = bookingService.bookTicket(request);
        System.out.println("\n  [SUCCESS] Booking confirmed!");
        printer.printTicket(confirmation.ticket(), confirmation.allocationNote());
    }

    private SeatPreference readSeatPreference() {
        if (!input.readConfirmation("Would you like to specify a seat preference?")) {
            return SeatPreference.any();
        }
        System.out.println("Seat Type Options:");
        SeatType[] types = SeatType.values();
        System.out.println("  0. No preference");
        for (int i = 0; i < types.length; i++) {
            System.out.printf("  %d. %s (%s)%n", i + 1, types[i].getDisplayName(), types[i].getShortCode());
        }
        int typeChoice = input.readIntInRange("Choice (0-" + types.length + "): ", 0, types.length);
        SeatType preferredType = (typeChoice == 0) ? null : types[typeChoice - 1];

        String preferredCoach = input.readLine("Preferred Coach (press Enter to skip): ");
        return SeatPreference.of(preferredType, preferredCoach);
    }

    private Passenger readPassengerDetails() {
        System.out.println("\n--- Enter Passenger Details ---");
        String fullName = input.readNonBlank("Full Name: ");
        int age = input.readIntInRange(
                "Age (" + Validators.MIN_PASSENGER_AGE + "-" + Validators.MAX_PASSENGER_AGE + "): ",
                Validators.MIN_PASSENGER_AGE,
                Validators.MAX_PASSENGER_AGE);

        System.out.println("Gender:");
        Gender[] genders = Gender.values();
        for (int i = 0; i < genders.length; i++) {
            System.out.printf("  %d. %s%n", i + 1, genders[i].getDisplayName());
        }
        Gender gender = genders[input.readIntInRange("Choice (1-" + genders.length + "): ", 1, genders.length) - 1];

        String contact = input.readNonBlank("Contact Number (10-digit Indian mobile): ");
        return passengerService.registerPassenger(fullName, age, gender, contact);
    }

    private void handleViewBookingByPnr() {
        String rawPnr = input.readNonBlank("Enter 10-character PNR: ");
        PNR pnr = PNR.of(rawPnr);
        Booking booking = bookingService.getBookingByPnr(pnr);
        printer.printBookingDetails(booking);
    }

    private void handleCancelTicket() {
        String rawPnr = input.readNonBlank("Enter PNR to cancel: ");
        PNR pnr = PNR.of(rawPnr);
        Booking existing = bookingService.getBookingByPnr(pnr);
        printer.printBookingDetails(existing);

        if (!input.readConfirmation("Are you sure you want to cancel this booking?")) {
            System.out.println("  [INFO] Cancellation aborted.");
            return;
        }

        Booking cancelled = bookingService.cancelBooking(pnr);
        System.out.println("  [SUCCESS] Booking " + cancelled.getPnr() + " cancelled and seats released.");
    }

    private void handleViewBookingHistory() {
        printer.printBookingHistory(bookingService.getBookingHistory());
    }

    private void handleViewTrainSeatLayout() {
        printer.printTrainsTable(trainService.getAllTrains());
        String trainNumber = input.readNonBlank("Enter Train Number: ");
        Train train = trainService.getTrainByNumber(trainNumber);
        printer.printSeatLayout(train);
    }
}
