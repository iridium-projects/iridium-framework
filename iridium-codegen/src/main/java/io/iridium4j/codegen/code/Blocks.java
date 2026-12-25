package io.iridium4j.codegen.code;

import io.iridium4j.forgery.expr.Expr;
import io.iridium4j.forgery.model.TypeRef;
import io.iridium4j.forgery.stmt.Block;
import io.iridium4j.forgery.stmt.BlockStmt;
import io.iridium4j.forgery.stmt.ExprStmt;
import io.iridium4j.forgery.stmt.LocalDeclStmt;
import io.iridium4j.forgery.stmt.ReturnStmt;
import io.iridium4j.forgery.stmt.Stmt;

import java.util.List;

/**
 * Factory helpers for constructing generated statements.
 *
 * <p>All methods are stateless and return new statement values; the class is a
 * static utility holder and is not intended for instantiation.
 */
public final class Blocks {

  private Blocks() {
  }

  /**
   * Wraps an expression as an expression statement.
   *
   * @param value the expression to evaluate for its side effects
   * @return the statement
   */
  public static Stmt expr(final Expr value) {
    return new ExprStmt(value);
  }

  /**
   * Creates a {@code return} statement with a value.
   *
   * @param value the returned expression
   * @return the statement
   */
  public static Stmt ret(final Expr value) {
    return new ReturnStmt(value);
  }

  /**
   * Creates a void {@code return} statement.
   *
   * @return the statement
   */
  public static Stmt ret() {
    return new ReturnStmt(null);
  }

  /**
   * Declares a local variable with an initializer.
   *
   * @param type the declared type
   * @param name the variable name
   * @param value the initializer expression
   * @return the declaration statement
   */
  public static Stmt declare(final TypeRef type, final String name, final Expr value) {
    return new LocalDeclStmt(name, type, value, false);
  }

  /**
   * Declares a local variable whose type is given as a {@link Class}.
   *
   * @param type the declared type
   * @param name the variable name
   * @param value the initializer expression
   * @return the declaration statement
   */
  public static Stmt declare(final Class<?> type, final String name, final Expr value) {
    return declare(TypeRef.of(type), name, value);
  }

  /**
   * Declares a local variable without an initializer.
   *
   * @param type the declared type
   * @param name the variable name
   * @return the declaration statement
   */
  public static Stmt declare(final TypeRef type, final String name) {
    return new LocalDeclStmt(name, type, null, false);
  }

  /**
   * Declares a local variable using {@code var} type inference.
   *
   * @param name the variable name
   * @param value the initializer expression
   * @return the declaration statement
   */
  public static Stmt declareVar(final String name, final Expr value) {
    return new LocalDeclStmt(name, TypeRef.OBJECT, value, true);
  }

  /**
   * Assigns an expression to a local variable referenced by name.
   *
   * @param name the target variable name
   * @param value the assigned expression
   * @return the assignment statement
   */
  public static Stmt assign(final String name, final Expr value) {
    return assign(Exprs.name(name), value);
  }

  /**
   * Assigns an expression to a target expression.
   *
   * @param target the assignment target
   * @param value the assigned expression
   * @return the assignment statement
   */
  public static Stmt assign(final Expr target, final Expr value) {
    final Block block = new Block();
    block.assign(target, value);
    return block.statements().getFirst();
  }

  /**
   * Creates an {@code if} statement without an {@code else} branch.
   *
   * @param condition the guard expression
   * @param body the statements executed when the condition holds
   * @return the statement
   */
  public static Stmt ifThen(final Expr condition, final Stmt... body) {
    final Block block = new Block();
    block.if_(condition, then -> addAll(then, body));
    return block.statements().getFirst();
  }

  /**
   * Creates a {@code try}/{@code catch} statement with a single handler.
   *
   * @param body the statements in the try block
   * @param caught the caught exception type
   * @param name the name of the caught exception variable
   * @param handler the statements in the catch block
   * @return the statement
   */
  public static Stmt tryCatch(
      final List<Stmt> body,
      final TypeRef caught,
      final String name,
      final List<Stmt> handler
  ) {
    final Block block = new Block();
    block.try_(trial -> {
      trial.body(tryBody -> addAll(tryBody, body));
      trial.catch_(caught, name, catchBody -> addAll(catchBody, handler));
    });
    return block.statements().getFirst();
  }

  /**
   * Creates a {@code try}/{@code catch} statement whose caught type is given as
   * a {@link Class}.
   *
   * @param body the statements in the try block
   * @param caught the caught exception type
   * @param name the name of the caught exception variable
   * @param handler the statements in the catch block
   * @return the statement
   */
  public static Stmt tryCatch(
      final List<Stmt> body,
      final Class<?> caught,
      final String name,
      final List<Stmt> handler
  ) {
    return tryCatch(body, TypeRef.of(caught), name, handler);
  }

  /**
   * Creates a nested block statement.
   *
   * @param body the statements in the block
   * @return the statement
   */
  public static Stmt block(final Stmt... body) {
    return new BlockStmt(List.of(body));
  }

  /**
   * Adds non-null statements to a block.
   *
   * @param block the target block
   * @param statements the statements to add; {@code null} entries are skipped
   */
  public static void addAll(final Block block, final Stmt... statements) {
    for (final Stmt statement : statements) {
      if (statement != null) {
        block.add(statement);
      }
    }
  }

  /**
   * Adds non-null statements from a list to a block.
   *
   * @param block the target block
   * @param statements the statements to add; {@code null} entries are skipped
   */
  public static void addAll(final Block block, final List<Stmt> statements) {
    for (final Stmt statement : statements) {
      if (statement != null) {
        block.add(statement);
      }
    }
  }
}
