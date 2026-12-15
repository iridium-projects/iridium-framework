package cc.asylum.iridium.web.controller.mapping;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Meta-annotation declaring the HTTP method handled by a mapping annotation
 * such as {@link GET} or {@link POST}.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.ANNOTATION_TYPE)
public @interface HttpMapping {

  /**
   * HTTP method name, for example {@code "GET"}.
   *
   * @return the method name
   */
  String method();
}
