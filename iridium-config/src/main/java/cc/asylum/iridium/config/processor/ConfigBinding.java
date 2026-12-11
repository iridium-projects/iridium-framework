package cc.asylum.iridium.config.processor;

import cc.asylum.forgery.expr.Expr;
import cc.asylum.iridium.codegen.model.Elements;
import cc.asylum.iridium.codegen.Processing;
import cc.asylum.iridium.config.Default;

import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.RecordComponentElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;
import java.lang.annotation.Annotation;
import java.util.regex.Pattern;
import cc.asylum.iridium.config.processor.walk.ConfigWalk;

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
   * Builds the expression that constructs the configuration type.
   *
   * @param context the processing context
   * @param type the configuration type
   * @return the construction expression, or {@code null} on error
   */
  public static Expr bindRoot(final Processing context, final TypeElement type) {
    return new ConfigWalk(context).bindRoot(type);
  }

  /**
   * Builds the expression that reads a {@code @Value} constructor parameter.
   *
   * @param context the processing context
   * @param parameter the annotated parameter
   * @return the value expression, or {@code null} on error
   */
  public static Expr bindValue(final Processing context, final VariableElement parameter) {
    return new ConfigWalk(context).bindValue(parameter);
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
