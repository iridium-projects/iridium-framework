package io.iridium4j.codegen.bean;

import io.iridium4j.codegen.Register;
import io.iridium4j.codegen.write.NestedTypes;
import io.iridium4j.codegen.write.Registrar;

import io.iridium4j.codegen.Processing;

import io.iridium4j.forgery.expr.Expr;
import io.iridium4j.forgery.model.ClassRef;
import io.iridium4j.forgery.model.ParameterizedRef;
import io.iridium4j.forgery.model.TypeRef;

import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeMirror;
import java.lang.annotation.Annotation;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.ServiceLoader;
import java.util.Set;
import java.util.function.Consumer;

import io.iridium4j.codegen.code.Types;
import io.iridium4j.codegen.code.Exprs;
import io.iridium4j.codegen.model.Elements;
import io.iridium4j.codegen.model.Diagnostics;
import io.iridium4j.codegen.model.MergedAnnotation;
import io.iridium4j.codegen.model.MergedAnnotations;
import io.iridium4j.codegen.model.Mirrors;

/**
 * Shared context passed to {@link BeanContributor} implementations while a
 * registrar is generated.
 *
 * <p>It exposes the current processing round, the underlying
 * {@link Registrar}, element lookups and argument binding. Instances are used
 * by a single processor round and are not thread-safe.
 */
public final class BeanRegistration {

  /**
   * The current annotation-processing context.
   */
  public final Processing processing;
  /**
   * The registrar receiving generated bean definitions.
   */
  public final Registrar registrar;
  private final InjectionModel injection;
  private final Set<String> names;
  private final BeanMetadata metadata;
  private final List<BeanDependencySpec> pendingDependencies = new ArrayList<>();

  /**
   * Creates a registration context.
   *
   * @param processing the current annotation-processing context
   * @param registrar  the registrar that receives bean definitions
   */
  public BeanRegistration(final Processing processing, final Registrar registrar) {
    this(processing, registrar, new LinkedHashSet<>(), new BeanMetadata());
  }

  /**
   * Creates a registration context sharing an existing set of claimed bean
   * names across processing rounds.
   *
   * @param processing the current annotation-processing context
   * @param registrar  the registrar that receives bean definitions
   * @param names      the shared set of claimed bean names
   */
  public BeanRegistration(
    final Processing processing,
    final Registrar registrar,
    final Set<String> names
  ) {
    this(processing, registrar, names, new BeanMetadata());
  }

  /**
   * Creates a registration context sharing an existing set of claimed bean
   * names and bean graph metadata across processing rounds.
   *
   * @param processing the current annotation-processing context
   * @param registrar  the registrar that receives bean definitions
   * @param names      the shared set of claimed bean names
   * @param metadata   the shared bean graph metadata collector
   */
  public BeanRegistration(
    final Processing processing,
    final Registrar registrar,
    final Set<String> names,
    final BeanMetadata metadata
  ) {
    this(
      processing,
      registrar,
      names,
      metadata,
      processing != null && processing.injection() != null ? processing.injection() : InjectionModel.load()
    );
  }

  /**
   * Creates a registration context with explicit argument binders and
   * constructor resolvers.
   *
   * @param processing           the current annotation-processing context
   * @param registrar            the registrar that receives bean definitions
   * @param names                the shared set of claimed bean names
   * @param metadata             the shared bean graph metadata collector
   * @param binders              the argument binders to apply
   * @param constructorResolvers the constructor resolvers to consult
   */
  BeanRegistration(
    final Processing processing,
    final Registrar registrar,
    final Set<String> names,
    final BeanMetadata metadata,
    final List<ArgumentBinder> binders,
    final List<ConstructorResolver> constructorResolvers
  ) {
    this(processing, registrar, names, metadata, InjectionModel.of(binders, constructorResolvers));
  }

  private BeanRegistration(
    final Processing processing,
    final Registrar registrar,
    final Set<String> names,
    final BeanMetadata metadata,
    final InjectionModel injection
  ) {
    this.processing = processing;
    this.registrar = registrar;
    this.names = names;
    this.metadata = metadata;
    this.injection = injection;
  }

  /**
   * Returns all types in the current round annotated with the given annotation.
   *
   * @param annotation the annotation type to match
   * @param kind       the element kind the annotated types must have
   * @return the matching types
   */
  public Set<TypeElement> types(
    final Class<? extends Annotation> annotation,
    final ElementKind kind
  ) {
    return Elements.annotatedTypes(processing.round(), annotation, kind);
  }

