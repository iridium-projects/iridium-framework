package io.iridium4j.codegen.bean;

import java.util.List;

/**
 * Compile-time specification of a registered bean.
 *
 * @param name the registered bean name
 * @param type the declared fully qualified bean type name
 * @param kind creation kind ({@code component}, {@code factory}, {@code config}, {@code synthetic}, {@code shutdownHook}, or {@code custom})
 * @param supertypes transitive superclasses (excluding {@link Object}) and implemented interfaces
 * @param dependencies pool dependencies requested when constructing this bean
 */
public record BeanSpec(
    String name,
    String type,
    String kind,
    List<String> supertypes,
    List<BeanDependencySpec> dependencies
) {

  /**
   * Normalizes component lists into immutable copies.
   */
  public BeanSpec {
    supertypes = List.copyOf(supertypes);
    dependencies = List.copyOf(dependencies);
  }
}
