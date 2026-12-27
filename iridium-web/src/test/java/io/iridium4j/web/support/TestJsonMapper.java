package io.iridium4j.web.support;

import io.iridium4j.core.result.Result;
import io.iridium4j.serialization.GenericTypes;
import io.iridium4j.serialization.Serializable;
import io.iridium4j.serialization.SerializationTarget;
import io.iridium4j.serialization.SerializationType;
import io.iridium4j.serialization.json.JsonMapper;

import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.GenericArrayType;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Minimal JSON mapper used by the framework tests. The real JSON support lives
 * in the iridium-json-avaje component; the framework only needs enough
 * behaviour here to exercise its own serialization seams.
 */
public final class TestJsonMapper implements JsonMapper {

  @Override
  public <T> Result<String, Exception> serialize(final SerializationTarget<T> target) {
    if (target.format() != Serializable.Format.JSON) {
      return Result.err(new IllegalArgumentException("unsupported format " + target.format()));
    }

    return Result.of(() -> write(target.value()));
  }

  @Override
  public <T> Result<byte[], Exception> serializeBytes(final SerializationTarget<T> target) {
    return this.serialize(target).map(value -> value.getBytes(StandardCharsets.UTF_8));
  }

  @Override
  @SuppressWarnings("unchecked")
  public <T> Result<SerializationTarget<T>, Exception> deserialize(
    final String content,
    final SerializationType<T> type
  ) {
    if (type.format() != Serializable.Format.JSON) {
      return Result.err(new IllegalArgumentException("unsupported format " + type.format()));
    }

    return Result.of(() -> type.wrap((T) coerceType(new Parser(content).parse(), type.genericType())));
  }

  @Override
  public <T> Result<SerializationTarget<T>, Exception> deserializeBytes(
    final byte[] content,
    final SerializationType<T> type
  ) {
    return this.deserialize(new String(content, StandardCharsets.UTF_8), type);
  }

  private static String write(final Object value) {
    if (value == null) {
      return "null";
    }

    if (value instanceof final CharSequence text) {
      return quote(text.toString());
    }

    if (value instanceof final Boolean bool) {
      return bool.toString();
    }

    if (value instanceof final Number number) {
      return number.toString();
    }

    if (value instanceof final Map<?, ?> map) {
      final StringBuilder json = new StringBuilder("{");
      boolean first = true;
      for (final Map.Entry<?, ?> entry : map.entrySet()) {
        if (!first) {
          json.append(',');
        }
        first = false;
        json.append(quote(String.valueOf(entry.getKey()))).append(':').append(write(entry.getValue()));
      }
      return json.append('}').toString();
    }

    if (value instanceof final Iterable<?> iterable) {
      final StringBuilder json = new StringBuilder("[");
      boolean first = true;
      for (final Object item : iterable) {
        if (!first) {
          json.append(',');
        }
        first = false;
        json.append(write(item));
      }
      return json.append(']').toString();
    }

    if (value.getClass().isArray()) {
      final StringBuilder json = new StringBuilder("[");
      final int length = Array.getLength(value);
      for (int i = 0; i < length; i++) {
        if (i > 0) {
          json.append(',');
        }
        json.append(write(Array.get(value, i)));
      }
      return json.append(']').toString();
    }

    if (value.getClass().isRecord()) {
      final StringBuilder json = new StringBuilder("{");
      final RecordComponent[] components = value.getClass().getRecordComponents();
      for (int i = 0; i < components.length; i++) {
        if (i > 0) {
          json.append(',');
        }
        try {
          json.append(quote(components[i].getName()))
            .append(':')
            .append(write(components[i].getAccessor().invoke(value)));
        } catch (final ReflectiveOperationException failure) {
          throw new IllegalStateException(failure);
        }
      }
      return json.append('}').toString();
    }

    return quote(String.valueOf(value));
  }

  private static String quote(final String value) {
    final StringBuilder json = new StringBuilder("\"");
    for (int i = 0; i < value.length(); i++) {
      final char character = value.charAt(i);
      switch (character) {
        case '"' -> json.append("\\\"");
        case '\\' -> json.append("\\\\");
        case '\b' -> json.append("\\b");
        case '\f' -> json.append("\\f");
        case '\n' -> json.append("\\n");
        case '\r' -> json.append("\\r");
        case '\t' -> json.append("\\t");
        default -> json.append(character);
      }
    }
    return json.append('"').toString();
  }

