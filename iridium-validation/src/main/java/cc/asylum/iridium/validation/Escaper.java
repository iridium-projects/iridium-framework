package cc.asylum.iridium.validation;

import cc.asylum.iridium.core.annotation.Internal;

/**
 * Escapes validated values of a type, typically sanitizing HTML. This is an
 * internal SPI implemented by generated validators.
 *
 * @param <T> the value type
 */
@Internal
public interface Escaper<T> {

    /**
     * Returns an escaped copy of the given value.
     *
     * @param value the value to escape
     * @return the escaped value
     */
    T escape(final T value);
}
