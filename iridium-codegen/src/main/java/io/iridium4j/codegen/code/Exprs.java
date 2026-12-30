package io.iridium4j.codegen.code;

import io.iridium4j.forgery.expr.Expr;
import io.iridium4j.forgery.expr.LocalExpr;
import io.iridium4j.forgery.expr.ParamExpr;
import io.iridium4j.forgery.model.TypeRef;

import javax.lang.model.element.TypeElement;
import java.util.List;

/**
 * Factory helpers for building generated expressions.
 *
 * <p>All methods are stateless and return new expression values; the class is a
 * static utility holder and is not intended for instantiation.
 */
public final class Exprs {

  private Exprs() {
  }

  /**
   * References a local variable by name.
   *
   * @param name the variable name
   * @return the local reference expression
   */
  public static Expr name(final String name) {
    return new LocalExpr(name, TypeRef.OBJECT);
  }

  /**
   * References a method or constructor parameter by name.
   *
   * @param name the parameter name
   * @return the parameter reference expression
   */
  public static Expr param(final String name) {
    return new ParamExpr(name, TypeRef.OBJECT);
  }

  /**
   * Creates a literal expression from a boxed constant.
   *
   * <p>Supported values are {@code null}, {@link Expr} instances, booleans,
   * numeric primitives, characters and strings.
   *
   * @param value the constant value
   * @return the literal expression
   * @throws IllegalArgumentException if the value's type is unsupported
   */
  public static Expr lit(final Object value) {
    return switch (value) {
      case null -> Expr.nil();
      case Expr expr -> expr;
      case Boolean bool -> Expr.lit(bool.booleanValue());
      case Byte number -> Expr.lit(number.intValue()).cast(byte.class);
      case Short number -> Expr.lit(number.intValue()).cast(short.class);
      case Integer number -> Expr.lit(number.intValue());
      case Long number -> Expr.lit(number.longValue());
      case Float number -> Expr.lit(number.floatValue());
      case Double number -> Expr.lit(number.doubleValue());
      case Character character -> Expr.lit(character.charValue());
      case String text -> Expr.lit(text);
      default -> throw new IllegalArgumentException("unsupported literal: " + value.getClass().getName());
    };
  }

  /**
   * Creates a class-literal expression for a type reference.
   *
   * @param type the referenced type
   * @return the class-literal expression
   */
  public static Expr classLit(final TypeRef type) {
    return Expr.classLit(type);
  }

  /**
   * Creates a class-literal expression for a {@link Class}.
   *
   * @param type the referenced class
   * @return the class-literal expression
   */
  public static Expr classLit(final Class<?> type) {
    return Expr.classLit(type);
  }

  /**
   * Creates a class-literal expression for an annotation-processing type
   * element.
   *
   * @param type the referenced type element
   * @return the class-literal expression
   */
  public static Expr classLit(final TypeElement type) {
    return Expr.classLit(Types.of(type));
  }

  /**
   * Creates a static method invocation.
   *
   * @param owner the declaring class
   * @param name the method name
   * @param arguments the invocation arguments
   * @return the invocation expression
   */
  public static Expr invokeStatic(final Class<?> owner, final String name, final Expr... arguments) {
    return Expr.invokeStatic(owner, name, arguments);
  }

  /**
   * Creates a static method invocation on a type reference.
   *
   * @param owner the declaring type
   * @param name the method name
   * @param arguments the invocation arguments
   * @return the invocation expression
   */
  public static Expr invokeStatic(final TypeRef owner, final String name, final Expr... arguments) {
    return Expr.invokeStatic(owner, name, arguments);
  }

  /**
   * Creates a static method invocation with a list of arguments.
   *
   * @param owner the declaring class
   * @param name the method name
   * @param arguments the invocation arguments
   * @return the invocation expression
   */
  public static Expr invokeStatic(final Class<?> owner, final String name, final List<Expr> arguments) {
    return Expr.invokeStatic(owner, name, arguments.toArray(Expr[]::new));
  }

  /**
   * Creates a static method invocation on a type reference with a list of
   * arguments.
   *
   * @param owner the declaring type
   * @param name the method name
   * @param arguments the invocation arguments
   * @return the invocation expression
   */
  public static Expr invokeStatic(final TypeRef owner, final String name, final List<Expr> arguments) {
    return Expr.invokeStatic(owner, name, arguments.toArray(Expr[]::new));
  }

