package io.iridium4j.cache;

import io.iridium4j.core.aop.InterceptorBinding;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Evicts a single entry or all entries from a named {@link CacheBackend} after
 * the annotated method completes normally.
 */
@Documented
@InterceptorBinding(CacheEvictInterceptor.class)
@Target({ ElementType.TYPE, ElementType.METHOD, ElementType.ANNOTATION_TYPE })
@Retention(RetentionPolicy.RUNTIME)
public @interface CacheEvict {

  /**
   * Name of the cache to evict from.
   *
   * @return cache name
   */
  String cache();

  /**
   * Optional key template supporting {@code {paramName}} placeholders. Ignored
   * when {@link #allEntries()} is {@code true}.
   *
   * @return key template, or empty string for automatic argument-based keys
   */
  String key() default "";

  /**
   * Whether to clear every entry in {@link #cache()} instead of evicting a
   * single key.
   *
   * @return {@code true} to clear the entire cache
   */
  boolean allEntries() default false;
}
