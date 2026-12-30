package io.iridium4j.web.processor.route;

import io.iridium4j.codegen.Processing;
import io.iridium4j.codegen.bean.BeanRegistration;
import io.iridium4j.codegen.code.Blocks;
import io.iridium4j.codegen.code.Exprs;
import io.iridium4j.codegen.code.Names;
import io.iridium4j.codegen.code.Types;
import io.iridium4j.codegen.model.Diagnostics;
import io.iridium4j.codegen.model.Elements;
import io.iridium4j.codegen.model.MergedAnnotation;
import io.iridium4j.codegen.model.MergedAnnotations;
import io.iridium4j.codegen.model.Mirrors;
import io.iridium4j.codegen.model.TypeMirrors;
import io.iridium4j.codegen.write.Body;
import io.iridium4j.codegen.write.NestedTypes;
import io.iridium4j.codegen.write.Registrar;
import io.iridium4j.core.annotation.Internal;
import io.iridium4j.core.bean.BeanPool;
import io.iridium4j.core.util.PathUtils;
import io.iridium4j.core.util.ServiceUtils;
import io.iridium4j.core.util.StringUtils;
import io.iridium4j.forgery.expr.Expr;
import io.iridium4j.forgery.model.TypeRef;
import io.iridium4j.validation.Valid;
import io.iridium4j.validation.Validation;
import io.iridium4j.validation.annotation.EscapeHtml;
import io.iridium4j.web.controller.Blocking;
import io.iridium4j.web.controller.Produces;
import io.iridium4j.web.controller.RestController;
import io.iridium4j.web.controller.mapping.HttpMapping;
import io.iridium4j.web.http.HttpClient;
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

import javax.lang.model.element.AnnotationMirror;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.RecordComponentElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.ArrayType;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.type.WildcardType;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Emits handler classes and registration code for {@link RestController}
 * methods, including parameter binding, validation diagnostics, and
 * response-type handling.
 */
@Internal
public final class RouteWriter {

  private static final TypeRef RESPONSE = Types.parameterized(Response.class, Types.wildcardExtends(TypeRef.OBJECT));

  private static final Set<String> SCALAR_TYPES = Set.of(
    "java.lang.String",
    "java.lang.CharSequence",
    "java.lang.Object",
    "java.lang.Boolean",
    "java.lang.Byte",
    "java.lang.Short",
    "java.lang.Integer",
    "java.lang.Long",
    "java.lang.Character",
    "java.lang.Float",
    "java.lang.Double",
    "java.math.BigDecimal",
    "java.math.BigInteger",
    "java.util.UUID",
    "java.net.URI",
    "java.net.URL",
    "java.time.LocalDate",
    "java.time.LocalTime",
    "java.time.LocalDateTime",
    "java.time.OffsetDateTime",
    "java.time.OffsetTime",
    "java.time.ZonedDateTime",
    "java.time.Instant",
    "java.time.Duration",
    "java.time.Period"
  );

  private static final Set<String> COLLECTION_CONTAINERS = Set.of(
    "java.util.Optional",
    "java.util.List",
    "java.util.Set",
    "java.util.Collection",
    "java.lang.Iterable"
  );

  private final ParameterBinding binding;
  private final List<RouteHandlerContributor> contributors;
  private final Processing processing;
  private final Names names = new Names();

