package cc.asylum.iridium.config.processor.binding;

import cc.asylum.forgery.expr.Expr;

/**
 * A constructor argument bound from configuration.
 *
 * @param code expression that reads the value
 * @param result whether {@code code} evaluates to a {@code Result}
 * @param name local variable name used when composing the constructor call
 */
public record ConfigPiece(Expr code, boolean result, String name) {
}
