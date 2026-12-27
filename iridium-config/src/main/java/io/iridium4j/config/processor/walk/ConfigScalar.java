package io.iridium4j.config.processor.walk;

import io.iridium4j.forgery.expr.Expr;
import io.iridium4j.codegen.model.Diagnostics;
import io.iridium4j.codegen.code.Exprs;
import io.iridium4j.codegen.Processing;
import io.iridium4j.codegen.code.Types;
import io.iridium4j.config.Config;
import io.iridium4j.config.ConfigError;
import io.iridium4j.config.Environment;
import io.iridium4j.core.result.Result;

import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.TypeElement;

/**
 * Describes how a scalar configuration value is read and converted.
 *
 * @param method the {@code Config} read method name
 * @param converter expression converting a raw string to the target type
 * @param enumType the enum type, when the scalar is an enum
 */
public record ConfigScalar(String method, Expr converter, TypeElement enumType) {

  /**
   * Creates a scalar binding for a built-in read method.
   *
   * @param method the {@code Config} read method name
   * @param converter the converter expression
   * @return the scalar binding
   */
  public static ConfigScalar simple(final String method, final Expr converter) {
     return new ConfigScalar(method, converter, null);
  }

  /**
   * Creates a scalar binding that parses an enum type.
   *
   * @param enumType the enum type
   * @return the scalar binding
   */
  public static ConfigScalar enumeration(final TypeElement enumType) {
     return new ConfigScalar(
        "enumeration",
        Exprs.lambda("value", Exprs.invokeStatic(
            Config.class,
            "parseEnum",
            Exprs.name("value"),
            Exprs.classLit(Types.of(enumType)))),
        enumType);
  }

  /**
   * Builds the expression that reads the value using the static {@link Config}
   * facade, honouring the fallback and nullability.
   *
   * @param context  the processing context
   * @param element  the element being bound
   * @param key      the configuration key
   * @param fallback the fallback value, or {@code null}
   * @param nullable whether an absent value may be {@code null}
   * @return the read expression, or {@code null} on error
   */
  public Expr read(
      final Processing context,
      final Element element,
      final ConfigKey key,
      final String fallback,
      final boolean nullable
  ) {
    return this.read(context, element, key, fallback, nullable, null);
  }

  /**
   * Builds the expression that reads the value, honouring the fallback,
   * nullability, and optional {@code BeanPool} scope for {@link Environment}
   * resolution.
   *
   * @param context  the processing context
   * @param element  the element being bound
   * @param key      the configuration key
   * @param fallback the fallback value, or {@code null}
   * @param nullable whether an absent value may be {@code null}
   * @param pool     expression referring to the active {@code BeanPool}, or {@code null}
   * @return the read expression, or {@code null} on error
   */
  public Expr read(
      final Processing context,
      final Element element,
      final ConfigKey key,
      final String fallback,
      final boolean nullable,
      final Expr pool
  ) {
    if (fallback != null) {
      return this.withFallback(context, element, key, fallback, pool);
    }
    if (this.enumType != null) {
      return this.enumValue(key, nullable, pool);
    }
    if (nullable && "string".equals(this.method)) {
      return invokeConfig(pool, "find", key.code());
    }
    if (nullable) {
      return Exprs.select(
          invokeConfig(pool, "has", key.code()),
          invokeConfig(pool, this.method, key.code()).invoke("unwrap"),
          Expr.nil());
    }
    return invokeConfig(pool, this.method, key.code());
  }

  private Expr withFallback(
      final Processing context,
      final Element element,
      final ConfigKey key,
      final String fallback,
      final Expr pool
  ) {
    final Expr literal = this.literal(context, element, fallback);
    if (literal == null) {
      return null;
    }
    if (this.enumType != null) {
      return invokeConfig(
          pool,
          "enumeration",
          key.code(),
          Exprs.classLit(Types.of(this.enumType)),
          literal);
    }
    return invokeConfig(pool, this.method, key.code(), literal);
  }

  private Expr enumValue(final ConfigKey key, final boolean nullable, final Expr pool) {
    final Expr value = invokeConfig(
        pool,
        "enumeration",
        key.code(),
        Exprs.classLit(Types.of(this.enumType)));
    if (!nullable) {
      return value;
    }
    return Exprs.select(
        invokeConfig(pool, "has", key.code()),
        value.invoke("unwrap"),
        Expr.nil());
  }

  private static Expr invokeConfig(final Expr pool, final String method, final Expr... args) {
    if (pool == null) {
      return Exprs.invokeStatic(Config.class, method, args);
    }
    return Exprs.invokeStatic(Environment.class, "resolve", pool).invoke(method, args);
  }

  private Expr literal(final Processing context, final Element element, final String fallback) {
    try {
      if (enumType != null) {
         return enumLiteral(context, element, fallback);
      }
      return switch (method) {
        case "string" -> Expr.lit(fallback);
        case "bool" -> boolLiteral(context, element, fallback);
        case "integer" -> Expr.lit(Integer.parseInt(fallback.trim()));
        case "longValue" -> Expr.lit(Long.parseLong(fallback.trim()));
        case "doubleValue" -> Expr.lit(Double.parseDouble(fallback.trim()));
        case "floatValue" -> Expr.lit(Float.parseFloat(fallback.trim()));
        case "shortValue" -> Exprs.lit((short) Short.parseShort(fallback.trim()));
        case "byteValue" -> Exprs.lit((byte) Byte.parseByte(fallback.trim()));
        default -> {
          Diagnostics.error(context.messager(), element, "invalid default '" + fallback + "'");
          yield null;
        }
      };
    } catch (final RuntimeException exception) {
      Diagnostics.error(context.messager(), element, "invalid default '" + fallback + "'");
      return null;
    }
  }

  private Expr boolLiteral(final Processing context, final Element element, final String fallback) {
    final Result<Boolean, ConfigError> parsed = Config.parseBool(fallback);
    if (parsed.isErr()) {
      Diagnostics.error(context.messager(), element, "invalid default '" + fallback + "'");
      return null;
    }
    return Expr.lit(parsed.unwrap());
  }

  private Expr enumLiteral(final Processing context, final Element element, final String fallback) {
    for (final Element enclosed : enumType.getEnclosedElements()) {
      if (enclosed.getKind() == ElementKind.ENUM_CONSTANT
          && enclosed.getSimpleName().contentEquals(fallback)) {
        return Exprs.staticField(Types.of(enumType), fallback);
      }
    }
    Diagnostics.error(context.messager(), element, "invalid default '" + fallback + "'");
    return null;
  }
}
