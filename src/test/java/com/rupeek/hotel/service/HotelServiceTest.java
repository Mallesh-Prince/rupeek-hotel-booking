package com.rupeek.hotel.service;

import com.rupeek.hotel.api.ApiModels.*;
import com.rupeek.hotel.domain.*;
import com.rupeek.hotel.memory.*;
import com.rupeek.hotel.payment.PaymentProcessor;
import com.rupeek.hotel.policy.*;
import com.rupeek.hotel.refund.*;
import com.rupeek.hotel.pricing.*;
import com.rupeek.hotel.repository.*;
import com.rupeek.hotel.search.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

class HotelServiceTest {
    private HotelService service;
    private PropertyRepository properties;
    private BookingRepository bookings;
    private final AtomicInteger paymentCalls = new AtomicInteger();

    @BeforeEach void setUp() {
        paymentCalls.set(0);
        properties = new InMemoryPropertyRepository();
        OwnerRepository owners = new InMemoryOwnerRepository();
        bookings = new InMemoryBookingRepository();
        List<PaymentProcessor> processors = Arrays.stream(PaymentMethod.values()).<PaymentProcessor>map(method -> new PaymentProcessor() {
            public PaymentMethod method() { return method; }
            public PaymentResult charge(String id, BigDecimal amount, String key) {
                paymentCalls.incrementAndGet(); return new PaymentResult(true, "mock-ref", "ok");
            }
        }).toList();
        service = new HotelService(properties, owners, bookings, processors, new FullRefundBeforeCheckInPolicy(),
                new MockRefundProcessor(), new StandardPricingStrategy(), defaultFilters());
        addProperty(2, 2, "1000", "Bengaluru", "Indiranagar", Set.of("WIFI"), 4);
    }
    private List<PropertySearchFilter> defaultFilters() { return List.of(new CityFilter(), new LocalityFilter(), new StarRatingFilter(), new AmenitiesFilter(), new RoomCriteriaFilter()); }
    private Property addProperty(int inventory, int capacity, String price, String city, String locality, Set<String> amenities, int stars) {
        return service.addStandaloneProperty(new PropertyInput("Test Hotel", city, locality, stars, amenities,
                List.of(new RoomType("DELUXE", "Deluxe", capacity, inventory, new BigDecimal(price)))), "Owner");
    }
    private String propertyId() { return service.search(new SearchRequest(null,null,null,null,null,null,null,null,null)).get(0).id(); }
    private BookingInput request() { return request(propertyId(), LocalDate.now().plusDays(5), 1); }
    private BookingInput request(String property, LocalDate from, int rooms) { return new BookingInput(property, "DELUXE", "Guest", from, from.plusDays(2), 2, rooms); }

