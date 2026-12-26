package io.iridium4j.web.middleware;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class MiddlewareEntryTest {

  @Test
  void exposesHandlerAndPriority() {
    final MiddlewareHandler handler = (request, next) -> next.proceed();
    final MiddlewareEntry entry = new MiddlewareEntry(handler, -10);

    assertSame(handler, entry.handler());
    assertEquals(-10, entry.priority());
  }

  @Test
  void comparesAndSortsByAscendingPriority() {
    final MiddlewareHandler firstHandler = (request, next) -> next.proceed();
    final MiddlewareHandler secondHandler = (request, next) -> next.proceed();
    final MiddlewareHandler thirdHandler = (request, next) -> next.proceed();

    final MiddlewareEntry late = new MiddlewareEntry(thirdHandler, 10);
    final MiddlewareEntry neutral = new MiddlewareEntry(secondHandler, 0);
    final MiddlewareEntry neutralCopy = new MiddlewareEntry(secondHandler, 0);
    final MiddlewareEntry early = new MiddlewareEntry(firstHandler, -10);

    assertTrue(early.compareTo(neutral) < 0);
    assertTrue(neutral.compareTo(late) < 0);
    assertTrue(late.compareTo(early) > 0);
    assertEquals(0, neutral.compareTo(neutralCopy));

    final List<MiddlewareHandler> sorted = List.of(late, neutral, early).stream()
      .sorted()
      .map(MiddlewareEntry::handler)
      .toList();

    assertEquals(List.of(firstHandler, secondHandler, thirdHandler), sorted);
  }
}
