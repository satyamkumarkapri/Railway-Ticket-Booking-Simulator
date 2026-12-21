package com.railway.repository;

import com.railway.domain.identifier.EntityId;

import java.util.List;
import java.util.Optional;

/**
 * Generic base repository interface using bounded type parameters.
 * Allows Part 3 to provide database-backed implementations without modifying domain or service logic.
 *
 * @param <T>  aggregate root or entity type
 * @param <ID> strongly typed identifier implementing {@link EntityId}
 */
public interface Repository<T, ID extends EntityId> {

    /**
     * Persists or updates the given entity.
     * Precondition: {@code entity} must not be null.
     * Postcondition: {@code findById(id)} returns the saved entity.
     */
    T save(T entity);

    /**
     * Finds an entity by its strongly typed identifier.
     * Precondition: {@code id} must not be null.
     */
    Optional<T> findById(ID id);

    /**
     * Returns an unmodifiable snapshot of all stored entities.
     */
    List<T> findAll();

    /**
     * Removes an entity by identifier if present.
     *
     * @return true if an entity was removed, false otherwise
     */
    boolean deleteById(ID id);
}
