package io.iridium4j.serialization.processor;

import io.iridium4j.forgery.expr.Expr;
import io.iridium4j.forgery.model.TypeRef;
import io.iridium4j.codegen.Processing;
import io.iridium4j.codegen.code.Exprs;
import io.iridium4j.codegen.code.Types;
import io.iridium4j.codegen.model.Diagnostics;
import io.iridium4j.codegen.model.Elements;
import io.iridium4j.codegen.write.SourceWriter;
import io.iridium4j.core.annotation.Internal;
import io.iridium4j.serialization.Serializable;
import io.iridium4j.serialization.SerializationTarget;
import io.iridium4j.serialization.SerializationType;

import javax.annotation.processing.Filer;
import javax.annotation.processing.Messager;
import javax.lang.model.element.Element;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;

/**
 * Writes generated {@link SerializationTarget} implementations for
 * {@link Serializable} types. This is an internal code-generation helper.
 */
@Internal
public final class SerializationWriter {

  private final Messager messager;

  /**
   * Creates a writer that reports diagnostics through {@code messager}.
   *
   * @param messager the diagnostics sink
   */
  public SerializationWriter(final Messager messager) {
    this.messager = messager;
  }

  /**
   * Writes the serialization target for a type using {@code processing}.
   *
   * @param processing the current processing context
   * @param pkg        the target package
   * @param type       the annotated type
   * @param format     the serialization format
   * @return {@code true} if a target was generated
   */
  public boolean write(
    final Processing processing,
    final String pkg,
    final TypeElement type,
    final Serializable.Format format
  ) {
    if (!this.isPublicHierarchy(type)) {
      Diagnostics.error(
        this.messager,
        type,
        "@Serializable types and their enclosing types must be public"
      );
      return false;
    }

    this.wrapper(processing.filer(), pkg, type, format, Elements.includeTimestamps(processing));
    return true;
  }

  /**
   * Writes the serialization target for a type.
   *
   * @param filer the filer used to emit sources
   * @param pkg the target package
   * @param type the annotated type
   * @param format the serialization format
   * @return {@code true} if a target was generated
   */
  public boolean write(
    final Filer filer,
    final String pkg,
    final TypeElement type,
    final Serializable.Format format
  ) {
    if (!this.isPublicHierarchy(type)) {
      Diagnostics.error(
        this.messager,
        type,
        "@Serializable types and their enclosing types must be public"
      );
      return false;
    }

    this.wrapper(filer, pkg, type, format, false);
    return true;
  }

  private boolean isPublicHierarchy(final TypeElement type) {
    Element current = type;
    while (current instanceof final TypeElement enclosing) {
      if (!enclosing.getModifiers().contains(Modifier.PUBLIC)) {
        return false;
      }
      current = enclosing.getEnclosingElement();
    }
    return true;
  }

  /**
   * Returns the generated target class name for a type and format.
   *
   * @param type   the source type
   * @param format the serialization format
   * @return the generated simple class name
   */
  public static String targetName(final TypeElement type, final Serializable.Format format) {
    return Elements.generatedNamePrefix(type) + suffix(format) + "SerializationTarget";
  }

  private static String suffix(final Serializable.Format format) {
    return switch (format) {
      case JSON -> "Json";
      case XML -> "Xml";
    };
  }

  private void wrapper(
      final Filer filer,
      final String pkg,
      final TypeElement type,
      final Serializable.Format format,
      final boolean includeTimestamp
  ) {
    final TypeRef valueType = Types.of(type.asType());
    final String name = targetName(type, format);
    final TypeRef targetType = Types.of(pkg, name);

    SourceWriter.writeJava(filer, pkg, name, "iridium-serialization", includeTimestamp, generated -> {
      generated.implements_(Types.parameterized(SerializationTarget.class, valueType));
      generated.field(valueType, "value", field -> field.private_().final_());

      generated.field(Types.parameterized(SerializationType.class, valueType), "TYPE", field -> field
          .public_().static_().final_()
          .init(Exprs.invokeStatic(SerializationType.class, "of",
              Exprs.classLit(valueType),
              Exprs.staticField(Serializable.Format.class, format.name()),
              Exprs.lambda("value", Exprs.new_(targetType, Exprs.name("value"))))));

      generated.constructor(constructor -> {
        constructor.public_();
        constructor.parameter(valueType, "value");
        constructor.body(body -> body.assign(Expr.this_().field("value"), Exprs.name("value")));
      });

      generated.method("value", method -> {
        method.public_().overrides();
        method.returns(valueType);
        method.body(body -> body.return_(Expr.this_().field("value")));
      });

      generated.method("type", method -> {
        method.public_().overrides();
        method.returns(Types.parameterized(Class.class, valueType));
        method.body(body -> body.return_(Exprs.classLit(valueType)));
      });

      generated.method("format", method -> {
        method.public_().overrides();
        method.returns(Types.of(Serializable.Format.class));
        method.body(body -> body.return_(Exprs.staticField(Serializable.Format.class, format.name())));
      });
    }, type);
  }
}
