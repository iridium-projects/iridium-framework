package cc.asylum.iridium.web.controller.parameter;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Binds a controller parameter to the request body.
 */
@RequestBinding(BindingSource.BODY)
@Target(ElementType.PARAMETER)
@Retention(RetentionPolicy.CLASS)
public @interface RequestBody {

  /**
   * Whether a body must be present.
   *
   * @return {@code true} if absence is a bad request, {@code true} by default
   */
  boolean required() default true;
}
