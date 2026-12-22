# ADR-004: Repository Pattern & Domain-Persistence Separation

- **Status:** Accepted
- **Context:** Parts 1 and 2 define pure Java domain models and repository interfaces (`BookingRepository`, `TrainRepository`, `PassengerRepository`, `PaymentRepository`, `RefundRepository`, `OutboxRepository`).
- **Problem:** Integrate PostgreSQL/JPA persistence without polluting domain models or breaking existing modules.
- **Decision:** Implement **Adapter Repositories** (`Jpa*RepositoryAdapter`) and **Mappers** (`*Mapper`) in `com.railway.infrastructure.persistence` implementing the existing interfaces, returning pure domain models or read-only DTOs (`SeatInventoryDto`, `BookingSummaryDto`, `TransactionHistoryDto`).
- **Alternatives Considered:** Annotating Part 1/Part 2 domain classes directly with `@Entity` and `@Table`.
- **Rejected Alternative:** Direct JPA annotations on domain models.
- **Reason for Rejection:** Direct JPA annotations force mutable no-arg constructors, break `final` invariants/Design-by-Contract checks, leak Hibernate proxies, and couple Parts 1 & 2 to Hibernate.
- **Cost and Trade-offs:** Requires explicit mapping between `*Entity` and domain models (including `rehydrate(...)` factory methods).
- **Consequences:** Domain purity is preserved and verified automatically by `ArchitectureBoundaryTest`.
