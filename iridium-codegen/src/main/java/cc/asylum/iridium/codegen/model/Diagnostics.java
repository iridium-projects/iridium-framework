package cc.asylum.iridium.codegen.model;

import javax.annotation.processing.Messager;
import javax.lang.model.element.AnnotationMirror;
import javax.lang.model.element.AnnotationValue;
import javax.lang.model.element.Element;
import javax.tools.Diagnostic;

/**
 * Helpers for emitting compiler diagnostics through a
 * {@link javax.annotation.processing.Messager}.
 *
 * <p>All methods are stateless; the class is a static utility holder.
 */
public final class Diagnostics {

  private Diagnostics() {
  }

  /**
   * Reports a compilation error against an element.
   *
   * @param messager the diagnostic reporter
   * @param element the element the error is attached to
   * @param message the error message
   */
  public static void error(final Messager messager, final Element element, final String message) {
    messager.printMessage(Diagnostic.Kind.ERROR, message, element);
  }

  /**
   * Reports a compilation error against a specific annotation value.
   *
   * @param messager the diagnostic reporter
   * @param element the element the error is attached to
   * @param mirror the annotation containing the offending value
   * @param value the offending annotation value
   * @param message the error message
   */
  public static void error(
    final Messager messager,
    final Element element,
    final AnnotationMirror mirror,
    final AnnotationValue value,
    final String message
  ) {
    messager.printMessage(Diagnostic.Kind.ERROR, message, element, mirror, value);
  }

  /**
   * Reports a compilation warning against an element.
   *
   * @param messager the diagnostic reporter
   * @param element the element the warning is attached to
   * @param message the warning message
   */
  public static void warning(final Messager messager, final Element element, final String message) {
    messager.printMessage(Diagnostic.Kind.WARNING, message, element);
  }
}
