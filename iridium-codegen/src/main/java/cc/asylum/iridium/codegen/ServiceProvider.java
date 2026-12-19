package cc.asylum.iridium.codegen;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Declares that a type should be registered as a
 * {@link java.util.ServiceLoader}
 * provider.
 *
 * <p>
 * The processor writes {@code META-INF/services} entries and, for
 * annotation processors, Gradle incremental-compilation metadata.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface ServiceProvider {

  /**
   * Explicit service contracts this type is registered under.
   *
   * @return the contract types; empty to infer them from the type hierarchy
   */
  Class<?>[] value() default {};

  /**
   * Services that should be ordered before this one.
   *
   * @return the predecessor contract types
   */
  Class<?>[] before() default {};

  /**
   * Services that should be ordered after this one.
   *
   * @return the successor contract types
   */
  Class<?>[] after() default {};

  /**
   * Whether the generated processor entry is isolating for incremental
   * compilation.
   *
   * @return {@code true} for an isolating processor, {@code false} for an
   *         aggregating one
   */
  boolean isolating() default false;
}
