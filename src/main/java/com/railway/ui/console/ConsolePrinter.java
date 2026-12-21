package com.railway.ui.console;

import com.railway.domain.enums.TravelClass;
import com.railway.domain.model.Booking;
import com.railway.domain.model.Seat;
import com.railway.domain.model.Ticket;
import com.railway.domain.model.Train;
import com.railway.domain.valueobject.Money;
import com.railway.domain.valueobject.RouteStop;

import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Presentation helper responsible for formatted console tables, schedules,
 * seat layouts, and ticket receipts.
 */
public class ConsolePrinter {

    private static final DateTimeFormatter DATE_TIME_FMT = DateTimeFormatter.ofPattern("dd-MMM-yyyy HH:mm");
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("HH:mm");

    public void printMenu() {
        System.out.println();
        System.out.println("========================================");
        System.out.println("       RAILWAY TICKET BOOKING SYSTEM    ");
        System.out.println("========================================");
        System.out.println("1. View All Trains");
        System.out.println("2. Search Trains");
        System.out.println("3. Check Seat Availability");
        System.out.println("4. Book Ticket");
        System.out.println("5. View Booking by PNR");
        System.out.println("6. Cancel Ticket");
        System.out.println("7. View Booking History");
        System.out.println("8. View Train Seat Layout");
        System.out.println("9. Exit");
        System.out.println("========================================");
    }

    public void printTrainsTable(List<Train> trains) {
        if (trains.isEmpty()) {
            System.out.println("  No trains found.");
            return;
        }
        System.out.println();
        System.out.printf("%-8s %-28s %-14s %-18s %-18s %-10s%n",
                "NUMBER", "TRAIN NAME", "ROUTE", "DEPARTURE", "ARRIVAL", "AVAIL");
        System.out.println("-".repeat(100));
        for (Train t : trains) {
            String routeSummary = t.getSource().code() + " -> " + t.getDestination().code();
            String avail = t.countTotalAvailableSeats() + "/" + t.getTotalSeatCount();
            System.out.printf("%-8s %-28s %-14s %-18s %-18s %-10s%n",
                    t.getTrainNumber(),
                    t.getTrainName(),
                    routeSummary,
                    t.getDepartureTime().format(DATE_TIME_FMT),
                    t.getArrivalTime().format(DATE_TIME_FMT),
                    avail);
        }
        System.out.println("-".repeat(100));
    }

    public void printTrainRouteSchedule(Train train) {
        System.out.println();
        System.out.println("Route & Schedule for " + train.getTrainNumber() + " - " + train.getTrainName());
        System.out.println("Total Distance: " + train.getRoute().getTotalDistanceKm() + " km");
        System.out.printf("%-6s %-36s %-10s %-10s %-10s%n", "CODE", "STATION", "ARR", "DEP", "DIST(km)");
        System.out.println("-".repeat(76));
        for (RouteStop stop : train.getRoute().getStops()) {
            String arr = stop.arrivalTime() == null ? "START" : stop.arrivalTime().format(TIME_FMT);
            String dep = stop.departureTime() == null ? "END" : stop.departureTime().format(TIME_FMT);
            System.out.printf("%-6s %-36s %-10s %-10s %-10d%n",
                    stop.station().code(),
                    stop.station().name(),
                    arr,
                    dep,
                    stop.distanceFromSourceKm());
        }
        System.out.println("-".repeat(76));
    }

    public void printSeatAvailability(Train train) {
        System.out.println();
        System.out.println("Seat Availability for " + train.getTrainNumber() + " - " + train.getTrainName());
        System.out.printf("%-20s %-12s %-12s %-14s%n", "TRAVEL CLASS", "AVAILABLE", "TOTAL", "BASE FARE");
        System.out.println("-".repeat(62));
        for (TravelClass tc : TravelClass.values()) {
            List<Seat> classSeats = train.getSeatsByClass(tc);
            if (classSeats.isEmpty()) {
                continue;
            }
            long avail = train.countAvailableSeats(tc);
            String fare = train.getBaseFare(tc).map(Money::format).orElse("N/A");
            System.out.printf("%-20s %-12d %-12d %-14s%n", tc.toString(), avail, classSeats.size(), fare);
        }
        System.out.println("-".repeat(62));
    }

    public void printSeatLayout(Train train) {
        System.out.println();
        System.out.println("Seat Layout for " + train.getTrainNumber() + " - " + train.getTrainName());
        System.out.println("Legend: [O]=AVAILABLE  [R]=RESERVED  [X]=BOOKED");
        System.out.println("-".repeat(72));

        Map<String, List<Seat>> byCoach = train.getSeats().stream()
                .collect(Collectors.groupingBy(Seat::getCoachNumber));

        byCoach.keySet().stream().sorted().forEach(coach -> {
            List<Seat> seats = byCoach.get(coach).stream()
                    .sorted(Comparator.comparingInt(Seat::getSeatNumber))
                    .toList();
            TravelClass tc = seats.getFirst().getTravelClass();
            System.out.printf("Coach %s (%s):%n  ", coach, tc.getDisplayName());
            int count = 0;
            for (Seat seat : seats) {
                char symbol = switch (seat.getStatus()) {
                    case AVAILABLE -> 'O';
                    case RESERVED -> 'R';
                    case BOOKED -> 'X';
                };
                System.out.printf("%s(%s)[%c]  ",
                        seat.getSeatId().value(),
                        seat.getSeatType().getShortCode(),
                        symbol);
                count++;
                if (count % 4 == 0 && count < seats.size()) {
                    System.out.print("\n  ");
                }
            }
            System.out.println("\n");
        });
        System.out.println("-".repeat(72));
    }

