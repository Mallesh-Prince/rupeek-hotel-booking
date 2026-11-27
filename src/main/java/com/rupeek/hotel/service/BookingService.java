package com.rupeek.hotel.service;

import com.rupeek.hotel.api.ApiModels.BookingInput;
import com.rupeek.hotel.api.ApiModels.CancellationResponse;
import com.rupeek.hotel.api.ApiModels.PaymentInput;
import com.rupeek.hotel.domain.*;
import com.rupeek.hotel.payment.PaymentProcessor;
import com.rupeek.hotel.policy.CancellationPolicy;
import com.rupeek.hotel.pricing.PricingStrategy;
import com.rupeek.hotel.refund.RefundProcessor;
import com.rupeek.hotel.repository.BookingRepository;
import com.rupeek.hotel.repository.PropertyRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Coordinates booking lifecycle, inventory protection, payment and cancellation. */
@Service
public class BookingService {
    private record PaymentAttempt(PaymentMethod method, PaymentResult result) { }

    private final PropertyRepository properties;
    private final BookingRepository bookings;
    private final Map<PaymentMethod, PaymentProcessor> processors;
    private final CancellationPolicy cancellationPolicy;
    private final RefundProcessor refundProcessor;
    private final PricingStrategy pricingStrategy;
    private final Map<String, PaymentAttempt> paymentIdempotency = new ConcurrentHashMap<>();
    private final Map<String, Object> inventoryLocks = new ConcurrentHashMap<>();

    public BookingService(PropertyRepository properties,
                          BookingRepository bookings,
                          List<PaymentProcessor> processors,
                          CancellationPolicy cancellationPolicy,
                          RefundProcessor refundProcessor,
                          PricingStrategy pricingStrategy) {
        this.properties = properties;
        this.bookings = bookings;
        this.cancellationPolicy = cancellationPolicy;
        this.refundProcessor = refundProcessor;
        this.pricingStrategy = pricingStrategy;
        this.processors = processors.stream().collect(java.util.stream.Collectors.toUnmodifiableMap(
                PaymentProcessor::method, processor -> processor));
    }

    public Booking book(BookingInput input) {
        validateDates(input.checkIn(), input.checkOut());
        synchronized (inventoryLock(input.propertyId(), input.roomTypeCode())) {
            Property property = getProperty(input.propertyId());
            RoomType room = findRoom(property, input.roomTypeCode());
            if (input.guests() > room.capacity() * input.rooms()) {
                throw badRequest("Guest count exceeds selected room capacity");
            }
            if (available(property.id(), room.code(), input.checkIn(), input.checkOut()) < input.rooms()) {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Insufficient room inventory for requested dates");
            }

            BigDecimal total = pricingStrategy.calculate(room, input.checkIn(), input.checkOut(), input.rooms());
            Booking booking = new Booking(UUID.randomUUID().toString(), property.id(), room.code(),
                    input.guestName(), input.checkIn(), input.checkOut(), input.guests(), input.rooms(),
                    total, BookingStatus.PENDING_PAYMENT, null);
            return bookings.save(booking);
        }
    }

    public Booking pay(String bookingId, PaymentInput input) {
        Booking initial = getBooking(bookingId);
        synchronized (inventoryLock(initial.propertyId(), initial.roomTypeCode())) {
            Booking booking = getBooking(bookingId);
            String idempotencyKey = bookingId + ":" + input.idempotencyKey();
            PaymentAttempt previous = paymentIdempotency.get(idempotencyKey);
            if (previous != null && previous.method() != input.method()) {
                throw badRequest("Idempotency key was already used with a different payment method");
            }
            if (booking.status() == BookingStatus.CONFIRMED) {
                return booking;
            }
            if (booking.status() != BookingStatus.PENDING_PAYMENT) {
                throw badRequest("Only pending bookings can be paid");
            }

            PaymentAttempt attempt = paymentIdempotency.computeIfAbsent(idempotencyKey, ignored -> {
                PaymentProcessor processor = processors.get(input.method());
                if (processor == null) {
                    throw badRequest("Unsupported payment method");
                }
                return new PaymentAttempt(input.method(),
                        processor.charge(bookingId, booking.totalAmount(), idempotencyKey));
            });

            PaymentResult result = attempt.result();
            BookingStatus nextStatus = result.successful()
                    ? BookingStatus.CONFIRMED : BookingStatus.PAYMENT_FAILED;
            return bookings.save(booking.withStatus(nextStatus, result.reference()));
        }
    }

