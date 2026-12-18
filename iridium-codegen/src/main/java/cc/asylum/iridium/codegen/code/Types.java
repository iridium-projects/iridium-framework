package cc.asylum.iridium.codegen.code;

import cc.asylum.forgery.model.TypeRef;

import javax.lang.model.element.Element;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.ArrayType;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.type.TypeVariable;
import javax.lang.model.type.WildcardType;
import java.util.List;

/**
 * Factory helpers that adapt annotation-processing types to {@link TypeRef}
 * values.
 *
 * <p>All methods are stateless; the class is a static utility holder and is not
 * intended for instantiation.
 */
public final class Types {

  private Types() {
  }

  /**
   * Adapts a {@link Class} to a type reference.
   *
   * @param type the class
   * @return the type reference
   */
  public static TypeRef of(final Class<?> type) {
    return TypeRef.of(type);
  }

  /**
   * Adapts a type element to a type reference using its qualified name.
   *
   * @param type the type element
   * @return the type reference
   */
  public static TypeRef of(final TypeElement type) {
    return TypeRef.of(type.getQualifiedName().toString());
  }

  /**
   * Adapts a {@link TypeMirror} to a type reference.
   *
   * <p>Primitives, arrays, declared types, type variables and wildcards are
   * translated structurally; other kinds fall back to their string form.
   *
   * @param type the mirror to adapt
   * @return the type reference
   */
  public static TypeRef of(final TypeMirror type) {
    return switch (type.getKind()) {
      case BOOLEAN -> TypeRef.BOOLEAN;
      case BYTE -> TypeRef.BYTE;
      case SHORT -> TypeRef.SHORT;
      case INT -> TypeRef.INT;
      case LONG -> TypeRef.LONG;
      case CHAR -> TypeRef.CHAR;
      case FLOAT -> TypeRef.FLOAT;
      case DOUBLE -> TypeRef.DOUBLE;
      case VOID -> TypeRef.VOID;
      case ARRAY -> of(((ArrayType) type).getComponentType()).array();
      case DECLARED -> declared((DeclaredType) type);
      case TYPEVAR -> TypeRef.typeVar(((TypeVariable) type).asElement().getSimpleName().toString());
      case WILDCARD -> wildcard((WildcardType) type);
      default -> TypeRef.of(type.toString());
    };
  }

  /**
   * Adapts a {@link TypeMirror} to a raw (erased) type reference suitable for
   * class literals.
   *
   * @param type the mirror to adapt
   * @return the raw type reference
   */
  public static TypeRef raw(final TypeMirror type) {
    if (type instanceof final DeclaredType declared) {
      final Element element = declared.asElement();
      return element instanceof final TypeElement typeElement
        ? of(typeElement)
        : TypeRef.of(declared.toString());
    }
    return of(type);
  }

  /**
   * Builds a type reference from a package name and simple name.
   *
   * @param packageName the package, or {@code null}/empty for the default
   *     package
   * @param simpleName the simple type name
   * @return the type reference
   */
  public static TypeRef of(final String packageName, final String simpleName) {
    if (packageName == null || packageName.isEmpty()) {
      return TypeRef.of(simpleName);
    }
    return TypeRef.of(packageName + "." + simpleName);
  }

  /**
   * Builds a type reference from a canonical name.
   *
   * @param canonicalName the fully qualified type name
   * @return the type reference
   */
  public static TypeRef of(final String canonicalName) {
    return TypeRef.of(canonicalName);
  }

  /**
   * Creates a parameterized type reference from a raw class.
   *
   * @param raw the raw type
   * @param arguments the type arguments
   * @return the parameterized type reference
   */
  public static TypeRef parameterized(final Class<?> raw, final TypeRef... arguments) {
    return TypeRef.parameterized(raw, arguments);
  }

  /**
   * Creates a parameterized type reference from a raw type reference.
   *
   * @param raw the raw type
   * @param arguments the type arguments
   * @return the parameterized type reference
   */
  public static TypeRef parameterized(final TypeRef raw, final TypeRef... arguments) {
    return TypeRef.parameterized(raw, arguments);
  }

  /**
   * Creates a {@link java.util.List} type reference for the given element type.
   *
   * @param element the list element type
   * @return the list type reference
   */
  public static TypeRef list(final TypeRef element) {
    return TypeRef.parameterized(List.class, element);
  }

  /**
   * Creates a {@link java.util.Optional} type reference for the given value
   * type.
   *
   * @param element the optional value type
   * @return the optional type reference
   */
  public static TypeRef optional(final TypeRef element) {
    return TypeRef.parameterized(java.util.Optional.class, element);
  }

  /**
   * Creates an upper-bounded wildcard type reference.
   *
   * @param bound the upper bound
   * @return the wildcard type reference
   */
  public static TypeRef wildcardExtends(final TypeRef bound) {
    return TypeRef.wildcardExtends(bound);
  }

  private static TypeRef declared(final DeclaredType type) {
    final Element element = type.asElement();
    final TypeRef raw = element instanceof final TypeElement typeElement
      ? of(typeElement)
      : TypeRef.of(type.toString());

    if (type.getTypeArguments().isEmpty()) {
      return raw;
    }

    final TypeRef[] arguments = type.getTypeArguments().stream().map(Types::of).toArray(TypeRef[]::new);
    return TypeRef.parameterized(raw, arguments);
  }

  private static TypeRef wildcard(final WildcardType type) {
    if (type.getExtendsBound() != null) {
      return TypeRef.wildcardExtends(of(type.getExtendsBound()));
    }
    if (type.getSuperBound() != null) {
      return TypeRef.wildcardSuper(of(type.getSuperBound()));
    }
    return TypeRef.wildcard();
  }
}
