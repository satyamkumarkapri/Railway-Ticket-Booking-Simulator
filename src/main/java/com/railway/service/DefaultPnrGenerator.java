package com.railway.service;

import com.railway.domain.valueobject.PNR;
import com.railway.repository.BookingRepository;
import com.railway.validation.Contract;

import java.security.SecureRandom;

/**
 * Default cryptographically random 10-character {@link PNR} generator that guarantees uniqueness
 * against the configured {@link BookingRepository}.
 */
public class DefaultPnrGenerator implements PnrGenerator {

    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int PNR_LENGTH = 10;
    private static final int MAX_ATTEMPTS = 100;

    private final BookingRepository bookingRepository;
    private final SecureRandom random;

    public DefaultPnrGenerator(BookingRepository bookingRepository) {
        this.bookingRepository = Contract.requireNonNull(bookingRepository, "bookingRepository");
        this.random = new SecureRandom();
    }

    @Override
    public PNR generateUniquePnr() {
        for (int attempt = 0; attempt < MAX_ATTEMPTS; attempt++) {
            StringBuilder sb = new StringBuilder(PNR_LENGTH);
            for (int i = 0; i < PNR_LENGTH; i++) {
                sb.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
            }
            PNR candidate = PNR.of(sb.toString());
            if (!bookingRepository.existsByPnr(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("Unable to generate a unique PNR after " + MAX_ATTEMPTS + " attempts");
    }
}
