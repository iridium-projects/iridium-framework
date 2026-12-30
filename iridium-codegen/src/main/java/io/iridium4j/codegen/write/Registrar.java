package io.iridium4j.codegen.write;

import io.iridium4j.forgery.expr.Expr;
import io.iridium4j.forgery.model.TypeRef;
import io.iridium4j.forgery.stmt.Block;
import io.iridium4j.forgery.stmt.Stmt;

import javax.annotation.processing.Filer;
import javax.lang.model.element.Element;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import io.iridium4j.codegen.Processing;
import io.iridium4j.codegen.code.Exprs;
import io.iridium4j.codegen.model.Elements;

/**
 * Builds a generated {@code register} implementation that populates a bean
 * pool.
 *
 * <p>Instances are mutable and not thread-safe; most methods return {@code this}
 * to allow chaining.
 */
public final class Registrar {

  private final String name;
  private final Class<?> implemented;
  private final TypeRef parameterType;
  private final String parameter;
  private final TypeRef secondParameterType;
  private final String secondParameter;
  private final String author;
  private final List<Consumer<Block>> statements = new ArrayList<>();
  private final List<Consumer<NestedTypes>> nested = new ArrayList<>();

  private Registrar(
    final String name,
    final Class<?> implemented,
    final Class<?> parameterType,
    final String parameter,
    final Class<?> secondParameterType,
    final String secondParameter,
    final String author
  ) {
    this.name = name;
    this.implemented = implemented;
    this.parameterType = TypeRef.of(parameterType);
    this.parameter = parameter;
    this.secondParameterType = secondParameterType == null ? null : TypeRef.of(secondParameterType);
    this.secondParameter = secondParameter;
    this.author = author;
  }

  /**
   * Creates a registrar for a generated implementation of a service interface.
   *
   * @param name the generated type's simple name
   * @param implemented the service interface implemented by the generated type
   * @param parameter the type of the {@code register} parameter (the bean pool)
   * @param parameterName the name of the {@code register} parameter
   * @return a new registrar
   */
  public static Registrar of(
    final String name,
    final Class<?> implemented,
    final Class<?> parameter,
    final String parameterName
  ) {
    return of(name, implemented, parameter, parameterName, null);
  }

  /**
   * Creates a registrar for a generated implementation of a service interface
   * attributed to the given generating module.
   *
   * @param name the generated type's simple name
   * @param implemented the service interface implemented by the generated type
   * @param parameter the type of the {@code register} parameter (the bean pool)
   * @param parameterName the name of the {@code register} parameter
   * @param author the generating module or tool name
   * @return a new registrar
   */
  public static Registrar of(
    final String name,
    final Class<?> implemented,
    final Class<?> parameter,
    final String parameterName,
    final String author
  ) {
    return new Registrar(name, implemented, parameter, parameterName, null, null, author);
  }

  /**
   * Creates a registrar for a generated implementation of a two-parameter
   * service interface attributed to the given generating module.
   *
   * @param name                the generated type's simple name
   * @param implemented         the service interface implemented by the generated type
   * @param parameter           the type of the first {@code register} parameter
   * @param parameterName       the name of the first {@code register} parameter
   * @param secondParameter     the type of the second {@code register} parameter
   * @param secondParameterName the name of the second {@code register} parameter
   * @param author              the generating module or tool name
   * @return a new registrar
   */
  public static Registrar of(
    final String name,
    final Class<?> implemented,
    final Class<?> parameter,
    final String parameterName,
    final Class<?> secondParameter,
    final String secondParameterName,
    final String author
  ) {
    return new Registrar(
      name,
      implemented,
      parameter,
      parameterName,
      secondParameter,
      secondParameterName,
      author
    );
  }

  /**
   * Returns the expression that references the first parameter.
   *
   * @return the first parameter access expression
   */
  public Expr pool() {
    return Exprs.name(this.parameter);
  }

  /**
   * Returns the expression that references the second {@code register}
   * parameter.
   *
   * @return the second parameter access expression
   * @throws IllegalStateException if this registrar was created with only one parameter
   */
  public Expr secondParameter() {
    if (this.secondParameter == null) {
      throw new IllegalStateException("Registrar '" + this.name + "' does not declare a second parameter");
    }

    return Exprs.name(this.secondParameter);
  }

