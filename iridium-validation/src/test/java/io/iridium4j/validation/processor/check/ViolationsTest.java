package io.iridium4j.validation.processor.check;

import io.iridium4j.codegen.code.Exprs;
import io.iridium4j.forgery.expr.Expr;
import io.iridium4j.forgery.expr.InvokeExpr;
import io.iridium4j.forgery.expr.NewExpr;
import io.iridium4j.forgery.expr.NullExpr;
import io.iridium4j.forgery.stmt.ExprStmt;
import io.iridium4j.forgery.stmt.IfStmt;
import io.iridium4j.forgery.stmt.Stmt;
import io.iridium4j.validation.annotation.Sensitive;
import org.junit.jupiter.api.Test;

import javax.lang.model.element.Element;
import javax.lang.model.type.TypeMirror;
import java.lang.annotation.Annotation;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

final class ViolationsTest {

  @Test
  void addAndWhenBuildStatements() {
    final ValidatedField field = new ValidatedField("name", mock(TypeMirror.class), mock(Element.class), Exprs.name("name"));
    assertNotNull(Violations.add(Expr.lit("name"), Expr.lit("bad"), Expr.nil()));
    assertNotNull(Violations.when(Expr.lit(true), field, "bad", Expr.nil()));
    assertNotNull(Violations.LIST);
    assertNotNull(Violations.VALUE);
  }

  @Test
  void redactsSensitiveAnnotationAndSensitiveFieldNames() {
    final Element sensitiveElement = mock(Element.class);
    when(sensitiveElement.getAnnotation(Sensitive.class)).thenAnswer(_ -> this.sensitive());
    final ValidatedField annotated = new ValidatedField("code", mock(TypeMirror.class), sensitiveElement, Exprs.name("code"));
    assertTrue(Violations.isSensitive(annotated));
    assertSame(NullExpr.INSTANCE, this.rejectedArgument(Violations.when(Expr.lit(true), annotated, "bad", Exprs.name("code"))));

    final List<String> sensitiveNames = List.of(
      "password",
      "userPassword",
      "passwd",
      "passphrase",
      "secret",
      "clientSecret",
      "token",
      "accessToken",
      "apikey",
      "apiKey",
      "api_key",
      "credential",
      "userCredentials",
      "authorization",
      "cookie",
      "sessionCookie",
      "pin",
      "userPin",
      "pinCode",
      "card_pin",
      "cvv",
      "cardCvv",
      "cvc",
      "ssn",
      "userSsn",
      "privatekey",
      "privateKey",
      "private_key"
    );
    for (final String name : sensitiveNames) {
      assertTrue(Violations.isSensitiveName(name), () -> "Expected sensitive name: " + name);
      final ValidatedField field = new ValidatedField(name, mock(TypeMirror.class), mock(Element.class), Exprs.name(name));
      assertSame(NullExpr.INSTANCE, this.rejectedArgument(Violations.when(Expr.lit(true), field, "bad", Exprs.name(name))));
    }

    final List<String> nonSensitiveNames = List.of(
      "name",
      "email",
      "title",
      "shippingAddress",
      "processName",
      "addressName",
      "opinion",
      "mapping"
    );
    for (final String name : nonSensitiveNames) {
      assertFalse(Violations.isSensitiveName(name), () -> "Expected non-sensitive name: " + name);
      final ValidatedField field = new ValidatedField(name, mock(TypeMirror.class), mock(Element.class), Exprs.name(name));
      final Expr rejected = Exprs.name(name);
      assertSame(rejected, this.rejectedArgument(Violations.when(Expr.lit(true), field, "bad", rejected)));
    }
  }

  private Expr rejectedArgument(final Stmt stmt) {
    final IfStmt ifStmt = assertInstanceOf(IfStmt.class, stmt);
    final ExprStmt exprStmt = assertInstanceOf(ExprStmt.class, ifStmt.thenBranch().getFirst());
    final InvokeExpr addCall = assertInstanceOf(InvokeExpr.class, exprStmt.expression());
    final NewExpr ctor = assertInstanceOf(NewExpr.class, addCall.arguments().getFirst());
    return ctor.arguments().get(2);
  }

  private Sensitive sensitive() {
    return new Sensitive() {
      @Override
      public Class<? extends Annotation> annotationType() {
        return Sensitive.class;
      }
    };
  }
}
