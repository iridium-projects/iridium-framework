package cc.asylum.iridium.codegen.write;

import cc.asylum.forgery.expr.Expr;
import cc.asylum.forgery.model.TypeRef;
import cc.asylum.forgery.stmt.Block;

import javax.annotation.processing.Filer;
import javax.lang.model.element.Element;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import cc.asylum.iridium.codegen.code.Exprs;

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
  private final String author;
  private final List<Consumer<Block>> statements = new ArrayList<>();
  private final List<Consumer<NestedTypes>> nested = new ArrayList<>();

  private Registrar(
    final String name,
    final Class<?> implemented,
    final Class<?> parameterType,
    final String parameter,
    final String author
  ) {
    this.name = name;
    this.implemented = implemented;
    this.parameterType = TypeRef.of(parameterType);
    this.parameter = parameter;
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
    return new Registrar(name, implemented, parameter, parameterName, author);
  }

  /**
   * Returns the expression that references the bean pool parameter.
   *
   * @return the pool access expression
   */
  public Expr pool() {
    return Exprs.name(parameter);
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
    return register(bean, TypeRef.of(type), factory);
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
   * Writes the generated implementation and its
   * {@code META-INF/services} entry.
   *
   * @param filer the file creator
   * @param pkg the package of the generated type
   * @param origins the originating elements for incremental compilation
   */
  public void write(final Filer filer, final String pkg, final Element... origins) {
    SourceWriter.writeJava(filer, pkg, name, author, type -> {
      type.implements_(implemented);

      final NestedTypes nestedTypes = SourceWriter.nested(type, author);
      for (final Consumer<NestedTypes> configure : nested) {
        configure.accept(nestedTypes);
      }

      type.method("register", method -> {
        method.public_().overrides();
        method.parameter(parameterType, parameter);
        method.body(body -> {
          for (final Consumer<Block> statement : statements) {
            statement.accept(body);
          }
        });
      });

    }, origins);
    SourceWriter.writeService(filer, implemented, pkg + "." + name, origins);
  }
}
