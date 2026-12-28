package io.iridium4j.web.processor.route;

import io.iridium4j.codegen.Processing;
import io.iridium4j.codegen.code.Exprs;
import io.iridium4j.codegen.code.Names;
import io.iridium4j.core.annotation.Internal;
import io.iridium4j.core.bean.BeanPool;
import io.iridium4j.forgery.expr.Expr;
import io.iridium4j.forgery.model.TypeRef;
import io.iridium4j.forgery.stmt.Stmt;

import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.TypeElement;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

/**
 * Mutable compile-time context passed to {@link RouteHandlerContributor}
 * implementations while {@link RouteWriter} builds a route handler class.
 */
@Internal
public final class RouteHandlerContext {

  private final Processing processing;
  private final TypeElement controller;
  private final ExecutableElement method;
  private final Expr pool;
  private final Names names;
  private final List<FieldContribution> fields = new ArrayList<>();
  private final List<Stmt> beforeStatements = new ArrayList<>();
  private final List<Function<Expr, Expr>> responseTransforms = new ArrayList<>();

  /**
   * Creates a handler generation context for a controller method.
   *
   * @param processing the annotation-processing context
   * @param controller the controller type element
   * @param method     the handler method element
   * @param pool       expression referring to the active {@link BeanPool}, or {@code null}
   * @param names      unique local variable name allocator
   */
  RouteHandlerContext(
    final Processing processing,
    final TypeElement controller,
    final ExecutableElement method,
    final Expr pool,
    final Names names
  ) {
    this.processing = Objects.requireNonNull(processing, "processing must not be null");
    this.controller = Objects.requireNonNull(controller, "controller must not be null");
    this.method = Objects.requireNonNull(method, "method must not be null");
    this.pool = pool;
    this.names = Objects.requireNonNull(names, "names must not be null");
  }

  /**
   * Returns the annotation-processing context.
   *
   * @return the processing context
   */
  public Processing processing() {
    return this.processing;
  }

  /**
   * Returns the controller type declaring the route.
   *
   * @return the controller type element
   */
  public TypeElement controller() {
    return this.controller;
  }

  /**
   * Returns the handler method being generated.
   *
   * @return the handler method element
   */
  public ExecutableElement method() {
    return this.method;
  }

  /**
   * Returns an expression referencing the {@link BeanPool} available inside the
   * generated handler constructor ({@code _pool} when scoped, or
   * {@code BeanPool.instance()} otherwise).
   *
   * @return the bean pool lookup expression
   */
  public Expr constructorPool() {
    return this.pool != null
      ? Exprs.name("_pool")
      : Exprs.invokeStatic(BeanPool.class, "instance");
  }

  /**
   * Allocates a unique local variable name derived from {@code base}.
   *
   * @param base the preferred prefix
   * @return a unique identifier
   */
  public String nextName(final String base) {
    return this.names.next(base);
  }

  /**
   * Adds a {@code private final} field to the generated handler class,
   * initialized inside its constructor.
   *
   * @param type        the field type
   * @param name        the field name
   * @param initializer expression evaluated inside the handler constructor
   */
  public void addField(final TypeRef type, final String name, final Expr initializer) {
    Objects.requireNonNull(type, "type must not be null");
    Objects.requireNonNull(name, "name must not be null");
    Objects.requireNonNull(initializer, "initializer must not be null");
    this.fields.add(new FieldContribution(type, name, initializer));
  }

  /**
   * Adds a {@code private final} field using a {@link Class} type.
   *
   * @param type        the field class
   * @param name        the field name
   * @param initializer expression evaluated inside the handler constructor
   */
  public void addField(final Class<?> type, final String name, final Expr initializer) {
    this.addField(TypeRef.of(type), name, initializer);
  }

  /**
   * Appends a statement executed before parameter binding and controller
   * invocation inside {@code handle(Request _request)}.
   *
   * @param statement the statement to emit
   */
  public void addBefore(final Stmt statement) {
    Objects.requireNonNull(statement, "statement must not be null");
    this.beforeStatements.add(statement);
  }

  /**
   * Registers a transformation applied to the controller's {@code Response<?>}
   * expression before it is returned.
   *
   * @param transform function mapping the current response expression to a wrapped expression
   */
  public void addResponseTransform(final Function<Expr, Expr> transform) {
    Objects.requireNonNull(transform, "transform must not be null");
    this.responseTransforms.add(transform);
  }

  List<FieldContribution> fields() {
    return List.copyOf(this.fields);
  }

  List<Stmt> beforeStatements() {
    return List.copyOf(this.beforeStatements);
  }

  List<Function<Expr, Expr>> responseTransforms() {
    return List.copyOf(this.responseTransforms);
  }

  record FieldContribution(TypeRef type, String name, Expr initializer) {
  }
}
