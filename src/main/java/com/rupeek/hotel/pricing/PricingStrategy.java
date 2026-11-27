package com.rupeek.hotel.pricing;

import com.rupeek.hotel.domain.RoomType;
import java.math.BigDecimal;
import java.time.LocalDate;

/** Calculates the room subtotal; add seasonal or demand-based implementations without changing booking flow. */
public interface PricingStrategy {
    BigDecimal calculate(RoomType roomType, LocalDate checkIn, LocalDate checkOut, int rooms);
}
