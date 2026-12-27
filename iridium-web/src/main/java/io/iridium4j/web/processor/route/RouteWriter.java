package io.iridium4j.web.processor.route;

import io.iridium4j.forgery.expr.Expr;
import io.iridium4j.forgery.model.TypeRef;
import io.iridium4j.codegen.Processing;
import io.iridium4j.codegen.bean.BeanRegistration;
import io.iridium4j.codegen.code.Blocks;
import io.iridium4j.codegen.write.Body;
import io.iridium4j.codegen.write.NestedTypes;
import io.iridium4j.codegen.write.Registrar;
import io.iridium4j.codegen.code.Exprs;
import io.iridium4j.codegen.model.Diagnostics;
import io.iridium4j.codegen.model.Mirrors;
import io.iridium4j.codegen.code.Names;
import io.iridium4j.codegen.code.Types;
import io.iridium4j.core.annotation.Internal;
import io.iridium4j.core.bean.BeanPool;
import io.iridium4j.core.util.PathUtils;
import io.iridium4j.core.util.ServiceUtils;
import io.iridium4j.core.util.StringUtils;
import io.iridium4j.validation.Valid;
import io.iridium4j.validation.Validation;
import io.iridium4j.web.controller.Blocking;
import io.iridium4j.web.controller.Produces;
import io.iridium4j.web.controller.RestController;
import io.iridium4j.web.controller.mapping.HttpMapping;
import io.iridium4j.web.controller.parameter.BindingSource;
import io.iridium4j.web.controller.parameter.RequestBinding;
import io.iridium4j.web.controller.parameter.RequestBody;
import io.iridium4j.web.processor.binding.ParameterBinder;
import io.iridium4j.web.processor.binding.ParameterBinderFactory;
import io.iridium4j.web.processor.binding.ParameterBinding;
import io.iridium4j.web.processor.binding.convert.RequestConversion;
import io.iridium4j.web.processor.binding.convert.RequestRead;
import io.iridium4j.web.processor.binding.convert.WebRequestValues;
import io.iridium4j.web.response.Response;
import io.iridium4j.web.response.ResponseType;
import io.iridium4j.web.router.Handler;
import io.iridium4j.web.router.Request;

import javax.annotation.processing.Messager;
import javax.lang.model.element.AnnotationMirror;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.util.Elements;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Emits handler classes and registration code for {@link RestController}
 * methods, including parameter binding and response-type handling.
 */
@Internal
public final class RouteWriter {

  private static final TypeRef RESPONSE = Types.parameterized(Response.class, Types.wildcardExtends(TypeRef.OBJECT));

  private final ParameterBinding binding;
  private final Processing processing;
  private final Names names = new Names();

  /**
   * Creates a writer, loading parameter binders from the classpath.
   *
   * @param processing the annotation-processing context
   */
  public RouteWriter(final Processing processing) {
    final List<ParameterBinder> binders = ServiceUtils.loadAll(
        ParameterBinderFactory.class,
        ParameterBinderFactory.class.getClassLoader()).stream()
      .map(factory -> factory.create(
        processing.types(), processing.elements(), processing.messager(), new WebRequestValues()))
      .toList();

    this.processing = processing;
    this.binding = new ParameterBinding(
      processing.types(), processing.elements(), new RequestConversion(processing.types()), binders);
  }

  /**
   * Builds constructor arguments that resolve an instance from the singleton
   * bean pool.
   *
   * @param constructor the constructor to resolve arguments for
   * @param processing  the annotation-processing context
   * @return the constructor argument expressions
   */
  public List<Expr> args(final ExecutableElement constructor, final Processing processing) {
    return this.args(constructor, processing, this.beanLookup());
  }

  /**
   * Resolves the target constructor for a bean type through
   * {@link BeanRegistration}, reporting any compiler diagnostics.
   *
   * @param type the type whose target constructor should be resolved
   * @return the resolved constructor, or empty when invalid
   */
  public Optional<ExecutableElement> resolveConstructor(final TypeElement type) {
    return new BeanRegistration(
      this.processing,
      Registrar.of("_", Object.class, Object.class, "pool")
    ).resolveConstructor(type);
  }

  /**
   * Builds constructor arguments that resolve an instance from the supplied
   * bean pool expression.
   *
   * @param constructor the constructor to resolve arguments for
   * @param processing  the annotation-processing context
   * @param pool        expression referring to the active {@link BeanPool}
   * @return the constructor argument expressions
   */
  public List<Expr> args(final ExecutableElement constructor, final Processing processing, final Expr pool) {
    return new BeanRegistration(
      processing,
      Registrar.of("_", Object.class, Object.class, "pool")
    ).args(constructor, pool);
  }

