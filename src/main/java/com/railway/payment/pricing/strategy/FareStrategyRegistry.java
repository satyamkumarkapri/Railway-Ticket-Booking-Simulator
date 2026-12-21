package com.railway.payment.pricing.strategy;

import com.railway.domain.enums.TravelClass;
import com.railway.payment.domain.valueobject.FareClassCode;
import com.railway.validation.Contract;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Registry / Factory mapping {@link FareClassCode} to its {@link FareStrategy}.
 * Eliminates scattered {@code if-else} / {@code switch} blocks and allows registering
 * new travel classes (e.g., Executive Chair Car {@code EC}) without modifying existing code (OCP).
 */
public class FareStrategyRegistry {

    private final Map<String, FareStrategy> strategies = new LinkedHashMap<>();

    public FareStrategyRegistry() {
        register(new GeneralFareStrategy());
        register(new SleeperFareStrategy());
        register(new ChairCarFareStrategy());
        register(new AC3TierFareStrategy());
        register(new AC2TierFareStrategy());
        register(new FirstClassFareStrategy());
    }

    public static FareStrategyRegistry defaultRegistry() {
        return new FareStrategyRegistry();
    }

    public final FareStrategyRegistry register(FareStrategy strategy) {
        Contract.requireNonNull(strategy, "fareStrategy");
        strategies.put(strategy.classCode().code(), strategy);
        return this;
    }

    public FareStrategy resolve(FareClassCode classCode) {
        Contract.requireNonNull(classCode, "classCode");
        FareStrategy strategy = strategies.get(classCode.code());
        if (strategy == null) {
            throw new IllegalArgumentException("No FareStrategy registered for travel class: " + classCode);
        }
        return strategy;
    }

    public FareStrategy resolve(TravelClass travelClass) {
        return resolve(FareClassCode.fromTravelClass(travelClass));
    }

    public Collection<FareStrategy> allStrategies() {
        return Collections.unmodifiableCollection(strategies.values());
    }
}
