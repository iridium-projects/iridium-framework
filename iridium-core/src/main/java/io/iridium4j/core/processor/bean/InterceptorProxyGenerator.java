package io.iridium4j.core.processor.bean;

import io.iridium4j.codegen.Processing;
import io.iridium4j.codegen.bean.BeanRegistration;
import io.iridium4j.codegen.code.Exprs;
import io.iridium4j.codegen.code.Types;
import io.iridium4j.codegen.model.Diagnostics;
import io.iridium4j.codegen.model.Elements;
import io.iridium4j.codegen.model.MergedAnnotation;
import io.iridium4j.codegen.model.MergedAnnotations;
import io.iridium4j.codegen.write.SourceWriter;
import io.iridium4j.core.aop.InterceptedMethod;
import io.iridium4j.core.aop.InterceptorBinding;
import io.iridium4j.core.aop.InvocationChain;
import io.iridium4j.core.aop.MethodInterceptor;
import io.iridium4j.core.bean.BeanPool;
import io.iridium4j.forgery.expr.Expr;
import io.iridium4j.forgery.model.TypeRef;
import io.iridium4j.forgery.stmt.Block;
import io.iridium4j.forgery.type.ClassBuilder;

import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.TypeParameterElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Generates zero-reflection compile-time subclass proxies for managed beans
 * carrying annotations meta-annotated with {@link InterceptorBinding}.
 */
final class InterceptorProxyGenerator {

  private InterceptorProxyGenerator() {
  }

  /**
   * Checks whether {@code type} requires compile-time interception and, if so,
   * emits {@code <Outer_><Bean>_Intercepted} and returns the proxy constructor
   * expression to wire in {@code BeanRegistrarGenerated}.
   *
   * @param processing   the current processing context
   * @param registration the active bean registration context
   * @param type         the candidate bean type
   * @return proxy instantiation expression, or empty if no interception applies
   */
  static Optional<Expr> generateIfNeeded(
    final Processing processing,
    final BeanRegistration registration,
    final TypeElement type
  ) {
    final MergedAnnotations classMerged = MergedAnnotations.from(processing, type);
    final List<MergedAnnotation> classBindings = classMerged.all(InterceptorBinding.class);

    final List<ExecutableElement> allMethods = declaredMethods(type);
    final Map<ExecutableElement, List<MergedAnnotation>> methodBindingsMap = new LinkedHashMap<>();
    boolean hasInvalidMethod = false;

    for (final ExecutableElement method : allMethods) {
      final List<MergedAnnotation> methodBindings = MergedAnnotations.from(processing, method)
        .all(InterceptorBinding.class);
      if (!methodBindings.isEmpty()) {
        final Set<Modifier> mods = method.getModifiers();
        if (mods.contains(Modifier.FINAL) || mods.contains(Modifier.PRIVATE) || mods.contains(Modifier.STATIC)) {
          Diagnostics.error(
            processing.messager(),
            method,
            "Intercepted method '" + method.getSimpleName() + "' on '" + type.getQualifiedName()
              + "' must not be final, private, or static"
          );
          hasInvalidMethod = true;
          continue;
        }
        methodBindingsMap.put(method, methodBindings);
      }
    }

    if (classBindings.isEmpty() && methodBindingsMap.isEmpty() && !hasInvalidMethod) {
      return Optional.empty();
    }

    if (type.getKind() == ElementKind.RECORD || type.getModifiers().contains(Modifier.FINAL)) {
      Diagnostics.error(
        processing.messager(),
        type,
        "Intercepted bean '" + type.getQualifiedName() + "' must not be final or a record"
      );
      return Optional.empty();
    }

    if (hasInvalidMethod) {
      return Optional.empty();
    }

    final List<InterceptedTarget> targets = new ArrayList<>();
    for (final ExecutableElement method : allMethods) {
      final List<MergedAnnotation> methodBindings = methodBindingsMap.getOrDefault(method, List.of());
      final Set<Modifier> mods = method.getModifiers();
      final boolean overridable = !mods.contains(Modifier.PRIVATE)
        && !mods.contains(Modifier.STATIC)
        && !mods.contains(Modifier.FINAL)
        && !mods.contains(Modifier.ABSTRACT)
        && !mods.contains(Modifier.NATIVE);

      if (!methodBindings.isEmpty()) {
        final List<MergedAnnotation> combined = new ArrayList<>(classBindings.size() + methodBindings.size());
        combined.addAll(classBindings);
        combined.addAll(methodBindings);
        targets.add(buildTarget(targets.size(), method, combined));
      } else if (!classBindings.isEmpty() && overridable) {
        targets.add(buildTarget(targets.size(), method, classBindings));
      }
    }

    if (targets.isEmpty()) {
      return Optional.empty();
    }

    final Optional<ExecutableElement> ctorOpt = registration.resolveConstructor(type);
    if (ctorOpt.isEmpty()) {
      return Optional.empty();
    }
    final ExecutableElement constructor = ctorOpt.get();

    final boolean publicAccessible = type.getModifiers().contains(Modifier.PUBLIC)
      && (constructor.getModifiers().contains(Modifier.PUBLIC)
      || constructor.getModifiers().contains(Modifier.PROTECTED));
    final String proxyPkg = publicAccessible
      ? Elements.generatedPackageForType(processing, type, "aop")
      : Elements.packageOf(processing.elements(), type);
    final String proxyName = Elements.generatedNamePrefix(type) + "_Intercepted";

    writeProxyClass(processing, type, constructor, proxyPkg, proxyName, targets);

    final List<Expr> ctorArgs = new ArrayList<>();
    ctorArgs.add(registration.pool());
    ctorArgs.addAll(registration.args(constructor));
    return Optional.of(Exprs.new_(Types.of(proxyPkg, proxyName), ctorArgs));
  }

