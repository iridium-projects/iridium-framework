package cc.asylum.iridium.serialization.codegen;

import cc.asylum.iridium.serialization.Serializable;

import javax.lang.model.element.TypeElement;
import javax.lang.model.type.TypeMirror;

/**
 * Describes a generated serialization target for one type and format.
 *
 * @param type the annotated type element
 * @param valueType the mirrored value type
 * @param format the serialization format
 * @param targetPackage the package of the generated target
 * @param targetClass the simple name of the generated target
 */
public record SerializationTargetModel(
    TypeElement type,
    TypeMirror valueType,
    Serializable.Format format,
    String targetPackage,
    String targetClass
) {}
