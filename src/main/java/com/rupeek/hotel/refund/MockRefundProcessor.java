package com.rupeek.hotel.refund;

import com.rupeek.hotel.domain.Booking;
import com.rupeek.hotel.domain.RefundResult;
import org.springframework.stereotype.Component;
import java.math.BigDecimal;
import java.util.UUID;

@Component
public class MockRefundProcessor implements RefundProcessor {
    @Override
    public RefundResult refund(Booking booking, BigDecimal amount, String idempotencyKey) {
        return new RefundResult(true, amount, "REFUND-" + UUID.randomUUID(), "Refund processed (mock)");
    }
}
