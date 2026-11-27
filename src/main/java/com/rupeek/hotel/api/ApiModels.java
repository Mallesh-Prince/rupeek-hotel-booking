package com.rupeek.hotel.api;

import com.rupeek.hotel.domain.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

public final class ApiModels {
    private ApiModels() { }
    public record PropertyInput(@NotBlank String name, @NotBlank String city, String locality,
            @Min(1) @Max(5) int starRating, Set<String> amenities, @NotEmpty List<@Valid RoomType> roomTypes) { }
    public record OwnerInput(@NotBlank String name, @NotEmpty List<@Valid PropertyInput> properties) { }
    public record BookingInput(@NotBlank String propertyId, @NotBlank String roomTypeCode,
            @NotBlank String guestName, @NotNull LocalDate checkIn, @NotNull LocalDate checkOut,
            @Min(1) int guests, @Min(1) int rooms) { }
    public record PaymentInput(@NotNull PaymentMethod method, @NotBlank String idempotencyKey) { }
    public record SearchRequest(String city, String locality, LocalDate checkIn, LocalDate checkOut,
            Integer guests, BigDecimal minPrice, BigDecimal maxPrice, Set<String> amenities, Integer minStarRating) { }
    public record CancellationResponse(Booking booking, BigDecimal refundAmount, boolean refundSuccessful, String refundReference, String refundMessage) { }
}
