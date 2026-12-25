package io.iridium4j.codegen.write;

import io.iridium4j.forgery.model.TypeRef;
import io.iridium4j.forgery.type.ClassBuilder;

import java.util.function.Consumer;

/**
 * Receives nested support types that must be emitted alongside generated code.
 */
public interface NestedTypes {

  /**
   * Adds a nested type to the enclosing generated source.
   *
   * @param name the nested type's simple name
   * @param configure callback that populates the nested type
   * @return a reference to the nested type
   */
  TypeRef nest(final String name, final Consumer<ClassBuilder> configure);
}
