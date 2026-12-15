package cc.asylum.iridium.web.http;

import cc.asylum.iridium.codegen.Register;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks an interface for which a client implementation is generated. Each
 * abstract method must be annotated with {@link RequestMapping}.
 */
@Register(suffix = "Client")
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.CLASS)
public @interface HttpClient {

  /**
   * Name of the generated client bean.
   *
   * @return the bean name
   */
  String value();

  /**
   * Base URL prepended to every request path.
   *
   * @return the base URL
   */
  String url();
}
