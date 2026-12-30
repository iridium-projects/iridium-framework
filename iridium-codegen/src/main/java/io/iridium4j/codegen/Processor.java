package io.iridium4j.codegen;

import io.iridium4j.codegen.bean.InjectionModel;

import javax.annotation.processing.AbstractProcessor;
import javax.annotation.processing.Filer;
import javax.annotation.processing.Messager;
import javax.annotation.processing.ProcessingEnvironment;
import javax.annotation.processing.RoundEnvironment;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.TypeElement;
import javax.lang.model.util.Elements;
import javax.lang.model.util.Types;
import javax.tools.Diagnostic;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * Convenience base class for annotation processors.
 *
 * <p>It captures the standard processing utilities in protected fields and
 * dispatches each round to {@link #process(Processing)}, with a final
 * {@link #finish(Processing)} hook.
 */
public abstract class Processor extends AbstractProcessor {

  /**
   * Element utilities for the current compilation.
   */
  protected Elements elements;
  /**
   * Type utilities for the current compilation.
   */
  protected Types types;
  /**
   * Source and resource file creator.
   */
  protected Filer filer;
  /**
   * Reporter for compilation diagnostics.
   */
  protected Messager messager;
  /**
   * Compiler processor options ({@code -Akey=value}).
   */
  protected Map<String, String> options = Map.of();
  /**
   * Cached compile-time dependency-injection model for this processor instance.
   */
  protected InjectionModel injection;

  /**
   * Captures the processing utilities and delegates to the superclass.
   *
   * @param processingEnv the environment supplied by the compiler
   */
  @Override
  public synchronized void init(final ProcessingEnvironment processingEnv) {
    super.init(processingEnv);
    this.elements = processingEnv.getElementUtils();
    this.types = processingEnv.getTypeUtils();
    this.filer = processingEnv.getFiler();
    this.messager = processingEnv.getMessager();

    final Map<String, String> rawOptions = processingEnv.getOptions();
    this.options = rawOptions == null ? Map.of() : Map.copyOf(rawOptions);
    this.injection = InjectionModel.load();
  }

  /**
   * Returns the latest source version supported by the compiler.
   *
   * @return the latest supported source version
   */
  @Override
  public SourceVersion getSupportedSourceVersion() {
    return SourceVersion.latestSupported();
  }

  /**
   * Declares support for Iridium's standard codegen compiler options in
   * addition to any options declared by subclasses.
   *
   * @return the supported option keys
   */
  @Override
  public Set<String> getSupportedOptions() {
    final Set<String> supported = new LinkedHashSet<>(super.getSupportedOptions());
    supported.add(io.iridium4j.codegen.model.Elements.CODEGEN_SCOPE_OPTION);
    supported.add(io.iridium4j.codegen.model.Elements.CODEGEN_MODULE_OPTION);
    supported.add(io.iridium4j.codegen.model.Elements.CODEGEN_TIMESTAMPS_OPTION);
    return Set.copyOf(supported);
  }

  /**
   * Dispatching entry point; calls {@link #process(Processing)} during normal
   * rounds and {@link #finish(Processing)} once processing is over.
   *
   * <p>This method is final so subclasses cannot bypass the round lifecycle.
   * Uncaught {@link RuntimeException}s are converted into compiler error
   * diagnostics rather than crashing {@code javac}.
   *
   * @param annotations the annotations requested for this round
   * @param roundEnv    the current round environment
   * @return always {@code false} so other processors may claim the annotations
   */
  @Override
  public final boolean process(final Set<? extends TypeElement> annotations, final RoundEnvironment roundEnv) {
    final Processing processing = new Processing(
      this.types, this.elements, this.messager, this.filer, roundEnv, this.options, this.injection
    );
    try {
      if (roundEnv.processingOver()) {
        this.finish(processing);
      } else {
        this.process(processing);
      }
    } catch (final RuntimeException failure) {
      this.reportFailure(failure);
    }
    return false;
  }

  private void reportFailure(final RuntimeException failure) {
    if (this.messager == null) {
      return;
    }

    final String simpleName = this.getClass().getSimpleName();
    final String processorName = simpleName.isEmpty() ? this.getClass().getName() : simpleName;
    final String message = failure.getMessage();
    final String detail = message == null || message.isBlank()
      ? failure.getClass().getName()
      : failure.getClass().getSimpleName() + ": " + message;

    this.messager.printMessage(
      Diagnostic.Kind.ERROR,
      "Iridium annotation processor " + processorName + " failed: " + detail
    );
  }

  /**
   * Handles a non-final processing round.
   *
   * @param processing the current processing context
   */
  protected abstract void process(Processing processing);

  /**
   * Called once after the final round, allowing deferred output to be written.
   *
   * @param processing the current processing context
   */
  protected void finish(final Processing processing) {
  }
}
