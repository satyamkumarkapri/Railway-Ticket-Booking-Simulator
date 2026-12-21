package com.railway.service;

import com.railway.domain.valueobject.PNR;

/**
 * Generates unique {@link PNR} identifiers for new bookings.
 */
public interface PnrGenerator {

    /**
     * Generates a valid, unique 10-character alphanumeric {@link PNR}.
     */
    PNR generateUniquePnr();
}
