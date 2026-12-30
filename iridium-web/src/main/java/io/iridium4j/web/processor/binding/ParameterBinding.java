package io.iridium4j.web.processor.binding;

import io.iridium4j.codegen.code.Blocks;
import io.iridium4j.codegen.code.Exprs;
import io.iridium4j.codegen.code.Types;
import io.iridium4j.codegen.model.MergedAnnotation;
import io.iridium4j.codegen.model.MergedAnnotations;
import io.iridium4j.codegen.model.Mirrors;
import io.iridium4j.codegen.model.TypeMirrors;
import io.iridium4j.codegen.write.Body;
import io.iridium4j.core.annotation.Internal;
import io.iridium4j.core.util.StringUtils;
import io.iridium4j.forgery.expr.Expr;
import io.iridium4j.forgery.model.TypeRef;
import io.iridium4j.forgery.stmt.Block;
import io.iridium4j.forgery.stmt.Stmt;
import io.iridium4j.web.controller.Parameters;
import io.iridium4j.web.controller.parameter.BindingSource;
import io.iridium4j.web.controller.parameter.RequestBinding;
import io.iridium4j.web.controller.parameter.RequestBody;
import io.iridium4j.web.processor.binding.convert.RequestConversion;
import io.iridium4j.web.processor.binding.convert.RequestRead;
import io.iridium4j.web.router.Request;

import javax.lang.model.element.AnnotationMirror;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.util.Elements;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Produces code that binds controller method parameters from a
 * {@link Request}, delegating to registered {@link ParameterBinder}s and
 * falling back to annotations declared on the parameter.
 */
@Internal
public final class ParameterBinding {

  private final javax.lang.model.util.Types types;
  private final Elements elements;
  private final RequestConversion conversion;
  private final List<ParameterBinder> binders;

  /**
   * Creates a binding strategy.
   *
   * @param types      the annotation-processing type utilities
   * @param elements   the annotation-processing element utilities
   * @param conversion the value conversion strategy
   * @param binders    the binders to consult, in order
   */
  public ParameterBinding(
    final javax.lang.model.util.Types types,
    final Elements elements,
    final RequestConversion conversion,
    final List<ParameterBinder> binders
  ) {
    this.types = types;
    this.elements = elements;
    this.conversion = conversion;
    this.binders = binders;
  }

  /**
   * Reports whether {@code parameter} binds from the HTTP request body,
   * matching {@link #emit(Body, VariableElement)}'s default-to-body rule for
   * unannotated parameters.
   *
   * @param parameter the controller parameter to inspect
   * @return {@code true} if the parameter consumes the request body
   */
  public boolean isBodyParameter(final VariableElement parameter) {
    final TypeMirror type = parameter.asType();
    if (TypeMirrors.isSame(this.types, this.elements, type, Request.class)) {
      return false;
    }

    for (final ParameterBinder binder : this.binders) {
      if (binder.matches(parameter)) {
        return false;
      }
    }

    final MergedAnnotations merged = MergedAnnotations.from(this.elements, parameter);
    if (merged.isPresent(RequestBody.class) || parameter.getAnnotation(RequestBody.class) != null) {
      return true;
    }

    final Optional<MergedAnnotation> mergedBinding = merged.get(RequestBinding.class);
    if (mergedBinding.isPresent()) {
      return mergedBinding.get().enumValue("value", BindingSource.class).orElse(BindingSource.BODY) == BindingSource.BODY;
    }

    final AnnotationMirror mirror = Mirrors.withMeta(parameter, RequestBinding.class);
    if (mirror == null) {
      return true;
    }

    final RequestBinding binding = mirror.getAnnotationType().asElement().getAnnotation(RequestBinding.class);
    return binding != null && binding.value() == BindingSource.BODY;
  }

  /**
   * Emits code that binds a controller parameter.
   *
   * @param body      the method body being generated
   * @param parameter the controller parameter
   * @return an expression referring to the bound value, or empty when binding
   *         is unsupported
   */
  public Optional<Expr> emit(final Body body, final VariableElement parameter) {
    final TypeMirror type = parameter.asType();
    if (TypeMirrors.isSame(this.types, this.elements, type, Request.class)) {
      return Optional.of(RequestRead.REQUEST);
    }

    for (final ParameterBinder binder : this.binders) {
      if (binder.matches(parameter)) {
        return binder.emit(body, parameter);
      }
    }

    return this.emitRequest(body, parameter, type);
  }

