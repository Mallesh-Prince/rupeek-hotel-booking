package com.rupeek.hotel.domain;

import java.math.BigDecimal;

public record RefundResult(boolean successful, BigDecimal amount, String reference, String message) { }