  private static Object coerceType(final Object value, final Type targetType) {
    if (value == null) {
      return null;
    }

    if (targetType instanceof final ParameterizedType parameterized) {
      final Class<?> raw = GenericTypes.rawType(parameterized);
      final Type[] typeArgs = parameterized.getActualTypeArguments();
      if (List.class.isAssignableFrom(raw) || Collection.class == raw) {
        if (!(value instanceof final List<?> list)) {
          throw new IllegalArgumentException("expected JSON array for " + parameterized);
        }
        final List<Object> result = new ArrayList<>(list.size());
        for (final Object item : list) {
          result.add(coerceType(item, typeArgs[0]));
        }
        return result;
      }

      if (Set.class.isAssignableFrom(raw)) {
        if (!(value instanceof final List<?> list)) {
          throw new IllegalArgumentException("expected JSON array for " + parameterized);
        }
        final Set<Object> result = new LinkedHashSet<>(list.size());
        for (final Object item : list) {
          result.add(coerceType(item, typeArgs[0]));
        }
        return result;
      }

      if (Map.class.isAssignableFrom(raw)) {
        if (!(value instanceof final Map<?, ?> map)) {
          throw new IllegalArgumentException("expected JSON object for " + parameterized);
        }
        final Map<Object, Object> result = new LinkedHashMap<>(map.size());
        for (final Map.Entry<?, ?> entry : map.entrySet()) {
          result.put(coerceType(entry.getKey(), typeArgs[0]), coerceType(entry.getValue(), typeArgs[1]));
        }
        return result;
      }

      return coerce(value, raw);
    }

    if (targetType instanceof final GenericArrayType genericArray) {
      if (!(value instanceof final List<?> list)) {
        throw new IllegalArgumentException("expected JSON array for " + genericArray);
      }
      final Class<?> componentRaw = GenericTypes.rawType(genericArray.getGenericComponentType());
      final Object array = Array.newInstance(componentRaw, list.size());
      for (int i = 0; i < list.size(); i++) {
        Array.set(array, i, coerceType(list.get(i), genericArray.getGenericComponentType()));
      }
      return array;
    }

    return coerce(value, GenericTypes.rawType(targetType));
  }

  @SuppressWarnings("unchecked")
  private static <T> T coerce(final Object value, final Class<T> type) {
    if (value == null) {
      return null;
    }

    if (type == Object.class || type.isInstance(value)) {
      return (T) value;
    }

    if (type == String.class) {
      return (T) String.valueOf(value);
    }

    if (type == Integer.class || type == int.class) {
      return (T) Integer.valueOf(((Number) value).intValue());
    }

    if (type == Long.class || type == long.class) {
      return (T) Long.valueOf(((Number) value).longValue());
    }

    if (type == Double.class || type == double.class) {
      return (T) Double.valueOf(((Number) value).doubleValue());
    }

    if (type == Boolean.class || type == boolean.class) {
      return (T) value;
    }

    if (type.isArray() && value instanceof final List<?> list) {
      final Class<?> component = type.getComponentType();
      final Object array = Array.newInstance(component, list.size());
      for (int i = 0; i < list.size(); i++) {
        Array.set(array, i, coerce(list.get(i), component));
      }
      return (T) array;
    }

    if (type.isRecord() && value instanceof final Map<?, ?> map) {
      try {
        final RecordComponent[] components = type.getRecordComponents();
        final Class<?>[] paramTypes = new Class<?>[components.length];
        final Object[] args = new Object[components.length];
        for (int i = 0; i < components.length; i++) {
          paramTypes[i] = components[i].getType();
          args[i] = coerceType(map.get(components[i].getName()), components[i].getGenericType());
        }
        final Constructor<T> ctor = type.getDeclaredConstructor(paramTypes);
        ctor.setAccessible(true);
        return ctor.newInstance(args);
      } catch (final ReflectiveOperationException failure) {
        throw new IllegalArgumentException("cannot instantiate record " + type.getName(), failure);
      }
    }

    throw new IllegalArgumentException("cannot convert JSON value to " + type.getName());
  }

