package cc.asylum.iridium.web.support;

import cc.asylum.iridium.core.result.Result;
import cc.asylum.iridium.serialization.Serializable;
import cc.asylum.iridium.serialization.SerializationTarget;
import cc.asylum.iridium.serialization.SerializationType;
import cc.asylum.iridium.serialization.json.JsonMapper;

import java.lang.reflect.Array;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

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
    return serialize(target).map(value -> value.getBytes(StandardCharsets.UTF_8));
  }

  @Override
  public <T> Result<SerializationTarget<T>, Exception> deserialize(
      final String content,
      final SerializationType<T> type) {
    if (type.format() != Serializable.Format.JSON) {
      return Result.err(new IllegalArgumentException("unsupported format " + type.format()));
    }

    return Result.of(() -> type.wrap(coerce(new Parser(content).parse(), type.type())));
  }

  @Override
  public <T> Result<SerializationTarget<T>, Exception> deserializeBytes(
      final byte[] content,
      final SerializationType<T> type) {
    return deserialize(new String(content, StandardCharsets.UTF_8), type);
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

    throw new IllegalArgumentException("cannot convert JSON value to " + type.getName());
  }

  private static final class Parser {

    private final String text;
    private int index;

    private Parser(final String text) {
      this.text = text;
    }

    private Object parse() {
      final Object value = value();
      skipWhitespace();
      if (index != text.length()) {
        throw error("trailing content");
      }
      return value;
    }

    private Object value() {
      skipWhitespace();
      if (index >= text.length()) {
        throw error("unexpected end of input");
      }

      return switch (text.charAt(index)) {
        case '{' -> object();
        case '[' -> array();
        case '"' -> string();
        case 't' -> literal("true", Boolean.TRUE);
        case 'f' -> literal("false", Boolean.FALSE);
        case 'n' -> literal("null", null);
        default -> number();
      };
    }

    private Map<String, Object> object() {
      final Map<String, Object> map = new LinkedHashMap<>();
      index++;
      skipWhitespace();
      if (peek('}')) {
        index++;
        return map;
      }

      while (true) {
        skipWhitespace();
        final String key = string();
        skipWhitespace();
        expect(':');
        map.put(key, value());
        skipWhitespace();
        if (peek('}')) {
          index++;
          return map;
        }
        expect(',');
      }
    }

    private List<Object> array() {
      final List<Object> list = new ArrayList<>();
      index++;
      skipWhitespace();
      if (peek(']')) {
        index++;
        return list;
      }

      while (true) {
        list.add(value());
        skipWhitespace();
        if (peek(']')) {
          index++;
          return list;
        }
        expect(',');
      }
    }

    private String string() {
      expect('"');
      final StringBuilder text = new StringBuilder();
      while (index < this.text.length()) {
        final char character = this.text.charAt(index++);
        if (character == '"') {
          return text.toString();
        }

        if (character != '\\') {
          text.append(character);
          continue;
        }

        if (index >= this.text.length()) {
          throw error("unterminated escape");
        }

        final char escaped = this.text.charAt(index++);
        switch (escaped) {
          case '"' -> text.append('"');
          case '\\' -> text.append('\\');
          case '/' -> text.append('/');
          case 'b' -> text.append('\b');
          case 'f' -> text.append('\f');
          case 'n' -> text.append('\n');
          case 'r' -> text.append('\r');
          case 't' -> text.append('\t');
          case 'u' -> {
            if (index + 4 > this.text.length()) {
              throw error("invalid unicode escape");
            }
            text.append((char) Integer.parseInt(this.text.substring(index, index + 4), 16));
            index += 4;
          }
          default -> throw error("invalid escape");
        }
      }

      throw error("unterminated string");
    }

    private Object number() {
      final int start = index;
      while (index < text.length() && "-+.eE0123456789".indexOf(text.charAt(index)) >= 0) {
        index++;
      }

      final String number = text.substring(start, index);
      if (number.isEmpty()) {
        throw error("invalid value");
      }

      return number.contains(".") || number.contains("e") || number.contains("E")
          ? Double.valueOf(number)
          : Long.valueOf(number);
    }

    private Object literal(final String literal, final Object value) {
      if (!text.startsWith(literal, index)) {
        throw error("invalid literal");
      }
      index += literal.length();
      return value;
    }

    private void expect(final char character) {
      skipWhitespace();
      if (index >= text.length() || text.charAt(index) != character) {
        throw error("expected '" + character + "'");
      }
      index++;
    }

    private boolean peek(final char character) {
      return index < text.length() && text.charAt(index) == character;
    }

    private void skipWhitespace() {
      while (index < text.length() && Character.isWhitespace(text.charAt(index))) {
        index++;
      }
    }

    private IllegalArgumentException error(final String message) {
      return new IllegalArgumentException("Invalid JSON at " + index + ": " + message);
    }
  }
}
