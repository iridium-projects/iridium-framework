package cc.asylum.iridium.serialization;

/**
 * Immutable {@link SerializationTarget} backed by a class, value, and format.
 *
 * @param type the value class
 * @param value the wrapped value
 * @param format the serialization format
 * @param <T> the value type
 */
public record ValueTarget<T>(
    Class<T> type,
    T value,
    Serializable.Format format
) implements SerializationTarget<T> {}
