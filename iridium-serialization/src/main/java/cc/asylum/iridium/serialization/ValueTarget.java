package cc.asylum.iridium.serialization;

public record ValueTarget<T>(
    Class<T> type,
    T value,
    Serializable.Format format
) implements SerializationTarget<T> {}