  /**
   * Returns all methods in the current round annotated with the given
   * annotation.
   *
   * @param annotation the annotation type to match
   * @return the matching methods
   */
  public Set<ExecutableElement> methods(final Class<? extends Annotation> annotation) {
    return Elements.annotatedMethods(processing.round(), annotation);
  }

  /**
   * Derives a bean name for {@code type}, honoring an explicit
   * {@link Register#value()} (including via {@link io.iridium4j.codegen.AliasFor})
   * when present, otherwise decapitalizing the type's simple name.
   *
   * @param type the type whose name is used
   * @return the candidate bean name
   */
  public String beanName(final TypeElement type) {
    final Optional<MergedAnnotation> register = MergedAnnotations.from(this.processing, type).get(Register.class);
    if (register.isPresent()) {
      final String explicit = register.get().string("value");
      if (!explicit.isBlank()) {
        return explicit.trim();
      }
    }
    final Register meta = Mirrors.meta(type, Register.class);
    if (meta != null && meta.value() != null && !meta.value().isBlank()) {
      return meta.value().trim();
    }
    return Elements.decapitalize(type.getSimpleName().toString());
  }

  /**
   * Attempts to reserve a bean name, reporting an error on collision.
   *
   * @param element the originating element used for diagnostics
   * @param name    the bean name to claim
   * @return {@code true} if the name was free and is now claimed
   */
  public boolean claim(final Element element, final String name) {
    if (names.add(name)) {
      return true;
    }

    error(element, "duplicate bean name '" + name + "'");
    return false;
  }

  /**
   * Reports whether a bean name has already been claimed.
   *
   * @param name the bean name to test
   * @return {@code true} if the name is already in use
   */
  public boolean claimed(final String name) {
    return names.contains(name);
  }

  /**
   * Registers a bean expression under the given name.
   *
   * @param name  the bean name
   * @param value the expression that produces the bean
   */
  public void put(final String name, final Expr value) {
    registrar.put(name, value);
    pendingDependencies.clear();
  }

  /**
   * Claims a bean name and registers a lazy bean factory under that name.
   *
   * @param origin  the originating element used for diagnostics
   * @param name    the bean name
   * @param type    the bean's declared type
   * @param factory the expression that produces the bean
   * @return {@code true} if the name was claimed and registered
   */
  public boolean register(
    final Element origin,
    final String name,
    final TypeRef type,
    final Expr factory
  ) {
    if (!claim(origin, name)) {
      pendingDependencies.clear();
      return false;
    }

    registrar.register(name, type, factory);
    recordBean(origin, name, type, inferKind(origin));
    return true;
  }

  /**
   * Registers a lazy bean factory for a bean name that was already claimed via
   * {@link #claim(Element, String)}.
   *
   * @param origin  the originating element
   * @param name    the already-claimed bean name
   * @param type    the bean's declared type
   * @param factory the expression that produces the bean
   * @param kind    the bean creation kind recorded in bean graph metadata
   */
  public void registerClaimed(
    final Element origin,
    final String name,
    final TypeRef type,
    final Expr factory,
    final String kind
  ) {
    this.registrar.register(name, type, factory);
    this.recordBean(origin, name, type, kind);
  }

  /**
   * Claims a bean name and registers a fallback default bean factory under that
   * name, recording kind {@code "default"} in bean graph metadata.
   *
   * @param origin  the originating element used for diagnostics
   * @param name    the bean name
   * @param type    the bean's declared type
   * @param factory the expression that produces the bean
   * @return {@code true} if the name was claimed and registered
   */
  public boolean registerDefault(
    final Element origin,
    final String name,
    final TypeRef type,
    final Expr factory
  ) {
    if (!this.claim(origin, name)) {
      this.pendingDependencies.clear();
      return false;
    }

    this.registrar.registerDefault(name, type, factory);
    this.recordBean(origin, name, type, "default");
    return true;
  }

  /**
   * Registers a fallback default bean factory for an already-claimed bean name,
   * recording kind {@code "default"} in bean graph metadata.
   *
   * @param origin  the originating element
   * @param name    the already-claimed bean name
   * @param type    the bean's declared type
   * @param factory the expression that produces the bean
   */
  public void registerClaimedDefault(
    final Element origin,
    final String name,
    final TypeRef type,
    final Expr factory
  ) {
    this.registrar.registerDefault(name, type, factory);
    this.recordBean(origin, name, type, "default");
  }

