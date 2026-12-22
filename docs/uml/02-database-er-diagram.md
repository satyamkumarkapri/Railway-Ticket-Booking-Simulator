# 2. Database Entity-Relationship (ER) Diagram

```mermaid
erDiagram
    STATIONS ||--o{ TRAINS : "source / destination"
    STATIONS ||--o{ TRAIN_ROUTES : "stop"
    TRAINS ||--o{ TRAIN_ROUTES : "has route"
    TRAINS ||--o{ TRAIN_BASE_FARES : "has base fare"
    TRAINS ||--o{ COACHES : "contains"
    COACHES ||--o{ SEATS : "contains"
    TRAINS ||--o{ SEATS : "owns"
    PASSENGERS ||--o{ BOOKINGS : "places"
    TRAINS ||--o{ BOOKINGS : "for train"
    BOOKINGS ||--o{ BOOKING_SEATS : "allocates"
    SEATS ||--o{ BOOKING_SEATS : "assigned in"
    BOOKINGS ||--o| TICKETS : "issues"
    BOOKINGS ||--o{ PAYMENTS : "paid by"
    PAYMENTS ||--o{ REFUNDS : "refunded by"
    BOOKINGS ||--o{ TRANSACTIONS : "ledger"
    PAYMENTS ||--o{ TRANSACTIONS : "ledger"
    REFUNDS ||--o{ TRANSACTIONS : "ledger"

    PASSENGERS {
        varchar passenger_id PK
        varchar full_name
        int age
        varchar gender
        varchar contact_number UK
        bigint version
    }
    TRAINS {
        varchar train_id PK
        varchar train_number UK
        varchar train_name
        varchar source_station_code FK
        varchar destination_station_code FK
        timestamp departure_time
        timestamp arrival_time
        bigint version
    }
    SEATS {
        varchar seat_pk PK
        varchar train_id FK
        varchar coach_id FK
        varchar seat_code
        varchar travel_class
        varchar seat_type
        varchar status
        bigint version
    }
    BOOKINGS {
        varchar booking_id PK
        varchar pnr UK
        varchar passenger_id FK
        varchar train_id FK
        varchar travel_class
        date journey_date
        bigint total_fare_paise
        varchar status
        bigint version
    }
    BOOKING_SEATS {
        bigint booking_seat_id PK
        varchar booking_id FK
        varchar train_id FK
        varchar seat_pk FK
        date journey_date
        boolean is_active
        varchar active_allocation_key UK
    }
    PAYMENTS {
        varchar payment_id PK
        varchar booking_id FK
        bigint amount_paise
        bigint refunded_amount_paise
        varchar idempotency_key UK
        varchar transaction_reference UK
        varchar status
        bigint version
    }
    REFUNDS {
        varchar refund_id PK
        varchar payment_id FK
        varchar booking_id FK
        varchar idempotency_key UK
        bigint gross_requested_paise
        bigint cancellation_charge_paise
        bigint net_refund_paise
        varchar status
        bigint version
    }
    OUTBOX_EVENTS {
        varchar event_id PK
        varchar event_type
        varchar aggregate_id
        text payload
        varchar processing_status
        int retry_count
        bigint version
    }
    PROCESSED_EVENTS {
        varchar event_id PK
        varchar consumer_name PK
        timestamptz processed_at
    }
    IDEMPOTENCY_RECORDS {
        varchar idempotency_key PK
        varchar request_fingerprint
        varchar status
        varchar resource_id
    }
    AUDIT_LOGS {
        bigint audit_id PK
        varchar correlation_id
        varchar actor
        varchar action
        varchar entity_id
        varchar outcome
    }
```
