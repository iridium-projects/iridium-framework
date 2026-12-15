package cc.asylum.iridium.data.specification.annotation;

import cc.asylum.iridium.data.specification.MissingPathVarPolicy;
import cc.asylum.iridium.data.specification.OnTypeMismatch;
import cc.asylum.iridium.data.specification.Specification;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Repeatable;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Declares a single query predicate on a controller method parameter or
 * specification interface, binding an entity property {@link #path()} to a
 * {@link Specification} filter operator.
 *
 * <p>Repeat this annotation, or combine predicates with {@link And}, {@link Or},
 * {@link Conjunction}, or {@link Disjunction}.
 */
@Documented
@Repeatable(And.class)
@Retention(RetentionPolicy.RUNTIME)
@Target({
  ElementType.PARAMETER,
  ElementType.TYPE
})
public @interface Spec {

  /**
   * Returns the entity property path to filter on (for example, {@code "firstName"}
   * or {@code "address.city"}).
   *
   * @return the property path
   */
  String path();

  /**
   * Returns the {@link Specification} operator type applied to the resolved value.
   *
   * @return the specification filter class
   */
  @SuppressWarnings("rawtypes")
  Class<? extends Specification> spec();

  /**
   * Returns the HTTP query parameter names supplying filter values.
   *
   * <p>When empty (and {@link #headers()}, {@link #pathVars()}, and
   * {@link #jsonPaths()} are also empty), defaults to {@link #path()}.
   *
   * @return the query parameter names
   */
  String[] params() default {};

  /**
   * Returns the character used to split multi-valued query parameters.
   *
   * <p>A value of {@code 0} disables delimiter splitting.
   *
   * @return the parameter separator character
   */
  char paramSeparator() default 0;

  /**
   * Returns the URI path variable names supplying filter values.
   *
   * @return the path variable names
   */
  String[] pathVars() default {};

  /**
   * Returns the HTTP request header names supplying filter values.
   *
   * @return the header names
   */
  String[] headers() default {};

  /**
   * Returns the JSONPath expressions used to extract filter values from a JSON
   * request body.
   *
   * @return the JSONPath expressions
   */
  String[] jsonPaths() default {};

  /**
   * Returns operator-specific configuration arguments (such as date/time format
   * patterns).
   *
   * @return the configuration values
   */
  String[] config() default {};

  /**
   * Returns constant values for static query predicates not bound to any HTTP
   * parameter.
   *
   * <p>Supplying {@code constVal} takes precedence over {@link #defaultVal()}.
   *
   * @return the constant values
   */
  String[] constVal() default {};

  /**
   * Returns fallback values used when the bound request parameter is absent or empty.
   *
   * @return the default values
   */
  String[] defaultVal() default {};

  /**
   * Returns the policy applied when a request parameter value cannot be
   * converted to the target property type.
   *
   * @return the type-mismatch policy
   */
  OnTypeMismatch onTypeMismatch() default OnTypeMismatch.EMPTY_RESULT;

  /**
   * Returns the policy applied when a path variable referenced by
   * {@link #pathVars()} is absent from the matched route.
   *
   * @return the missing path-variable policy
   */
  MissingPathVarPolicy missingPathVarPolicy() default MissingPathVarPolicy.EXCEPTION;

  /**
   * Returns a human-readable description of the HTTP parameter for API documentation.
   *
   * @return the parameter description
   */
  String description() default "";
}
