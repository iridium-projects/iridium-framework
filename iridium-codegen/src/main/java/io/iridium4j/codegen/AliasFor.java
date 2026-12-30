package io.iridium4j.codegen;

import java.lang.annotation.Annotation;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Declares an alias for an annotation attribute, either within the same
 * annotation type or forwarding to an attribute of a meta-annotation.
 *
 * <p>Resolved at compile time by {@link io.iridium4j.codegen.model.MergedAnnotations}
 * across arbitrary meta-annotation nesting depth.
 */
@Documented
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface AliasFor {

  /**
   * The target meta-annotation type whose attribute is aliased. Defaults to
   * {@link Annotation}, which denotes an alias within the declaring annotation
   * itself.
   *
   * @return the target annotation type
   */
  Class<? extends Annotation> annotation() default Annotation.class;

  /**
   * The name of the aliased attribute on the target annotation. When empty,
   * {@link #value()} is checked next, falling back to the declaring method's
   * simple name.
   *
   * @return the target attribute name
   */
  String attribute() default "";

  /**
   * Alias for {@link #attribute()}, allowing concise single-attribute usage
   * such as {@code @AliasFor("name")}.
   *
   * @return the target attribute name
   */
  String value() default "";
}
