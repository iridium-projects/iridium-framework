package io.iridium4j.validation.processor.check;

import io.iridium4j.forgery.expr.Expr;
import io.iridium4j.forgery.stmt.Stmt;
import io.iridium4j.codegen.code.Exprs;
import io.iridium4j.core.annotation.Internal;
import io.iridium4j.validation.annotation.Email;
import io.iridium4j.validation.annotation.Pattern;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Emits checks for {@link Pattern} and {@link Email}.
 */
@Internal
public final class TextChecks implements ConstraintCheck {

  /**
   * The regular expression used to validate email addresses.
   */
  public static final String EMAIL_REGEX = "^[^@\\s]+@[^@\\s.]+(\\.[^@\\s.]+)+$";

  /**
   * {@inheritDoc}
   */
  @Override
  public List<Stmt> emit(final ValidatedField field, final Map<String, String> patterns) {
    final List<Stmt> statements = new ArrayList<>();
    final Pattern pattern = field.element().getAnnotation(Pattern.class);
    if (pattern != null) {
      statements.add(match(field, named(patterns, pattern.regexp()), "must match " + pattern.regexp()));
    }

    if (field.element().getAnnotation(Email.class) != null) {
      statements.add(match(field, named(patterns, EMAIL_REGEX), "must be a valid email address"));
    }

    return statements;
  }

  private Stmt match(final ValidatedField field, final String pattern, final String message) {
    final Expr acc = field.accessor();
    return Violations.when(
        acc.ne(Expr.nil()).and(Exprs.name(pattern).invoke("matcher", acc).invoke("matches").not()),
        field,
        message,
        acc);
  }

  private static String named(final Map<String, String> patterns, final String regexp) {
    for (final Map.Entry<String, String> entry : patterns.entrySet()) {
      if (entry.getValue().equals(regexp)) {
        return entry.getKey();
      }
    }

    throw new IllegalStateException(regexp);
  }
}
