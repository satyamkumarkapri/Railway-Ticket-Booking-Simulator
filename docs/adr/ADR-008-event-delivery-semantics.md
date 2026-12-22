# ADR-008: At-Least-Once Event Delivery with Idempotent Consumers

- **Status:** Accepted
- **Context:** When a relay worker crashes after delivering an event to a consumer but before marking `outbox_events.processing_status = 'PUBLISHED'`, restart recovery redelivers that event.
- **Problem:** Define realistic distributed delivery guarantees.
- **Decision:** Provide **durable at-least-once delivery** from `DurableOutboxService` paired with **idempotent consumption** via `PersistentIdempotentEventConsumer` backed by `processed_events(event_id, consumer_name)`.
- **Alternatives Considered:** Claiming "exactly-once delivery" without consumer deduplication.
- **Rejected Alternative:** Unprotected at-most-once or unverified exactly-once claims.
- **Reason for Rejection:** In distributed/crash-prone systems, network or process crashes between delivery and acknowledgment make duplicate delivery inevitable.
- **Cost and Trade-offs:** Adds a primary-key lookup/insert on `processed_events` inside the consumer's transaction.
- **Consequences:** Duplicate deliveries are safely ignored with zero duplicate side effects (`OutboxPersistenceAndRecoveryTest`).
