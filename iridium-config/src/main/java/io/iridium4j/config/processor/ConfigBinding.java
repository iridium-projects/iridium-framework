package io.iridium4j.config.processor;

import io.iridium4j.forgery.expr.Expr;
import io.iridium4j.codegen.model.Elements;
import io.iridium4j.codegen.Processing;
import io.iridium4j.config.Default;

import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.RecordComponentElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;
import java.lang.annotation.Annotation;
import java.util.regex.Pattern;
import io.iridium4j.config.processor.walk.ConfigWalk;

/**
 * Shared helpers for binding configuration types and values during annotation
 * processing.
 */
public final class ConfigBinding {

  /**
   * Pattern matching a {@code ${key}} or {@code ${key:default}} placeholder.
   */
  public static final Pattern PLACEHOLDER = Pattern.compile("^\\$\\{([^}:]+)(?::(.*))?}$");

  private ConfigBinding() {
  }

  /**
   * Builds the expression that constructs the configuration type using the
   * static {@link io.iridium4j.config.Config} facade.
   *
   * @param context the processing context
   * @param type    the configuration type
   * @return the construction expression, or {@code null} on error
   */
  public static Expr bindRoot(final Processing context, final TypeElement type) {
    return bindRoot(context, type, null);
  }

  /**
   * Builds the expression that constructs the configuration type, resolving
   * values from the scoped {@link io.iridium4j.config.Environment} in
   * {@code pool} when non-null.
   *
   * @param context the processing context
   * @param type    the configuration type
   * @param pool    expression referring to the active {@code BeanPool}, or {@code null}
   * @return the construction expression, or {@code null} on error
   */
  public static Expr bindRoot(final Processing context, final TypeElement type, final Expr pool) {
    return new ConfigWalk(context, pool).bindRoot(type);
  }

  /**
   * Builds the expression that reads a {@code @Value} constructor parameter
   * using the static {@link io.iridium4j.config.Config} facade.
   *
   * @param context   the processing context
   * @param parameter the annotated parameter
   * @return the value expression, or {@code null} on error
   */
  public static Expr bindValue(final Processing context, final VariableElement parameter) {
    return bindValue(context, parameter, null);
  }

  /**
   * Builds the expression that reads a {@code @Value} constructor parameter,
   * resolving values from the scoped {@link io.iridium4j.config.Environment} in
   * {@code pool} when non-null.
   *
   * @param context   the processing context
   * @param parameter the annotated parameter
   * @param pool      expression referring to the active {@code BeanPool}, or {@code null}
   * @return the value expression, or {@code null} on error
   */
  public static Expr bindValue(final Processing context, final VariableElement parameter, final Expr pool) {
    return new ConfigWalk(context, pool).bindValue(parameter);
  }

  /**
   * Returns the {@code @Default} value declared on the parameter or record
   * component, or {@code null} when absent.
   *
   * @param parameter the constructor parameter
   * @param component the matching record component, if any
   * @return the fallback value or {@code null}
   */
  public static String defaultOf(final VariableElement parameter, final RecordComponentElement component) {
    final Default annotation = annotation(parameter, component, Default.class);
    return annotation == null ? null : annotation.value();
  }

  /**
   * Returns the constructor used to instantiate the configuration type.
   *
   * @param type the configuration type
   * @return the constructor, or {@code null} when none is found
   */
  public static ExecutableElement constructorOf(final TypeElement type) {
    if (type.getKind() != ElementKind.RECORD) {
      return Elements.constructor(type);
    }
    final int count = type.getRecordComponents().size();
    for (final Element enclosed : type.getEnclosedElements()) {
      if (enclosed.getKind() == ElementKind.CONSTRUCTOR
          && ((ExecutableElement) enclosed).getParameters().size() == count) {
        return (ExecutableElement) enclosed;
      }
    }
    return null;
  }

  /**
   * Looks up an annotation on the parameter, falling back to the record
   * component.
   *
   * @param parameter the constructor parameter
   * @param component the matching record component, if any
   * @param type the annotation type
   * @param <A> the annotation type
   * @return the annotation, or {@code null} when absent
   */
  public static <A extends Annotation> A annotation(
      final VariableElement parameter,
      final RecordComponentElement component,
      final Class<A> type
  ) {
    final A onParameter = parameter.getAnnotation(type);
    if (onParameter != null) {
      return onParameter;
    }
    return component == null ? null : component.getAnnotation(type);
  }

  /**
   * Returns whether the prefix is a valid configuration key prefix.
   *
   * @param prefix the prefix to validate
   * @return {@code true} when the prefix is valid
   */
  public static boolean validPrefix(final String prefix) {
    if (prefix.isEmpty()) {
      return true;
    }
    if (prefix.startsWith(".") || prefix.endsWith(".") || prefix.contains("..")) {
      return false;
    }
    for (int i = 0; i < prefix.length(); i++) {
      final char c = prefix.charAt(i);
      if (!Character.isLetterOrDigit(c) && c != '.' && c != '-' && c != '_') {
        return false;
      }
    }
    return true;
  }
}
