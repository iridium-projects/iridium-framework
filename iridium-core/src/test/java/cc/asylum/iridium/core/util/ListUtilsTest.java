package cc.asylum.iridium.core.util;

import org.junit.jupiter.api.Test;

import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class ListUtilsTest {

  @Test
  void firstOfList() {
    assertNull(ListUtils.first((List<String>) null));
    assertNull(ListUtils.first(List.of()));
    assertEquals("a", ListUtils.first(List.of("a", "b")));
  }

  @Test
  void firstOfCollection() {
    assertNull(ListUtils.first((Set<String>) null));
    assertNull(ListUtils.first(Set.of()));
    final Set<String> values = new LinkedHashSet<>();
    values.add("a");
    values.add("b");
    assertEquals("a", ListUtils.first(values));
  }

  @Test
  void isEmptyHandlesNullAndEmpty() {
    assertTrue(ListUtils.isEmpty(null));
    assertTrue(ListUtils.isEmpty(List.of()));
    assertFalse(ListUtils.isEmpty(List.of("a")));
  }

  @Test
  void topologicalSortHandlesNullAndEmpty() {
    assertEquals(List.of(), ListUtils.topologicalSort(null, Map.of()));
    assertEquals(List.of(), ListUtils.topologicalSort(List.of(), Map.of()));
  }

  @Test
  void topologicalSortOrdersLinearChainAndDiamond() {
    final Object a = new Object();
    final Object b = new Object();
    final Object c = new Object();
    final Object d = new Object();

    final Map<Object, List<Object>> chainDeps = new IdentityHashMap<>();
    chainDeps.put(a, List.of(b));
    chainDeps.put(b, List.of(c));
    chainDeps.put(c, List.of());
    assertEquals(List.of(c, b, a), ListUtils.topologicalSort(List.of(a, b, c), chainDeps));

    final Map<Object, List<Object>> diamondDeps = new IdentityHashMap<>();
    diamondDeps.put(d, List.of(b, c));
    diamondDeps.put(b, List.of(a));
    diamondDeps.put(c, List.of(a));
    diamondDeps.put(a, List.of());
    final List<Object> sorted = ListUtils.topologicalSort(List.of(d, c, b, a), diamondDeps);
    assertEquals(a, sorted.get(0));
    assertEquals(d, sorted.get(3));
    assertTrue(sorted.containsAll(List.of(b, c)));
  }

  @Test
  void topologicalSortAppendsCyclesInEncounterOrder() {
    final Object root = new Object();
    final Object cycleA = new Object();
    final Object cycleB = new Object();

    final Map<Object, List<Object>> deps = new IdentityHashMap<>();
    deps.put(cycleA, List.of(cycleB));
    deps.put(cycleB, List.of(cycleA));
    deps.put(root, List.of());

    assertEquals(List.of(root, cycleA, cycleB), ListUtils.topologicalSort(List.of(cycleA, root, cycleB), deps));
  }
}