  /**
   * Claims a bean name and registers a conditional lazy bean factory under that
   * name.
   *
   * @param origin      the originating element used for diagnostics
   * @param name        the bean name
   * @param type        the bean's declared type
   * @param defaultBean whether this bean acts as a fallback default bean
   * @param condition   a {@code Predicate<BeanPool>} expression evaluated lazily
   * @param factory     the expression that produces the bean
   * @return {@code true} if the name was claimed and registered
   */
  public boolean registerConditional(
    final Element origin,
    final String name,
    final TypeRef type,
    final boolean defaultBean,
    final Expr condition,
    final Expr factory
  ) {
    if (!this.claim(origin, name)) {
      this.pendingDependencies.clear();
      return false;
    }

    this.registrar.registerConditional(name, type, defaultBean, condition, factory);
    this.recordBean(origin, name, type, defaultBean ? "default" : inferKind(origin));
    return true;
  }

  /**
   * Registers a conditional lazy bean factory for an already-claimed bean name.
   *
   * @param origin      the originating element
   * @param name        the already-claimed bean name
   * @param type        the bean's declared type
   * @param defaultBean whether this bean acts as a fallback default bean
   * @param condition   a {@code Predicate<BeanPool>} expression evaluated lazily
   * @param factory     the expression that produces the bean
   * @param kind        the bean creation kind recorded in bean graph metadata
   */
  public void registerClaimedConditional(
    final Element origin,
    final String name,
    final TypeRef type,
    final boolean defaultBean,
    final Expr condition,
    final Expr factory,
    final String kind
  ) {
    this.registrar.registerConditional(name, type, defaultBean, condition, factory);
    this.recordBean(origin, name, type, defaultBean ? "default" : kind);
  }

  /**
   * Registers a synthetic framework bean using {@code pool.registerIfAbsent(...)}
   * so multiple compiled modules may emit the same synthetic registration
   * without colliding at runtime, and records it with kind {@code "synthetic"}
   * in the bean graph metadata.
   *
   * @param origin  the originating element used for diagnostics (may be {@code null})
   * @param name    the bean name
   * @param type    the bean's declared class
   * @param factory the expression that produces the bean
   * @return {@code true} if the name was claimed and registered
   */
  public boolean registerSynthetic(
    final Element origin,
    final String name,
    final Class<?> type,
    final Expr factory
  ) {
    return this.registerSynthetic(origin, name, TypeRef.of(type), factory);
  }

  /**
   * Registers a synthetic framework bean using {@code pool.registerIfAbsent(...)}
   * and records it with kind {@code "synthetic"} in the bean graph metadata.
   *
   * @param origin  the originating element used for diagnostics (may be {@code null})
   * @param name    the bean name
   * @param type    the bean's declared type
   * @param factory the expression that produces the bean
   * @return {@code true} if the name was claimed and registered
   */
  public boolean registerSynthetic(
    final Element origin,
    final String name,
    final TypeRef type,
    final Expr factory
  ) {
    if (!this.claim(origin, name)) {
      this.pendingDependencies.clear();
      return false;
    }

    this.registrar.registerIfAbsent(name, type, factory);
    this.recordBean(origin, name, type, "synthetic");
    return true;
  }

  /**
   * Claims a bean name and registers a lazy bean factory under that name.
   *
   * @param origin  the originating element used for diagnostics
   * @param name    the bean name
   * @param type    the bean's declared class
   * @param factory the expression that produces the bean
   * @return {@code true} if the name was claimed and registered
   */
  public boolean register(
    final Element origin,
    final String name,
    final Class<?> type,
    final Expr factory
  ) {
    return this.register(origin, name, TypeRef.of(type), factory);
  }

  /**
   * Claims the default bean name for a type and registers a lazy bean factory
   * for it.
   *
   * @param type    the bean type
   * @param factory the expression that produces the bean
   * @return {@code true} if the name was claimed and registered
   */
  public boolean register(final TypeElement type, final Expr factory) {
    return register(type, beanName(type), Types.of(type), factory);
  }

  /**
   * Claims the default bean name for a type and registers a lazy constructor
   * factory for it.
   *
   * @param type the bean type to construct
   * @return {@code true} if the name was claimed and registered
   */
  public boolean register(final TypeElement type) {
    return register(type, construct(type));
  }

