package io.iridium4j.codegen.bean;

import io.iridium4j.codegen.Processing;
import io.iridium4j.codegen.code.Exprs;
import io.iridium4j.codegen.code.Types;
import io.iridium4j.codegen.model.Diagnostics;
import io.iridium4j.codegen.model.Elements;
import io.iridium4j.forgery.expr.Expr;
import io.iridium4j.forgery.model.ClassRef;
import io.iridium4j.forgery.model.ParameterizedRef;
import io.iridium4j.forgery.model.TypeRef;

import javax.annotation.processing.Messager;
import javax.lang.model.element.Element;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeMirror;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.ServiceLoader;
import java.util.function.Consumer;

/**
 * Shared compile-time dependency-injection model caching discovered
 * {@link ArgumentBinder} and {@link ConstructorResolver} SPI providers.
 *
 * <p>Exposed via {@link Processing#injection()} so processors and contributors
 * share one cached set of providers rather than reloading {@link ServiceLoader}
 * on every type or round.
 */
public final class InjectionModel {

  private final List<ArgumentBinder> binders;
  private final List<ConstructorResolver> constructorResolvers;

  private InjectionModel(
    final List<ArgumentBinder> binders,
    final List<ConstructorResolver> constructorResolvers
  ) {
    this.binders = List.copyOf(binders);
    this.constructorResolvers = List.copyOf(constructorResolvers);
  }

  /**
   * Loads {@link ArgumentBinder} and {@link ConstructorResolver} providers from
   * {@link ServiceLoader}.
   *
   * @return a new injection model backed by discovered providers
   */
  public static InjectionModel load() {
    final List<ArgumentBinder> binders = ServiceLoader.load(
        ArgumentBinder.class,
        ArgumentBinder.class.getClassLoader()
      )
      .stream()
      .map(ServiceLoader.Provider::get)
      .toList();
    final List<ConstructorResolver> resolvers = ServiceLoader.load(
        ConstructorResolver.class,
        ConstructorResolver.class.getClassLoader()
      )
      .stream()
      .map(ServiceLoader.Provider::get)
      .toList();
    return new InjectionModel(binders, resolvers);
  }

  /**
   * Creates an injection model with explicit providers (primarily for unit tests).
   *
   * @param binders              the argument binders
   * @param constructorResolvers the constructor resolvers
   * @return a new injection model
   */
  public static InjectionModel of(
    final List<ArgumentBinder> binders,
    final List<ConstructorResolver> constructorResolvers
  ) {
    return new InjectionModel(
      binders == null ? List.of() : binders,
      constructorResolvers == null ? List.of() : constructorResolvers
    );
  }

  /**
   * Returns the discovered argument binders.
   *
   * @return immutable list of binders
   */
  public List<ArgumentBinder> binders() {
    return this.binders;
  }

  /**
   * Returns the discovered constructor resolvers.
   *
   * @return immutable list of constructor resolvers
   */
  public List<ConstructorResolver> constructorResolvers() {
    return this.constructorResolvers;
  }

  /**
   * Selects the target constructor for {@code type} without emitting compiler
   * diagnostics.
   *
   * @param type the type to inspect
   * @return the selected constructor, or empty if none can be chosen
   */
  public Optional<ExecutableElement> findConstructor(final TypeElement type) {
    for (final ConstructorResolver resolver : this.constructorResolvers) {
      final Optional<ConstructorResolver.Resolution> outcome = resolver.resolve(type);
      if (outcome.isPresent()) {
        return switch (outcome.get()) {
          case ConstructorResolver.Resolution.Resolved(final ExecutableElement constructor) -> Optional.of(constructor);
          case ConstructorResolver.Resolution.Rejected _ -> Optional.empty();
        };
      }
    }
    return Optional.ofNullable(Elements.constructor(type));
  }

  /**
   * Resolves the target constructor for {@code type}, emitting a compiler error
   * via {@code messager} if no valid constructor can be chosen.
   *
   * @param type     the type to instantiate
   * @param messager the diagnostic reporter
   * @return the selected constructor, or empty on failure
   */
  public Optional<ExecutableElement> resolveConstructor(final TypeElement type, final Messager messager) {
    for (final ConstructorResolver resolver : this.constructorResolvers) {
      final Optional<ConstructorResolver.Resolution> outcome = resolver.resolve(type);
      if (outcome.isPresent()) {
        return switch (outcome.get()) {
          case ConstructorResolver.Resolution.Resolved(final ExecutableElement constructor) -> Optional.of(constructor);
          case ConstructorResolver.Resolution.Rejected(final Element target, final String message) -> {
            Diagnostics.error(messager, target, message);
            yield Optional.empty();
          }
        };
      }
    }

    final ExecutableElement constructor = Elements.constructor(type);
    if (constructor == null) {
      Diagnostics.error(messager, type, "type must have exactly one constructor");
      return Optional.empty();
    }
    return Optional.of(constructor);
  }

