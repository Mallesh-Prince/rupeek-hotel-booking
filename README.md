# Rupeek Hotel Booking — SDE-3 Machine Coding

A runnable Java 17 / Spring Boot REST service implementing owner/property onboarding, date-based discovery, room inventory, booking lifecycle, pluggable payment processors, cancellation/refund policy and refund gateway, pricing strategy, and tests.

## Run locally

Prerequisites: JDK 17+ and Maven 3.8+.

```bash
mvn clean test
mvn spring-boot:run
```

In VS Code, open the extracted `rupeek-hotel-booking` folder, install the recommended Java extensions, then run the `Run Hotel Booking API` launch configuration (or use the terminal commands above). The API starts at `http://localhost:8080`. OpenAPI UI: `http://localhost:8080/swagger-ui/index.html`.

## Main endpoints

| Method | Endpoint | Purpose |
|---|---|---|
| POST | `/api/owners` | Create an owner account with one or many properties |
| POST | `/api/properties?ownerName=...` | Create a standalone property (represented internally as a one-property owner) |
| GET | `/api/properties/search` | Search by city, locality, dates, guests, price, amenities, and minimum stars |
| GET | `/api/properties/{id}` | Property details |
| GET | `/api/properties/{id}/availability?roomTypeCode=DELUXE&checkIn=2027-01-10&checkOut=2027-01-12` | Availability for a room type and date range |
| POST | `/api/bookings` | Reserve inventory and create a pending-payment booking |
| GET | `/api/bookings/{id}` | Booking status/details |
| POST | `/api/bookings/{id}/payments` | Pay using CARD, UPI, or WALLET |
| POST | `/api/bookings/{id}/cancellation` | Cancel, apply policy, invoke mock refund processor, and release inventory |

## Example requests

Create an owner and property:

```json
{
  "name": "rupeek Hospitality",
  "properties": [{
    "name": "rupeek Bengaluru",
    "city": "Bengaluru",
    "locality": "Indiranagar",
    "starRating": 4,
    "amenities": ["WIFI", "POOL"],
    "roomTypes": [{"code":"DELUXE","name":"Deluxe","capacity":2,"inventory":10,"pricePerNight":3500}]
  }]
}
```

Book a room:

```json
{
  "propertyId": "<property-id>", "roomTypeCode": "DELUXE", "guestName": "A Guest",
  "checkIn": "2027-01-10", "checkOut": "2027-01-12", "guests": 2, "rooms": 1
}
```

Pay:

```json
{"method":"UPI","idempotencyKey":"payment-request-unique-key"}
```

## Design decisions and assumptions

- **Domain-first layering:** API DTOs/controllers, domain records, focused application services, repository contracts, in-memory adapters, payment strategies, and cancellation policy are separated.
- **Use-case boundaries:** `PropertyService` owns owner/property onboarding and discovery. `BookingService` owns inventory availability, booking lifecycle, payment orchestration, cancellation, and refund retry. `HotelService` is a thin compatibility/application facade that delegates to these services; it contains no business workflow implementation.
- **Owner modelling:** A standalone property is represented by an owner with exactly one property. A group/chain uses the same owner aggregate with multiple property IDs.
- **Inventory semantics:** Room inventory is the number of sellable rooms per room type. Date ranges are half-open `[checkIn, checkOut)`, so a checkout date can be another guest's check-in date. A pending-payment booking holds inventory; confirmed bookings also consume inventory. Failed and cancelled bookings release it.
- **Concurrency:** Booking, payment, and cancellation transitions synchronize on a per-property/room-type lock, so unrelated inventory can be processed concurrently. This is safe for this single-process in-memory exercise. A multi-instance deployment should use database transactions plus row/advisory locks or an atomic inventory reservation mechanism.
- **Payments:** Card, UPI, and wallet are strategy implementations behind `PaymentProcessor`; all are mocked as successful. Payment idempotency is represented by an idempotency key. A real integration should persist the key scoped to the booking and reconcile gateway timeouts.
- **Cancellation and refunds:** The default `CancellationPolicy` refunds the full amount before check-in and zero from check-in onward. `RefundProcessor` is a separate gateway abstraction. If a positive refund fails, the booking moves to `CANCELLED_REFUND_PENDING`; inventory is released immediately and calling cancellation again retries the refund with the same deterministic provider idempotency key. On success it moves to `CANCELLED`. This retry state is in-memory; production should persist it and use a transactional outbox.
- **Pricing:** `PricingStrategy` isolates price calculation; the default is nightly room rate × nights × room count. A seasonal or demand-based implementation can be added without changing booking orchestration. Taxes, discounts, and currency conversion are omitted.
- **Storage:** Repository interfaces isolate in-memory concurrent-map adapters. Data is intentionally lost on restart.
- **Search extensibility:** `PropertyService` receives an ordered list of `PropertySearchFilter` Spring beans. Each filter owns one criterion. Add a new `@Component` implementing the interface to extend search without editing the orchestration services.

