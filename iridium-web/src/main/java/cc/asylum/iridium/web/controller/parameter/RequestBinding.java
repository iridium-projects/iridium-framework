package cc.asylum.iridium.web.controller.parameter;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Meta-annotation declaring the {@link BindingSource} used by a parameter
 * binding annotation such as {@link RequestParam}.
 */
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.ANNOTATION_TYPE)
public @interface RequestBinding {

  /**
   * Source the annotated parameter is read from.
   *
   * @return the binding source
   */
  BindingSource value();
}