  /**
   * Creates an instance method invocation.
   *
   * @param receiver the receiver expression
   * @param name the method name
   * @param arguments the invocation arguments
   * @return the invocation expression
   */
  public static Expr invoke(final Expr receiver, final String name, final List<Expr> arguments) {
    return receiver.invoke(name, arguments.toArray(Expr[]::new));
  }

  /**
   * Creates a constructor invocation for a class.
   *
   * @param type the type to instantiate
   * @param arguments the constructor arguments
   * @return the constructor-call expression
   */
  public static Expr new_(final Class<?> type, final Expr... arguments) {
    return Expr.new_(type, arguments);
  }

  /**
   * Creates a constructor invocation for a type reference.
   *
   * @param type the type to instantiate
   * @param arguments the constructor arguments
   * @return the constructor-call expression
   */
  public static Expr new_(final TypeRef type, final Expr... arguments) {
    return Expr.new_(type, arguments);
  }

  /**
   * Creates a constructor invocation for a class with a list of arguments.
   *
   * @param type the type to instantiate
   * @param arguments the constructor arguments
   * @return the constructor-call expression
   */
  public static Expr new_(final Class<?> type, final List<Expr> arguments) {
    return Expr.new_(TypeRef.of(type), arguments.toArray(Expr[]::new));
  }

  /**
   * Creates a constructor invocation for a type reference with a list of
   * arguments.
   *
   * @param type the type to instantiate
   * @param arguments the constructor arguments
   * @return the constructor-call expression
   */
  public static Expr new_(final TypeRef type, final List<Expr> arguments) {
    return Expr.new_(type, arguments.toArray(Expr[]::new));
  }

  /**
   * Concatenates expressions using string concatenation.
   *
   * @param parts the expressions to join
   * @return the concatenated expression, or an empty string literal if
   *     {@code parts} is empty
   */
  public static Expr concat(final List<Expr> parts) {
    if (parts.isEmpty()) {
      return Expr.lit("");
    }

    Expr result = parts.getFirst();
    for (int i = 1; i < parts.size(); i++) {
      result = result.concat(parts.get(i));
    }

    return result;
  }

  /**
   * Creates a single-parameter lambda expression.
   *
   * @param param the parameter name
   * @param body the lambda body
   * @return the lambda expression
   */
  public static Expr lambda(final String param, final Expr body) {
    return Expr.lambda(List.of(param), body);
  }

  /**
   * Creates a lambda expression with the given parameters.
   *
   * @param params the parameter names
   * @param body the lambda body
   * @return the lambda expression
   */
  public static Expr lambda(final List<String> params, final Expr body) {
    return Expr.lambda(params, body);
  }

  /**
   * Creates a method reference for a class.
   *
   * @param owner the declaring class
   * @param name the referenced method name
   * @return the method-reference expression
   */
  public static Expr methodRef(final Class<?> owner, final String name) {
    return Expr.methodRef(TypeRef.of(owner), name);
  }

  /**
   * Creates a method reference for a type reference.
   *
   * @param owner the declaring type
   * @param name the referenced method name
   * @return the method-reference expression
   */
  public static Expr methodRef(final TypeRef owner, final String name) {
    return Expr.methodRef(owner, name);
  }

  /**
   * Creates a conditional (ternary) expression.
   *
   * @param condition the guard expression
   * @param whenTrue the value when the condition holds
   * @param whenFalse the value otherwise
   * @return the conditional expression
   */
  public static Expr select(final Expr condition, final Expr whenTrue, final Expr whenFalse) {
    return condition.ternary(whenTrue, whenFalse);
  }

  /**
   * References a static field of a class.
   *
   * @param owner the declaring class
   * @param name the field name
   * @return the field-access expression
   */
  public static Expr staticField(final Class<?> owner, final String name) {
    return Expr.staticField(owner, name);
  }

  /**
   * References a static field of a type reference.
   *
   * @param owner the declaring type
   * @param name the field name
   * @return the field-access expression
   */
  public static Expr staticField(final TypeRef owner, final String name) {
    return Expr.staticField(owner, name);
  }

  /**
   * Creates a parameterized code template expression ({@code $T}, {@code $S},
   * {@code $N}, {@code $L}, {@code $$}).
   *
   * @param format the template format string
   * @param args   positional placeholder arguments
   * @return the template expression
   */
  public static Expr template(final String format, final Object... args) {
    return Expr.template(format, args);
  }
}
