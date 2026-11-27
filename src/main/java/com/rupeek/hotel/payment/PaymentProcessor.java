package com.rupeek.hotel.payment;
import com.rupeek.hotel.domain.*;
import java.math.BigDecimal;
public interface PaymentProcessor { PaymentMethod method(); PaymentResult charge(String bookingId, BigDecimal amount, String idempotencyKey); }
