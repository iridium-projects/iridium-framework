package cc.asylum.iridium.web.controller;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a controller or controller method as potentially blocking so its handler
 * is dispatched away from the web server's IO thread.
 *
 * <p>Can be placed directly on a controller class or method, or used as a
 * meta-annotation on an integration annotation.
 */
@Target({ElementType.METHOD, ElementType.TYPE, ElementType.ANNOTATION_TYPE})
@Retention(RetentionPolicy.RUNTIME)
public @interface Blocking {
}
