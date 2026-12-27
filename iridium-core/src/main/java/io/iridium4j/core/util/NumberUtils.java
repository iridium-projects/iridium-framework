package io.iridium4j.core.util;

import io.iridium4j.core.annotation.Internal;

import java.math.BigDecimal;
import java.math.BigInteger;

/**
 * Bounded parsing and validation helpers for {@link BigDecimal} and
 * {@link BigInteger} to prevent CPU and memory exhaustion from unbounded
 * exponents or arbitrarily large numeric inputs.
 */
@Internal
public final class NumberUtils {

  /**
   * Maximum absolute scale permitted for {@link BigDecimal} values.
   */
  public static final int MAX_BIG_DECIMAL_SCALE = 10_000;

  /**
   * Maximum character length permitted when parsing arbitrary-precision numbers.
   */
  public static final int MAX_BIG_NUMBER_LENGTH = 1_024;

  private NumberUtils() {
  }

  /**
   * Parses a {@link BigDecimal} after enforcing input length, exponent magnitude,
   * and final scale bounds.
   *
   * @param value the decimal text to parse
   * @return the parsed bounded {@link BigDecimal}
   * @throws NumberFormatException if {@code value} is null, malformed, too long,
   *                               or exceeds {@link #MAX_BIG_DECIMAL_SCALE}
   */
  public static BigDecimal parseBigDecimal(final String value) {
    if (value == null || value.isEmpty()) {
      throw new NumberFormatException("BigDecimal value must not be null or empty");
    }
    if (value.length() > MAX_BIG_NUMBER_LENGTH) {
      throw new NumberFormatException(
        "BigDecimal input length " + value.length() + " exceeds maximum " + MAX_BIG_NUMBER_LENGTH
      );
    }

    precheckExponent(value);
    final BigDecimal parsed = new BigDecimal(value);
    if (Math.abs((long) parsed.scale()) > MAX_BIG_DECIMAL_SCALE) {
      throw new NumberFormatException(
        "BigDecimal scale " + parsed.scale() + " exceeds maximum allowed scale " + MAX_BIG_DECIMAL_SCALE
      );
    }

    return parsed;
  }

  /**
   * Parses a {@link BigInteger} after enforcing {@link #MAX_BIG_NUMBER_LENGTH}.
   *
   * @param value the integer text to parse
   * @return the parsed {@link BigInteger}
   * @throws NumberFormatException if {@code value} is null, malformed, or exceeds
   *                               {@link #MAX_BIG_NUMBER_LENGTH}
   */
  public static BigInteger parseBigInteger(final String value) {
    if (value == null || value.isEmpty()) {
      throw new NumberFormatException("BigInteger value must not be null or empty");
    }
    if (value.length() > MAX_BIG_NUMBER_LENGTH) {
      throw new NumberFormatException(
        "BigInteger input length " + value.length() + " exceeds maximum " + MAX_BIG_NUMBER_LENGTH
      );
    }

    return new BigInteger(value);
  }

  /**
   * Validates that {@code value} is non-null and has an absolute scale no
   * greater than {@link #MAX_BIG_DECIMAL_SCALE}.
   *
   * @param value the {@link BigDecimal} to check
   * @return the validated {@link BigDecimal}
   * @throws IllegalArgumentException if {@code value} is null or its scale exceeds
   *                                  {@link #MAX_BIG_DECIMAL_SCALE}
   */
  public static BigDecimal requireBoundedScale(final BigDecimal value) {
    if (value == null) {
      throw new IllegalArgumentException("BigDecimal value must not be null");
    }
    if (Math.abs((long) value.scale()) > MAX_BIG_DECIMAL_SCALE) {
      throw new IllegalArgumentException(
        "BigDecimal scale " + value.scale() + " exceeds maximum allowed scale " + MAX_BIG_DECIMAL_SCALE
      );
    }

    return value;
  }

  private static void precheckExponent(final String value) {
    int expIndex = value.indexOf('e');
    if (expIndex < 0) {
      expIndex = value.indexOf('E');
    }
    if (expIndex < 0) {
      return;
    }

    final int length = value.length();
    int index = expIndex + 1;
    if (index >= length) {
      throw new NumberFormatException("Missing exponent in BigDecimal value");
    }

    final char first = value.charAt(index);
    if (first == '+' || first == '-') {
      index++;
    }
    if (index >= length) {
      throw new NumberFormatException("Invalid exponent in BigDecimal value");
    }

    long magnitude = 0;
    final long limit = (long) MAX_BIG_DECIMAL_SCALE + MAX_BIG_NUMBER_LENGTH;
    for (int i = index; i < length; i++) {
      final char ch = value.charAt(i);
      if (ch < '0' || ch > '9') {
        throw new NumberFormatException("Invalid exponent character in BigDecimal value");
      }
      magnitude = magnitude * 10 + (ch - '0');
      if (magnitude > limit) {
        throw new NumberFormatException(
          "BigDecimal exponent exceeds maximum allowed scale " + MAX_BIG_DECIMAL_SCALE
        );
      }
    }
  }
}
