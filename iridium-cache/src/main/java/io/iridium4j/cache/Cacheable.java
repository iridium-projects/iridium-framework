package io.iridium4j.cache;

import io.iridium4j.core.aop.InterceptorBinding;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Caches the return value of a managed bean method in a named
 * {@link CacheBackend}.
 *
 * <p>Supports {@code {paramName}} key interpolation resolved against the
 * method's declared parameter names and runtime arguments. When {@link #key()}
 * is empty, arguments are joined with {@code ":"} (or the method name is used
 * for no-arg methods).
 */
@Documented
@InterceptorBinding(CacheInterceptor.class)
@Target({ ElementType.TYPE, ElementType.METHOD, ElementType.ANNOTATION_TYPE })
@Retention(RetentionPolicy.RUNTIME)
public @interface Cacheable {

  /**
   * Name of the cache storing entries produced by this method.
   *
   * @return cache name
   */
  String cache();

  /**
   * Optional key template supporting {@code {paramName}} placeholders.
   *
   * @return key template, or empty string for automatic argument-based keys
   */
  String key() default "";

  /**
   * Time-to-live in seconds; negative or zero disables expiration.
   *
   * @return TTL in seconds, defaulting to {@code -1} (no expiration)
   */
  int ttl() default -1;
}