  private static InterceptedTarget buildTarget(
    final int index,
    final ExecutableElement method,
    final List<MergedAnnotation> bindings
  ) {
    final Set<TypeRef> explicitInterceptors = new LinkedHashSet<>();
    final Set<TypeRef> dynamicBindingAnnotations = new LinkedHashSet<>();

    for (final MergedAnnotation binding : bindings) {
      final List<TypeMirror> declared = binding.typeMirrors("value");
      if (!declared.isEmpty()) {
        for (final TypeMirror mirror : declared) {
          explicitInterceptors.add(Types.raw(mirror));
        }
      } else if (binding.metaSource() != null && binding.metaSource().annotationType() != null) {
        dynamicBindingAnnotations.add(Types.of(binding.metaSource().annotationType()));
      }
    }

    return new InterceptedTarget(
      index,
      method,
      List.copyOf(explicitInterceptors),
      List.copyOf(dynamicBindingAnnotations)
    );
  }

  private static void writeProxyClass(
    final Processing processing,
    final TypeElement beanType,
    final ExecutableElement constructor,
    final String proxyPkg,
    final String proxyName,
    final List<InterceptedTarget> targets
  ) {
    final TypeRef superRef = Types.of(beanType.asType());
    final TypeRef rawSuperRef = Types.raw(beanType.asType());
    final TypeRef interceptorListType = TypeRef.parameterized(
      TypeRef.of(List.class),
      TypeRef.of(MethodInterceptor.class)
    );

    SourceWriter.writeJava(processing, proxyPkg, proxyName, "iridium-core", cls -> {
      cls.annotation(SuppressWarnings.class, a -> a.member("value", "unchecked"));
      cls.extends_(superRef);

      for (final InterceptedTarget target : targets) {
        emitMethodDescriptorField(cls, rawSuperRef, target);
        cls.field(interceptorListType, "interceptors_" + target.index(), f -> f.private_().final_());
      }

      emitConstructor(cls, constructor, targets);

      for (final InterceptedTarget target : targets) {
        emitOverriddenMethod(cls, target);
      }
    }, beanType);
  }

  private static void emitMethodDescriptorField(
    final ClassBuilder cls,
    final TypeRef beanRawType,
    final InterceptedTarget target
  ) {
    final ExecutableElement method = target.method();
    final List<? extends VariableElement> params = method.getParameters();
    final List<Expr> paramNames = new ArrayList<>(params.size());
    final List<Expr> paramTypes = new ArrayList<>(params.size());
    for (final VariableElement param : params) {
      paramNames.add(Expr.lit(param.getSimpleName().toString()));
      paramTypes.add(Exprs.classLit(Types.raw(param.asType())));
    }

    final Expr init = Exprs.new_(
      InterceptedMethod.class,
      Exprs.classLit(beanRawType),
      Expr.lit(method.getSimpleName().toString()),
      Exprs.classLit(Types.raw(method.getReturnType())),
      Exprs.invokeStatic(List.class, "of", paramNames),
      Exprs.invokeStatic(List.class, "of", paramTypes)
    );

    cls.field(InterceptedMethod.class, "METHOD_" + target.index(), f -> f
      .private_().static_().final_()
      .init(init));
  }

