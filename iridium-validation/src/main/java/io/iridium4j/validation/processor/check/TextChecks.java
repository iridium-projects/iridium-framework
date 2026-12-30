package io.iridium4j.validation.processor.check;

import io.iridium4j.codegen.code.Exprs;
import io.iridium4j.codegen.model.MergedAnnotation;
import io.iridium4j.codegen.model.MergedAnnotations;
import io.iridium4j.core.annotation.Internal;
import io.iridium4j.forgery.expr.Expr;
import io.iridium4j.forgery.stmt.Stmt;
import io.iridium4j.validation.annotation.Email;
import io.iridium4j.validation.annotation.Pattern;

import javax.lang.model.util.Elements;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Emits checks for {@link Pattern} and {@link Email} (direct or composed).
 */
@Internal
public final class TextChecks implements ConstraintCheck {

  /**
   * The regular expression used to validate email addresses. Uses possessive
   * quantifiers so matching runs in O(1) stack space without recursive
   * backtracking.
   */
  public static final String EMAIL_REGEX = "^[^@\\s]++@[^@\\s.]++(?:\\.[^@\\s.]++)++$";

  /**
   * Maximum permitted length of an email address (RFC 5321).
   */
  public static final int MAX_EMAIL_LENGTH = 254;

  private final Elements elements;

  /**
   * Creates text checks without element utilities.
   */
  public TextChecks() {
    this(null);
  }

  /**
   * Creates text checks using the given element utilities.
   *
   * @param elements the element utilities (may be {@code null})
   */
  public TextChecks(final Elements elements) {
    this.elements = elements;
  }

  /**
   * {@inheritDoc}
   */
  @Override
  public List<Stmt> emit(final ValidatedField field, final Map<String, String> patterns) {
    final List<Stmt> statements = new ArrayList<>();
    final MergedAnnotations merged = MergedAnnotations.from(this.elements, field.element());
    final List<MergedAnnotation> mergedPatterns = merged.all(Pattern.class);
    if (!mergedPatterns.isEmpty()) {
      for (final MergedAnnotation mergedPattern : mergedPatterns) {
        final String regexp = mergedPattern.string("regexp");
        statements.add(this.match(field, this.named(patterns, regexp), "must match " + regexp));
      }
    } else {
      final Pattern pattern = field.element().getAnnotation(Pattern.class);
      if (pattern != null) {
        statements.add(this.match(field, this.named(patterns, pattern.regexp()), "must match " + pattern.regexp()));
      }
    }

    if (merged.isPresent(Email.class) || field.element().getAnnotation(Email.class) != null) {
      statements.add(this.matchEmail(field, this.named(patterns, EMAIL_REGEX)));
    }

    return statements;
  }

  private Stmt match(final ValidatedField field, final String pattern, final String message) {
    final Expr acc = field.accessor();
    return Violations.when(
      acc.ne(Expr.nil()).and(Exprs.name(pattern).invoke("matcher", acc).invoke("matches").not()),
      field,
      message,
      acc
    );
  }

  private Stmt matchEmail(final ValidatedField field, final String pattern) {
    final Expr acc = field.accessor();
    final Expr condition = acc.ne(Expr.nil()).and(
      acc.invoke("length").gt(Expr.lit(MAX_EMAIL_LENGTH))
        .or(Exprs.name(pattern).invoke("matcher", acc).invoke("matches").not())
    );
    return Violations.when(condition, field, "must be a valid email address", acc);
  }

  private String named(final Map<String, String> patterns, final String regexp) {
    for (final Map.Entry<String, String> entry : patterns.entrySet()) {
      if (entry.getValue().equals(regexp)) {
        return entry.getKey();
      }
    }

    throw new IllegalStateException(regexp);
  }
}
