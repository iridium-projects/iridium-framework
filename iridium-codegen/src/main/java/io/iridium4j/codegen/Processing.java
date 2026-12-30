package io.iridium4j.codegen;

import io.iridium4j.codegen.bean.InjectionModel;

import javax.annotation.processing.Filer;
import javax.annotation.processing.Messager;
import javax.annotation.processing.RoundEnvironment;
import javax.lang.model.util.Elements;
import javax.lang.model.util.Types;
import java.util.Map;

/**
 * Immutable bundle of annotation-processing services passed to processors.
 *
 * @param types     the type utilities for the current compilation
 * @param elements  the element utilities for the current compilation
 * @param messager  the reporter for diagnostics
 * @param filer     the source and resource file creator
 * @param round     the current processing round
 * @param options   processor-specific compiler options ({@code -Akey=value})
 * @param injection cached compile-time dependency-injection model
 */
public record Processing(
  Types types,
  Elements elements,
  Messager messager,
  Filer filer,
  RoundEnvironment round,
  Map<String, String> options,
  InjectionModel injection
) {

  /**
   * Normalizes {@code options} to an immutable map and ensures {@code injection}
   * is initialized.
   */
  public Processing {
    options = options == null ? Map.of() : Map.copyOf(options);
    injection = injection == null ? InjectionModel.load() : injection;
  }

  /**
   * Creates a processing bundle with compiler options and a default
   * {@link InjectionModel}.
   *
   * @param types    the type utilities for the current compilation
   * @param elements the element utilities for the current compilation
   * @param messager the reporter for diagnostics
   * @param filer    the source and resource file creator
   * @param round    the current processing round
   * @param options  processor-specific compiler options ({@code -Akey=value})
   */
  public Processing(
    final Types types,
    final Elements elements,
    final Messager messager,
    final Filer filer,
    final RoundEnvironment round,
    final Map<String, String> options
  ) {
    this(types, elements, messager, filer, round, options, null);
  }

  /**
   * Creates a processing bundle with no processor options.
   *
   * @param types    the type utilities for the current compilation
   * @param elements the element utilities for the current compilation
   * @param messager the reporter for diagnostics
   * @param filer    the source and resource file creator
   * @param round    the current processing round
   */
  public Processing(
    final Types types,
    final Elements elements,
    final Messager messager,
    final Filer filer,
    final RoundEnvironment round
  ) {
    this(types, elements, messager, filer, round, Map.of(), null);
  }

  /**
   * Looks up a compiler processor option ({@code -Aname=value}).
   *
   * @param name option key
   * @return option value, or {@code null} when absent
   */
  public String option(final String name) {
    return this.options.get(name);
  }
}