  /**
   * Records a {@code pool.put(name, value)} call in the generated registrar.
   *
   * @param bean the bean name
   * @param value the expression that produces the bean
   * @return this registrar, for chaining
   */
  public Registrar put(final String bean, final Expr value) {
    statements.add(body -> body.invoke(pool(), "put", Expr.lit(bean), value));
    return this;
  }

  /**
   * Records a lazy {@code pool.register(name, type.class, () -> factory)} call
   * in the generated registrar.
   *
   * @param bean the bean name
   * @param type the bean's declared type
   * @param factory the expression that produces the bean
   * @return this registrar, for chaining
   */
  public Registrar register(final String bean, final TypeRef type, final Expr factory) {
    statements.add(body -> body.invoke(pool(), "register", Expr.lit(bean), Exprs.classLit(type), Expr.lambda(List.of(), factory)));
    return this;
  }

  /**
   * Records a lazy {@code pool.register(name, type.class, () -> factory)} call
   * in the generated registrar.
   *
   * @param bean the bean name
   * @param type the bean's declared class
   * @param factory the expression that produces the bean
   * @return this registrar, for chaining
   */
  public Registrar register(final String bean, final Class<?> type, final Expr factory) {
    return this.register(bean, TypeRef.of(type), factory);
  }

  /**
   * Records a lazy {@code pool.registerIfAbsent(name, type.class, () -> factory)}
   * call in the generated registrar.
   *
   * @param bean    the bean name
   * @param type    the bean's declared type
   * @param factory the expression that produces the bean
   * @return this registrar, for chaining
   */
  public Registrar registerIfAbsent(final String bean, final TypeRef type, final Expr factory) {
    this.statements.add(body -> body.invoke(
      this.pool(),
      "registerIfAbsent",
      Expr.lit(bean),
      Exprs.classLit(type),
      Expr.lambda(List.of(), factory)
    ));
    return this;
  }

  /**
   * Records a lazy {@code pool.registerIfAbsent(name, type.class, () -> factory)}
   * call in the generated registrar.
   *
   * @param bean    the bean name
   * @param type    the bean's declared class
   * @param factory the expression that produces the bean
   * @return this registrar, for chaining
   */
  public Registrar registerIfAbsent(final String bean, final Class<?> type, final Expr factory) {
    return this.registerIfAbsent(bean, TypeRef.of(type), factory);
  }

  /**
   * Records a lazy {@code pool.registerDefault(name, type.class, () -> factory)}
   * call in the generated registrar.
   *
   * @param bean    the bean name
   * @param type    the bean's declared type
   * @param factory the expression that produces the bean
   * @return this registrar, for chaining
   */
  public Registrar registerDefault(final String bean, final TypeRef type, final Expr factory) {
    this.statements.add(body -> body.invoke(
      this.pool(),
      "registerDefault",
      Expr.lit(bean),
      Exprs.classLit(type),
      Expr.lambda(List.of(), factory)
    ));
    return this;
  }

  /**
   * Records a lazy {@code pool.registerDefault(name, type.class, () -> factory)}
   * call in the generated registrar.
   *
   * @param bean    the bean name
   * @param type    the bean's declared class
   * @param factory the expression that produces the bean
   * @return this registrar, for chaining
   */
  public Registrar registerDefault(final String bean, final Class<?> type, final Expr factory) {
    return this.registerDefault(bean, TypeRef.of(type), factory);
  }

  /**
   * Records a conditional lazy
   * {@code pool.registerConditional(name, type.class, defaultBean, condition, () -> factory)}
   * call in the generated registrar.
   *
   * @param bean        the bean name
   * @param type        the bean's declared type
   * @param defaultBean whether this bean acts as a fallback default bean
   * @param condition   a {@code Predicate<BeanPool>} expression evaluated lazily
   * @param factory     the expression that produces the bean
   * @return this registrar, for chaining
   */
  public Registrar registerConditional(
    final String bean,
    final TypeRef type,
    final boolean defaultBean,
    final Expr condition,
    final Expr factory
  ) {
    this.statements.add(body -> body.invoke(
      this.pool(),
      "registerConditional",
      Expr.lit(bean),
      Exprs.classLit(type),
      Expr.lit(defaultBean),
      condition,
      Expr.lambda(List.of(), factory)
    ));
    return this;
  }

