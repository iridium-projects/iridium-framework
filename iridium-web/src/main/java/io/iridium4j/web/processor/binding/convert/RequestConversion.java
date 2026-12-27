package io.iridium4j.web.processor.binding.convert;

import io.iridium4j.codegen.code.Exprs;
import io.iridium4j.codegen.code.Types;
import io.iridium4j.codegen.model.TypeMirrors;
import io.iridium4j.core.annotation.Internal;
import io.iridium4j.forgery.expr.Expr;
import io.iridium4j.serialization.GenericTypes;
import io.iridium4j.serialization.Serializers;
import io.iridium4j.web.controller.Parameters;

import javax.lang.model.type.ArrayType;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.type.TypeVariable;
import javax.lang.model.type.WildcardType;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.OffsetTime;
import java.time.Period;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Builds expressions that convert raw request values into controller parameter
 * types.
 */
@Internal
public final class RequestConversion {

  private final javax.lang.model.util.Types types;

  /**
   * Creates a conversion strategy.
   *
   * @param types the annotation-processing type utilities
   */
  public RequestConversion(final javax.lang.model.util.Types types) {
    this.types = types;
  }

  /**
   * Reports whether a request body of {@code type} is deserialized as JSON and
   * therefore requires a JSON {@code Content-Type} header.
   *
   * <p>{@code byte[]} and {@link String}/{@link CharSequence} (as well as
   * {@link Optional} wrappers around them) return {@code false}; all other
   * types return {@code true}.
   *
   * @param type the body parameter type
   * @return {@code true} if JSON {@code Content-Type} validation is required
   */
  public boolean requiresJsonContentType(final TypeMirror type) {
    final TypeMirror target = TypeMirrors.optionalValue(this.types, type).orElse(type);
    if (target.getKind() == TypeKind.ARRAY && "byte[]".equals(target.toString())) {
      return false;
    }

    return !TypeMirrors.isString(this.types, target);
  }

  /**
   * Emits an expression converting a raw value to the target type.
   *
   * @param type the target type
   * @param raw  the raw value expression
   * @param body whether the raw value comes from the request body
   * @return the conversion expression
   */
  public Expr convert(final TypeMirror type, final Expr raw, final boolean body) {
    if (body) {
      if (type.getKind() == TypeKind.ARRAY && "byte[]".equals(type.toString())) {
        return raw;
      }

      if (TypeMirrors.isString(this.types, type)) {
        return Exprs.invokeStatic(Parameters.class, "text", raw);
      }

      return this.json(type, raw);
    }

    if (type.getKind().isPrimitive()) {
      return this.primitive(type.getKind(), raw);
    }

    return this.boxed(TypeMirrors.qualified(this.types, type), raw, type);
  }

  /**
   * Wraps a raw non-body string value in an {@link Optional}, mapping it to
   * the inner type when non-null.
   *
   * @param inner the optional's value type
   * @param raw   the raw value expression
   * @return the optional expression
   */
  public Expr optionalWrap(final TypeMirror inner, final Expr raw) {
    final Expr optional = Exprs.invokeStatic(Optional.class, "ofNullable", raw);
    if (TypeMirrors.isString(this.types, inner)) {
      return optional;
    }

    return optional.invoke("map", Exprs.lambda("_raw", this.convert(inner, Exprs.name("_raw"), false)));
  }

  private Expr boxed(final String name, final Expr raw, final TypeMirror type) {
    return switch (name) {
      case "java.lang.String", "java.lang.CharSequence" -> raw;
      case "java.lang.Boolean" -> Exprs.invokeStatic(
        Boolean.class,
        "valueOf",
        Exprs.invokeStatic(Parameters.class, "parseBoolean", raw)
      );
      case "java.lang.Byte" -> Exprs.invokeStatic(Byte.class, "valueOf", raw);
      case "java.lang.Short" -> Exprs.invokeStatic(Short.class, "valueOf", raw);
      case "java.lang.Integer" -> Exprs.invokeStatic(Integer.class, "valueOf", raw);
      case "java.lang.Long" -> Exprs.invokeStatic(Long.class, "valueOf", raw);
      case "java.lang.Character" -> Exprs.invokeStatic(
        Character.class,
        "valueOf",
        Exprs.invokeStatic(Parameters.class, "parseChar", raw)
      );
      case "java.lang.Float" -> Exprs.invokeStatic(Float.class, "valueOf", raw);
      case "java.lang.Double" -> Exprs.invokeStatic(Double.class, "valueOf", raw);
      case "java.util.UUID" -> Exprs.invokeStatic(Parameters.class, "parseUuid", raw);
      case "java.time.LocalDate" -> Exprs.invokeStatic(LocalDate.class, "parse", raw);
      case "java.time.LocalTime" -> Exprs.invokeStatic(LocalTime.class, "parse", raw);
      case "java.time.LocalDateTime" -> Exprs.invokeStatic(LocalDateTime.class, "parse", raw);
      case "java.time.OffsetDateTime" -> Exprs.invokeStatic(OffsetDateTime.class, "parse", raw);
      case "java.time.OffsetTime" -> Exprs.invokeStatic(OffsetTime.class, "parse", raw);
      case "java.time.ZonedDateTime" -> Exprs.invokeStatic(ZonedDateTime.class, "parse", raw);
      case "java.time.Instant" -> Exprs.invokeStatic(Instant.class, "parse", raw);
      case "java.time.Duration" -> Exprs.invokeStatic(Duration.class, "parse", raw);
      case "java.time.Period" -> Exprs.invokeStatic(Period.class, "parse", raw);
      case "java.math.BigDecimal" -> Exprs.invokeStatic(Parameters.class, "parseBigDecimal", raw);
      case "java.math.BigInteger" -> Exprs.invokeStatic(Parameters.class, "parseBigInteger", raw);
      case "java.net.URI" -> Exprs.invokeStatic(URI.class, "create", raw);
      default -> TypeMirrors.isEnum(this.types, type)
        ? Exprs.invokeStatic(Parameters.class, "parseEnum", raw, Exprs.classLit(Types.raw(type)))
        : this.json(type, raw);
    };
  }

