package cc.asylum.iridium.codegen;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface Service {

  Class<?>[] value() default {};

  Class<?>[] before() default {};

  Class<?>[] after() default {};

  boolean isolating() default false;
}
