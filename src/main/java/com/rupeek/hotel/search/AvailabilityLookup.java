package com.rupeek.hotel.search;
import java.time.LocalDate;
@FunctionalInterface public interface AvailabilityLookup { int available(String propertyId, String roomCode, LocalDate checkIn, LocalDate checkOut); }