  private Expr primitive(final TypeKind kind, final Expr raw) {
    return switch (kind) {
      case BOOLEAN -> Exprs.invokeStatic(Parameters.class, "parseBoolean", raw);
      case BYTE -> Exprs.invokeStatic(Byte.class, "parseByte", raw);
      case SHORT -> Exprs.invokeStatic(Short.class, "parseShort", raw);
      case INT -> Exprs.invokeStatic(Integer.class, "parseInt", raw);
      case LONG -> Exprs.invokeStatic(Long.class, "parseLong", raw);
      case CHAR -> Exprs.invokeStatic(Parameters.class, "parseChar", raw);
      case FLOAT -> Exprs.invokeStatic(Float.class, "parseFloat", raw);
      case DOUBLE -> Exprs.invokeStatic(Double.class, "parseDouble", raw);
      default -> raw;
    };
  }

  private Expr json(final TypeMirror type, final Expr raw) {
    final Expr typeDescriptor = this.typeDescriptor(type);
    final Expr unwrapped = Exprs.invokeStatic(Types.of(Serializers.class), "json")
      .invoke("deserialize", raw, typeDescriptor)
      .invoke("unwrap");

    if (this.isGeneric(type)) {
      return unwrapped.cast(Types.of(type));
    }

    return unwrapped;
  }

  private boolean isGeneric(final TypeMirror type) {
    if (type instanceof final DeclaredType declared) {
      return declared.getTypeArguments() != null && !declared.getTypeArguments().isEmpty();
    }
    if (type instanceof final ArrayType array) {
      return this.isGeneric(array.getComponentType());
    }
    return type instanceof WildcardType || type instanceof TypeVariable;
  }

  private Expr typeDescriptor(final TypeMirror type) {
    if (type.getKind().isPrimitive()) {
      return Exprs.classLit(Types.of(TypeMirrors.boxed(this.types, type)));
    }

    if (type instanceof final WildcardType wildcard) {
      if (wildcard.getExtendsBound() != null) {
        return this.typeDescriptor(wildcard.getExtendsBound());
      }
      if (wildcard.getSuperBound() != null) {
        return this.typeDescriptor(wildcard.getSuperBound());
      }
      return Exprs.classLit(Object.class);
    }

    if (type instanceof final TypeVariable typeVar) {
      return typeVar.getUpperBound() != null
        ? this.typeDescriptor(typeVar.getUpperBound())
        : Exprs.classLit(Object.class);
    }

    if (type instanceof final ArrayType array) {
      final TypeMirror component = array.getComponentType();
      if (this.isGeneric(component)) {
        return Exprs.invokeStatic(GenericTypes.class, "arrayOf", this.typeDescriptor(component));
      }
      return Exprs.classLit(Types.of(array));
    }

    if (type instanceof final DeclaredType declared
      && declared.getTypeArguments() != null
      && !declared.getTypeArguments().isEmpty()) {
      final List<Expr> args = new ArrayList<>(1 + declared.getTypeArguments().size());
      args.add(Exprs.classLit(Types.raw(declared)));
      for (final TypeMirror argument : declared.getTypeArguments()) {
        args.add(this.typeDescriptor(argument));
      }
      return Exprs.invokeStatic(GenericTypes.class, "parameterized", args);
    }

    final TypeMirror erased = this.types.erasure(type);
    return Exprs.classLit(Types.of(erased != null ? erased : type));
  }
}
