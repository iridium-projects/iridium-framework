package io.iridium4j.validation.processor.check;

import io.iridium4j.forgery.expr.Expr;
import io.iridium4j.forgery.stmt.Stmt;
import io.iridium4j.codegen.code.Blocks;
import io.iridium4j.codegen.code.Exprs;
import io.iridium4j.codegen.model.MergedAnnotations;
import io.iridium4j.core.annotation.Internal;
import io.iridium4j.validation.ConstraintViolation;
import io.iridium4j.validation.annotation.Sensitive;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Helpers for emitting violation-recording statements in generated validators.
 */
@Internal
public final class Violations {

  /**
   * The generated local holding the collected violations list.
   */
  public static final Expr LIST = Exprs.name("violations");

  /**
   * The generated parameter holding the value under validation.
   */
  public static final Expr VALUE = Exprs.name("value");

  private static final List<String> SENSITIVE_SUBSTRINGS = List.of(
    "password",
    "passwd",
    "passphrase",
    "secret",
    "token",
    "apikey",
    "api_key",
    "credential",
    "authorization",
    "cookie",
    "privatekey",
    "private_key"
  );

  private static final Set<String> SENSITIVE_WORDS = Set.of(
    "pin",
    "cvv",
    "cvc",
    "ssn"
  );

  private Violations() {
  }

  /**
   * Emits a statement adding a violation.
   *
   * @param path     the field path expression
   * @param message  the message expression
   * @param rejected the rejected-value expression
   * @return the emitted statement
   */
  public static Stmt add(final Expr path, final Expr message, final Expr rejected) {
    return Blocks.expr(LIST.invoke("add", Exprs.new_(ConstraintViolation.class, path, message, rejected)));
  }

  /**
   * Emits a conditional statement adding a violation when {@code condition}
   * holds. Sensitive fields redact the rejected value to {@code null}.
   *
   * @param condition the violation condition
   * @param field     the validated field
   * @param message   the violation message
   * @param rejected  the rejected-value expression
   * @return the emitted statement
   */
  public static Stmt when(
    final Expr condition,
    final ValidatedField field,
    final String message,
    final Expr rejected
  ) {
    final Expr effectiveRejected = isSensitive(field) ? Expr.nil() : rejected;
    return Blocks.ifThen(condition, add(Expr.lit(field.name()), Expr.lit(message), effectiveRejected));
  }

  /**
   * Reports whether a validated field is marked {@link Sensitive} or has a
   * sensitive credential/PII field name whose rejected value must be redacted.
   *
   * @param field the validated field
   * @return {@code true} if the rejected value should be redacted
   */
  public static boolean isSensitive(final ValidatedField field) {
    if (field == null) {
      return false;
    }

    if (field.element() != null
      && (field.element().getAnnotation(Sensitive.class) != null
        || MergedAnnotations.from(field.element()).isPresent(Sensitive.class))) {
      return true;
    }

    return isSensitiveName(field.name());
  }

  /**
   * Reports whether a field name matches a sensitive credential or PII token.
   *
   * @param name the field name
   * @return {@code true} if the name is considered sensitive
   */
  public static boolean isSensitiveName(final String name) {
    if (name == null || name.isBlank()) {
      return false;
    }

    final String lower = name.toLowerCase(Locale.ROOT);
    final String compact = lower.replace("_", "").replace("-", "");
    for (final String token : SENSITIVE_SUBSTRINGS) {
      if (lower.contains(token) || compact.contains(token)) {
        return true;
      }
    }

    for (final String word : words(name)) {
      if (SENSITIVE_WORDS.contains(word)) {
        return true;
      }
    }

    return false;
  }

  private static List<String> words(final String name) {
    final List<String> tokens = new ArrayList<>();
    final StringBuilder current = new StringBuilder();
    final int length = name.length();
    for (int i = 0; i < length; i++) {
      final char ch = name.charAt(i);
      if (!Character.isLetter(ch)) {
        if (!current.isEmpty()) {
          tokens.add(current.toString().toLowerCase(Locale.ROOT));
          current.setLength(0);
        }
        continue;
      }

      if (!current.isEmpty() && Character.isUpperCase(ch)) {
        final char prev = name.charAt(i - 1);
        final boolean prevLower = Character.isLowerCase(prev);
        final boolean acronymEnd = Character.isUpperCase(prev)
          && i + 1 < length
          && Character.isLowerCase(name.charAt(i + 1));
        if (prevLower || acronymEnd) {
          tokens.add(current.toString().toLowerCase(Locale.ROOT));
          current.setLength(0);
        }
      }

      current.append(ch);
    }

    if (!current.isEmpty()) {
      tokens.add(current.toString().toLowerCase(Locale.ROOT));
    }

    return tokens;
  }
}
