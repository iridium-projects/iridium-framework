package io.iridium4j.web.router;

import io.iridium4j.core.util.PathUtils;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * A registered mapping between an HTTP method and path pattern and its
 * {@link Handler}.
 */
public final class Route {

  private final String method;
  private final String path;
  private final String signature;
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
   * @param method  the HTTP method
   * @param path    the path pattern
   * @param handler the handler invoked on a match
   */
  public Route(final String method, final String path, final Handler handler) {
    this.method = Request.normalizeMethod(method);
    this.path = path;
    this.segments = Request.split(path);
    this.names = new String[this.segments.length];
    this.variables = new boolean[this.segments.length];
    this.handler = handler;
    this.readsBody = handler.readsBody();
    this.blocking = handler.blocking();
    this.exact = !path.contains("{");

    int count = 0;
    for (int i = 0; i < this.segments.length; i++) {
      final String variable = PathUtils.variable(this.segments[i]);
      if (variable == null) {
        continue;
      }

      this.names[i] = variable;
      this.variables[i] = true;
      count++;
    }
    this.variableCount = count;
    this.signature = buildSignature(this.method, this.segments, this.variables);
  }

  /**
   * Computes the canonical route signature ({@code "METHOD /a/{}/b"}) for a
   * method and path pattern, collapsing every {@code {varName}} placeholder to
   * {@code {}}.
   *
   * @param method the HTTP method
   * @param path   the route path pattern
   * @return the canonical route signature
   */
  public static String canonicalSignature(final String method, final String path) {
    final String normalizedMethod = Request.normalizeMethod(method);
    final String normalizedPath = PathUtils.normalize(path);
    final String[] parts = PathUtils.segments(normalizedPath);
    if (parts.length == 1 && parts[0].isEmpty()) {
      return normalizedMethod + " /";
    }

    final StringBuilder out = new StringBuilder(normalizedMethod.length() + 1 + normalizedPath.length());
    out.append(normalizedMethod).append(' ');
    for (int i = 1; i < parts.length; i++) {
      out.append('/');
      out.append(PathUtils.variable(parts[i]) != null ? "{}" : parts[i]);
    }

    return out.toString();
  }

  private static String buildSignature(
    final String method,
    final String[] segments,
    final boolean[] variables
  ) {
    if (segments.length == 1 && segments[0].isEmpty()) {
      return method + " /";
    }

    final StringBuilder out = new StringBuilder();
    out.append(method).append(' ');
    for (int i = 1; i < segments.length; i++) {
      out.append('/');
      out.append(variables[i] ? "{}" : segments[i]);
    }

    return out.toString();
  }

  /**
   * Returns the normalized HTTP method.
   *
   * @return the normalized HTTP method
   */
  public String method() {
    return this.method;
  }

  /**
   * Returns the path pattern.
   *
   * @return the path pattern
   */
  public String path() {
    return this.path;
  }

  /**
   * Returns the canonical route signature ({@code "METHOD /a/{}/b"}).
   *
   * @return the canonical route signature
   */
  public String signature() {
    return this.signature;
  }

  /**
   * Returns the handler invoked on a match.
   *
   * @return the handler
   */
  public Handler handler() {
    return this.handler;
  }

  /**
   * Returns whether the handler consumes the request body.
   *
   * @return {@code true} if the handler reads the body
   */
  public boolean readsBody() {
    return this.readsBody;
  }

  /**
   * Returns whether the handler is marked as blocking.
   *
   * @return {@code true} if the handler is blocking
   */
  public boolean blocking() {
    return this.blocking;
  }

  /**
   * Checks whether actual path segments match this route without allocating a
   * path-variable map.
   *
   * @param actual the request path segments
   * @return {@code true} when the route matches
   */
  public boolean matches(final String[] actual) {
    if (this.segments.length != actual.length) {
      return false;
    }

    for (int i = 0; i < this.segments.length; i++) {
      if (!this.variables[i] && !this.segments[i].equals(actual[i])) {
        return false;
      }
    }

    return true;
  }

  /**
   * Returns whether the path has no variables and can be matched directly.
   *
   * @return {@code true} for an exact route
   */
  public boolean exact() {
    return this.exact;
  }

  /**
   * Matches actual path segments against this route and captures variables.
   *
   * @param actual the request path segments
   * @return the captured variables, or {@code null} when the route does not match
   */
  public Map<String, String> match(final String[] actual) {
    if (this.segments.length != actual.length) {
      return null;
    }

    if (this.variableCount == 0) {
      for (int i = 0; i < this.segments.length; i++) {
        if (!this.segments[i].equals(actual[i])) {
          return null;
        }
      }
      return Router.NO_VARIABLES;
    }

    final Map<String, String> captured = this.variableCount == 1 ? null : new LinkedHashMap<>(this.variableCount);
    int singleIndex = -1;

    for (int i = 0; i < this.segments.length; i++) {
      if (this.variables[i]) {
        if (this.variableCount == 1) {
          singleIndex = i;
        } else {
          captured.put(this.names[i], actual[i]);
        }
        continue;
      }

      if (!this.segments[i].equals(actual[i])) {
        return null;
      }
    }

    return this.variableCount == 1
      ? Map.of(this.names[singleIndex], actual[singleIndex])
      : captured;
  }
}
