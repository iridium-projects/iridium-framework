package cc.asylum.iridium.serialization;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target(ElementType.TYPE)
@Retention(RetentionPolicy.CLASS)
public @interface Serializable {

  Format[] value() default Format.JSON;

  enum Format {
    JSON,
    XML,
  }
}