  private static void emitConstructor(
    final ClassBuilder cls,
    final ExecutableElement constructor,
    final List<InterceptedTarget> targets
  ) {
    cls.constructor(ctor -> {
      ctor.public_();
      ctor.parameter(BeanPool.class, "__pool");
      final List<Expr> superArgs = new ArrayList<>();
      for (final VariableElement param : constructor.getParameters()) {
        final String paramName = param.getSimpleName().toString();
        ctor.parameter(Types.of(param.asType()), paramName);
        superArgs.add(Exprs.param(paramName));
      }

      ctor.body(body -> {
        body.super_(superArgs.toArray(Expr[]::new));
        final Expr poolParam = Exprs.param("__pool");

        for (final InterceptedTarget target : targets) {
          final Expr fieldRef = Expr.this_().field("interceptors_" + target.index());
          body.assign(fieldRef, buildInterceptorListExpr(poolParam, target));
        }
      });
    });
  }

  private static Expr buildInterceptorListExpr(final Expr poolParam, final InterceptedTarget target) {
    final boolean hasExplicit = !target.explicitInterceptors().isEmpty();
    final boolean hasDynamic = !target.dynamicBindings().isEmpty();

    if (hasExplicit && !hasDynamic) {
      final List<Expr> gets = new ArrayList<>(target.explicitInterceptors().size());
      for (final TypeRef interceptorType : target.explicitInterceptors()) {
        gets.add(poolParam.invoke("get", Exprs.classLit(interceptorType)));
      }
      return Exprs.invokeStatic(List.class, "of", gets);
    }

    if (!hasExplicit && hasDynamic) {
      final List<Expr> args = new ArrayList<>(target.dynamicBindings().size() + 1);
      args.add(poolParam);
      for (final TypeRef bindingType : target.dynamicBindings()) {
        args.add(Exprs.classLit(bindingType));
      }
      return Exprs.invokeStatic(InvocationChain.class, "resolveForBindings", args);
    }

    // Both explicit and dynamic bindings present on the same method: merge via Stream.concat.
    final List<Expr> gets = new ArrayList<>(target.explicitInterceptors().size());
    for (final TypeRef interceptorType : target.explicitInterceptors()) {
      gets.add(poolParam.invoke("get", Exprs.classLit(interceptorType)));
    }
    final List<Expr> dynamicArgs = new ArrayList<>(target.dynamicBindings().size() + 1);
    dynamicArgs.add(poolParam);
    for (final TypeRef bindingType : target.dynamicBindings()) {
      dynamicArgs.add(Exprs.classLit(bindingType));
    }
    return Expr.template(
      "$T.concat($T.of($L).stream(), $T.resolveForBindings($L).stream()).toList()",
      java.util.stream.Stream.class,
      List.class,
      joinArgs(gets),
      InvocationChain.class,
      joinArgs(dynamicArgs)
    );
  }

  private static Expr joinArgs(final List<Expr> exprs) {
    if (exprs.isEmpty()) {
      return Expr.template("");
    }
    final StringBuilder fmt = new StringBuilder();
    for (int i = 0; i < exprs.size(); i++) {
      if (i > 0) {
        fmt.append(", ");
      }
      fmt.append("$L");
    }
    return Expr.template(fmt.toString(), exprs.toArray());
  }

  private static void emitOverriddenMethod(final ClassBuilder cls, final InterceptedTarget target) {
    final ExecutableElement method = target.method();
    final String methodName = method.getSimpleName().toString();
    final TypeMirror returnMirror = method.getReturnType();
    final boolean isVoid = returnMirror.getKind() == TypeKind.VOID;
    final List<? extends TypeMirror> thrown = method.getThrownTypes();

    cls.method(methodName, m -> {
      m.overrides();
      if (method.getModifiers().contains(Modifier.PUBLIC)) {
        m.public_();
      } else if (method.getModifiers().contains(Modifier.PROTECTED)) {
        m.protected_();
      }

      for (final TypeParameterElement tp : method.getTypeParameters()) {
        m.typeVariable(tp.getSimpleName().toString());
      }

      m.returns(Types.of(returnMirror));

      final List<? extends VariableElement> params = method.getParameters();
      final List<Expr> paramRefs = new ArrayList<>(params.size());
      for (final VariableElement param : params) {
        final String paramName = param.getSimpleName().toString();
        m.parameter(Types.of(param.asType()), paramName);
        paramRefs.add(Exprs.param(paramName));
      }

      for (final TypeMirror thrownType : thrown) {
        m.throws_(Types.of(thrownType));
      }

      m.body(body -> emitProxyBody(body, target, methodName, returnMirror, isVoid, params, paramRefs, thrown));
    });
  }

