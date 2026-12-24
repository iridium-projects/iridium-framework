package cc.asylum.iridium.serialization.processor;

import cc.asylum.forgery.expr.Expr;
import cc.asylum.forgery.model.TypeRef;
import cc.asylum.iridium.codegen.code.Exprs;
import cc.asylum.iridium.codegen.code.Types;
import cc.asylum.iridium.codegen.model.Diagnostics;
import cc.asylum.iridium.codegen.write.SourceWriter;
import cc.asylum.iridium.core.annotation.Internal;
import cc.asylum.iridium.serialization.Serializable;
import cc.asylum.iridium.serialization.SerializationTarget;
import cc.asylum.iridium.serialization.SerializationType;

import javax.annotation.processing.Filer;
import javax.annotation.processing.Messager;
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
    if (!type.getModifiers().contains(Modifier.PUBLIC)) {
      Diagnostics.error(messager, type, "@Serializable types must be public to generate a serialization target");
      return false;
    }

    this.wrapper(filer, pkg, type, format);
    return true;
  }

  /**
   * Returns the generated target class name for a type and format.
   *
   * @param type the source type
   * @param format the serialization format
   * @return the generated simple class name
   */
  public static String targetName(final TypeElement type, final Serializable.Format format) {
    return type.getSimpleName() + suffix(format) + "SerializationTarget";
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
      final Serializable.Format format
  ) {
    final TypeRef valueType = Types.of(type.asType());
    final String name = targetName(type, format);
    final TypeRef targetType = Types.of(pkg, name);

    SourceWriter.writeJava(filer, pkg, name, "iridium-serialization", generated -> {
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