  /**
   * Records a conditional lazy
   * {@code pool.registerConditional(name, type.class, defaultBean, condition, () -> factory)}
   * call in the generated registrar.
   *
   * @param bean        the bean name
   * @param type        the bean's declared class
   * @param defaultBean whether this bean acts as a fallback default bean
   * @param condition   a {@code Predicate<BeanPool>} expression evaluated lazily
   * @param factory     the expression that produces the bean
   * @return this registrar, for chaining
   */
  public Registrar registerConditional(
    final String bean,
    final Class<?> type,
    final boolean defaultBean,
    final Expr condition,
    final Expr factory
  ) {
    return this.registerConditional(bean, TypeRef.of(type), defaultBean, condition, factory);
  }

  /**
   * Records a {@code pool.onReady(() -> action)} callback in the generated
   * registrar.
   *
   * @param action the expression executed once all beans are initialized
   * @return this registrar, for chaining
   */
  public Registrar onReady(final Expr action) {
    statements.add(body -> body.invoke(pool(), "onReady", Expr.lambda(List.of(), action)));
    return this;
  }

  /**
   * Adds a raw expression statement to the generated method body.
   *
   * @param statement the expression to emit
   * @return this registrar, for chaining
   */
  public Registrar line(final Expr statement) {
    statements.add(body -> body.expr(statement));
    return this;
  }

  /**
   * Adds a raw {@link Stmt} to the generated method body.
   *
   * @param statement the statement to emit
   * @return this registrar, for chaining
   */
  public Registrar add(final Stmt statement) {
    this.statements.add(body -> body.add(statement));
    return this;
  }

  /**
   * Registers nested support types for the generated implementation.
   *
   * @param configure callback applied to the nested-types builder
   * @return this registrar, for chaining
   */
  public Registrar nest(final Consumer<NestedTypes> configure) {
    nested.add(configure);
    return this;
  }

  /**
   * Reports whether no statements have been recorded.
   *
   * @return {@code true} if the registrar has no statements
   */
  public boolean empty() {
    return statements.isEmpty();
  }

  /**
   * Writes the generated implementation and its {@code META-INF/services} entry
   * using {@code processing}'s filer and timestamp option.
   *
   * @param processing the current annotation-processing context
   * @param pkg        the package of the generated type
   * @param origins    the originating elements for incremental compilation
   */
  public void write(final Processing processing, final String pkg, final Element... origins) {
    this.write(processing.filer(), pkg, Elements.includeTimestamps(processing), origins);
  }

  /**
   * Writes the generated implementation and its
   * {@code META-INF/services} entry.
   *
   * @param filer   the file creator
   * @param pkg     the package of the generated type
   * @param origins the originating elements for incremental compilation
   */
  public void write(final Filer filer, final String pkg, final Element... origins) {
    this.write(filer, pkg, false, origins);
  }

  private void write(
    final Filer filer,
    final String pkg,
    final boolean includeTimestamp,
    final Element... origins
  ) {
    SourceWriter.writeJava(filer, pkg, this.name, this.author, includeTimestamp, type -> {
      type.implements_(this.implemented);

      final NestedTypes nestedTypes = SourceWriter.nested(type, this.author, includeTimestamp);
      for (final Consumer<NestedTypes> configure : this.nested) {
        configure.accept(nestedTypes);
      }

      type.method("register", method -> {
        method.public_().overrides();
        method.parameter(this.parameterType, this.parameter);
        if (this.secondParameterType != null && this.secondParameter != null) {
          method.parameter(this.secondParameterType, this.secondParameter);
        }

        method.body(body -> {
          for (final Consumer<Block> statement : this.statements) {
            statement.accept(body);
          }
        });
      });

    }, origins);
    SourceWriter.writeService(filer, this.implemented, pkg + "." + this.name, origins);
  }
}
