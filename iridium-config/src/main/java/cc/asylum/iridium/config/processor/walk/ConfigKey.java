package cc.asylum.iridium.config.processor.walk;

import cc.asylum.forgery.expr.Expr;
import cc.asylum.iridium.codegen.code.Exprs;

/**
 * A configuration key being built during the walk, either as a literal path or
 * as an expression assembled at runtime.
 *
 * @param literal the literal path, when the key is fully known
 * @param index the index expression name, when the key is indexed
 * @param suffix the property suffix after the index
 * @param expression the runtime expression, when the key is dynamic
 */
public record ConfigKey(String literal, String index, String suffix, Expr expression) {

  /**
   * Creates a key from a literal property path.
   *
   * @param value the property path
   * @return the literal key
   */
  public static ConfigKey literal(final String value) {
     return new ConfigKey(value, null, "", null);
  }

  private static ConfigKey expression(final Expr expression) {
     return new ConfigKey(null, null, "", expression);
  }

  /**
   * Returns the key of the named child property.
   *
   * @param name the child property name
   * @return the child key
   */
  public ConfigKey child(final String name) {
    if (expression != null) {
       return expression(expression.concat(Expr.lit("." + name)));
    }
    if (index == null) {
       return literal(literal.isEmpty() ? name : literal + "." + name);
    }
    if (suffix.isEmpty()) {
       return new ConfigKey(literal, index, name, null);
    }
     return new ConfigKey(literal, index, suffix + "." + name, null);
  }

  /**
   * Returns the key indexed by the given expression name.
   *
   * @param indexName the name of the index expression
   * @return the indexed key
   */
  public ConfigKey indexed(final String indexName) {
    if (expression != null || index != null) {
       return expression(code().concat(Expr.lit("[")).concat(Exprs.name(indexName)).concat(Expr.lit("]")));
    }
     return new ConfigKey(literal, indexName, "", null);
  }

  /**
   * Returns the expression that evaluates the key string.
   *
   * @return the key expression
   */
  public Expr code() {
    if (expression != null) {
      return expression;
    }
    if (index == null) {
      return Expr.lit(literal);
    }
    if (suffix.isEmpty()) {
      return Expr.lit(literal + "[").concat(Exprs.name(index)).concat(Expr.lit("]"));
    }
    return Expr.lit(literal + "[").concat(Exprs.name(index)).concat(Expr.lit("]." + suffix));
  }
}