  private static void emitProxyBody(
    final Block body,
    final InterceptedTarget target,
    final String methodName,
    final TypeMirror returnMirror,
    final boolean isVoid,
    final List<? extends VariableElement> params,
    final List<Expr> paramRefs,
    final List<? extends TypeMirror> thrown
  ) {
    final Expr argsArrayInit = Expr.newArray(TypeRef.OBJECT, paramRefs.toArray(Expr[]::new));
    final var argsLocal = body.local("__args", TypeRef.of(Object[].class), argsArrayInit);

    final List<Expr> superArgs = new ArrayList<>(params.size());
    for (int i = 0; i < params.size(); i++) {
      final TypeRef boxedParamType = boxedType(params.get(i).asType());
      superArgs.add(argsLocal.arrayGet(Expr.lit(i)).cast(boxedParamType));
    }

    final Expr superCall = Exprs.invoke(Expr.super_(), methodName, superArgs);
    final Expr terminalLambda = Expr.lambda(List.of(), superCall);
    final Expr methodField = Exprs.name("METHOD_" + target.index());
    final Expr interceptorsField = Expr.this_().field("interceptors_" + target.index());

    final boolean hasThrown = !thrown.isEmpty();
    if (!hasThrown) {
      if (isVoid) {
        body.expr(Exprs.invokeStatic(
          InvocationChain.class,
          "invokeVoidUnchecked",
          Expr.this_(),
          methodField,
          argsLocal,
          interceptorsField,
          terminalLambda
        ));
      } else {
        final Expr call = Exprs.invokeStatic(
          InvocationChain.class,
          "invokeUnchecked",
          Expr.this_(),
          methodField,
          argsLocal,
          interceptorsField,
          terminalLambda
        );
        body.return_(call.cast(boxedType(returnMirror)));
      }
      return;
    }

    body.try_(tryBuilder -> {
      tryBuilder.body(tryBody -> {
        if (isVoid) {
          tryBody.expr(Exprs.invokeStatic(
            InvocationChain.class,
            "invokeVoid",
            Expr.this_(),
            methodField,
            argsLocal,
            interceptorsField,
            terminalLambda
          ));
        } else {
          final Expr call = Exprs.invokeStatic(
            InvocationChain.class,
            "invoke",
            Expr.this_(),
            methodField,
            argsLocal,
            interceptorsField,
            terminalLambda
          );
          tryBody.return_(call.cast(boxedType(returnMirror)));
        }
      });

      for (final TypeMirror thrownType : thrown) {
        tryBuilder.catch_(Types.of(thrownType), "__declaredEx", catchBody -> catchBody.throw_(Exprs.name("__declaredEx")));
      }
      tryBuilder.catch_(RuntimeException.class, "__runtimeEx", catchBody -> catchBody.throw_(Exprs.name("__runtimeEx")));
      tryBuilder.catch_(Error.class, "__errorEx", catchBody -> catchBody.throw_(Exprs.name("__errorEx")));
      tryBuilder.catch_(Throwable.class, "__otherEx", catchBody ->
        catchBody.throw_(Exprs.new_(RuntimeException.class, Exprs.name("__otherEx")))
      );
    });
  }

  private static TypeRef boxedType(final TypeMirror mirror) {
    return switch (mirror.getKind()) {
      case BOOLEAN -> TypeRef.of(Boolean.class);
      case BYTE -> TypeRef.of(Byte.class);
      case SHORT -> TypeRef.of(Short.class);
      case INT -> TypeRef.of(Integer.class);
      case LONG -> TypeRef.of(Long.class);
      case CHAR -> TypeRef.of(Character.class);
      case FLOAT -> TypeRef.of(Float.class);
      case DOUBLE -> TypeRef.of(Double.class);
      default -> Types.of(mirror);
    };
  }

  private static List<ExecutableElement> declaredMethods(final TypeElement type) {
    final List<? extends Element> enclosed = type.getEnclosedElements();
    if (enclosed == null || enclosed.isEmpty()) {
      return List.of();
    }
    final List<ExecutableElement> methods = new ArrayList<>();
    for (final Element member : enclosed) {
      if (member.getKind() == ElementKind.METHOD && member instanceof final ExecutableElement executable) {
        methods.add(executable);
      }
    }
    return methods;
  }

  private record InterceptedTarget(
    int index,
    ExecutableElement method,
    List<TypeRef> explicitInterceptors,
    List<TypeRef> dynamicBindings
  ) {
  }
}
