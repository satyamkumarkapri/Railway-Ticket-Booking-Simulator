package com.railway.config;

import com.railway.allocator.PreferenceBasedSeatAllocator;
import com.railway.allocator.SeatAllocator;
import com.railway.repository.BookingRepository;
import com.railway.repository.PassengerRepository;
import com.railway.repository.TrainRepository;
import com.railway.repository.memory.InMemoryBookingRepository;
import com.railway.repository.memory.InMemoryPassengerRepository;
import com.railway.repository.memory.InMemoryTrainRepository;
import com.railway.service.BookingService;
import com.railway.service.DefaultPnrGenerator;
import com.railway.service.FareCalculator;
import com.railway.service.PassengerService;
import com.railway.service.PnrGenerator;
import com.railway.service.SimpleBaseFareCalculator;
import com.railway.service.TrainService;

/**
 * Composition root wiring repositories, seat allocator, fare calculator, and application services.
 * Part 2 can swap {@link FareCalculator} and Part 3 can swap repository implementations right here.
 */
public class AppConfig {

    private final TrainRepository trainRepository;
    private final BookingRepository bookingRepository;
    private final PassengerRepository passengerRepository;
    private final SeatAllocator seatAllocator;
    private final PnrGenerator pnrGenerator;
    private final FareCalculator fareCalculator;
    private final TrainService trainService;
    private final PassengerService passengerService;
    private final BookingService bookingService;

    public AppConfig() {
        this.trainRepository = new InMemoryTrainRepository();
        this.bookingRepository = new InMemoryBookingRepository();
        this.passengerRepository = new InMemoryPassengerRepository();
        this.seatAllocator = new PreferenceBasedSeatAllocator();
        this.pnrGenerator = new DefaultPnrGenerator(bookingRepository);
        this.fareCalculator = new SimpleBaseFareCalculator();

        this.trainService = new TrainService(trainRepository, seatAllocator);
        this.passengerService = new PassengerService(passengerRepository);
        this.bookingService = new BookingService(
                trainRepository,
                bookingRepository,
                seatAllocator,
                pnrGenerator,
                fareCalculator
        );

        SampleDataLoader.load(trainRepository, passengerRepository);
    }

    public TrainRepository getTrainRepository() {
        return trainRepository;
    }

    public BookingRepository getBookingRepository() {
        return bookingRepository;
    }

    public PassengerRepository getPassengerRepository() {
        return passengerRepository;
    }

    public SeatAllocator getSeatAllocator() {
        return seatAllocator;
    }

    public PnrGenerator getPnrGenerator() {
        return pnrGenerator;
    }

    public FareCalculator getFareCalculator() {
        return fareCalculator;
    }

    public TrainService getTrainService() {
        return trainService;
    }

    public PassengerService getPassengerService() {
        return passengerService;
    }

    public BookingService getBookingService() {
        return bookingService;
    }
}
