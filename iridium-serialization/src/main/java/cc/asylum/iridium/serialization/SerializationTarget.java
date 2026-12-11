package cc.asylum.iridium.serialization;

/**
 * A value paired with its type and serialization format.
 *
 * @param <T> the value type
 */
public interface SerializationTarget<T> {

  /**
   * Returns the wrapped value.
   *
   * @return the value
   */
  T value();

  /**
   * Returns the value type.
   *
   * @return the value class
   */
  Class<T> type();

  /**
   * Returns the serialization format.
   *
   * @return the format
   */
  Serializable.Format format();
}
