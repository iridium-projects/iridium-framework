package io.iridium4j.core.util;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.math.BigInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

final class NumberUtilsTest {

  @Test
  void parsesValidBigDecimalsWithinBounds() {
    assertEquals(new BigDecimal("123.45"), NumberUtils.parseBigDecimal("123.45"));
    assertEquals(new BigDecimal("1e-10000"), NumberUtils.parseBigDecimal("1e-10000"));
    assertEquals(new BigDecimal("1E+10000"), NumberUtils.parseBigDecimal("1E+10000"));
    assertEquals(new BigDecimal("0.00001e+10005"), NumberUtils.parseBigDecimal("0.00001e+10005"));
    assertEquals(new BigDecimal("1e+000005"), NumberUtils.parseBigDecimal("1e+000005"));
  }

  @Test
  void rejectsInvalidOrUnboundedBigDecimals() {
    assertThrows(NumberFormatException.class, () -> NumberUtils.parseBigDecimal(null));
    assertThrows(NumberFormatException.class, () -> NumberUtils.parseBigDecimal(""));
    assertThrows(NumberFormatException.class, () -> NumberUtils.parseBigDecimal("not-a-number"));
    assertThrows(NumberFormatException.class, () -> NumberUtils.parseBigDecimal("1e"));
    assertThrows(NumberFormatException.class, () -> NumberUtils.parseBigDecimal("1e+"));
    assertThrows(NumberFormatException.class, () -> NumberUtils.parseBigDecimal("1e999999999"));
    assertThrows(NumberFormatException.class, () -> NumberUtils.parseBigDecimal("1e-999999999"));
    assertThrows(NumberFormatException.class, () -> NumberUtils.parseBigDecimal("1e-10001"));
    assertThrows(NumberFormatException.class, () -> NumberUtils.parseBigDecimal("1e+10001"));
    assertThrows(NumberFormatException.class, () -> NumberUtils.parseBigDecimal("0.0001e-9997"));
    assertThrows(
      NumberFormatException.class,
      () -> NumberUtils.parseBigDecimal("1" + "0".repeat(NumberUtils.MAX_BIG_NUMBER_LENGTH))
    );
  }

  @Test
  void parsesAndBoundsBigIntegers() {
    assertEquals(new BigInteger("98765432109876543210"), NumberUtils.parseBigInteger("98765432109876543210"));
    assertEquals(new BigInteger("-42"), NumberUtils.parseBigInteger("-42"));
    assertThrows(NumberFormatException.class, () -> NumberUtils.parseBigInteger(null));
    assertThrows(NumberFormatException.class, () -> NumberUtils.parseBigInteger(""));
    assertThrows(NumberFormatException.class, () -> NumberUtils.parseBigInteger("12.34"));
    assertThrows(
      NumberFormatException.class,
      () -> NumberUtils.parseBigInteger("9".repeat(NumberUtils.MAX_BIG_NUMBER_LENGTH + 1))
    );
  }

  @Test
  void validatesBoundedBigDecimalScale() {
    final BigDecimal okPos = BigDecimal.valueOf(1, NumberUtils.MAX_BIG_DECIMAL_SCALE);
    final BigDecimal okNeg = BigDecimal.valueOf(1, -NumberUtils.MAX_BIG_DECIMAL_SCALE);
    assertSame(okPos, NumberUtils.requireBoundedScale(okPos));
    assertSame(okNeg, NumberUtils.requireBoundedScale(okNeg));

    assertThrows(IllegalArgumentException.class, () -> NumberUtils.requireBoundedScale(null));
    assertThrows(
      IllegalArgumentException.class,
      () -> NumberUtils.requireBoundedScale(BigDecimal.valueOf(1, NumberUtils.MAX_BIG_DECIMAL_SCALE + 1))
    );
    assertThrows(
      IllegalArgumentException.class,
      () -> NumberUtils.requireBoundedScale(BigDecimal.valueOf(1, -(NumberUtils.MAX_BIG_DECIMAL_SCALE + 1)))
    );
    assertThrows(
      IllegalArgumentException.class,
      () -> NumberUtils.requireBoundedScale(BigDecimal.valueOf(1, Integer.MIN_VALUE))
    );
  }
}