    @Test void bookingHoldsInventoryAndCancellationReleasesIt() {
        Booking booking = service.book(request());
        assertEquals(1, service.available(propertyId(), "DELUXE", request().checkIn(), request().checkOut()));
        service.cancel(booking.id());
        assertEquals(2, service.available(propertyId(), "DELUXE", request().checkIn(), request().checkOut()));
    }
    @Test void confirmedBookingCancellationCalculatesAndProcessesRefundAndReleasesInventory() {
        Booking pending = service.book(request());
        Booking confirmed = service.pay(pending.id(), new PaymentInput(PaymentMethod.CARD, "pay-cancel-test"));
        var response = service.cancel(confirmed.id());
        assertEquals(BookingStatus.CANCELLED, response.booking().status());
        assertEquals(new BigDecimal("2000"), response.refundAmount());
        assertTrue(response.refundSuccessful()); assertNotNull(response.refundReference());
        assertEquals(2, service.available(propertyId(), "DELUXE", request().checkIn(), request().checkOut()));
    }
    @Test void pendingPaymentCancellationReleasesInventoryWithoutRefund() {
        Booking pending = service.book(request()); var response = service.cancel(pending.id());
        assertEquals(BigDecimal.ZERO, response.refundAmount()); assertTrue(response.refundSuccessful());
        assertEquals(2, service.available(propertyId(), "DELUXE", request().checkIn(), request().checkOut()));
    }
    @Test void paymentConfirmsBooking() {
        Booking confirmed = service.pay(service.book(request()).id(), new PaymentInput(PaymentMethod.UPI, "key-1"));
        assertEquals(BookingStatus.CONFIRMED, confirmed.status());
    }
    @Test void availabilityUsesPeakConcurrentOccupancyNotSumAcrossDifferentNights() {
        LocalDate start = LocalDate.now().plusDays(10);
        service.book(new BookingInput(propertyId(), "DELUXE", "A", start, start.plusDays(2), 2, 1));
        service.book(new BookingInput(propertyId(), "DELUXE", "B", start.plusDays(3), start.plusDays(5), 2, 1));
        assertEquals(1, service.available(propertyId(), "DELUXE", start, start.plusDays(5)));
    }
    @Test void overlappingBookingsCannotOverbookInventory() {
        service.book(new BookingInput(propertyId(), "DELUXE", "A", LocalDate.now().plusDays(5), LocalDate.now().plusDays(7), 2, 2));
        assertThrows(ResponseStatusException.class, () -> service.book(request()));
    }
    @Test void concurrentRequestsCannotSellLastRoomTwice() throws Exception {
        Property onlyOne = addProperty(1, 2, "1000", "Mysuru", "Central", Set.of("WIFI"), 3);
        LocalDate from = LocalDate.now().plusDays(20);
        var pool = Executors.newFixedThreadPool(2); var ready = new CountDownLatch(2); var start = new CountDownLatch(1);
        Callable<Boolean> task = () -> { ready.countDown(); start.await(); try { service.book(request(onlyOne.id(), from, 1)); return true; } catch (ResponseStatusException ex) { return false; } };
        try {
            Future<Boolean> a = pool.submit(task), b = pool.submit(task); assertTrue(ready.await(2, TimeUnit.SECONDS)); start.countDown();
            assertEquals(1, (int)(a.get(3, TimeUnit.SECONDS) ? 1 : 0) + (b.get(3, TimeUnit.SECONDS) ? 1 : 0));
            assertEquals(0, service.available(onlyOne.id(), "DELUXE", from, from.plusDays(2)));
        } finally { pool.shutdownNow(); }
    }
    @Test void failedPaymentMarksBookingFailedAndReleasesInventory() {
        PropertyRepository p = new InMemoryPropertyRepository(); OwnerRepository o = new InMemoryOwnerRepository(); BookingRepository b = new InMemoryBookingRepository();
        PaymentProcessor failing = new PaymentProcessor() { public PaymentMethod method(){return PaymentMethod.CARD;} public PaymentResult charge(String id, BigDecimal amount, String key){return new PaymentResult(false,"declined","declined");} };
        HotelService failed = new HotelService(p,o,b,List.of(failing),new FullRefundBeforeCheckInPolicy(),new MockRefundProcessor(),new StandardPricingStrategy(),defaultFilters());
        Property prop = failed.addStandaloneProperty(new PropertyInput("H","City","Area",4,Set.of(),List.of(new RoomType("D","Deluxe",2,1,new BigDecimal("500")))),"Owner");
        LocalDate from=LocalDate.now().plusDays(8); Booking pending=failed.book(new BookingInput(prop.id(),"D","Guest",from,from.plusDays(1),2,1));
        assertEquals(BookingStatus.PAYMENT_FAILED, failed.pay(pending.id(),new PaymentInput(PaymentMethod.CARD,"decline-1")).status());
        assertEquals(1,failed.available(prop.id(),"D",from,from.plusDays(1)));
    }
    @Test void paymentIdempotencyChargesOnlyOnceForSameKey() {
        Booking pending=service.book(request()); PaymentInput input=new PaymentInput(PaymentMethod.CARD,"same-key");
        Booking first=service.pay(pending.id(),input); Booking second=service.pay(pending.id(),input);
        assertEquals(first.paymentReference(),second.paymentReference()); assertEquals(1,paymentCalls.get());
    }
    @Test void paymentIdempotencyRejectsSameKeyWithDifferentMethod() {
        Booking pending=service.book(request()); service.pay(pending.id(),new PaymentInput(PaymentMethod.CARD,"collision"));
        assertThrows(ResponseStatusException.class,()->service.pay(pending.id(),new PaymentInput(PaymentMethod.UPI,"collision")));
    }
    @Test void searchFiltersComposeAcrossLocationStarsAmenitiesPriceAndGuests() {
        addProperty(2, 2, "1000", "Hyderabad", "Gachibowli", Set.of("WIFI","POOL"), 5);
        var result=service.search(new SearchRequest("Hyderabad","Gachibowli",null,null,2,new BigDecimal("900"),new BigDecimal("1100"),Set.of("POOL"),5));
        assertEquals(1,result.size()); assertEquals("Hyderabad",result.get(0).city());
        assertTrue(service.search(new SearchRequest("Hyderabad",null,null,null,3,null,null,null,null)).isEmpty());
    }
    @Test void searchDateFilterRequiresAvailability() {
        LocalDate from=LocalDate.now().plusDays(12); service.book(request(propertyId(),from,2));
        var result=service.search(new SearchRequest("Bengaluru",null,from,from.plusDays(2),2,null,null,null,null));
        assertTrue(result.isEmpty());
    }
    @Test void refundFailureIsReportedAndDoesNotReopenInventory() {
        PropertyRepository p=new InMemoryPropertyRepository(); OwnerRepository o=new InMemoryOwnerRepository(); BookingRepository b=new InMemoryBookingRepository();
        PaymentProcessor ok=new PaymentProcessor(){public PaymentMethod method(){return PaymentMethod.CARD;} public PaymentResult charge(String id,BigDecimal amount,String key){return new PaymentResult(true,"paid","ok");}};
        RefundProcessor broken=(booking,amount,key)->{throw new IllegalStateException("gateway down");};
        HotelService refundService=new HotelService(p,o,b,List.of(ok),new FullRefundBeforeCheckInPolicy(),broken,new StandardPricingStrategy(),defaultFilters());
        Property prop=refundService.addStandaloneProperty(new PropertyInput("H","City","Area",4,Set.of(),List.of(new RoomType("D","Deluxe",2,1,new BigDecimal("500")))),"Owner");
        LocalDate from=LocalDate.now().plusDays(9); Booking pending=refundService.book(new BookingInput(prop.id(),"D","Guest",from,from.plusDays(1),2,1));
        Booking confirmed=refundService.pay(pending.id(),new PaymentInput(PaymentMethod.CARD,"refund-fail-pay"));
        var response=refundService.cancel(confirmed.id());
        assertEquals(BookingStatus.CANCELLED_REFUND_PENDING,response.booking().status()); assertFalse(response.refundSuccessful());
        assertTrue(response.refundMessage().contains("can be retried")); assertEquals(1,refundService.available(prop.id(),"D",from,from.plusDays(1)));
    }
    @Test void invalidDateRangeIsRejectedBeforeInventoryReservation() {
        LocalDate day = LocalDate.now().plusDays(4);
        assertThrows(ResponseStatusException.class, () -> service.book(
                new BookingInput(propertyId(), "DELUXE", "Guest", day, day, 1, 1)));
        assertThrows(ResponseStatusException.class, () -> service.book(
                new BookingInput(propertyId(), "DELUXE", "Guest", day.plusDays(2), day, 1, 1)));
    }

