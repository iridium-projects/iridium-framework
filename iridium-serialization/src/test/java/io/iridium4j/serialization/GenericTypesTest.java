package io.iridium4j.serialization;

import io.iridium4j.core.result.Result;
import org.junit.jupiter.api.Test;

import java.lang.reflect.GenericArrayType;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

final class GenericTypesTest {

  @SuppressWarnings("unused")
  private List<String> stringListField;
  @SuppressWarnings("unused")
  private Map<String, List<Integer>> nestedMapField;
  @SuppressWarnings("unused")
  private Map.Entry<String, Integer> mapEntryField;
  @SuppressWarnings("unused")
  private List<String>[] genericArrayField;

  @Test
  void parameterizedTypeMatchesJdkEqualsHashCodeAndToString() throws Exception {
    final Type jdkList = GenericTypesTest.class.getDeclaredField("stringListField").getGenericType();
    final ParameterizedType customList = GenericTypes.parameterized(List.class, String.class);

    assertEquals(jdkList, customList);
    assertEquals(customList, jdkList);
    assertEquals(jdkList.hashCode(), customList.hashCode());
    assertEquals(jdkList.toString(), customList.toString());

    final Type jdkMap = GenericTypesTest.class.getDeclaredField("nestedMapField").getGenericType();
    final ParameterizedType customMap = GenericTypes.parameterized(
      Map.class,
      String.class,
      GenericTypes.parameterized(List.class, Integer.class)
    );
    assertEquals(jdkMap, customMap);
    assertEquals(customMap, jdkMap);
    assertEquals(jdkMap.hashCode(), customMap.hashCode());
    assertEquals(jdkMap.toString(), customMap.toString());

    final Type jdkEntry = GenericTypesTest.class.getDeclaredField("mapEntryField").getGenericType();
    final ParameterizedType customEntry = GenericTypes.parameterized(Map.Entry.class, String.class, Integer.class);
    assertEquals(jdkEntry, customEntry);
    assertEquals(customEntry, jdkEntry);
    assertEquals(jdkEntry.hashCode(), customEntry.hashCode());
    assertEquals(jdkEntry.toString(), customEntry.toString());

    assertNotEquals(customList, customMap);
  }

  @Test
  void parameterizedTypeIsImmutableAndValidatesArguments() {
    final Type[] args = new Type[] { String.class };
    final ParameterizedType type = GenericTypes.parameterized(List.class, args);
    args[0] = Integer.class;
    assertArrayEquals(new Type[] { String.class }, type.getActualTypeArguments());

    final Type[] returned = type.getActualTypeArguments();
    returned[0] = Double.class;
    assertArrayEquals(new Type[] { String.class }, type.getActualTypeArguments());

    assertThrows(NullPointerException.class, () -> GenericTypes.parameterized(null, String.class));
    assertThrows(NullPointerException.class, () -> GenericTypes.parameterized(List.class, (Type[]) null));
    assertThrows(NullPointerException.class, () -> GenericTypes.parameterized(List.class, (Type) null));
    assertThrows(IllegalArgumentException.class, () -> GenericTypes.parameterized(List.class));
    assertThrows(IllegalArgumentException.class, () -> GenericTypes.parameterized(Map.class, String.class));
    assertThrows(IllegalArgumentException.class, () -> GenericTypes.parameterized(String.class, Integer.class));
  }

  @Test
  void genericArrayTypeMatchesJdkEqualsHashCodeAndToString() throws Exception {
    final Type jdkArray = GenericTypesTest.class.getDeclaredField("genericArrayField").getGenericType();
    final GenericArrayType customArray = GenericTypes.arrayOf(GenericTypes.parameterized(List.class, String.class));

    assertEquals(jdkArray, customArray);
    assertEquals(customArray, jdkArray);
    assertEquals(jdkArray.hashCode(), customArray.hashCode());
    assertEquals(jdkArray.toString(), customArray.toString());
    assertThrows(NullPointerException.class, () -> GenericTypes.arrayOf(null));
  }

  @Test
  void extractsRawTypesAndDelegatesGenericObjectMapperOverloads() {
    final ParameterizedType listOfString = GenericTypes.parameterized(List.class, String.class);
    final GenericArrayType arrayOfList = GenericTypes.arrayOf(listOfString);

    assertSame(String.class, GenericTypes.rawType(String.class));
    assertSame(List.class, GenericTypes.rawType(listOfString));
    assertSame(List[].class, GenericTypes.rawType(arrayOfList));
    assertThrows(IllegalArgumentException.class, () -> GenericTypes.rawType(null));
    assertThrows(IllegalArgumentException.class, () -> GenericTypes.rawType(GenericTypes.arrayOf(void.class)));

    final SerializationType<String> simpleToken = SerializationType.of(
      String.class,
      Serializable.Format.JSON,
      value -> new ValueTarget<>(String.class, value, Serializable.Format.JSON)
    );
    assertSame(String.class, simpleToken.type());
    assertSame(String.class, simpleToken.genericType());

    final AtomicReference<SerializationType<?>> captured = new AtomicReference<>();
    final ObjectMapper mapper = new ObjectMapper() {
      @Override
      public Serializable.Format format() {
        return Serializable.Format.JSON;
      }

      @Override
      public <T> Result<String, Exception> serialize(final SerializationTarget<T> target) {
        return Result.ok("");
      }

      @Override
      public <T> Result<byte[], Exception> serializeBytes(final SerializationTarget<T> target) {
        return Result.ok(new byte[0]);
      }

      @Override
      @SuppressWarnings("unchecked")
      public <T> Result<SerializationTarget<T>, Exception> deserialize(
        final String content,
        final SerializationType<T> type
      ) {
        captured.set(type);
        final Object value = type.type().isArray() ? new List<?>[] { List.of(content) } : List.of(content);
        return Result.ok(type.wrap((T) value));
      }

      @Override
      @SuppressWarnings("unchecked")
      public <T> Result<SerializationTarget<T>, Exception> deserializeBytes(
        final byte[] content,
        final SerializationType<T> type
      ) {
        captured.set(type);
        return Result.ok(type.wrap((T) List.of(new String(content, StandardCharsets.UTF_8))));
      }
    };

    final Result<List<String>, Exception> fromString = mapper.deserialize("hello", (Type) listOfString);
    assertEquals(List.of("hello"), fromString.unwrap());
    assertSame(List.class, captured.get().type());
    assertEquals(listOfString, captured.get().genericType());
    assertSame(Serializable.Format.JSON, captured.get().format());

    final Result<List<String>, Exception> fromBytes = mapper.deserializeBytes(
      "world".getBytes(StandardCharsets.UTF_8),
      (Type) listOfString
    );
    assertEquals(List.of("world"), fromBytes.unwrap());
    assertEquals(listOfString, captured.get().genericType());

    final Result<List<String>, Exception> fromBytesAlias = mapper.deserialize(
      "alias".getBytes(StandardCharsets.UTF_8),
      (Type) listOfString
    );
    assertEquals(List.of("alias"), fromBytesAlias.unwrap());
    assertEquals(listOfString, captured.get().genericType());

    final Result<List<String>[], Exception> fromArray = mapper.deserialize("arr", (Type) arrayOfList);
    assertSame(List[].class, captured.get().type());
    assertEquals(arrayOfList, captured.get().genericType());
    assertSame(Serializable.Format.JSON, fromArray.map(_ -> Serializable.Format.JSON).unwrap());
  }
}