  /**
   * Registers an action to run after all beans in the pool have been
   * initialized.
   *
   * @param action the expression to execute
   */
  public void onReady(final Expr action) {
    registrar.onReady(action);
    metadata.addReadyHook(new ReadyHookSpec(drainDependencies()));
  }

  /**
   * Returns an expression that looks up a bean by type from the pool.
   *
   * @param type the bean type
   * @return a {@code pool.get(Type.class)} expression
   */
  public Expr get(final TypeElement type) {
    pendingDependencies.add(new BeanDependencySpec("SINGLE", type.getQualifiedName().toString()));
    return pool().invoke("get", Exprs.classLit(type));
  }

  /**
   * Returns an expression that looks up a bean by class from the pool.
   *
   * @param type the bean class
   * @return a {@code pool.get(Type.class)} expression
   */
  public Expr get(final Class<?> type) {
    pendingDependencies.add(new BeanDependencySpec("SINGLE", type.getName()));
    return pool().invoke("get", Exprs.classLit(type));
  }

  /**
   * Reports whether a type carries {@link Register} directly (via a stereotype
   * meta-annotation) or inherits a {@code @Register(inherited = true)}
   * stereotype from a supertype.
   *
   * @param type the type to inspect
   * @return {@code true} if the type is registered as a bean
   */
  public boolean isRegistered(final TypeElement type) {
    if (Mirrors.meta(type, Register.class) != null) {
      return true;
    }

    if (type.getKind() != ElementKind.CLASS || type.getModifiers().contains(Modifier.ABSTRACT)) {
      return false;
    }

    return Mirrors.inheritedMeta(processing.types(), type, Register.class, Register::inherited) != null;
  }

  /**
   * Validates that a method is declared on a registered type whose bean name
   * has been claimed, reporting diagnostics otherwise.
   *
   * @param method         the annotated method
   * @param annotationName the simple annotation name used in error messages
   * @return the enclosing type element, or {@code null} when validation fails
   */
  public TypeElement requireOwner(final ExecutableElement method, final String annotationName) {
    final Element enclosing = method.getEnclosingElement();
    if (!(enclosing instanceof final TypeElement owner) || !isRegistered(owner)) {
      error(method, "@" + annotationName + " methods must be declared on a @Register type");
      return null;
    }

    final String ownerName = beanName(owner);
    if (!claimed(ownerName)) {
      error(owner, "no bean registered for '" + ownerName + "'");
      return null;
    }

    return owner;
  }

  /**
   * Adds nested support types to the generated source.
   *
   * @param configure callback applied to the nested-types builder
   */
  public void nest(final Consumer<NestedTypes> configure) {
    registrar.nest(configure);
  }

  /**
   * Reports a compilation error against the given element.
   *
   * @param element the element to attach the diagnostic to
   * @param message the error message
   */
  public void error(final Element element, final String message) {
    Diagnostics.error(processing.messager(), element, message);
  }

  /**
   * Returns the expression used to access the generated bean pool.
   *
   * @return the pool access expression
   */
  public Expr pool() {
    return registrar.pool();
  }

  /**
   * Builds argument expressions for every parameter of an executable using the
   * default pool.
   *
   * @param executable the constructor or method whose arguments are bound
   * @return the argument expressions in declaration order
   */
  public List<Expr> args(final ExecutableElement executable) {
    return args(executable, pool());
  }

  /**
   * Builds argument expressions for every parameter of an executable.
   *
   * <p>Parameters with no binder fall back to a pool lookup by parameter type.
   *
   * @param executable the constructor or method whose arguments are bound; may
   *                   be {@code null}, in which case an empty list is returned
   * @param pool       the expression used for fallback pool lookups
   * @return the argument expressions in declaration order
   */
  public List<Expr> args(final ExecutableElement executable, final Expr pool) {
    return this.injection.args(executable, this.processing, pool, this.pendingDependencies::add);
  }

  private void recordBean(final Element origin, final String name, final TypeRef type, final String kind) {
    final String qualifiedType = typeName(type);

    metadata.addBean(new BeanSpec(
      name,
      qualifiedType,
      kind,
      supertypes(origin, qualifiedType),
      drainDependencies()));
  }

  private List<BeanDependencySpec> drainDependencies() {
    if (pendingDependencies.isEmpty()) {
      return List.of();
    }
    final List<BeanDependencySpec> drained = new ArrayList<>(new LinkedHashSet<>(pendingDependencies));
    pendingDependencies.clear();
    return drained;
  }

