package cc.asylum.iridium.core.result;

/**
 * A supplier whose {@link #get()} may throw a checked exception.
 *
 * @param <T> the supplied value type
 * @param <X> the throwable type
 */
@FunctionalInterface
public interface ThrowingSupplier<T, X extends Throwable> {

  /**
   * Produces a value.
   *
   * @return the supplied value
   * @throws X if the operation fails
   */
  T get() throws X;
}
