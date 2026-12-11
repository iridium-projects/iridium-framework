package cc.asylum.iridium.core.hook;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a method to be invoked when the application shuts down.
 *
 * <p>Annotated methods must be declared on a {@code @Register} type. A
 * {@link ShutdownHook} is generated for each annotated method; hooks run in
 * priority order.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.CLASS)
public @interface OnShutdown {

  /**
   * The shutdown priority; higher values run first.
   *
   * @return the hook priority
   */
  int priority() default 0;
}
