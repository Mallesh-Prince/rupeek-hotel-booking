package com.rupeek.hotel.refund;

import com.rupeek.hotel.domain.Booking;
import com.rupeek.hotel.domain.RefundResult;
import java.math.BigDecimal;

/** Gateway seam for issuing refunds; implementations may call a real payment provider. */
public interface RefundProcessor {
    RefundResult refund(Booking booking, BigDecimal amount, String idempotencyKey);
}
