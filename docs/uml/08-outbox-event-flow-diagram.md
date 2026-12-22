# 8. Outbox Event Flow Diagram

```mermaid
sequenceDiagram
    participant BizTx as Business Transaction
    participant OutboxTable as outbox_events (PostgreSQL)
    participant Relay as DurableOutboxService (Relay Worker)
    participant Consumer as PersistentIdempotentEventConsumer
    participant ProcessedTable as processed_events (PostgreSQL)
    participant Notif as NotificationDispatcher (BoundedAsyncExecutor)

    BizTx->>OutboxTable: INSERT domain row + INSERT outbox_event (PENDING) in SAME TX
    loop Scheduled / Recovery Poll
        Relay->>OutboxTable: SELECT ... WHERE status IN ('PENDING','FAILED') FOR UPDATE SKIP LOCKED
        OutboxTable-->>Relay: Batch of events
        Relay->>Consumer: accept(event)
        Consumer->>ProcessedTable: Exists (event_id, consumer_name)?
        alt Already processed (duplicate delivery)
            ProcessedTable-->>Consumer: true -> Ignore duplicate
        else First time
            Consumer->>Notif: dispatch async notification
            Consumer->>ProcessedTable: INSERT (event_id, consumer_name)
        end
        alt Delivery succeeded
            Relay->>OutboxTable: UPDATE status='PUBLISHED', published_at=NOW()
        else Failure / Crash mid-batch
            Relay->>OutboxTable: UPDATE status='FAILED' (or 'DEAD_LETTER'), retry_count++
            Note over OutboxTable,Relay: Unprocessed PENDING/FAILED events recover automatically on restart
        end
    end
```