  /**
   * Creates a writer, loading parameter binders and route handler contributors
   * from the classpath.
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

    this.contributors = ServiceUtils.loadAll(
      RouteHandlerContributor.class,
      RouteHandlerContributor.class.getClassLoader()
    );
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
    final MergedAnnotations merged = MergedAnnotations.from(this.processing, method);
    final Optional<MergedAnnotation> httpMapping = merged.get(HttpMapping.class);
    if (httpMapping.isPresent()) {
      final String httpMethod = httpMapping.get().string("method", "");
      final MergedAnnotation source = httpMapping.get().metaSource();
      final String path = source != null ? source.string("value", "") : "";
      if (!httpMethod.isEmpty()) {
        return Optional.of(new MethodMapping(httpMethod, path));
      }
    }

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
    final Optional<MergedAnnotation> merged = MergedAnnotations.from(this.processing, controller).get(RestController.class);
    if (merged.isPresent()) {
      return merged.get().string("value", "");
    }

    final RestController direct = controller.getAnnotation(RestController.class);
    if (direct != null) {
      return direct.value();
    }

    return Mirrors.string(controller, RestController.class, "value", "");
  }

  /**
   * Joins a controller prefix and a method path.
   *
   * @param prefix the controller prefix
   * @param path   the method path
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
   *         cannot be bound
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
   *         cannot be bound
   */
  public Optional<Expr> routeHandler(
    final NestedTypes nested,
    final TypeElement controller,
    final ExecutableElement method,
    final Expr pool
  ) {
    final TypeRef controllerType = Types.of(controller.asType());
    final RouteHandlerContext contributorContext = new RouteHandlerContext(
      this.processing,
      controller,
      method,
      pool,
      this.names
    );
    for (final RouteHandlerContributor contributor : this.contributors) {
      if (!contributor.contribute(contributorContext)) {
        return Optional.empty();
      }
    }

    final Body body = new Body();
    for (final var before : contributorContext.beforeStatements()) {
      body.add(before);
    }
    body.add(Blocks.declare(controllerType, "_controller", Expr.this_().field("controller")));

    final List<Expr> arguments = new ArrayList<>();
    boolean readsBody = false;
    int bodyCount = 0;
    for (final VariableElement parameter : method.getParameters()) {
      final boolean isBody = this.readsBody(parameter);
      if (isBody) {
        bodyCount++;
        if (bodyCount > 1) {
          Diagnostics.error(
            this.processing.messager(),
            parameter,
            "Only one request body parameter is allowed"
          );
          return Optional.empty();
        }
      }
      readsBody |= isBody;

      final Optional<Expr> argument = this.binding.emit(body, parameter);
      if (argument.isEmpty()) {
        return Optional.empty();
      }

      Expr bound = argument.get();
      if (this.hasValid(parameter)) {
        this.warnIfValidOnScalar(parameter);
        bound = this.escapeHtml(body, bound);
        this.validate(body, bound);
      } else {
        this.warnIfMissingValidForEscapeHtml(parameter);
      }

      arguments.add(bound);
    }

    final Expr invocation = Exprs.invoke(Exprs.name("_controller"), method.getSimpleName().toString(), arguments);
    final Optional<ResponseType> produces = this.responseTypeOf(method);
    final var transforms = contributorContext.responseTransforms();
    if (produces.isPresent() && produces.get() == ResponseType.XML) {
      final String response = this.names.next("response");
      body.add(Blocks.declare(RESPONSE, response, invocation));
      body.add(Blocks.ifThen(
        Exprs.name(response).invoke("responseType").eq(Exprs.staticField(ResponseType.class, ResponseType.JSON.name())),
        Blocks.assign(response, Exprs.name(response).invoke(
          "withResponseType", Exprs.staticField(ResponseType.class, ResponseType.XML.name())))
      ));
      Expr finalResponse = Exprs.name(response);
      for (final var transform : transforms) {
        finalResponse = transform.apply(finalResponse);
      }
      body.add(Blocks.ret(finalResponse));
    } else if (!transforms.isEmpty()) {
      final String response = this.names.next("response");
      body.add(Blocks.declare(RESPONSE, response, invocation));
      Expr finalResponse = Exprs.name(response);
      for (final var transform : transforms) {
        finalResponse = transform.apply(finalResponse);
      }
      body.add(Blocks.ret(finalResponse));
    } else {
      body.add(Blocks.ret(invocation));
    }

    final boolean bodyReader = readsBody;
    final boolean handlerBlocking = isBlocking(controller, this.processing) || isBlocking(method, this.processing);
    if (!handlerBlocking && !bodyReader) {
      this.warnIfNonBlockingControllerInjectsHttpClient(controller, method);
    }

    final String name = controller.getSimpleName() + StringUtils.capitalize(method.getSimpleName().toString()) + "Handler";
    nested.nest(name, type -> {
      type.implements_(Handler.class);

      type.field(controllerType, "controller", field -> field.private_().final_());
      for (final var fieldSpec : contributorContext.fields()) {
        type.field(fieldSpec.type(), fieldSpec.name(), field -> field.private_().final_());
      }
      type.constructor(constructor -> {
        if (pool != null) {
          constructor.parameter(BeanPool.class, "_pool");
          constructor.body(init -> {
            init.assign(
              Exprs.name("controller"),
              Exprs.name("_pool").invoke("get", Exprs.classLit(controllerType)));
            for (final var fieldSpec : contributorContext.fields()) {
              init.assign(Exprs.name(fieldSpec.name()), fieldSpec.initializer());
            }
          });
        } else {
          constructor.body(init -> {
            init.assign(
              Exprs.name("controller"),
              Exprs.invokeStatic(BeanPool.class, "instance").invoke("get", Exprs.classLit(controllerType)));
            for (final var fieldSpec : contributorContext.fields()) {
              init.assign(Exprs.name(fieldSpec.name()), fieldSpec.initializer());
            }
          });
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

  private void warnIfNonBlockingControllerInjectsHttpClient(
    final TypeElement controller,
    final ExecutableElement method
  ) {
    final List<ExecutableElement> constructors = Elements.constructors(controller);
    for (final ExecutableElement constructor : constructors) {
      final List<? extends VariableElement> params = constructor.getParameters();
      if (params == null) {
        continue;
      }

      for (final VariableElement param : params) {
        final TypeMirror paramType = param.asType();
        if (paramType == null) {
          continue;
        }
        final Optional<TypeElement> depElement = TypeMirrors.asTypeElement(this.processing.types(), paramType);
        if (depElement.isEmpty()) {
          continue;
        }
        final TypeElement dep = depElement.get();
        if (MergedAnnotations.from(this.processing, dep).isPresent(HttpClient.class)
          || dep.getAnnotation(HttpClient.class) != null
          || Mirrors.of(dep, HttpClient.class) != null) {
          Diagnostics.warning(
            this.processing.messager(),
            method,
            "Non-@Blocking controller '" + controller.getSimpleName()
              + "' injects @HttpClient '" + dep.getSimpleName()
              + "' but bodyless handler '" + method.getSimpleName()
              + "' is not annotated @Blocking; annotate the controller or method with @Blocking to avoid blocking the HTTP I/O thread"
          );
          return;
        }
      }
    }
  }

  private void warnIfValidOnScalar(final VariableElement parameter) {
    if (this.isScalarOrScalarContainer(parameter.asType())) {
      Diagnostics.warning(
        this.processing.messager(),
        parameter,
        "@Valid on scalar parameter '" + parameter.getSimpleName()
          + "' has no registered validator and has no effect"
      );
    }
  }

  private boolean isScalarOrScalarContainer(final TypeMirror type) {
    if (type == null) {
      return false;
    }

    if (type.getKind().isPrimitive()) {
      return true;
    }

    if (type instanceof final ArrayType array) {
      return this.isScalarOrScalarContainer(array.getComponentType());
    }

    if (type instanceof final WildcardType wildcard) {
      if (wildcard.getExtendsBound() != null) {
        return this.isScalarOrScalarContainer(wildcard.getExtendsBound());
      }
      if (wildcard.getSuperBound() != null) {
        return this.isScalarOrScalarContainer(wildcard.getSuperBound());
      }
      return true;
    }

    final String qualified = TypeMirrors.qualified(this.processing.types(), type);
    if (SCALAR_TYPES.contains(qualified) || TypeMirrors.isEnum(this.processing.types(), type)) {
      return true;
    }

    if (type instanceof final DeclaredType declared) {
      final List<? extends TypeMirror> args = declared.getTypeArguments();
      if (COLLECTION_CONTAINERS.contains(qualified)) {
        return args == null || args.isEmpty() || this.isScalarOrScalarContainer(args.getFirst());
      }
      if ("java.util.Map".equals(qualified)) {
        return args == null || args.size() < 2 || this.isScalarOrScalarContainer(args.get(1));
      }
    }

    return false;
  }

  private void warnIfMissingValidForEscapeHtml(final VariableElement parameter) {
    final TypeMirror type = parameter.asType();
    if (type == null || type.getKind().isPrimitive()) {
      return;
    }

    if (this.referencesEscapeHtml(type, new HashSet<>())) {
      Diagnostics.warning(
        this.processing.messager(),
        parameter,
        "Parameter '" + parameter.getSimpleName()
          + "' references a type with @EscapeHtml fields but is missing @Valid; HTML escaping will not run unless @Valid is added"
      );
    }
  }

  private boolean referencesEscapeHtml(final TypeMirror type, final Set<String> visited) {
    if (type == null || type.getKind().isPrimitive()) {
      return false;
    }

    if (type instanceof final ArrayType array) {
      return this.referencesEscapeHtml(array.getComponentType(), visited);
    }

    if (type instanceof final WildcardType wildcard) {
      return this.referencesEscapeHtml(wildcard.getExtendsBound(), visited)
        || this.referencesEscapeHtml(wildcard.getSuperBound(), visited);
    }

    final String qualified = TypeMirrors.qualified(this.processing.types(), type);
    if (SCALAR_TYPES.contains(qualified)) {
      return false;
    }

    if (type instanceof final DeclaredType declared) {
      final List<? extends TypeMirror> args = declared.getTypeArguments();
      if (COLLECTION_CONTAINERS.contains(qualified)) {
        return args != null && !args.isEmpty() && this.referencesEscapeHtml(args.getFirst(), visited);
      }
      if ("java.util.Map".equals(qualified)) {
        return args != null && args.size() >= 2 && this.referencesEscapeHtml(args.get(1), visited);
      }
    }

    final Optional<TypeElement> maybeElement = TypeMirrors.asTypeElement(this.processing.types(), type);
    if (maybeElement.isEmpty()) {
      return false;
    }

    final TypeElement element = maybeElement.get();
    final String fqcn = element.getQualifiedName() == null ? qualified : element.getQualifiedName().toString();
    if (!visited.add(fqcn)) {
      return false;
    }

    if (element.getKind() == ElementKind.RECORD) {
      final List<? extends RecordComponentElement> components = element.getRecordComponents();
      if (components != null) {
        for (final RecordComponentElement component : components) {
          if (this.hasEscapeHtml(component) || this.referencesEscapeHtml(component.asType(), visited)) {
            return true;
          }
        }
      }
    }

    final List<? extends Element> enclosed = element.getEnclosedElements();
    if (enclosed != null) {
      for (final Element member : enclosed) {
        if (member.getKind() == ElementKind.FIELD) {
          if (this.hasEscapeHtml(member) || this.referencesEscapeHtml(member.asType(), visited)) {
            return true;
          }
        }
      }
    }

    return false;
  }

  private boolean hasValid(final Element element) {
    return MergedAnnotations.from(this.processing, element).isPresent(Valid.class)
      || element.getAnnotation(Valid.class) != null
      || Mirrors.of(element, Valid.class) != null;
  }

  private boolean hasEscapeHtml(final Element element) {
    if (MergedAnnotations.from(this.processing, element).isPresent(EscapeHtml.class)) {
      return true;
    }
    if (element.getAnnotation(EscapeHtml.class) != null) {
      return true;
    }
    return Mirrors.of(element, EscapeHtml.class) != null;
  }

  private void validate(final Body body, final Expr value) {
    final String checked = this.names.next("checked");

    body.add(Blocks.declareVar(checked, Exprs.invokeStatic(Validation.class, "validate", value)));
    body.add(Blocks.ifThen(
      Exprs.name(checked).invoke("isErr"),
      Blocks.ret(RequestRead.badRequest(Exprs.name(checked).invoke("unwrapErr")))
    ));
  }

  private Expr escapeHtml(final Body body, final Expr value) {
    final String escaped = this.names.next("escaped");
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
    final String name;
    final Optional<MergedAnnotation> merged = MergedAnnotations.from(this.processing, method).get(Produces.class);
    if (merged.isPresent()) {
      name = merged.get().enumName("value").orElse(ResponseType.JSON.name());
    } else {
      final AnnotationMirror mirror = Mirrors.of(method, Produces.class);
      if (mirror == null) {
        return Optional.empty();
      }
      final Object value = Mirrors.member(this.processing.elements(), mirror, "value");
      name = value instanceof final VariableElement element
        ? element.getSimpleName().toString()
        : ResponseType.JSON.name();
    }

    final ResponseType type;
    try {
      type = ResponseType.valueOf(name);
    } catch (final IllegalArgumentException invalid) {
      Diagnostics.error(this.processing.messager(), method, "@Produces uses an unknown response type '" + name + "'");
      return Optional.empty();
    }

    if (type != ResponseType.JSON && type != ResponseType.XML) {
      Diagnostics.error(this.processing.messager(), method, "@Produces supports only ResponseType.JSON and ResponseType.XML");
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
    return isBlocking(element, null);
  }

  static boolean isBlocking(final Element element, final Processing processing) {
    if (MergedAnnotations.from(processing, element).isPresent(Blocking.class)) {
      return true;
    }

    if (element.getAnnotation(Blocking.class) != null) {
      return true;
    }

    return Mirrors.withMeta(element, Blocking.class) != null;
  }

  private boolean readsBody(final VariableElement parameter) {
    return this.binding.isBodyParameter(parameter);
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
