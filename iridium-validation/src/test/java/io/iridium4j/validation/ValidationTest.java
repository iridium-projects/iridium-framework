package io.iridium4j.validation;

import io.iridium4j.core.result.Result;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(MockitoExtension.class)
final class ValidationTest {

  @AfterEach
  void reset() {
    Validation.reset();
  }

  @Test
  void validateNullAndUnknownType() {
    final Result<String, List<ConstraintViolation>> missing = Validation.validate(null);
    assertTrue(missing.isErr());
    assertEquals("", missing.unwrapErr().getFirst().field());
    assertEquals("must not be null", missing.unwrapErr().getFirst().message());
    assertNull(missing.unwrapErr().getFirst().invalidValue());
    assertEquals("plain", Validation.validate("plain").unwrap());
    Validation.initialize();
    assertEquals("again", Validation.validate("again").unwrap());
  }

  @Test
  void validateUsesRegisteredValidator() {
    Validation.initialize();
    assertEquals("kept", Validation.validate("kept").unwrap());
    final Result<Marked, List<ConstraintViolation>> failed = Validation.validate(new Marked("bad"));
    assertTrue(failed.isErr());
    assertEquals("name", failed.unwrapErr().getFirst().field());
    assertEquals("ok", Validation.validate(new Marked("ok")).unwrap().value());
  }

  @Test
  void escapeUsesEscaperOrReturnsValue() {
    assertNull(Validation.escape(null));
    assertEquals("plain", Validation.escape("plain"));
    assertEquals("escaped", Validation.escape(new Marked("raw")).value());
    Validation.initialize();
    assertEquals("escaped", Validation.escape(new Marked("raw")).value());
  }

  @Test
  void initializeIsIdempotentUnderContention() throws Exception {
    final CountDownLatch ready = new CountDownLatch(2);
    final CountDownLatch start = new CountDownLatch(1);
    final AtomicInteger failures = new AtomicInteger();
    final Runnable task = () -> {
      ready.countDown();
      try {
        start.await();
        Validation.initialize();
        Validation.validate("x");
      } catch (final Exception failure) {
        failures.incrementAndGet();
      }
    };
    final Thread first = new Thread(task);
    final Thread second = new Thread(task);
    first.start();
    second.start();
    ready.await();
    start.countDown();
    first.join();
    second.join();
    assertEquals(0, failures.get());
    assertEquals("escaped", Validation.escape(new Marked("raw")).value());
  }

  @Test
  void resetReloadsRegistrars() {
    Validation.initialize();
    Validation.reset();
    assertEquals("escaped", Validation.escape(new Marked("raw")).value());
  }

  @Test
  void reloadRefreshesValidatorsAtomically() {
    Validation.initialize();
    Validation.reload();
    assertEquals("escaped", Validation.escape(new Marked("raw")).value());
    assertEquals("ok", Validation.validate(new Marked("ok")).unwrap().value());
  }

  @Test
  void registrarRegistersTheValidator() {
    final ValidatorRegistry registry = new ValidatorRegistry();
    new SampleValidationRegistrar().register(registry);
    assertTrue(registry.get(Marked.class) instanceof Escaper<?>);
  }

  @Test
  void validateRecursivelyHandlesArraysListsMapsAndOptionals() {
    final Marked[] array = new Marked[] { new Marked("ok"), new Marked("bad"), null };
    final Result<Marked[], List<ConstraintViolation>> arrayResult = Validation.validate(array);
    assertTrue(arrayResult.isErr());
    assertEquals(2, arrayResult.unwrapErr().size());
    assertEquals("[1].name", arrayResult.unwrapErr().get(0).field());
    assertEquals("[2]", arrayResult.unwrapErr().get(1).field());
    assertEquals("must not be null", arrayResult.unwrapErr().get(1).message());

    final List<Marked> list = Arrays.asList(new Marked("bad"), null);
    final Result<List<Marked>, List<ConstraintViolation>> listResult = Validation.validate(list);
    assertTrue(listResult.isErr());
    assertEquals("[0].name", listResult.unwrapErr().get(0).field());
    assertEquals("[1]", listResult.unwrapErr().get(1).field());

    final Map<String, Marked> map = new LinkedHashMap<>();
    map.put("good", new Marked("ok"));
    map.put("bad", new Marked("bad"));
    map.put("missing", null);
    final Result<Map<String, Marked>, List<ConstraintViolation>> mapResult = Validation.validate(map);
    assertTrue(mapResult.isErr());
    assertEquals(2, mapResult.unwrapErr().size());
    assertEquals("[bad].name", mapResult.unwrapErr().get(0).field());
    assertEquals("[missing]", mapResult.unwrapErr().get(1).field());
    assertEquals("must not be null", mapResult.unwrapErr().get(1).message());

    assertTrue(Validation.validate(Optional.<Marked>empty()).isOk());
    assertTrue(Validation.validate(Optional.of(new Marked("ok"))).isOk());
    final Result<Optional<Marked>, List<ConstraintViolation>> optResult = Validation.validate(Optional.of(new Marked("bad")));
    assertTrue(optResult.isErr());
    assertEquals("name", optResult.unwrapErr().getFirst().field());

    final List<List<Marked>> nested = List.of(List.of(new Marked("ok"), new Marked("bad")));
    final Result<List<List<Marked>>, List<ConstraintViolation>> nestedResult = Validation.validate(nested);
    assertTrue(nestedResult.isErr());
    assertEquals("[0][1].name", nestedResult.unwrapErr().getFirst().field());
  }

  @Test
  void validateGuardsCyclesAndExcessiveDepth() {
    final List<Object> cycle = new ArrayList<>();
    cycle.add(cycle);
    assertTrue(Validation.validate(cycle).isOk());

    List<Object> deep = List.of(new Marked("ok"));
    for (int i = 0; i < 40; i++) {
      deep = List.of(deep);
    }
    assertTrue(Validation.validate(deep).isOk());
  }

  @Test
  void escapeRecursivelyHandlesArraysListsSetsMapsAndOptionals() {
    final Marked[] array = new Marked[] { new Marked("raw"), null };
    final Marked[] escapedArray = Validation.escape(array);
    assertEquals(Marked[].class, escapedArray.getClass());
    assertEquals("escaped", escapedArray[0].value());
    assertNull(escapedArray[1]);

    final List<Marked> escapedList = Validation.escape(Arrays.asList(new Marked("raw"), null));
    assertEquals("escaped", escapedList.get(0).value());
    assertNull(escapedList.get(1));

    final Set<Marked> set = new LinkedHashSet<>();
    set.add(new Marked("raw"));
    final Set<Marked> escapedSet = Validation.escape(set);
    assertEquals("escaped", escapedSet.iterator().next().value());

    final Map<String, Marked> map = new LinkedHashMap<>();
    map.put("a", new Marked("raw"));
    map.put("b", null);
    final Map<String, Marked> escapedMap = Validation.escape(map);
    assertEquals("escaped", escapedMap.get("a").value());
    assertNull(escapedMap.get("b"));

    assertEquals(Optional.empty(), Validation.escape(Optional.<Marked>empty()));
    assertEquals("escaped", Validation.escape(Optional.of(new Marked("raw"))).orElseThrow().value());

    final List<Object> cycle = new ArrayList<>();
    cycle.add(cycle);
    assertEquals(1, Validation.escape(cycle).size());
  }
}
