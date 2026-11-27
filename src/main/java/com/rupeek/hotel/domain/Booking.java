package com.rupeek.hotel.domain;

import java.math.BigDecimal;
import java.time.LocalDate;

public record Booking(String id, String propertyId, String roomTypeCode, String guestName,
                      LocalDate checkIn, LocalDate checkOut, int guests, int rooms,
                      BigDecimal totalAmount, BookingStatus status, String paymentReference) {
    public Booking withStatus(BookingStatus next, String reference) {
        return new Booking(id, propertyId, roomTypeCode, guestName, checkIn, checkOut, guests, rooms, totalAmount, next, reference);
    }
}