    public CancellationResponse cancel(String bookingId) {
        Booking initial = getBooking(bookingId);
        synchronized (inventoryLock(initial.propertyId(), initial.roomTypeCode())) {
            Booking booking = getBooking(bookingId);
            boolean retryingRefund = booking.status() == BookingStatus.CANCELLED_REFUND_PENDING;
            if (!retryingRefund && booking.status() != BookingStatus.CONFIRMED
                    && booking.status() != BookingStatus.PENDING_PAYMENT) {
                throw badRequest("Booking cannot be cancelled from state " + booking.status());
            }

            BigDecimal refundAmount = booking.status() == BookingStatus.CONFIRMED || retryingRefund
                    ? cancellationPolicy.refundAmount(booking) : BigDecimal.ZERO;
            validateRefundAmount(refundAmount, booking.totalAmount());

            // Save the release state before contacting the gateway so a gateway outage cannot hold inventory.
            Booking cancelled = retryingRefund ? booking : bookings.save(booking.withStatus(
                    refundAmount.signum() > 0 ? BookingStatus.CANCELLED_REFUND_PENDING : BookingStatus.CANCELLED,
                    booking.paymentReference()));
            RefundResult result = processRefund(cancelled, refundAmount);

            if (refundAmount.signum() > 0 && result.successful()) {
                cancelled = bookings.save(cancelled.withStatus(BookingStatus.CANCELLED, cancelled.paymentReference()));
            }
            return new CancellationResponse(cancelled, refundAmount, result.successful(),
                    result.reference(), result.message());
        }
    }

    private RefundResult processRefund(Booking booking, BigDecimal amount) {
        if (amount.signum() == 0) {
            return new RefundResult(true, BigDecimal.ZERO, null, "No refund due");
        }
        try {
            RefundResult result = refundProcessor.refund(booking, amount, "cancel:" + booking.id());
            if (result != null) {
                return result;
            }
        } catch (RuntimeException ignored) {
            // Keep the booking retryable; callers receive a stable, actionable result.
        }
        return new RefundResult(false, BigDecimal.ZERO, null,
                "Refund processing failed; booking remains CANCELLED_REFUND_PENDING and can be retried");
    }

    private void validateRefundAmount(BigDecimal amount, BigDecimal bookingTotal) {
        if (amount == null || amount.signum() < 0 || amount.compareTo(bookingTotal) > 0) {
            throw new IllegalStateException("Cancellation policy returned an invalid refund amount");
        }
    }

    public int available(String propertyId, String roomCode, LocalDate from, LocalDate to) {
        validateDates(from, to);
        Property property = getProperty(propertyId);
        RoomType room = findRoom(property, roomCode);
        NavigableMap<LocalDate, Integer> occupancyChanges = new TreeMap<>();

        bookings.findAll().stream()
                .filter(booking -> booking.propertyId().equals(propertyId)
                        && booking.roomTypeCode().equalsIgnoreCase(roomCode))
                .filter(booking -> booking.status() == BookingStatus.PENDING_PAYMENT
                        || booking.status() == BookingStatus.CONFIRMED)
                .filter(booking -> booking.checkIn().isBefore(to) && from.isBefore(booking.checkOut()))
                .forEach(booking -> {
                    LocalDate start = booking.checkIn().isBefore(from) ? from : booking.checkIn();
                    LocalDate end = booking.checkOut().isAfter(to) ? to : booking.checkOut();
                    occupancyChanges.merge(start, booking.rooms(), Integer::sum);
                    occupancyChanges.merge(end, -booking.rooms(), Integer::sum);
                });

        int currentOccupancy = 0;
        int peakOccupancy = 0;
        for (int change : occupancyChanges.values()) {
            currentOccupancy += change;
            peakOccupancy = Math.max(peakOccupancy, currentOccupancy);
        }
        return Math.max(0, room.inventory() - peakOccupancy);
    }

    public Booking getBooking(String id) {
        return bookings.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking not found"));
    }

    private Property getProperty(String id) {
        return properties.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Property not found"));
    }

    private RoomType findRoom(Property property, String roomCode) {
        return property.roomTypes().stream()
                .filter(room -> room.code().equalsIgnoreCase(roomCode))
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Room type not found"));
    }

    private Object inventoryLock(String propertyId, String roomCode) {
        String lockKey = propertyId + ":" + roomCode.toUpperCase(Locale.ROOT);
        return inventoryLocks.computeIfAbsent(lockKey, ignored -> new Object());
    }

    private void validateDates(LocalDate from, LocalDate to) {
        if (from == null || to == null || !to.isAfter(from)) {
            throw badRequest("Check-out must be after check-in");
        }
    }

    private ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}
