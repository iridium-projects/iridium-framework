package io.iridium4j.core.test;

import io.iridium4j.core.result.Result;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class ResultAssertionsTest {

  @Test
  void assertsOkAndErrOutcomes() {
    assertEquals("hello", ResultAssertions.assertOk(Result.ok("hello")));
    ResultAssertions.assertOk("hello", Result.ok("hello"));

    final IllegalArgumentException cause = new IllegalArgumentException("bad");
    assertSame(cause, ResultAssertions.assertErr(Result.err(cause)));
    assertSame(cause, ResultAssertions.assertErrInstanceOf(IllegalArgumentException.class, Result.err(cause)));

    final AssertionError okOnErr = assertThrows(AssertionError.class, () -> ResultAssertions.assertOk(Result.err(cause)));
    assertSame(cause, okOnErr.getCause());
    assertThrows(AssertionError.class, () -> ResultAssertions.assertOk("other", Result.ok("hello")));
    assertThrows(AssertionError.class, () -> ResultAssertions.assertErr(Result.ok("hello")));
    assertThrows(
        AssertionError.class,
        () -> ResultAssertions.assertErrInstanceOf(IllegalStateException.class, Result.err(cause))
    );
  }

  @Test
  void testBeanPoolFreshDoesNotMutateSingleton() {
    try (final TestBeanPool scoped = TestBeanPool.fresh()) {
      scoped.pool().put("local", "only-here");
      assertEquals("only-here", scoped.pool().get("local"));
      assertTrue(io.iridium4j.core.bean.BeanPool.instance().find(String.class).isEmpty());
    }
  }
}