  /**
   * Extracts the HTTP method and path from a controller method's mapping
   * annotation.
   *
   * @param method the controller method
   * @return the mapping, or empty when the method is not mapped
   */
  public Optional<MethodMapping> mappingOf(final ExecutableElement method) {
    final HttpMapping mapping = Mirrors.meta(method, HttpMapping.class);
    if (mapping == null) {
      return Optional.empty();
    }

    final AnnotationMirror mirror = Mirrors.withMeta(method, HttpMapping.class);
    return Optional.of(new MethodMapping(mapping.method(), Mirrors.string(mirror, "value", "")));
  }

  /**
   * Returns the route prefix declared by {@link RestController}.
   *
   * @param controller the controller type
   * @return the prefix, empty when none is declared
   */
  public String prefixOf(final TypeElement controller) {
    return Mirrors.string(controller, RestController.class, "value", "");
  }

  /**
   * Joins a controller prefix and a method path.
   *
   * @param prefix the controller prefix
   * @param path the method path
   * @return the resolved route path
   */
  public static String resolvePath(final String prefix, final String path) {
    return PathUtils.join(prefix, path);
  }

  /**
   * Emits an expression referring to the bean pool instance.
   *
   * @return the bean pool lookup expression
   */
  public Expr beanLookup() {
    return Exprs.invokeStatic(BeanPool.class, "instance");
  }

  /**
   * Emits a {@link Handler} type for a controller method using the singleton
   * bean pool and returns an expression instantiating it.
   *
   * @param nested     the nested-type builder receiving the generated handler
   * @param controller the controller type
   * @param method     the controller method
   * @return the handler instantiation expression, or empty when a parameter
   *     cannot be bound
   */
  public Optional<Expr> routeHandler(
    final NestedTypes nested,
    final TypeElement controller,
    final ExecutableElement method
  ) {
    return this.routeHandler(nested, controller, method, null);
  }

  /**
   * Emits a {@link Handler} type for a controller method and returns an
   * expression instantiating it. When {@code pool} is non-null, the generated
   * handler constructor accepts a {@link BeanPool} instead of reading the
   * static singleton.
   *
   * @param nested     the nested-type builder receiving the generated handler
   * @param controller the controller type
   * @param method     the controller method
   * @param pool       expression referring to the active {@link BeanPool}, or {@code null}
   * @return the handler instantiation expression, or empty when a parameter
   *     cannot be bound
   */
  public Optional<Expr> routeHandler(
    final NestedTypes nested,
    final TypeElement controller,
    final ExecutableElement method,
    final Expr pool
  ) {
    final TypeRef controllerType = Types.of(controller.asType());
    final Body body = new Body();
    body.add(Blocks.declare(controllerType, "_controller", Expr.this_().field("controller")));

    final List<Expr> arguments = new ArrayList<>();
    boolean readsBody = false;
    for (final VariableElement parameter : method.getParameters()) {
      readsBody |= readsBody(parameter);

      final Optional<Expr> argument = binding.emit(body, parameter);
      if (argument.isEmpty()) {
        return Optional.empty();
      }

      Expr bound = argument.get();
      if (parameter.getAnnotation(Valid.class) != null) {
        bound = escapeHtml(body, bound);
        this.validate(body, bound);
      }

      arguments.add(bound);
    }

    final Expr invocation = Exprs.invoke(Exprs.name("_controller"), method.getSimpleName().toString(), arguments);
    final Optional<ResponseType> produces = responseTypeOf(method);
    if (produces.isPresent() && produces.get() == ResponseType.XML) {
      final String response = names.next("response");
      body.add(Blocks.declare(RESPONSE, response, invocation));
      body.add(Blocks.ifThen(
        Exprs.name(response).invoke("responseType").eq(Exprs.staticField(ResponseType.class, ResponseType.JSON.name())),
        Blocks.ret(Exprs.name(response).invoke(
          "withResponseType", Exprs.staticField(ResponseType.class, ResponseType.XML.name())))));
      body.add(Blocks.ret(Exprs.name(response)));
    } else {
      body.add(Blocks.ret(invocation));
    }

    final boolean bodyReader = readsBody;
    final boolean handlerBlocking = isBlocking(controller) || isBlocking(method);
    final String name = controller.getSimpleName() + StringUtils.capitalize(method.getSimpleName().toString()) + "Handler";
    nested.nest(name, type -> {
      type.implements_(Handler.class);

      type.field(controllerType, "controller", field -> field.private_().final_());
      type.constructor(constructor -> {
        if (pool != null) {
          constructor.parameter(BeanPool.class, "_pool");
          constructor.body(init -> init.assign(
            Exprs.name("controller"),
            Exprs.name("_pool").invoke("get", Exprs.classLit(controllerType))));
        } else {
          constructor.body(init -> init.assign(
            Exprs.name("controller"),
            Exprs.invokeStatic(BeanPool.class, "instance").invoke("get", Exprs.classLit(controllerType))));
        }
      });

      type.method("handle", handle -> {
        handle.public_().overrides();
        handle.returns(RESPONSE);
        handle.parameter(Request.class, "_request");
        handle.throws_(Exception.class);
        handle.body(block -> Blocks.addAll(block, body.statements()));
      });

      if (bodyReader) {
        type.method("readsBody", reads -> {
          reads.public_().overrides();
          reads.returns(boolean.class);
          reads.body(block -> block.return_(Expr.lit(true)));
        });
      }

      if (handlerBlocking) {
        type.method("blocking", blocking -> {
          blocking.public_().overrides();
          blocking.returns(boolean.class);
          blocking.body(block -> block.return_(Expr.lit(true)));
        });
      }

    });

    for (final var configure : body.nested()) {
      configure.accept(nested);
    }
    return Optional.of(pool != null
      ? Exprs.new_(TypeRef.of(name), pool)
      : Exprs.new_(TypeRef.of(name)));
  }

