package com.rupeek.hotel.api;

import com.rupeek.hotel.api.ApiModels.*;
import com.rupeek.hotel.domain.*;
import com.rupeek.hotel.service.HotelService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
import java.math.BigDecimal;
import java.util.*;

@RestController
@RequestMapping("/api")
public class HotelController {
    private final HotelService service;
    public HotelController(HotelService service) { this.service = service; }

    @PostMapping("/owners") public OwnerAccount addOwner(@Valid @RequestBody OwnerInput input) { return service.addOwner(input); }
    @PostMapping("/properties") public Property addProperty(@Valid @RequestBody PropertyInput input,
            @RequestParam(defaultValue = "Independent Owner") String ownerName) { return service.addStandaloneProperty(input, ownerName); }
    @GetMapping("/properties/{id}") public Property getProperty(@PathVariable String id) { return service.getProperty(id); }
    @GetMapping("/properties/search") public List<Property> search(@RequestParam(required = false) String city,
            @RequestParam(required = false) String locality, @RequestParam(required = false) LocalDate checkIn,
            @RequestParam(required = false) LocalDate checkOut, @RequestParam(required = false) Integer guests,
            @RequestParam(required = false) BigDecimal minPrice, @RequestParam(required = false) BigDecimal maxPrice,
            @RequestParam(required = false) Set<String> amenities, @RequestParam(required = false) Integer minStarRating) {
        return service.search(new SearchRequest(city, locality, checkIn, checkOut, guests, minPrice, maxPrice, amenities, minStarRating));
    }
    @GetMapping("/properties/{propertyId}/availability") public Map<String, Integer> availability(@PathVariable String propertyId,
            @RequestParam String roomTypeCode, @RequestParam LocalDate checkIn, @RequestParam LocalDate checkOut) {
        if (!checkOut.isAfter(checkIn)) throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST, "Check-out must be after check-in");
        return Map.of("availableRooms", service.available(propertyId, roomTypeCode, checkIn, checkOut));
    }
    @PostMapping("/bookings") public Booking book(@Valid @RequestBody BookingInput input) { return service.book(input); }
    @GetMapping("/bookings/{id}") public Booking getBooking(@PathVariable String id) { return service.getBooking(id); }
    @PostMapping("/bookings/{id}/payments") public Booking pay(@PathVariable String id, @Valid @RequestBody PaymentInput input) { return service.pay(id, input); }
    @PostMapping("/bookings/{id}/cancellation") public CancellationResponse cancel(@PathVariable String id) { return service.cancel(id); }
}
