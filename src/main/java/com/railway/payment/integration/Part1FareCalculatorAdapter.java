package com.railway.payment.integration;

import com.railway.domain.enums.TravelClass;
import com.railway.domain.model.Train;
import com.railway.domain.valueobject.Money;
import com.railway.payment.domain.enums.PassengerCategory;
import com.railway.payment.domain.enums.TrainCategory;
import com.railway.payment.domain.valueobject.FareBreakdown;
import com.railway.payment.domain.valueobject.FareClassCode;
import com.railway.payment.failure.BusinessFailure;
import com.railway.payment.failure.Result;
import com.railway.payment.pricing.service.FareCalculationService;
import com.railway.payment.pricing.service.FareRequest;
import com.railway.service.FareCalculator;
import com.railway.validation.Contract;

/**
 * Adapter Pattern bridging Part 1's {@link FareCalculator} extension hook to
 * Part 2's {@link FareCalculationService}. Allows {@code BookingService} to use
 * Part 2 strategies, taxes, and charges without changing a single line of Part 1!
 */
public class Part1FareCalculatorAdapter implements FareCalculator {

    private final FareCalculationService fareCalculationService;

    public Part1FareCalculatorAdapter(FareCalculationService fareCalculationService) {
        this.fareCalculationService = Contract.requireNonNull(fareCalculationService, "fareCalculationService");
    }

    @Override
    public Money calculateFare(Train train, TravelClass travelClass, int seatCount) {
        Contract.requireNonNull(train, "train");
        Contract.requireNonNull(travelClass, "travelClass");
        Contract.require(seatCount > 0, "seatCount must be positive");

        FareRequest request = FareRequest.builder()
                .trainCategory(TrainCategory.inferFromTrainName(train.getTrainName()))
                .distanceKm(Math.max(1, train.getRoute().getTotalDistanceKm()))
                .fareClass(FareClassCode.fromTravelClass(travelClass))
                .passengerCategory(PassengerCategory.ADULT)
                .passengerAge(30)
                .seatCount(seatCount)
                .baseFareOverride(train.getBaseFare(travelClass).orElse(null))
                .build();

        Result<FareBreakdown, BusinessFailure> result = fareCalculationService.calculateFare(request);
        if (result instanceof Result.Success<FareBreakdown, BusinessFailure> success) {
            return success.value().finalFare();
        }
        BusinessFailure failure = ((Result.Failure<FareBreakdown, BusinessFailure>) result).error();
        throw new IllegalStateException("Fare calculation failed: " + failure.code() + " - " + failure.message());
    }
}