  private void validate(final Body body, final Expr value) {
    final String checked = names.next("checked");

    body.add(Blocks.declareVar(checked, Exprs.invokeStatic(Validation.class, "validate", value)));
    body.add(Blocks.ifThen(
      Exprs.name(checked).invoke("isErr"),
      Blocks.ret(RequestRead.badRequest(Exprs.name(checked).invoke("unwrapErr")))));
  }

  private Expr escapeHtml(final Body body, final Expr value) {
    final String escaped = names.next("escaped");
    body.add(Blocks.declareVar(escaped, Exprs.invokeStatic(Validation.class, "escape", value)));
    return Exprs.name(escaped);
  }

  /**
   * Extracts and validates the {@link ResponseType} declared by
   * {@link Produces} on a controller method.
   *
   * @param method the controller method to inspect
   * @return the declared response type, or empty when absent or invalid
   */
  Optional<ResponseType> responseTypeOf(final ExecutableElement method) {
    final AnnotationMirror mirror = Mirrors.of(method, Produces.class);
    if (mirror == null) {
      return Optional.empty();
    }

    final Object value = Mirrors.member(processing.elements(), mirror, "value");
    final String name = value instanceof final VariableElement element
      ? element.getSimpleName().toString()
      : ResponseType.JSON.name();

    final ResponseType type;
    try {
      type = ResponseType.valueOf(name);
    } catch (final IllegalArgumentException invalid) {
      Diagnostics.error(processing.messager(), method, "@Produces uses an unknown response type '" + name + "'");
      return Optional.empty();
    }

    if (type != ResponseType.JSON && type != ResponseType.XML) {
      Diagnostics.error(processing.messager(), method, "@Produces supports only ResponseType.JSON and ResponseType.XML");
      return Optional.empty();
    }

    return Optional.of(type);
  }

  /**
   * Reports whether an element is annotated directly or meta-annotated with
   * {@link Blocking}.
   *
   * @param element the controller type or method to inspect
   * @return {@code true} if the element should execute on a blocking thread
   */
  static boolean isBlocking(final Element element) {
    if (element.getAnnotation(Blocking.class) != null) {
      return true;
    }

    return Mirrors.withMeta(element, Blocking.class) != null;
  }

  private boolean readsBody(final VariableElement parameter) {
    if (parameter.getAnnotation(RequestBody.class) != null) {
      return true;
    }

    final AnnotationMirror mirror = Mirrors.withMeta(parameter, RequestBinding.class);
    if (mirror == null) {
      return false;
    }

    final RequestBinding binding = mirror.getAnnotationType().asElement().getAnnotation(RequestBinding.class);
    return binding != null && binding.value() == BindingSource.BODY;
  }

  /**
   * Lists the declared methods of a controller type.
   *
   * @param controller the controller type
   * @return the controller methods
   */
  public static List<ExecutableElement> handlerMethods(final TypeElement controller) {
    final List<ExecutableElement> result = new ArrayList<>();

    for (final Element enclosed : controller.getEnclosedElements()) {
      if (enclosed.getKind() == ElementKind.METHOD) {
        result.add((ExecutableElement) enclosed);
      }
    }

    return result;
  }
}
