package com.rupeek.hotel.payment;

import com.rupeek.hotel.domain.*;
import org.springframework.stereotype.Component;
import java.math.BigDecimal;
import java.util.UUID;

@Component
class MockCardProcessor implements PaymentProcessor {
    public PaymentMethod method() { return PaymentMethod.CARD; }
    public PaymentResult charge(String id, BigDecimal amount, String key) { return new PaymentResult(true, "CARD-" + UUID.randomUUID(), "Approved (mock)"); }
}
@Component
class MockUpiProcessor implements PaymentProcessor {
    public PaymentMethod method() { return PaymentMethod.UPI; }
    public PaymentResult charge(String id, BigDecimal amount, String key) { return new PaymentResult(true, "UPI-" + UUID.randomUUID(), "Approved (mock)"); }
}
@Component
class MockWalletProcessor implements PaymentProcessor {
    public PaymentMethod method() { return PaymentMethod.WALLET; }
    public PaymentResult charge(String id, BigDecimal amount, String key) { return new PaymentResult(true, "WALLET-" + UUID.randomUUID(), "Approved (mock)"); }
}