  private List<String> supertypes(final Element origin, final String qualifiedType) {
    TypeElement element = null;
    if (origin instanceof final TypeElement typeElement) {
      if (qualifiedType.equals(typeElement.getQualifiedName().toString())) {
        element = typeElement;
      }
    }

    if (element == null && this.processing.elements() != null) {
      element = this.processing.elements().getTypeElement(qualifiedType);
    }

    if (element == null) {
      if (origin instanceof final TypeElement originType) {
        final Set<String> collected = new LinkedHashSet<>();
        final String originName = originType.getQualifiedName() == null
          ? null
          : originType.getQualifiedName().toString();
        if (originName != null && !originName.isEmpty() && !"java.lang.Object".equals(originName)) {
          collected.add(originName);
        }
        if (originType.asType() != null && this.processing.types() != null) {
          this.collectSupertypes(originType.asType(), collected);
        }
        collected.remove("java.lang.Object");
        return List.copyOf(collected);
      }

      if (origin instanceof final ExecutableElement method
        && method.getReturnType() instanceof final DeclaredType declared
        && declared.asElement() instanceof final TypeElement returnType) {
        element = returnType;
      }
    }

    if (element == null || element.asType() == null || this.processing.types() == null) {
      return List.of();
    }

    final Set<String> collected = new LinkedHashSet<>();
    this.collectSupertypes(element.asType(), collected);

    collected.remove("java.lang.Object");
    return List.copyOf(collected);
  }

  private void collectSupertypes(final TypeMirror type, final Set<String> collected) {
    final List<? extends TypeMirror> direct = processing.types().directSupertypes(type);
    if (direct == null) {
      return;
    }
    for (final TypeMirror supertype : direct) {
      if (!(supertype instanceof final DeclaredType declared)
        || !(declared.asElement() instanceof final TypeElement element)) {
        continue;
      } else {
        element.getQualifiedName();
      }

      final String name = element.getQualifiedName().toString();
      if (!"java.lang.Object".equals(name) && collected.add(name)) {
        this.collectSupertypes(supertype, collected);
      }
    }
  }

  private static String inferKind(final Element origin) {
    if (origin instanceof ExecutableElement) {
      return "factory";
    }

    if (origin instanceof TypeElement) {
      return "component";
    }

    return "custom";
  }

  private static String typeName(final TypeRef type) {
    if (type instanceof final ClassRef classRef) {
      return classRef.canonicalName();
    }

    if (type instanceof final ParameterizedRef parameterized) {
      return typeName(parameterized.raw());
    }

    return type.toString();
  }

  /**
   * Attempts to bind a single parameter using the registered binders and the
   * registrar's default pool expression.
   *
   * @param parameter the parameter to bind
   * @return the first binder result, or empty if none applies
   */
  public Optional<Expr> bind(final VariableElement parameter) {
    return this.bind(parameter, this.pool());
  }

  /**
   * Attempts to bind a single parameter using the registered binders and the
   * supplied pool expression.
   *
   * @param parameter the parameter to bind
   * @param pool      expression referring to the active {@code BeanPool}
   * @return the first binder result, or empty if none applies
   */
  public Optional<Expr> bind(final VariableElement parameter, final Expr pool) {
    return this.injection.bind(parameter, this.processing, pool);
  }

  /**
   * Finds the target constructor for a type without emitting compiler
   * diagnostics.
   *
   * @param type the type to inspect
   * @return the selected constructor, or empty if none can be selected
   */
  public Optional<ExecutableElement> findConstructor(final TypeElement type) {
    return this.injection.findConstructor(type);
  }

  /**
   * Resolves the target constructor for a type, reporting a compiler
   * diagnostic when resolution fails.
   *
   * @param type the type to instantiate
   * @return the selected constructor, or empty when invalid
   */
  public Optional<ExecutableElement> resolveConstructor(final TypeElement type) {
    return this.injection.resolveConstructor(type, this.processing.messager());
  }

  /**
   * Builds a constructor-call expression for the given type.
   *
   * <p>The target constructor is selected through registered
   * {@link ConstructorResolver} providers, falling back to the single
   * constructor rule when no resolver claims the type.
   *
   * @param type the type to instantiate
   * @return an expression that constructs the type
   */
  public Expr construct(final TypeElement type) {
    return this.injection.construct(type, this.processing, this.pool(), this.pendingDependencies::add);
  }
}
