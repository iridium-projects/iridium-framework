package io.iridium4j.data.repository.paging;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class PagingTest {

  @Test
  void sortCombinesOrdersAndValidatesProperty() {
    final Sort sort = Sort.asc("lastName").and(Sort.desc("createdAt"));

    assertTrue(sort.isSorted());
    assertEquals(2, sort.orders().size());
    assertEquals(Sort.Order.asc("lastName"), sort.orders().get(0));
    assertEquals(Sort.Order.desc("createdAt"), sort.orders().get(1));
    assertFalse(Sort.unsorted().isSorted());
    assertThrows(IllegalArgumentException.class, () -> Sort.asc("   "));
  }

  @Test
  void pageRequestCalculatesOffsetAndNavigates() {
    final PageRequest first = PageRequest.of(0, 20, Sort.asc("id"));
    final PageRequest second = first.next();

    assertEquals(0L, first.offset());
    assertEquals(20L, second.offset());
    assertEquals(first, second.previous());
    assertEquals(first, first.previous());
    assertThrows(IllegalArgumentException.class, () -> PageRequest.of(-1, 10));
    assertThrows(IllegalArgumentException.class, () -> PageRequest.of(0, 0));
  }

  @Test
  void pageCopiesDefensivelyAndComputesMetadata() {
    final List<String> rows = new ArrayList<>(List.of("a", "b"));
    final Page<String> page = new Page<>(rows, 0, 2, 5L);
    rows.add("c");

    assertEquals(2, page.content().size());
    assertEquals(3L, page.totalPages());
    assertTrue(page.hasNext());
    assertFalse(page.hasPrevious());
    assertFalse(page.isEmpty());

    final Page<Integer> lengths = page.map(String::length);
    assertEquals(List.of(1, 1), lengths.content());
    assertEquals(5L, lengths.total());

    final Page<String> empty = Page.empty(PageRequest.of(0, 10));
    assertTrue(empty.isEmpty());
    assertEquals(0L, empty.totalPages());
    assertFalse(empty.hasNext());
  }

  @Test
  void totalPagesAndHasNextHandleCountsExceedingIntMaxAndLongMaxWithoutOverflow() {
    final Page<String> exceedsIntMax = new Page<>(List.of(), 0, 1, 5_000_000_000L);
    assertEquals(5_000_000_000L, exceedsIntMax.totalPages());
    assertTrue(exceedsIntMax.hasNext());

    final Page<String> longMaxTotal = new Page<>(List.of(), 0, 10, Long.MAX_VALUE);
    assertEquals(922_337_203_685_477_581L, longMaxTotal.totalPages());
    assertTrue(longMaxTotal.hasNext());

    final Page<String> maxIntPageEmpty = new Page<>(List.of(), Integer.MAX_VALUE, 10, 0L);
    assertEquals(0L, maxIntPageEmpty.totalPages());
    assertFalse(maxIntPageEmpty.hasNext());

    final Page<String> maxIntPageWithMorePages = new Page<>(List.of(), Integer.MAX_VALUE, 1, 5_000_000_000L);
    assertTrue(maxIntPageWithMorePages.hasNext());

    assertThrows(ArithmeticException.class, () -> PageRequest.of(Integer.MAX_VALUE, 10).next());
  }
}