  /**
   * Attempts to bind a single parameter using registered {@link ArgumentBinder}s.
   *
   * @param parameter  the parameter to bind
   * @param processing the current processing context
   * @param pool       expression referring to the active {@code BeanPool}
   * @return bound expression, or empty if no binder handles the parameter
   */
  public Optional<Expr> bind(
    final VariableElement parameter,
    final Processing processing,
    final Expr pool
  ) {
    for (final ArgumentBinder binder : this.binders) {
      final Optional<Expr> bound = binder.bind(parameter, processing, pool);
      if (bound.isPresent()) {
        return bound;
      }
    }
    return Optional.empty();
  }

  /**
   * Builds argument expressions for every parameter of {@code executable},
   * falling back to pool lookups ({@code get}, {@code all}, {@code find}).
   *
   * @param executable the constructor or method
   * @param processing the current processing context
   * @param pool       expression referring to the active {@code BeanPool}
   * @return argument expressions in declaration order
   */
  public List<Expr> args(
    final ExecutableElement executable,
    final Processing processing,
    final Expr pool
  ) {
    return this.args(executable, processing, pool, ignored -> {
    });
  }

  /**
   * Builds argument expressions for every parameter of {@code executable} and
   * notifies {@code dependencySink} for each pool lookup dependency.
   *
   * @param executable     the constructor or method
   * @param processing     the current processing context
   * @param pool           expression referring to the active {@code BeanPool}
   * @param dependencySink callback receiving discovered bean dependencies
   * @return argument expressions in declaration order
   */
  public List<Expr> args(
    final ExecutableElement executable,
    final Processing processing,
    final Expr pool,
    final Consumer<BeanDependencySpec> dependencySink
  ) {
    final List<Expr> result = new ArrayList<>();
    if (executable == null) {
      return result;
    }

    for (final VariableElement parameter : executable.getParameters()) {
      result.add(
        this.bind(parameter, processing, pool)
          .orElseGet(() -> this.resolvePoolArg(parameter.asType(), pool, dependencySink))
      );
    }
    return result;
  }

  /**
   * Builds a constructor-call expression for {@code type}.
   *
   * @param type       the type to construct
   * @param processing the current processing context
   * @param pool       expression referring to the active {@code BeanPool}
   * @return constructor invocation expression, or {@code null} literal on failure
   */
  public Expr construct(
    final TypeElement type,
    final Processing processing,
    final Expr pool
  ) {
    return this.construct(type, processing, pool, ignored -> {
    });
  }

  /**
   * Builds a constructor-call expression for {@code type} and records resolved
   * bean dependencies into {@code dependencySink}.
   *
   * @param type           the type to construct
   * @param processing     the current processing context
   * @param pool           expression referring to the active {@code BeanPool}
   * @param dependencySink callback receiving discovered bean dependencies
   * @return constructor invocation expression, or {@code null} literal on failure
   */
  public Expr construct(
    final TypeElement type,
    final Processing processing,
    final Expr pool,
    final Consumer<BeanDependencySpec> dependencySink
  ) {
    return this.resolveConstructor(type, processing.messager())
      .map(constructor -> Exprs.new_(Types.of(type.asType()), this.args(constructor, processing, pool, dependencySink)))
      .orElseGet(Expr::nil);
  }

  private Expr resolvePoolArg(
    final TypeMirror type,
    final Expr pool,
    final Consumer<BeanDependencySpec> dependencySink
  ) {
    if (type instanceof final DeclaredType declared
      && declared.asElement() instanceof final TypeElement element
      && declared.getTypeArguments().size() == 1) {
      final String qualified = element.getQualifiedName().toString();
      final TypeMirror argument = declared.getTypeArguments().getFirst();
      if ("java.util.List".equals(qualified)) {
        final TypeRef raw = Types.raw(argument);
        dependencySink.accept(new BeanDependencySpec("ALL", typeName(raw)));
        return pool.invoke("all", Exprs.classLit(raw));
      }
      if ("java.util.Optional".equals(qualified)) {
        final TypeRef raw = Types.raw(argument);
        dependencySink.accept(new BeanDependencySpec("OPTIONAL", typeName(raw)));
        return pool.invoke("find", Exprs.classLit(raw));
      }
    }
    final TypeRef raw = Types.raw(type);
    dependencySink.accept(new BeanDependencySpec("SINGLE", typeName(raw)));
    return pool.invoke("get", Exprs.classLit(raw));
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
}
