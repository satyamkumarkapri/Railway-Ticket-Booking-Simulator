package com.railway.payment.failure;

import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;

/**
 * Functional Result type for explicit, type-safe success/failure handling
 * without conflating expected business failures with exceptions.
 */
public sealed interface Result<T, E> permits Result.Success, Result.Failure {

    record Success<T, E>(T value) implements Result<T, E> {
    }

    record Failure<T, E>(E error) implements Result<T, E> {
        public Failure {
            Objects.requireNonNull(error, "Failure error must not be null");
        }
    }

    static <T, E> Result<T, E> success(T value) {
        return new Success<>(value);
    }

    static <T, E> Result<T, E> failure(E error) {
        return new Failure<>(error);
    }

    default boolean isSuccess() {
        return this instanceof Success<T, E>;
    }

    default boolean isFailure() {
        return this instanceof Failure<T, E>;
    }

    default Optional<T> valueOptional() {
        return this instanceof Success<T, E> s ? Optional.ofNullable(s.value()) : Optional.empty();
    }

    default Optional<E> errorOptional() {
        return this instanceof Failure<T, E> f ? Optional.of(f.error()) : Optional.empty();
    }

    default <U> Result<U, E> map(Function<? super T, ? extends U> mapper) {
        Objects.requireNonNull(mapper, "mapper");
        return switch (this) {
            case Success<T, E> s -> success(mapper.apply(s.value()));
            case Failure<T, E> f -> failure(f.error());
        };
    }

    default <U> Result<U, E> flatMap(Function<? super T, Result<U, E>> mapper) {
        Objects.requireNonNull(mapper, "mapper");
        return switch (this) {
            case Success<T, E> s -> mapper.apply(s.value());
            case Failure<T, E> f -> failure(f.error());
        };
    }

    default <R> R fold(Function<? super T, ? extends R> onSuccess,
                       Function<? super E, ? extends R> onFailure) {
        Objects.requireNonNull(onSuccess, "onSuccess");
        Objects.requireNonNull(onFailure, "onFailure");
        return switch (this) {
            case Success<T, E> s -> onSuccess.apply(s.value());
            case Failure<T, E> f -> onFailure.apply(f.error());
        };
    }
}
