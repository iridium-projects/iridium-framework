package cc.asylum.iridium.config.processor.binding;

import cc.asylum.forgery.expr.Expr;

/**
 * A bound configuration expression together with whether it yields a
 * {@code Result}.
 *
 * @param code expression that reads the value
 * @param result whether {@code code} evaluates to a {@code Result}
 */
public record ConfigBound(Expr code, boolean result) {
}