    public void printTicket(Ticket ticket, String allocationNote) {
        System.out.println();
        System.out.println("+--------------------------------------------------------------+");
        System.out.println("|                 RAILWAY E-TICKET CONFIRMATION                |");
        System.out.println("+--------------------------------------------------------------+");
        System.out.printf("| Ticket ID   : %-46s |%n", ticket.getTicketId());
        System.out.printf("| PNR         : %-46s |%n", ticket.getPnr());
        System.out.printf("| Passenger   : %-46s |%n", ticket.getPassengerName());
        System.out.printf("| Train       : %-46s |%n", ticket.getTrainNumber() + " - " + ticket.getTrainName());
        System.out.printf("| Route       : %-46s |%n", ticket.getSource().code() + " -> " + ticket.getDestination().code());
        System.out.printf("| Departure   : %-46s |%n", ticket.getDepartureTime().format(DATE_TIME_FMT));
        System.out.printf("| Arrival     : %-46s |%n", ticket.getArrivalTime().format(DATE_TIME_FMT));
        System.out.printf("| Class       : %-46s |%n", ticket.getTravelClass());
        String seatList = ticket.getSeatIds().stream().map(Object::toString).collect(Collectors.joining(", "));
        System.out.printf("| Seat(s)     : %-46s |%n", seatList);
        System.out.printf("| Total Fare  : %-46s |%n", ticket.getTotalFare().format());
        System.out.printf("| Issued At   : %-46s |%n", ticket.getIssuedAt().format(DATE_TIME_FMT));
        System.out.println("+--------------------------------------------------------------+");
        if (allocationNote != null && !allocationNote.isBlank()) {
            System.out.println("  Note: " + allocationNote);
        }
    }

    public void printBookingDetails(Booking booking) {
        System.out.println();
        System.out.println("------------------- BOOKING DETAILS -------------------");
        System.out.println("Booking ID   : " + booking.getBookingId());
        System.out.println("PNR          : " + booking.getPnr());
        System.out.println("Status       : " + booking.getStatus());
        System.out.println("Passenger    : " + booking.getPassenger().getFullName()
                + " (Age " + booking.getPassenger().getAge() + ", "
                + booking.getPassenger().getGender().getDisplayName() + ")");
        System.out.println("Contact      : " + booking.getPassenger().getContactNumber());
        System.out.println("Train        : " + booking.getTrain().getTrainNumber()
                + " - " + booking.getTrain().getTrainName());
        System.out.println("Route        : " + booking.getTrain().getSource().code()
                + " -> " + booking.getTrain().getDestination().code());
        System.out.println("Journey Date : " + booking.getJourneyDate());
        System.out.println("Travel Class : " + booking.getTravelClass());
        String seats = booking.getSelectedSeats().isEmpty()
                ? "None (released)"
                : booking.getSelectedSeats().stream()
                .map(s -> s.getSeatId().value() + "(" + s.getSeatType().getShortCode() + ")")
                .collect(Collectors.joining(", "));
        System.out.println("Seat(s)      : " + seats);
        System.out.println("Total Fare   : " + booking.getTotalFare().format());
        System.out.println("Booked At    : " + booking.getBookingDate().format(DATE_TIME_FMT));
        if (booking.getCancelledAt() != null) {
            System.out.println("Cancelled At : " + booking.getCancelledAt().format(DATE_TIME_FMT));
        }
        System.out.println("-------------------------------------------------------");
    }

    public void printBookingHistory(List<Booking> bookings) {
        if (bookings.isEmpty()) {
            System.out.println("  No bookings recorded yet.");
            return;
        }
        System.out.println();
        System.out.printf("%-12s %-10s %-20s %-8s %-11s %-12s %-14s%n",
                "PNR", "TRAIN", "PASSENGER", "CLASS", "STATUS", "FARE", "SEATS");
        System.out.println("-".repeat(94));
        for (Booking b : bookings) {
            String seats = b.getSelectedSeats().isEmpty()
                    ? "-"
                    : b.getSelectedSeats().stream()
                    .map(s -> s.getSeatId().value())
                    .collect(Collectors.joining(","));
            System.out.printf("%-12s %-10s %-20s %-8s %-11s %-12s %-14s%n",
                    b.getPnr(),
                    b.getTrain().getTrainNumber(),
                    truncate(b.getPassenger().getFullName(), 19),
                    b.getTravelClass().getCode(),
                    b.getStatus(),
                    b.getTotalFare().format(),
                    truncate(seats, 14));
        }
        System.out.println("-".repeat(94));
    }

    private String truncate(String text, int maxLen) {
        if (text.length() <= maxLen) {
            return text;
        }
        return text.substring(0, maxLen - 3) + "...";
    }
}
