package io.iridium4j.cache;

import io.iridium4j.core.aop.InvocationContext;

import java.util.List;
import java.util.Objects;

/**
 * Resolves cache entry keys from an {@link InvocationContext} using optional
 * {@code {paramName}} template placeholders.
 */
final class CacheKeys {

  private CacheKeys() {
  }

  static String resolve(final String template, final InvocationContext context) {
    final List<String> paramNames = context.parameterNames();
    final Object[] arguments = context.arguments();

    if (template == null || template.isEmpty()) {
      if (arguments.length == 0) {
        return context.method().name();
      }
      final StringBuilder joined = new StringBuilder();
      for (int i = 0; i < arguments.length; i++) {
        if (i > 0) {
          joined.append(':');
        }
        joined.append(Objects.toString(arguments[i]));
      }
      return joined.toString();
    }

    if (!template.contains("{")) {
      return template;
    }

    final StringBuilder out = new StringBuilder(template.length());
    int cursor = 0;
    while (cursor < template.length()) {
      final int open = template.indexOf('{', cursor);
      if (open < 0) {
        out.append(template, cursor, template.length());
        break;
      }
      out.append(template, cursor, open);
      final int close = template.indexOf('}', open + 1);
      if (close < 0) {
        out.append(template, open, template.length());
        break;
      }
      final String name = template.substring(open + 1, close).trim();
      final int index = paramNames.indexOf(name);
      if (index < 0 || index >= arguments.length) {
        throw new IllegalArgumentException(
          "Unknown cache key placeholder '{" + name + "}' on method "
            + context.method().targetType().getName() + "#" + context.method().name()
        );
      }
      out.append(Objects.toString(arguments[index]));
      cursor = close + 1;
    }
    return out.toString();
  }
}