    @Test void unknownRoomTypeIsRejected() {
        LocalDate from = LocalDate.now().plusDays(4);
        assertThrows(ResponseStatusException.class, () -> service.book(
                new BookingInput(propertyId(), "UNKNOWN", "Guest", from, from.plusDays(1), 1, 1)));
    }

    @Test void excessGuestsAreRejected() {
        LocalDate from = LocalDate.now().plusDays(4);
        assertThrows(ResponseStatusException.class, () -> service.book(
                new BookingInput(propertyId(), "DELUXE", "Guest", from, from.plusDays(1), 3, 1)));
    }

    @Test void insufficientInventoryIsRejectedWithoutCreatingSecondReservation() {
        LocalDate from = LocalDate.now().plusDays(4);
        service.book(new BookingInput(propertyId(), "DELUXE", "First", from, from.plusDays(2), 2, 2));
        assertThrows(ResponseStatusException.class, () -> service.book(
                new BookingInput(propertyId(), "DELUXE", "Second", from, from.plusDays(2), 2, 1)));
        assertEquals(0, service.available(propertyId(), "DELUXE", from, from.plusDays(2)));
    }

    @Test void invalidBookingStateTransitionsAreRejected() {
        Booking pending = service.book(request());
        Booking confirmed = service.pay(pending.id(), new PaymentInput(PaymentMethod.CARD, "transition-confirm"));
        service.cancel(confirmed.id());
        assertThrows(ResponseStatusException.class, () -> service.cancel(confirmed.id()));
        assertThrows(ResponseStatusException.class, () -> service.pay(confirmed.id(),
                new PaymentInput(PaymentMethod.CARD, "another-key")));
    }

