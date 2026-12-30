package io.iridium4j.codegen.code;

import io.iridium4j.forgery.Forgery;
import io.iridium4j.forgery.SourceFile;
import io.iridium4j.forgery.expr.Expr;
import io.iridium4j.forgery.jodist.JodistBackend;
import io.iridium4j.forgery.model.TypeRef;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class LiteralsTest {

  private static final JodistBackend BACKEND = new JodistBackend();

  enum Mode {
    FAST, SAFE
  }

  record Inner(String label, Optional<Integer> limit) {
  }

  record Outer(Inner inner, Mode mode, List<String> tags) {
  }

  @Test
  void reifiesScalarsEnumsClassesCollectionsOptionalsReifiableAndRecords() {
    assertTrue(render(Literals.reify(null)).contains("return null;"));
    assertTrue(render(Literals.reify("abc")).contains("return \"abc\";"));
    assertTrue(render(Literals.reify(42L)).contains("return 42L;"));
    assertTrue(render(Literals.reify(true)).contains("return true;"));
    assertTrue(render(Literals.reify(String.class)).contains("return String.class;"));
    assertTrue(render(Literals.reify(TypeRef.of(Integer.class))).contains("return Integer.class;"));
    assertTrue(render(Literals.reify(Mode.FAST)).contains("return LiteralsTest.Mode.FAST;")
      || render(Literals.reify(Mode.FAST)).contains("Mode.FAST;"));
    assertTrue(render(Literals.reify(Optional.empty())).contains("return Optional.empty();"));
    assertTrue(render(Literals.reify(Optional.of(7))).contains("return Optional.of(7);"));
    assertTrue(render(Literals.reify(List.of("a", "b"))).contains("return List.of(\"a\", \"b\");"));
    assertTrue(render(Literals.reify(Set.of())).contains("return Set.of();"));

    final Reifiable custom = () -> Expr.template("$T.valueOf($L)", String.class, 99);
    assertTrue(render(Literals.reify(custom)).contains("return String.valueOf(99);"));

    final Outer record = new Outer(new Inner("demo", Optional.of(5)), Mode.SAFE, List.of("x"));
    final String renderedRecord = render(Literals.reify(record));
    assertTrue(renderedRecord.contains("Outer(new "), renderedRecord);
    assertTrue(renderedRecord.contains("Inner(\"demo\", Optional.of(5))"), renderedRecord);
    assertTrue(renderedRecord.contains("Mode.SAFE"), renderedRecord);
    assertTrue(renderedRecord.contains("List.of(\"x\")"), renderedRecord);

    final Map<String, Integer> largeMap = new LinkedHashMap<>();
    for (int i = 0; i < 12; i++) {
      largeMap.put("k" + i, i);
    }
    final String renderedLargeMap = render(Literals.reify(largeMap));
    assertTrue(renderedLargeMap.contains("Map.ofEntries("), renderedLargeMap);
    assertTrue(renderedLargeMap.contains("Map.entry(\"k11\", 11)"), renderedLargeMap);
  }

  @Test
  void rejectsUnsupportedObject() {
    assertThrows(IllegalArgumentException.class, () -> Literals.reify(new Object()));
  }

  private static String render(final Expr expr) {
    final SourceFile file = Forgery.file("app", f -> f.class_("Sample", c -> c
      .public_()
      .method("value", m -> m.public_().returns(Object.class).body(b -> b.return_(expr)))));
    return BACKEND.render(file);
  }
}