## What I would improve with more time

1. Add persistent entities and transactional inventory locking (e.g. PostgreSQL with exclusion constraints/locking).
2. Add reservation expiry for pending payments, scheduled cleanup, and payment/refund gateway reconciliation.
3. Persist payment/refund idempotency records per booking, including request hash and replayed response; use a transactional outbox for refund retries.
4. Add pagination/sorting and index searchable property attributes.
5. Add taxes/currency and policy configuration per property; the pricing and refund execution abstractions are already present.
6. Add persistence-adapter contract tests and broader HTTP integration coverage for malformed requests and error response consistency.

## Notes

This is an intentionally compact take-home implementation. Mock payment processors return success so the complete happy path is easy to demonstrate. The service rejects invalid lifecycle transitions and prevents overbooking within one running application instance.

## Design notes: SOLID and extension points

- **Single Responsibility:** `PropertyService` owns property onboarding/discovery; `BookingService` owns booking lifecycle and inventory; `HotelService` is a thin facade. Repository interfaces own persistence access; payment/refund processors own gateway interaction; pricing and cancellation policies own business rules; search filters own individual discovery criteria.
- **Open/Closed:** property discovery is composed from Spring beans implementing `PropertySearchFilter`. To add a criterion (for example, pet-friendly or chain), create a new `@Component` implementing `matches(Property, SearchRequest, AvailabilityLookup)`. `HotelService` does not need to change. The built-in filters cover city, locality, star rating, amenities, and room-level price/guest/date availability.
- **Liskov / Interface Segregation:** payment, refund, pricing, cancellation, repository, and search behavior are expressed as small interfaces so implementations can be substituted independently.
- **Dependency Inversion:** the use-case service depends on repository and policy/gateway abstractions; in-memory repositories and mock processors are replaceable adapters.

## Additional automated test coverage

The automated suite contains 25 focused service unit tests plus HTTP-level Spring MVC integration tests. It covers an end-to-end owner onboarding → property lookup → booking → payment → cancellation/refund flow, request validation, concurrent attempts to reserve the final room, failed payment releasing inventory, same-key payment idempotency, conflicting key reuse, independent and combined search criteria, date-aware availability, invalid date ranges, unknown room types, excess guests, insufficient inventory, invalid lifecycle transitions, refund gateway failure, and refund retry to success. Existing lifecycle, cancellation, availability-boundary, and overbooking tests are retained.

Refund failure behavior is deliberately explicit: cancellation remains committed, the booking is `CANCELLED_REFUND_PENDING`, and inventory is released. A subsequent cancellation call retries the refund; success transitions the booking to `CANCELLED`. The same provider idempotency key is reused. The retry state is not durable across process restarts in this in-memory exercise. Payment idempotency storage is also in-memory and should move to durable storage for production.

Run the complete suite with `mvn clean test`, build with `mvn clean package`, and start the API with `mvn spring-boot:run`. Swagger UI: `http://localhost:8080/swagger-ui/index.html`.
