package cc.asylum.iridium.web.router;

import java.util.LinkedHashMap;
import java.util.Map;

import cc.asylum.iridium.core.util.PathUtils;

/**
 * A registered mapping between an HTTP method and path pattern and its
 * {@link Handler}.
 */
public final class Route {

  private final String method;
  private final String path;
  private final String[] segments;
  private final String[] names;
  private final boolean[] variables;
  private final int variableCount;
  private final Handler handler;
  private final boolean readsBody;
  private final boolean blocking;
  private final boolean exact;

  /**
   * Creates a route, parsing any {@code {name}} path variables.
   *
   * @param method the HTTP method
   * @param path the path pattern
   * @param handler the handler invoked on a match
   */
  public Route(final String method, final String path, final Handler handler) {
    this.method = Request.normalizeMethod(method);
    this.path = path;
    this.segments = Request.split(path);
    this.names = new String[segments.length];
    this.variables = new boolean[segments.length];
    this.handler = handler;
    this.readsBody = handler.readsBody();
    this.blocking = handler.blocking();
    this.exact = !path.contains("{");

    int count = 0;
    for (int i = 0; i < segments.length; i++) {
      final String variable = PathUtils.variable(segments[i]);

      if (variable == null) {
        continue;
      }

      names[i] = variable;
      variables[i] = true;
      count++;
    }
    this.variableCount = count;
  }

  /**
   * @return the normalized HTTP method
   */
  public String method() {
    return method;
  }

  /**
   * @return the path pattern
   */
  public String path() {
    return path;
  }

  /**
   * @return the handler invoked on a match
   */
  public Handler handler() {
    return handler;
  }

  /**
   * @return whether the handler consumes the request body
   */
  public boolean readsBody() {
    return readsBody;
  }

  /**
   * @return whether the handler is marked as blocking
   */
  public boolean blocking() {
    return blocking;
  }

  /**
   * Checks whether actual path segments match this route without allocating a
   * path-variable map.
   *
   * @param actual the request path segments
   * @return {@code true} when the route matches
   */
  public boolean matches(final String[] actual) {
    if (segments.length != actual.length) {
      return false;
    }

    for (int i = 0; i < segments.length; i++) {
      if (!variables[i] && !segments[i].equals(actual[i])) {
        return false;
      }
    }

    return true;
  }

  /**
   * @return whether the path has no variables and can be matched directly
   */
  public boolean exact() {
    return exact;
  }

  /**
   * Matches actual path segments against this route and captures variables.
   *
   * @param actual the request path segments
   * @return the captured variables, or {@code null} when the route does not
   *     match
   */
  public Map<String, String> match(final String[] actual) {
    if (segments.length != actual.length) {
      return null;
    }

    if (variableCount == 0) {
      for (int i = 0; i < segments.length; i++) {
        if (!segments[i].equals(actual[i])) {
          return null;
        }
      }
      return Router.NO_VARIABLES;
    }

    Map<String, String> captured = variableCount == 1 ? null : new LinkedHashMap<>(variableCount);
    int singleIndex = -1;

    for (int i = 0; i < segments.length; i++) {
      if (variables[i]) {
        if (variableCount == 1) {
          singleIndex = i;
        } else {
          captured.put(names[i], actual[i]);
        }
        continue;
      }

      if (!segments[i].equals(actual[i])) {
        return null;
      }
    }

    return variableCount == 1
        ? Map.of(names[singleIndex], actual[singleIndex])
        : captured;
  }
}
