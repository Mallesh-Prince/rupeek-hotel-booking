# Rupeek Hotel Booking — Case Study

A runnable Java 17 / Spring Boot REST service implementing owner and property onboarding, date-based property discovery, room inventory management, booking lifecycle, pluggable payment processors, cancellation and refund policies, pricing strategies, and automated tests.

## 1. Run Locally

### Prerequisites

- JDK 17 or later
- Maven 3.8 or later

### Run automated tests

```bash
mvn clean test
```

### Start the application

```bash
mvn spring-boot:run
```

The API starts at:

`http://localhost:8080`

Swagger UI:

`http://localhost:8080/swagger-ui/index.html`

In VS Code, open the extracted `rupeek-hotel-booking` folder, install the recommended Java extensions, and use the `Run Hotel Booking API` launch configuration or the terminal commands above.

## 2. Main REST Endpoints

| Method | Endpoint | Purpose |
|---|---|---|
| POST | `/api/owners` | Create an owner account with one or multiple properties |
| POST | `/api/properties?ownerName=...` | Create a standalone property, represented internally as a one-property owner |
| GET | `/api/properties/search` | Search by city, locality, dates, guests, price, amenities, and minimum star rating |
| GET | `/api/properties/{id}` | Retrieve property details |
| GET | `/api/properties/{id}/availability` | Check room availability for a date range |
| POST | `/api/bookings` | Reserve inventory and create a pending-payment booking |
| GET | `/api/bookings/{id}` | Retrieve booking status and details |
| POST | `/api/bookings/{id}/payments` | Process payment using CARD, UPI, or WALLET |
| POST | `/api/bookings/{id}/cancellation` | Cancel a booking, apply refund policy, and release inventory |

Example availability request:

`GET /api/properties/{id}/availability?roomTypeCode=DELUXE&checkIn=2027-01-10&checkOut=2027-01-12`

## 3. Example API Requests

### Create an owner with a property

`POST /api/owners`

```json
{
  "name": "rupeek Hospitality",
  "properties": [
    {
      "name": "rupeek Bengaluru",
      "city": "Bengaluru",
      "locality": "Indiranagar",
      "starRating": 4,
      "amenities": ["WIFI", "POOL"],
      "roomTypes": [
        {
          "code": "DELUXE",
          "name": "Deluxe",
          "capacity": 2,
          "inventory": 10,
          "pricePerNight": 3500
        }
      ]
    }
  ]
}
```

### Create a booking

`POST /api/bookings`

```json
{
  "propertyId": "<property-id>",
  "roomTypeCode": "DELUXE",
  "guestName": "A Guest",
  "checkIn": "2027-01-10",
  "checkOut": "2027-01-12",
  "guests": 2,
  "rooms": 1
}
```

### Process payment

`POST /api/bookings/{id}/payments`

```json
{
  "method": "UPI",
  "idempotencyKey": "payment-request-unique-key"
}
```

## 4. Architecture and Design Decisions

### Domain-first layering

The application separates API DTOs and controllers, domain models, application services, repository contracts, in-memory adapters, payment strategies, and cancellation policies.

Package structure:

```text
com.rupeek.hotel
├── api
├── domain
├── service
├── repository
├── memory
├── payment
├── refund
├── policy
├── pricing
└── search
```

### Service responsibilities

- **PropertyService:** Handles owner onboarding, property creation, and property discovery.
- **BookingService:** Handles inventory availability, booking lifecycle, payment orchestration, cancellation, and refund retry.
- **HotelService:** Acts as a thin compatibility/application facade that delegates to the focused services without containing business workflow implementation.

### Owner modelling

A standalone property is represented by an owner with exactly one property. A group or chain can use the same owner model with multiple property IDs.

### Inventory semantics

- Room inventory represents the number of sellable rooms per room type.
- Date ranges use the half-open interval `[checkIn, checkOut)`.
- A checkout date can therefore be another guest's check-in date.
- Pending-payment and confirmed bookings consume inventory.
- Failed and cancelled bookings release inventory.

### Concurrency handling

Booking, payment, and cancellation transitions synchronize using a per-property/room-type lock.

This allows unrelated inventory to be processed concurrently while preventing overbooking within a single application instance.

For a multi-instance production deployment, database transactions with row-level or advisory locks, or an atomic inventory reservation mechanism, would be required.

### Payment processing

CARD, UPI, and WALLET are implemented as separate strategies behind the `PaymentProcessor` interface.

The processors are mocked and return successful payment responses.

Payment idempotency is supported through an idempotency key. A production integration should persist the key, scoped to the booking, and reconcile gateway timeouts.

### Cancellation and refunds

The default `CancellationPolicy` provides:

- Full refund before check-in.
- Zero refund from check-in onward.

`RefundProcessor` is a separate gateway abstraction.

If a positive refund fails:

