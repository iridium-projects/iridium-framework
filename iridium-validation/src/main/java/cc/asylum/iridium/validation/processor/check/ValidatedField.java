package cc.asylum.iridium.validation.processor.check;

import cc.asylum.forgery.expr.Expr;
import cc.asylum.iridium.core.annotation.Internal;

import javax.lang.model.element.Element;
import javax.lang.model.type.TypeMirror;

/**
 * Describes a field targeted by constraint checks.
 *
 * @param name the field name
 * @param type the field type
 * @param element the field element
 * @param accessor an expression reading the field
 */
@Internal
public record ValidatedField(String name, TypeMirror type, Element element, Expr accessor) {
}
