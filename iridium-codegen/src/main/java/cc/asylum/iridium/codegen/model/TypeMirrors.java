package cc.asylum.iridium.codegen.model;

import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeMirror;
import java.util.List;
import java.util.Optional;

/**
 * Utility helpers for inspecting {@link TypeMirror} values during annotation
 * processing.
 *
 * <p>All methods are stateless; the class is a static utility holder.
 */
public final class TypeMirrors {

  private TypeMirrors() {
  }

  /**
   * Reports whether a type is assignable to a target class.
   *
   * @param types the type utilities
   * @param elements the element utilities
   * @param type the source type
   * @param target the target class
   * @return {@code true} if the source is assignable to the target
   */
  public static boolean isAssignable(
    final javax.lang.model.util.Types types,
    final javax.lang.model.util.Elements elements,
    final TypeMirror type,
    final Class<?> target
  ) {
    return isAssignable(types, elements, type, target.getCanonicalName());
  }

  /**
   * Reports whether a type is assignable to a named target type.
   *
   * @param types the type utilities
   * @param elements the element utilities
   * @param type the source type
   * @param fqcn the target type's qualified name
   * @return {@code true} if the source is assignable to the target, or
   *     {@code false} if the target cannot be resolved
   */
  public static boolean isAssignable(
    final javax.lang.model.util.Types types,
    final javax.lang.model.util.Elements elements,
    final TypeMirror type,
    final String fqcn
  ) {
    final TypeElement target = elements.getTypeElement(fqcn);
    return target != null && types.isAssignable(type, target.asType());
  }

  /**
   * Reports whether a type is the same as a target class.
   *
   * @param types the type utilities
   * @param elements the element utilities
   * @param type the source type
   * @param target the target class
   * @return {@code true} if the types are identical
   */
  public static boolean isSame(
    final javax.lang.model.util.Types types,
    final javax.lang.model.util.Elements elements,
    final TypeMirror type,
    final Class<?> target
  ) {
    return isSame(types, elements, type, target.getCanonicalName());
  }

  /**
   * Reports whether a type is the same as a named target type.
   *
   * @param types the type utilities
   * @param elements the element utilities
   * @param type the source type
   * @param fqcn the target type's qualified name
   * @return {@code true} if the types are identical, or {@code false} if the
   *     target cannot be resolved
   */
  public static boolean isSame(
    final javax.lang.model.util.Types types,
    final javax.lang.model.util.Elements elements,
    final TypeMirror type,
    final String fqcn
  ) {
    final TypeElement target = elements.getTypeElement(fqcn);
    return target != null && types.isSameType(type, target.asType());
  }

  /**
   * Resolves the type element backing a type mirror.
   *
   * @param types the type utilities
   * @param type the mirror to resolve
   * @return the backing type element, or empty if there is none
   */
  public static Optional<TypeElement> asTypeElement(
    final javax.lang.model.util.Types types,
    final TypeMirror type
  ) {
    final Element element = types.asElement(type);
    return element instanceof final TypeElement typeElement
      ? Optional.of(typeElement)
      : Optional.empty();
  }

  /**
   * Returns the qualified name of a type, falling back to its string form.
   *
   * @param types the type utilities
   * @param type the mirror to name
   * @return the qualified name, or {@code type.toString()} if unresolved
   */
  public static String qualified(final javax.lang.model.util.Types types, final TypeMirror type) {
    return asTypeElement(types, type)
      .map(element -> element.getQualifiedName().toString())
      .orElse(type.toString());
  }

  /**
   * Maps a primitive type name to its boxed wrapper's qualified name.
   *
   * @param name the type name
   * @return the wrapper name, or the input unchanged if it is not primitive
   */
  public static String boxed(final String name) {
    return switch (name) {
      case "boolean" -> "java.lang.Boolean";
      case "byte" -> "java.lang.Byte";
      case "short" -> "java.lang.Short";
      case "int" -> "java.lang.Integer";
      case "long" -> "java.lang.Long";
      case "float" -> "java.lang.Float";
      case "double" -> "java.lang.Double";
      case "char" -> "java.lang.Character";
      default -> name;
    };
  }

  /**
   * Returns the boxed wrapper name for a type mirror, or its qualified name
   * when it is not primitive.
   *
   * @param types the type utilities
   * @param type the mirror to box
   * @return the wrapper or qualified name
   */
  public static String boxed(final javax.lang.model.util.Types types, final TypeMirror type) {
    return switch (type.getKind()) {
      case BOOLEAN -> "java.lang.Boolean";
      case BYTE -> "java.lang.Byte";
      case SHORT -> "java.lang.Short";
      case INT -> "java.lang.Integer";
      case LONG -> "java.lang.Long";
      case FLOAT -> "java.lang.Float";
      case DOUBLE -> "java.lang.Double";
      case CHAR -> "java.lang.Character";
      default -> qualified(types, type);
    };
  }

  /**
   * Reports whether a type is {@link String} or {@link CharSequence}.
   *
   * @param types the type utilities
   * @param type the mirror to test
   * @return {@code true} if the type is string-like
   */
  public static boolean isString(final javax.lang.model.util.Types types, final TypeMirror type) {
    final String name = qualified(types, type);
    return "java.lang.String".equals(name) || "java.lang.CharSequence".equals(name);
  }

  /**
   * Reports whether a type is an enum.
   *
   * @param types the type utilities
   * @param type the mirror to test
   * @return {@code true} if the type is an enum
   */
  public static boolean isEnum(final javax.lang.model.util.Types types, final TypeMirror type) {
    return asTypeElement(types, type)
      .filter(element -> element.getKind() == ElementKind.ENUM)
      .isPresent();
  }

  /**
   * Extracts the value type of a {@link java.util.Optional} type.
   *
   * @param types the type utilities
   * @param type the type to inspect
   * @return the optional's value type, or empty if the type is not a
   *     parameterized optional
   */
  public static Optional<TypeMirror> optionalValue(
    final javax.lang.model.util.Types types,
    final TypeMirror type
  ) {
    if (!(type instanceof final DeclaredType declared)
      || !"java.util.Optional".contentEquals(asTypeElement(types, type)
      .map(element -> element.getQualifiedName().toString())
      .orElse(""))) {
      return Optional.empty();
    }

    final List<? extends TypeMirror> arguments = declared.getTypeArguments();
    return arguments.isEmpty() ? Optional.empty() : Optional.of(arguments.get(0));
  }
}
