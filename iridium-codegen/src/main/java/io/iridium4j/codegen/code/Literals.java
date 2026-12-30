package io.iridium4j.codegen.code;

import io.iridium4j.forgery.expr.Expr;
import io.iridium4j.forgery.model.TypeRef;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.RecordComponent;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Reifies compile-time Java values (scalars, enums, classes, {@link TypeRef}s,
 * {@link Optional}s, collections, {@link Reifiable} values, and Java records)
 * into Forgery {@link Expr} trees.
 */
public final class Literals {

  private Literals() {
  }

  /**
   * Converts a compile-time value into an equivalent generated Java expression.
   *
   * @param value the value to reify (may be {@code null})
   * @return Forgery expression reproducing {@code value} at runtime
   * @throws IllegalArgumentException if {@code value}'s type cannot be reified
   */
  public static Expr reify(final Object value) {
    return switch (value) {
      case null -> Expr.nil();
      case Expr expr -> expr;
      case Reifiable reifiable -> reifiable.toExpr();
      case Boolean bool -> Expr.lit(bool.booleanValue());
      case Byte number -> Expr.lit(number.intValue()).cast(byte.class);
      case Short number -> Expr.lit(number.intValue()).cast(short.class);
      case Integer number -> Expr.lit(number.intValue());
      case Long number -> Expr.lit(number.longValue());
      case Float number -> Expr.lit(number.floatValue());
      case Double number -> Expr.lit(number.doubleValue());
      case Character ch -> Expr.lit(ch.charValue());
      case String text -> Expr.lit(text);
      case Enum<?> constant -> Expr.staticField(constant.getDeclaringClass(), constant.name());
      case Class<?> clazz -> Expr.classLit(clazz);
      case TypeRef typeRef -> Expr.classLit(typeRef);
      case Optional<?> optional -> reifyOptional(optional);
      case List<?> list -> reifyList(list);
      case Set<?> set -> reifySet(set);
      case Map<?, ?> map -> reifyMap(map);
      default -> {
        if (value.getClass().isRecord()) {
          yield reifyRecord(value);
        }
        throw new IllegalArgumentException("Cannot reify value of type " + value.getClass().getName());
      }
    };
  }

  private static Expr reifyOptional(final Optional<?> optional) {
    if (optional.isEmpty()) {
      return Expr.invokeStatic(Optional.class, "empty");
    }
    return Expr.invokeStatic(Optional.class, "of", reify(optional.get()));
  }

  private static Expr reifyList(final List<?> list) {
    if (list.isEmpty()) {
      return Expr.invokeStatic(List.class, "of");
    }
    boolean containsNull = false;
    final Expr[] elements = new Expr[list.size()];
    for (int i = 0; i < list.size(); i++) {
      final Object element = list.get(i);
      if (element == null) {
        containsNull = true;
      }
      elements[i] = reify(element);
    }
    return containsNull
      ? Expr.invokeStatic(Arrays.class, "asList", elements)
      : Expr.invokeStatic(List.class, "of", elements);
  }

  private static Expr reifySet(final Set<?> set) {
    if (set.isEmpty()) {
      return Expr.invokeStatic(Set.class, "of");
    }
    final List<Expr> elements = new ArrayList<>(set.size());
    for (final Object element : set) {
      elements.add(reify(element));
    }
    return Exprs.invokeStatic(Set.class, "of", elements);
  }

  private static Expr reifyMap(final Map<?, ?> map) {
    if (map.isEmpty()) {
      return Expr.invokeStatic(Map.class, "of");
    }
    if (map.size() <= 10) {
      final List<Expr> args = new ArrayList<>(map.size() * 2);
      for (final Map.Entry<?, ?> entry : map.entrySet()) {
        args.add(reify(entry.getKey()));
        args.add(reify(entry.getValue()));
      }
      return Exprs.invokeStatic(Map.class, "of", args);
    }

    final List<Expr> entries = new ArrayList<>(map.size());
    for (final Map.Entry<?, ?> entry : map.entrySet()) {
      entries.add(Expr.invokeStatic(Map.class, "entry", reify(entry.getKey()), reify(entry.getValue())));
    }
    return Exprs.invokeStatic(Map.class, "ofEntries", entries);
  }

  private static Expr reifyRecord(final Object record) {
    final Class<?> recordType = record.getClass();
    final RecordComponent[] components = recordType.getRecordComponents();
    final Expr[] args = new Expr[components.length];
    for (int i = 0; i < components.length; i++) {
      final Method accessor = components[i].getAccessor();
      try {
        accessor.trySetAccessible();
        args[i] = reify(accessor.invoke(record));
      } catch (final IllegalAccessException | InvocationTargetException failure) {
        throw new IllegalStateException(
          "Failed to read record component '" + components[i].getName() + "' on " + recordType.getName(),
          failure
        );
      }
    }
    return Expr.new_(recordType, args);
  }
}