1. The booking moves to `CANCELLED_REFUND_PENDING`.
2. Inventory is released immediately.
3. A subsequent cancellation request retries the refund.
4. The same deterministic provider idempotency key is reused.
5. On successful refund, the booking moves to `CANCELLED`.

Refund retry state is in-memory in this implementation. A production implementation should persist the state and use a transactional outbox.

### Pricing strategy

`PricingStrategy` isolates price calculation from booking orchestration.

The default implementation calculates:

`Nightly room rate × number of nights × number of rooms`

Seasonal or demand-based pricing can be introduced through another implementation without changing the booking orchestration.

Taxes, discounts, and currency conversion are outside the current scope.

### Storage

Repository interfaces separate persistence contracts from in-memory concurrent-map implementations.

The application intentionally loses data when restarted. Persistent database storage can be introduced without changing the business services substantially.

### Search extensibility

`PropertyService` receives an ordered list of Spring beans implementing `PropertySearchFilter`.

Each filter owns an individual search criterion.

A new criterion can be introduced by adding a `@Component` implementing `PropertySearchFilter`, without modifying the orchestration services.

## 5. SOLID Principles and Extension Points

### Single Responsibility Principle (SRP)

- `PropertyService` handles property onboarding and discovery.
- `BookingService` handles booking lifecycle and inventory.
- `HotelService` acts as a thin facade.
- Repository interfaces handle persistence access.
- Payment and refund processors handle gateway interaction.
- Pricing and cancellation policies handle their respective business rules.
- Search filters handle individual discovery criteria.

### Open/Closed Principle (OCP)

Property discovery is composed from Spring beans implementing `PropertySearchFilter`.

To introduce a new search criterion, such as pet-friendly properties or chain filtering, add a new `@Component` implementing:

`matches(Property, SearchRequest, AvailabilityLookup)`

The existing orchestration services do not need modification.

Built-in filters cover city, locality, star rating, amenities, and room-level price, guest, and date availability.

### Liskov Substitution and Interface Segregation

Payment, refund, pricing, cancellation, repository, and search behaviours are expressed through focused interfaces, allowing implementations to be substituted independently.

### Dependency Inversion Principle (DIP)

Application services depend on repository and policy/gateway abstractions rather than concrete storage or gateway implementations.

In-memory repositories and mock processors are replaceable adapters.

### Main extension points

| Requirement | Extension point |
|---|---|
| New search criterion | `PropertySearchFilter` |
| New payment processor | `PaymentProcessor` |
| New pricing model | `PricingStrategy` |
| New cancellation rules | `CancellationPolicy` |
| New refund gateway | `RefundProcessor` |
| New persistence implementation | Repository interfaces |

Adding a payment method also requires adding its value to the `PaymentMethod` enum.

## 6. Automated Test Coverage

The project contains **27 automated tests**:

- 25 focused service unit tests.
- 2 HTTP-level Spring MVC integration tests.

The tests cover:

- End-to-end owner onboarding, property lookup, booking, payment, cancellation, and refund.
- HTTP request validation.
- Concurrent attempts to reserve the final available room.
- Overbooking prevention.
- Failed payment releasing inventory.
- Payment idempotency and conflicting idempotency-key reuse.
- Independent and combined search criteria.
- Date-aware availability.
- Invalid date ranges.
- Unknown room types.
- Excess guest counts.
- Insufficient inventory.
- Invalid booking lifecycle transitions.
- Refund gateway failure.
- Refund retry and successful completion.
- Availability boundaries and cancellation behaviour.

### Test execution

Run the complete test suite:

```bash
mvn clean test
```

Build the executable application:

```bash
mvn clean package
```

## 7. Limitations and Future Improvements

The implementation is intentionally compact for the take-home exercise.

With additional development time, I would:

1. Introduce persistent entities and transactional inventory locking, for example using PostgreSQL.
2. Add reservation expiry for pending payments and scheduled cleanup.
3. Persist payment and refund idempotency records, including request hashes and replayed responses.
4. Introduce a transactional outbox for reliable refund retries.
5. Add payment/refund gateway reconciliation for timeouts and uncertain responses.
6. Add pagination, sorting, and database indexes for property discovery.
7. Support taxes, discounts, currency conversion, and property-specific pricing/refund policies.
8. Add persistence-adapter contract tests and broader HTTP integration coverage for malformed requests and consistent error responses.

## 8. Notes

- Mock payment processors return success to demonstrate the complete booking and payment flow.
- Repository implementations use in-memory storage, so data is lost on application restart.
- Concurrency protection is designed for a single running application instance.
- Payment idempotency and refund retry state are in-memory and would require durable storage in production.
- Invalid lifecycle transitions and overbooking are explicitly handled.

The implementation focuses on clear domain modelling, modular service boundaries, interface-based extensibility, inventory correctness, and testable business workflows.
