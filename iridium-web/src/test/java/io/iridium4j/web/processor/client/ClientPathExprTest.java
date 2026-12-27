package io.iridium4j.web.processor.client;

import io.iridium4j.forgery.expr.Expr;
import io.iridium4j.forgery.expr.InvokeStaticExpr;
import io.iridium4j.forgery.expr.StringConcatExpr;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;

final class ClientPathExprTest {

  @Test
  void buildsPathExpressions() {
    assertNotNull(ClientPath.expression("", List.of(), List.of()));
    assertNotNull(ClientPath.expression("/plain", List.of(), List.of()));

    final Expr substituted = ClientPath.expression("/users/{id}/posts/{pid}", List.of("id", "userId"), List.of());
    assertInstanceOf(StringConcatExpr.class, substituted);

    assertNotNull(ClientPath.expression("{id}", List.of("missing", "x"), List.of()));
    assertNotNull(ClientPath.expression("/open{", List.of(), List.of()));

    final Expr withQuery = ClientPath.expression("/q", List.of(), List.of("page", "page", "size", "size"));
    final InvokeStaticExpr invoke = assertInstanceOf(InvokeStaticExpr.class, withQuery);
    assertEquals("withQuery", invoke.name());

    final Expr segment = ClientPath.expression("{id}", List.of("id", "userId"), List.of());
    final InvokeStaticExpr segmentInvoke = assertInstanceOf(InvokeStaticExpr.class, segment);
    assertEquals("pathSegment", segmentInvoke.name());

    assertNotNull(ClientPath.CLIENTS);
  }
}
