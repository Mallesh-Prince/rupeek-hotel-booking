package com.rupeek.hotel.service;

import com.rupeek.hotel.api.ApiModels.*;
import com.rupeek.hotel.domain.Booking;
import com.rupeek.hotel.domain.OwnerAccount;
import com.rupeek.hotel.domain.Property;
import com.rupeek.hotel.payment.PaymentProcessor;
import com.rupeek.hotel.policy.CancellationPolicy;
import com.rupeek.hotel.pricing.PricingStrategy;
import com.rupeek.hotel.refund.RefundProcessor;
import com.rupeek.hotel.repository.BookingRepository;
import com.rupeek.hotel.repository.OwnerRepository;
import com.rupeek.hotel.repository.PropertyRepository;
import com.rupeek.hotel.search.PropertySearchFilter;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.util.List;

/** Backward-compatible application facade; use-case logic lives in focused services. */
@Service
public class HotelService {
    private final PropertyService propertyService;
    private final BookingService bookingService;

    @Autowired
    public HotelService(PropertyService propertyService, BookingService bookingService) {
        this.propertyService = propertyService;
        this.bookingService = bookingService;
    }

    /** Compatibility constructor retained for focused unit tests and simple manual composition. */
    public HotelService(PropertyRepository properties,
                        OwnerRepository owners,
                        BookingRepository bookings,
                        List<PaymentProcessor> processors,
                        CancellationPolicy cancellationPolicy,
                        RefundProcessor refundProcessor,
                        PricingStrategy pricingStrategy,
                        List<PropertySearchFilter> searchFilters) {
        this.bookingService = new BookingService(properties, bookings, processors,
                cancellationPolicy, refundProcessor, pricingStrategy);
        this.propertyService = new PropertyService(properties, owners, searchFilters, bookingService);
    }

    public OwnerAccount addOwner(OwnerInput input) {
        return propertyService.addOwner(input);
    }

    public Property addStandaloneProperty(PropertyInput input, String ownerName) {
        return propertyService.addStandaloneProperty(input, ownerName);
    }

    public List<Property> search(SearchRequest request) {
        return propertyService.search(request);
    }

    public Property getProperty(String id) {
        return propertyService.getProperty(id);
    }

    public Booking book(BookingInput input) {
        return bookingService.book(input);
    }

    public Booking pay(String bookingId, PaymentInput input) {
        return bookingService.pay(bookingId, input);
    }

    public CancellationResponse cancel(String bookingId) {
        return bookingService.cancel(bookingId);
    }

    public int available(String propertyId, String roomCode, LocalDate from, LocalDate to) {
        return bookingService.available(propertyId, roomCode, from, to);
    }

    public Booking getBooking(String id) {
        return bookingService.getBooking(id);
    }
}
