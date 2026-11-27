package com.rupeek.hotel.policy;
import com.rupeek.hotel.domain.Booking;
import org.springframework.stereotype.Component;
import java.math.BigDecimal;
import java.time.LocalDate;
@Component
public class FullRefundBeforeCheckInPolicy implements CancellationPolicy {
    public BigDecimal refundAmount(Booking booking) { return LocalDate.now().isBefore(booking.checkIn()) ? booking.totalAmount() : BigDecimal.ZERO; }
}
