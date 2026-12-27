package io.iridium4j.web.processor.client;

import io.iridium4j.codegen.code.Exprs;
import io.iridium4j.codegen.code.Types;
import io.iridium4j.core.annotation.Internal;
import io.iridium4j.forgery.expr.Expr;
import io.iridium4j.forgery.model.TypeRef;
import io.iridium4j.web.http.HttpClients;

import java.util.ArrayList;
import java.util.List;

/**
 * Builds request path expressions for generated clients, encoding path
 * variables via {@link HttpClients#pathSegment(Object)} and appending encoded
 * query parameters via {@link HttpClients#withQuery(String, Object...)}.
 */
@Internal
public final class ClientPath {

  static final TypeRef CLIENTS = Types.of(HttpClients.class);

  private ClientPath() {
  }

  /**
   * Builds an expression that renders a path with its encoded path variables
   * and query parameters.
   *
   * @param path     the path template containing {@code {name}} placeholders
   * @param pathArgs alternating variable names and argument names
   * @param query    alternating query parameter names and argument names
   * @return the path expression
   */
  public static Expr expression(
    final String path,
    final List<String> pathArgs,
    final List<String> query
  ) {
    final List<Expr> parts = new ArrayList<>();

    int cursor = 0;
    while (cursor < path.length()) {
      final int open = path.indexOf('{', cursor);
      if (open < 0) {
        parts.add(Expr.lit(path.substring(cursor)));
        break;
      }

      final int close = path.indexOf('}', open);
      if (close < 0) {
        parts.add(Expr.lit(path.substring(cursor)));
        break;
      }

      if (open > cursor) {
        parts.add(Expr.lit(path.substring(cursor, open)));
      }

      parts.add(argument(path.substring(open + 1, close), pathArgs));
      cursor = close + 1;
    }

    if (parts.isEmpty()) {
      parts.add(Expr.lit(path));
    }

    final Expr base = Exprs.concat(parts);
    if (query.isEmpty()) {
      return base;
    }

    final List<Expr> queryArgs = new ArrayList<>(1 + query.size());
    queryArgs.add(base);
    for (int i = 0; i < query.size(); i += 2) {
      queryArgs.add(Expr.lit(query.get(i)));
      queryArgs.add(Exprs.name(query.get(i + 1)));
    }

    return Exprs.invokeStatic(CLIENTS, "withQuery", queryArgs);
  }

  private static Expr argument(final String name, final List<String> args) {
    for (int i = 0; i < args.size(); i += 2) {
      if (args.get(i).equals(name)) {
        return Exprs.invokeStatic(CLIENTS, "pathSegment", Exprs.name(args.get(i + 1)));
      }
    }

    return Expr.lit("");
  }
}
