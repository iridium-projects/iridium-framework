package io.iridium4j.serialization;

import java.lang.reflect.GenericArrayType;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.util.Arrays;
import java.util.Objects;
import java.util.StringJoiner;

/**
 * Factory helpers for constructing immutable {@link ParameterizedType} and
 * {@link GenericArrayType} descriptors whose {@link Object#equals(Object)},
 * {@link Object#hashCode()}, and {@link Object#toString()} match the JDK
 * reflection implementations.
 */
public final class GenericTypes {

  private GenericTypes() {
  }

  /**
   * Creates an immutable {@link ParameterizedType} for {@code raw} parameterized
   * with {@code args}.
   *
   * @param raw  the raw generic class
   * @param args the actual type arguments
   * @return an immutable {@link ParameterizedType}
   * @throws NullPointerException     if {@code raw}, {@code args}, or any element of {@code args} is null
   * @throws IllegalArgumentException if {@code args} is empty or its length does not match {@code raw}'s type parameters
   */
  public static ParameterizedType parameterized(final Class<?> raw, final Type... args) {
    Objects.requireNonNull(raw, "raw must not be null");
    Objects.requireNonNull(args, "args must not be null");
    if (args.length == 0) {
      throw new IllegalArgumentException("At least one type argument is required for " + raw.getName());
    }

    final int expected = raw.getTypeParameters().length;
    if (expected != args.length) {
      throw new IllegalArgumentException(
        "Type " + raw.getName() + " expects " + expected + " type argument(s), got " + args.length
      );
    }

    final Type[] copy = args.clone();
    for (int i = 0; i < copy.length; i++) {
      Objects.requireNonNull(copy[i], "type argument at index " + i + " must not be null");
    }

    return new ImmutableParameterizedType(raw.getDeclaringClass(), raw, copy);
  }

  /**
   * Creates an immutable {@link GenericArrayType} whose component type is
   * {@code component}.
   *
   * @param component the generic component type
   * @return an immutable {@link GenericArrayType}
   * @throws NullPointerException if {@code component} is null
   */
  public static GenericArrayType arrayOf(final Type component) {
    Objects.requireNonNull(component, "component must not be null");
    return new ImmutableGenericArrayType(component);
  }

  /**
   * Extracts the erased raw {@link Class} from a {@link Class},
   * {@link ParameterizedType}, or {@link GenericArrayType}.
   *
   * @param type the type to erase
   * @return the erased raw class
   * @throws IllegalArgumentException if {@code type} is null or unsupported
   */
  public static Class<?> rawType(final Type type) {
    if (type instanceof final Class<?> raw) {
      return raw;
    }

    if (type instanceof final ParameterizedType parameterized) {
      final Type raw = parameterized.getRawType();
      if (raw instanceof final Class<?> rawClass) {
        return rawClass;
      }
      throw new IllegalArgumentException("Unsupported parameterized raw type: " + raw);
    }

    if (type instanceof final GenericArrayType array) {
      final Class<?> component = rawType(array.getGenericComponentType());
      if (component == void.class) {
        throw new IllegalArgumentException("Cannot create array type for void");
      }
      return component.arrayType();
    }

    throw new IllegalArgumentException("Unsupported target type: " + type);
  }

  private static final class ImmutableParameterizedType implements ParameterizedType {

    private final Type ownerType;
    private final Class<?> rawType;
    private final Type[] typeArguments;

    private ImmutableParameterizedType(
      final Type ownerType,
      final Class<?> rawType,
      final Type[] typeArguments
    ) {
      this.ownerType = ownerType;
      this.rawType = rawType;
      this.typeArguments = typeArguments;
    }

    @Override
    public Type[] getActualTypeArguments() {
      return this.typeArguments.clone();
    }

    @Override
    public Type getRawType() {
      return this.rawType;
    }

    @Override
    public Type getOwnerType() {
      return this.ownerType;
    }

    @Override
    public boolean equals(final Object other) {
      if (this == other) {
        return true;
      }
      if (!(other instanceof final ParameterizedType that)) {
        return false;
      }
      return Objects.equals(this.ownerType, that.getOwnerType())
        && Objects.equals(this.rawType, that.getRawType())
        && Arrays.equals(this.typeArguments, that.getActualTypeArguments());
    }

    @Override
    public int hashCode() {
      return Arrays.hashCode(this.typeArguments)
        ^ Objects.hashCode(this.ownerType)
        ^ Objects.hashCode(this.rawType);
    }

    @Override
    public String toString() {
      final StringBuilder sb = new StringBuilder();
      if (this.ownerType != null) {
        sb.append(this.ownerType.getTypeName());
        sb.append('$');
        if (this.ownerType instanceof final ParameterizedType ownerParameterized) {
          final String ownerRawName = ((Class<?>) ownerParameterized.getRawType()).getName() + "$";
          sb.append(this.rawType.getName().replace(ownerRawName, ""));
        } else {
          sb.append(this.rawType.getSimpleName());
        }
      } else {
        sb.append(this.rawType.getName());
      }

      if (this.typeArguments.length > 0) {
        final StringJoiner sj = new StringJoiner(", ", "<", ">");
        for (final Type arg : this.typeArguments) {
          sj.add(arg.getTypeName());
        }
        sb.append(sj);
      }

      return sb.toString();
    }
  }

  private static final class ImmutableGenericArrayType implements GenericArrayType {

    private final Type componentType;

    private ImmutableGenericArrayType(final Type componentType) {
      this.componentType = componentType;
    }

    @Override
    public Type getGenericComponentType() {
      return this.componentType;
    }

    @Override
    public boolean equals(final Object other) {
      if (this == other) {
        return true;
      }
      if (!(other instanceof final GenericArrayType that)) {
        return false;
      }
      return Objects.equals(this.componentType, that.getGenericComponentType());
    }

    @Override
    public int hashCode() {
      return Objects.hashCode(this.componentType);
    }

    @Override
    public String toString() {
      return this.componentType.getTypeName() + "[]";
    }
  }
}