  private Optional<Expr> emitRequest(
    final Body body,
    final VariableElement parameter,
    final TypeMirror type
  ) {
    final String name = parameter.getSimpleName().toString();
    final MergedAnnotations merged = MergedAnnotations.from(this.elements, parameter);
    final Optional<MergedAnnotation> mergedBinding = merged.get(RequestBinding.class);

    final BindingSource source;
    final boolean hasExplicitBinding;
    final boolean rawRequired;
    final String rawDefaultValue;
    final String explicitName;

    if (mergedBinding.isPresent()) {
      hasExplicitBinding = true;
      source = mergedBinding.get().enumValue("value", BindingSource.class).orElse(BindingSource.BODY);
      final MergedAnnotation bindingSourceAnn = mergedBinding.get().metaSource();
      rawRequired = bindingSourceAnn == null || bindingSourceAnn.bool("required", true);
      rawDefaultValue = bindingSourceAnn == null ? "" : bindingSourceAnn.string("defaultValue", "");
      explicitName = bindingSourceAnn == null ? name : bindingSourceAnn.string("value", name);
    } else {
      final AnnotationMirror mirror = Mirrors.withMeta(parameter, RequestBinding.class);
      final RequestBinding binding = mirror == null
        ? null
        : mirror.getAnnotationType().asElement().getAnnotation(RequestBinding.class);
      hasExplicitBinding = binding != null;
      source = binding == null ? BindingSource.BODY : binding.value();
      rawRequired = Mirrors.bool(mirror, "required", true);
      rawDefaultValue = Mirrors.string(mirror, "defaultValue", "");
      explicitName = Mirrors.string(mirror, "value", name);
    }

    final Optional<TypeMirror> optionalValue = TypeMirrors.optionalValue(this.types, type);
    final boolean optional = optionalValue.isPresent();
    final boolean required = !optional && rawRequired;
    final String defaultValue = optional ? "" : rawDefaultValue;
    final String bindingName = StringUtils.blank(explicitName) ? name : explicitName;
    final TypeRef declared = Types.of(type);

    if (source == BindingSource.BODY) {
      return this.emitBody(body, type, declared, name, optionalValue, !hasExplicitBinding || required);
    }

    final String rawName = name + "Raw";
    final String invalidMessage = "Invalid " + bindingName;

    if (!defaultValue.isEmpty()) {
      body.add(Blocks.declare(String.class, rawName, RequestRead.raw(source, bindingName, Expr.lit(defaultValue))));
      body.add(this.guardedConversion(type, declared, name, rawName, invalidMessage, false));
      return Optional.of(Exprs.name(name));
    }

    if (required) {
      body.add(Blocks.declare(String.class, rawName, RequestRead.raw(source, bindingName, Expr.nil())));
      body.add(this.missing(
        Exprs.name(rawName),
        "Missing required " + RequestRead.label(source) + " '" + bindingName + "'"
      ));
      body.add(this.guardedConversion(type, declared, name, rawName, invalidMessage, false));
      return Optional.of(Exprs.name(name));
    }

    body.add(Blocks.declare(String.class, rawName, RequestRead.raw(source, bindingName, Expr.nil())));
    body.add(Blocks.declare(declared, name));

    final Expr absentExpr = optional
      ? Exprs.invokeStatic(Optional.class, "empty")
      : this.absentValue(type);
    final Expr convertedExpr = optional
      ? Exprs.invokeStatic(
        Optional.class,
        "ofNullable",
        this.conversion.convert(optionalValue.get(), Exprs.name(rawName), false)
      )
      : this.conversion.convert(type, Exprs.name(rawName), false);

    body.add(this.ifElse(
      Exprs.name(rawName).eq(Expr.nil()),
      List.of(Blocks.assign(name, absentExpr)),
      List.of(Blocks.tryCatch(
        List.of(Blocks.assign(name, convertedExpr)),
        RuntimeException.class,
        "_invalid",
        List.of(Blocks.ret(RequestRead.badRequest(Expr.lit(invalidMessage))))
      ))
    ));

    return Optional.of(Exprs.name(name));
  }

