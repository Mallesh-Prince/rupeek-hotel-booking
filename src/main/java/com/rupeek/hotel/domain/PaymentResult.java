package com.rupeek.hotel.domain;
public record PaymentResult(boolean successful, String reference, String message) { }
