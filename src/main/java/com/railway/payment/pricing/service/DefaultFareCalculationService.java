package com.railway.payment.pricing.service;

import com.railway.domain.enums.TravelClass;
import com.railway.domain.model.Passenger;
import com.railway.domain.model.Train;
import com.railway.domain.valueobject.Money;
import com.railway.payment.domain.enums.PassengerCategory;
import com.railway.payment.domain.enums.TrainCategory;
import com.railway.payment.domain.valueobject.FareBreakdown;
import com.railway.payment.domain.valueobject.FareClassCode;
import com.railway.payment.domain.valueobject.MoneyMath;
import com.railway.payment.failure.BusinessFailure;
import com.railway.payment.failure.Result;
import com.railway.payment.pricing.strategy.FareStrategy;
import com.railway.payment.pricing.strategy.FareStrategyRegistry;
import com.railway.validation.Contract;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Default implementation of {@link FareCalculationService} combining the Strategy Pattern
 * ({@link FareStrategyRegistry}) with the Chain of Responsibility ({@link DiscountService}).
 * <p>
 * Formula:
 * {@code Final Fare = Base Fare + Reservation Charges + Superfast Charges + Applicable Tax - Discounts}
 * All monetary amounts use Part 1's immutable {@link Money} ({@code long} paise).
 */
public class DefaultFareCalculationService implements FareCalculationService {

    private static final Logger log = LoggerFactory.getLogger(DefaultFareCalculationService.class);

    private final FareStrategyRegistry strategyRegistry;
    private final DiscountService discountService;

    public DefaultFareCalculationService(FareStrategyRegistry strategyRegistry,
                                         DiscountService discountService) {
        this.strategyRegistry = Contract.requireNonNull(strategyRegistry, "strategyRegistry");
        this.discountService = Contract.requireNonNull(discountService, "discountService");
    }

    @Override
    public Result<FareBreakdown, BusinessFailure> calculateFare(FareRequest request) {
        Contract.requireNonNull(request, "fareRequest");

        FareStrategy strategy = strategyRegistry.resolve(request.fareClass());

        Money baseFare = request.baseFareOverride() != null
                ? request.baseFareOverride().times(request.seatCount())
                : strategy.calculateBaseFare(request.trainCategory(), request.distanceKm(), request.seatCount());

        Money reservationCharge = strategy.reservationCharge().times(request.seatCount());
        Money superfastCharge = request.trainCategory().getSuperfastSurcharge().times(request.seatCount());
        Money taxableAmount = baseFare.plus(reservationCharge).plus(superfastCharge);
        Money applicableTax = MoneyMath.percentage(taxableAmount, strategy.taxPercentage());
        Money grossTotal = taxableAmount.plus(applicableTax);

        Result<DiscountContext, BusinessFailure> discountResult =
                discountService.evaluateDiscounts(request, grossTotal);
        if (discountResult instanceof Result.Failure<DiscountContext, BusinessFailure> failure) {
            return Result.failure(failure.error());
        }

        DiscountContext discountContext = ((Result.Success<DiscountContext, BusinessFailure>) discountResult).value();
        Money totalDiscount = discountContext.getTotalDiscount();
        Money finalFare = grossTotal.minus(totalDiscount);
        if (finalFare.isNegative()) {
            finalFare = Money.ZERO_INR;
        }

        FareBreakdown breakdown = new FareBreakdown(
                strategy.classCode(),
                request.seatCount(),
                request.distanceKm(),
                baseFare,
                strategy.classMultiplier(),
                reservationCharge,
                superfastCharge,
                applicableTax,
                totalDiscount,
                discountContext.getAppliedLines(),
                finalFare
        );

        log.debug("Calculated fare for class={} dist={}km seats={}: final={}",
                strategy.classCode(), request.distanceKm(), request.seatCount(), finalFare);
        return Result.success(breakdown);
    }

    @Override
    public Result<FareBreakdown, BusinessFailure> calculateFare(Train train,
                                                                TravelClass travelClass,
                                                                Passenger passenger,
                                                                int seatCount,
                                                                String couponCode,
                                                                boolean festivalActive) {
        Contract.requireNonNull(train, "train");
        Contract.requireNonNull(travelClass, "travelClass");
        Contract.requireNonNull(passenger, "passenger");

        FareRequest request = FareRequest.builder()
                .trainCategory(TrainCategory.inferFromTrainName(train.getTrainName()))
                .distanceKm(Math.max(1, train.getRoute().getTotalDistanceKm()))
                .fareClass(FareClassCode.fromTravelClass(travelClass))
                .passengerCategory(PassengerCategory.inferFromAge(passenger.getAge()))
                .passengerAge(passenger.getAge())
                .seatCount(seatCount)
                .couponCode(couponCode)
                .festivalActive(festivalActive)
                .baseFareOverride(train.getBaseFare(travelClass).orElse(null))
                .build();

        return calculateFare(request);
    }

    public FareStrategyRegistry getStrategyRegistry() {
        return strategyRegistry;
    }

    public DiscountService getDiscountService() {
        return discountService;
    }
}