  private static final class Parser {

    private final String text;
    private int index;

    private Parser(final String text) {
      this.text = text;
    }

    private Object parse() {
      final Object value = this.value();
      this.skipWhitespace();
      if (this.index != this.text.length()) {
        throw this.error("trailing content");
      }
      return value;
    }

    private Object value() {
      this.skipWhitespace();
      if (this.index >= this.text.length()) {
        throw this.error("unexpected end of input");
      }

      return switch (this.text.charAt(this.index)) {
        case '{' -> this.object();
        case '[' -> this.array();
        case '"' -> this.string();
        case 't' -> this.literal("true", Boolean.TRUE);
        case 'f' -> this.literal("false", Boolean.FALSE);
        case 'n' -> this.literal("null", null);
        default -> this.number();
      };
    }

    private Map<String, Object> object() {
      final Map<String, Object> map = new LinkedHashMap<>();
      this.index++;
      this.skipWhitespace();
      if (this.peek('}')) {
        this.index++;
        return map;
      }

      while (true) {
        this.skipWhitespace();
        final String key = this.string();
        this.skipWhitespace();
        this.expect(':');
        map.put(key, this.value());
        this.skipWhitespace();
        if (this.peek('}')) {
          this.index++;
          return map;
        }
        this.expect(',');
      }
    }

    private List<Object> array() {
      final List<Object> list = new ArrayList<>();
      this.index++;
      this.skipWhitespace();
      if (this.peek(']')) {
        this.index++;
        return list;
      }

      while (true) {
        list.add(this.value());
        this.skipWhitespace();
        if (this.peek(']')) {
          this.index++;
          return list;
        }
        this.expect(',');
      }
    }

    private String string() {
      this.expect('"');
      final StringBuilder out = new StringBuilder();
      while (this.index < this.text.length()) {
        final char character = this.text.charAt(this.index++);
        if (character == '"') {
          return out.toString();
        }

        if (character != '\\') {
          out.append(character);
          continue;
        }

        if (this.index >= this.text.length()) {
          throw this.error("unterminated escape");
        }

        final char escaped = this.text.charAt(this.index++);
        switch (escaped) {
          case '"' -> out.append('"');
          case '\\' -> out.append('\\');
          case '/' -> out.append('/');
          case 'b' -> out.append('\b');
          case 'f' -> out.append('\f');
          case 'n' -> out.append('\n');
          case 'r' -> out.append('\r');
          case 't' -> out.append('\t');
          case 'u' -> {
            if (this.index + 4 > this.text.length()) {
              throw this.error("invalid unicode escape");
            }
            out.append((char) Integer.parseInt(this.text.substring(this.index, this.index + 4), 16));
            this.index += 4;
          }
          default -> throw this.error("invalid escape");
        }
      }

      throw this.error("unterminated string");
    }

    private Object number() {
      final int start = this.index;
      while (this.index < this.text.length() && "-+.eE0123456789".indexOf(this.text.charAt(this.index)) >= 0) {
        this.index++;
      }

      final String number = this.text.substring(start, this.index);
      if (number.isEmpty()) {
        throw this.error("invalid value");
      }

      return number.contains(".") || number.contains("e") || number.contains("E")
        ? Double.valueOf(number)
        : Long.valueOf(number);
    }

    private Object literal(final String literal, final Object value) {
      if (!this.text.startsWith(literal, this.index)) {
        throw this.error("invalid literal");
      }
      this.index += literal.length();
      return value;
    }

    private void expect(final char character) {
      this.skipWhitespace();
      if (this.index >= this.text.length() || this.text.charAt(this.index) != character) {
        throw this.error("expected '" + character + "'");
      }
      this.index++;
    }

    private boolean peek(final char character) {
      return this.index < this.text.length() && this.text.charAt(this.index) == character;
    }

    private void skipWhitespace() {
      while (this.index < this.text.length() && Character.isWhitespace(this.text.charAt(this.index))) {
        this.index++;
      }
    }

    private IllegalArgumentException error(final String message) {
      return new IllegalArgumentException("Invalid JSON at " + this.index + ": " + message);
    }
  }
}