  private Optional<Expr> emitBody(
    final Body body,
    final TypeMirror type,
    final TypeRef declared,
    final String name,
    final Optional<TypeMirror> optionalValue,
    final boolean required
  ) {
    final String rawName = name + "Raw";
    final boolean optional = optionalValue.isPresent();
    final TypeMirror targetType = optionalValue.orElse(type);
    final boolean requiresJson = this.conversion.requiresJsonContentType(targetType);

    body.add(Blocks.declare(byte[].class, rawName, RequestRead.raw(BindingSource.BODY, name, Expr.nil())));

    if (required && !optional) {
      if (requiresJson) {
        final Expr hasBodyOrContentType = Exprs.name(rawName).ne(Expr.nil())
          .or(RequestRead.REQUEST.invoke("header", Expr.lit("Content-Type")).ne(Expr.nil()));
        final Expr notJson = Exprs.invokeStatic(Parameters.class, "isJsonContentType", RequestRead.REQUEST).not();
        body.add(Blocks.ifThen(
          hasBodyOrContentType.and(notJson),
          Blocks.ret(RequestRead.unsupportedMediaType(Expr.lit("Unsupported Media Type")))
        ));
      }

      body.add(this.missing(Exprs.name(rawName), "Missing required request body"));
      body.add(this.guardedConversion(type, declared, name, rawName, "Invalid request body", true));
      return Optional.of(Exprs.name(name));
    }

    body.add(Blocks.declare(declared, name));

    final List<Stmt> presentBranch = new ArrayList<>();
    if (requiresJson) {
      presentBranch.add(Blocks.ifThen(
        Exprs.invokeStatic(Parameters.class, "isJsonContentType", RequestRead.REQUEST).not(),
        Blocks.ret(RequestRead.unsupportedMediaType(Expr.lit("Unsupported Media Type")))
      ));
    }

    final Expr converted = this.conversion.convert(targetType, Exprs.name(rawName), true);
    final Expr assigned = optional
      ? Exprs.invokeStatic(Optional.class, "ofNullable", converted)
      : converted;
    presentBranch.add(Blocks.tryCatch(
      List.of(Blocks.assign(name, assigned)),
      RuntimeException.class,
      "_invalid",
      List.of(Blocks.ret(RequestRead.badRequest(Expr.lit("Invalid request body"))))
    ));

    final Expr absentExpr = optional
      ? Exprs.invokeStatic(Optional.class, "empty")
      : this.absentValue(type);
    body.add(this.ifElse(
      Exprs.name(rawName).eq(Expr.nil()),
      List.of(Blocks.assign(name, absentExpr)),
      presentBranch
    ));

    return Optional.of(Exprs.name(name));
  }

  private Stmt missing(final Expr raw, final String message) {
    return Blocks.ifThen(raw.eq(Expr.nil()), Blocks.ret(RequestRead.badRequest(Expr.lit(message))));
  }

  private List<Stmt> guardedConversion(
    final TypeMirror type,
    final TypeRef declared,
    final String name,
    final String raw,
    final String message,
    final boolean body
  ) {
    return List.of(
      Blocks.declare(declared, name),
      Blocks.tryCatch(
        List.of(Blocks.assign(name, this.conversion.convert(type, Exprs.name(raw), body))),
        RuntimeException.class,
        "_invalid",
        List.of(Blocks.ret(RequestRead.badRequest(Expr.lit(message))))
      )
    );
  }

  private Stmt ifElse(final Expr condition, final List<Stmt> thenStmts, final List<Stmt> elseStmts) {
    final Block block = new Block();
    block.if_(condition, thenBlock -> Blocks.addAll(thenBlock, thenStmts))
      .else_(elseBlock -> Blocks.addAll(elseBlock, elseStmts));
    return block.statements().getFirst();
  }

  private Expr absentValue(final TypeMirror type) {
    if (!type.getKind().isPrimitive()) {
      return Expr.nil();
    }

    return switch (type.getKind()) {
      case BOOLEAN -> Expr.lit(false);
      case BYTE -> Expr.lit(0).cast(byte.class);
      case SHORT -> Expr.lit(0).cast(short.class);
      case INT -> Expr.lit(0);
      case LONG -> Expr.lit(0L);
      case CHAR -> Expr.lit('\0');
      case FLOAT -> Expr.lit(0.0F);
      case DOUBLE -> Expr.lit(0.0D);
      default -> Expr.nil();
    };
  }
}
