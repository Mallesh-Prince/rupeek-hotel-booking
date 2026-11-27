package com.rupeek.hotel.pricing;

import com.rupeek.hotel.domain.RoomType;
import org.springframework.stereotype.Component;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

@Component
public class StandardPricingStrategy implements PricingStrategy {
    @Override
    public BigDecimal calculate(RoomType roomType, LocalDate checkIn, LocalDate checkOut, int rooms) {
        long nights = ChronoUnit.DAYS.between(checkIn, checkOut);
        return roomType.pricePerNight().multiply(BigDecimal.valueOf(nights)).multiply(BigDecimal.valueOf(rooms));
    }
}
