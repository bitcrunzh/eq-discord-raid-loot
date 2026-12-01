package eqloot.server.registry;

import java.util.Objects;

/**
 * The outcome of a {@link CharacterRegistry} call: the result, or a refusal with a reason
 * that the website and Discord show to the member as is.
 */
public sealed interface RegistryResult<T> {

    static <T> RegistryResult<T> success(T value) {
        return new Success<>(value);
    }

    static <T> RegistryResult<T> refused(String reason) {
        return new Refused<>(reason);
    }

    record Success<T>(T value) implements RegistryResult<T> {
    }

    record Refused<T>(String reason) implements RegistryResult<T> {

        public Refused {
            Objects.requireNonNull(reason, "reason");
            if (reason.isBlank()) {
                throw new IllegalArgumentException("A refusal needs a reason to show the member");
            }
        }
    }
}
