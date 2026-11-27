package com.rupeek.hotel.policy;
import com.rupeek.hotel.domain.Booking;
import java.math.BigDecimal;
public interface CancellationPolicy { BigDecimal refundAmount(Booking booking); }
