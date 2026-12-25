package io.iridium4j.codegen.write;

import io.iridium4j.forgery.expr.Expr;
import io.iridium4j.forgery.model.TypeRef;
import io.iridium4j.forgery.stmt.Stmt;
import io.iridium4j.forgery.type.ClassBuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import io.iridium4j.codegen.code.Exprs;

/**
 * Accumulates the statements and nested types of a generated method body.
 *
 * <p>Instances are mutable and not thread-safe; the {@code add} methods return
 * {@code this} to allow chaining.
 */
public final class Body {

  private final List<Stmt> statements = new ArrayList<>();
  private final List<Consumer<NestedTypes>> nested = new ArrayList<>();
  private int nestedIndex;

  /**
   * Adds a statement, ignoring {@code null}.
   *
   * @param statement the statement to add
   * @return this body, for chaining
   */
  public Body add(final Stmt statement) {
    if (statement != null) {
      statements.add(statement);
    }
    return this;
  }

  /**
   * Adds several statements, ignoring {@code null} entries.
   *
   * @param statements the statements to add
   * @return this body, for chaining
   */
  public Body add(final Stmt... statements) {
    for (final Stmt statement : statements) {
      add(statement);
    }
    return this;
  }

  /**
   * Adds several statements from a list, ignoring {@code null} entries.
   *
   * @param statements the statements to add
   * @return this body, for chaining
   */
  public Body add(final List<Stmt> statements) {
    for (final Stmt statement : statements) {
      add(statement);
    }
    return this;
  }

  /**
   * Registers a nested type to be emitted alongside this body.
   *
   * @param name the nested type's simple name
   * @param configure callback that populates the nested type
   * @return a reference to the nested type
   */
  public TypeRef nest(final String name, final Consumer<ClassBuilder> configure) {
    nested.add(types -> types.nest(name, configure));
    return TypeRef.of(name);
  }

  /**
   * Registers an automatically named nested type.
   *
   * @param configure callback that populates the nested type
   * @return a reference to the nested type
   */
  public TypeRef nest(final Consumer<ClassBuilder> configure) {
    return nest("Nested" + nestedIndex++, configure);
  }

  /**
   * Returns an immutable snapshot of the accumulated statements.
   *
   * @return the statements
   */
  public List<Stmt> statements() {
    return List.copyOf(statements);
  }

  /**
   * Returns an immutable snapshot of the nested-type registrations.
   *
   * @return the nested-type callbacks
   */
  public List<Consumer<NestedTypes>> nested() {
    return List.copyOf(nested);
  }

  /**
   * Creates an expression that references a local variable by name.
   *
   * @param name the variable name
   * @return the reference expression
   */
  public static Expr name(final String name) {
    return Exprs.name(name);
  }
}