    @Test void refundFailureCanBeRetriedAndMovesBookingToCancelledAfterSuccess() {
        PropertyRepository p = new InMemoryPropertyRepository(); OwnerRepository o = new InMemoryOwnerRepository();
        BookingRepository b = new InMemoryBookingRepository();
        PaymentProcessor ok = new PaymentProcessor() {
            public PaymentMethod method() { return PaymentMethod.CARD; }
            public PaymentResult charge(String id, BigDecimal amount, String key) { return new PaymentResult(true, "paid", "ok"); }
        };
        AtomicInteger attempts = new AtomicInteger();
        RefundProcessor flaky = (booking, amount, key) -> attempts.incrementAndGet() == 1
                ? new RefundResult(false, BigDecimal.ZERO, null, "temporary gateway outage")
                : new RefundResult(true, amount, "refund-ok", "Refund completed");
        HotelService retryService = new HotelService(p, o, b, List.of(ok), new FullRefundBeforeCheckInPolicy(),
                flaky, new StandardPricingStrategy(), defaultFilters());
        Property prop = retryService.addStandaloneProperty(new PropertyInput("H", "City", "Area", 4, Set.of(),
                List.of(new RoomType("D", "Deluxe", 2, 1, new BigDecimal("500")))), "Owner");
        LocalDate from = LocalDate.now().plusDays(11);
        Booking pending = retryService.book(new BookingInput(prop.id(), "D", "Guest", from, from.plusDays(1), 2, 1));
        Booking confirmed = retryService.pay(pending.id(), new PaymentInput(PaymentMethod.CARD, "retry-refund-pay"));
        var first = retryService.cancel(confirmed.id());
        assertFalse(first.refundSuccessful());
        assertEquals(BookingStatus.CANCELLED_REFUND_PENDING, first.booking().status());
        assertEquals(1, retryService.available(prop.id(), "D", from, from.plusDays(1)));
        var second = retryService.cancel(confirmed.id());
        assertTrue(second.refundSuccessful());
        assertEquals(BookingStatus.CANCELLED, second.booking().status());
        assertEquals(2, attempts.get());
    }

    @Test void searchCityFilterIsCaseInsensitiveAndIndependent() {
        assertEquals(1, service.search(new SearchRequest("bengaluru", null, null, null, null, null, null, null, null)).size());
        assertTrue(service.search(new SearchRequest("Chennai", null, null, null, null, null, null, null, null)).isEmpty());
    }

    @Test void searchLocalityFilterIsIndependent() {
        assertEquals(1, service.search(new SearchRequest(null, "Indiranagar", null, null, null, null, null, null, null)).size());
        assertTrue(service.search(new SearchRequest(null, "Whitefield", null, null, null, null, null, null, null)).isEmpty());
    }

    @Test void searchStarAndAmenityFiltersAreIndependent() {
        assertEquals(1, service.search(new SearchRequest(null, null, null, null, null, null, null, null, 4)).size());
        assertTrue(service.search(new SearchRequest(null, null, null, null, null, null, null, null, 5)).isEmpty());
        assertEquals(1, service.search(new SearchRequest(null, null, null, null, null, null, null, Set.of("WIFI"), null)).size());
        assertTrue(service.search(new SearchRequest(null, null, null, null, null, null, null, Set.of("POOL"), null)).isEmpty());
    }

    @Test void searchPriceAndGuestFiltersAreIndependent() {
        assertEquals(1, service.search(new SearchRequest(null, null, null, null, 2, new BigDecimal("900"), new BigDecimal("1100"), null, null)).size());
        assertTrue(service.search(new SearchRequest(null, null, null, null, 2, new BigDecimal("1200"), null, null, null)).isEmpty());
        assertTrue(service.search(new SearchRequest(null, null, null, null, 3, null, null, null, null)).isEmpty());
    }

    @Test void invalidSearchDatePairIsRejected() {
        LocalDate from = LocalDate.now().plusDays(5);
        assertThrows(ResponseStatusException.class, () -> service.search(
                new SearchRequest(null, null, from, null, null, null, null, null, null)));
        assertThrows(ResponseStatusException.class, () -> service.search(
                new SearchRequest(null, null, from, from, null, null, null, null, null)));
    }

    @Test void customSearchFilterCanBeAddedWithoutChangingHotelService() {
        PropertySearchFilter custom = (property, query, availability) -> property.name().startsWith("Test");
        HotelService extended = new HotelService(properties, new InMemoryOwnerRepository(), bookings,
                Arrays.stream(PaymentMethod.values()).<PaymentProcessor>map(method -> new PaymentProcessor() {
                    public PaymentMethod method() { return method; }
                    public PaymentResult charge(String id, BigDecimal amount, String key) { return new PaymentResult(true, "ref", "ok"); }
                }).toList(), new FullRefundBeforeCheckInPolicy(), new MockRefundProcessor(),
                new StandardPricingStrategy(), List.of(custom));
        assertEquals(1, extended.search(new SearchRequest(null, null, null, null, null, null, null, null, null)).size());
    }

}
