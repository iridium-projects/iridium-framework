package cc.asylum.iridium.serialization.codegen;

import cc.asylum.iridium.serialization.Serializable;

import javax.lang.model.element.TypeElement;
import javax.lang.model.type.TypeMirror;

public record SerializationTargetModel(
    TypeElement type,
    TypeMirror valueType,
    Serializable.Format format,
    String targetPackage,
    String targetClass
) {}
