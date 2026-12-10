package cc.asylum.iridium.serialization;

public interface SerializationTarget<T> {

  T value();

  Class<T> type();

  Serializable.Format format();
}
