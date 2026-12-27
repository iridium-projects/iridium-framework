package io.iridium4j.web.processor.binding.convert;

import io.iridium4j.forgery.expr.CastExpr;
import io.iridium4j.forgery.expr.Expr;
import io.iridium4j.forgery.expr.InvokeStaticExpr;
import org.junit.jupiter.api.Test;

import javax.lang.model.element.ElementKind;
import javax.lang.model.element.Name;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.util.Types;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

final class RequestConversionTest {

  @Test
  void convertsBodyPrimitivesBoxedScalarsEnumsAndGenerics() {
    final Types types = mock(Types.class);
    final RequestConversion conversion = new RequestConversion(types);
    final Expr raw = Expr.lit("raw");

    final TypeMirror bytes = type(TypeKind.ARRAY, "byte[]");
    assertSame(raw, conversion.convert(bytes, raw, true));
    assertFalse(conversion.requiresJsonContentType(bytes));

    final TypeMirror text = declared(types, "java.lang.String");
    assertNotNull(conversion.convert(text, raw, true));
    assertNotNull(conversion.convert(text, raw, false));
    assertFalse(conversion.requiresJsonContentType(text));

    final InvokeStaticExpr boolPrim = assertInstanceOf(
      InvokeStaticExpr.class,
      conversion.convert(type(TypeKind.BOOLEAN, "boolean"), raw, false)
    );
    assertEquals("parseBoolean", boolPrim.name());

    assertNotNull(conversion.convert(type(TypeKind.BYTE, "byte"), raw, false));
    assertNotNull(conversion.convert(type(TypeKind.SHORT, "short"), raw, false));
    assertNotNull(conversion.convert(type(TypeKind.INT, "int"), raw, false));
    assertNotNull(conversion.convert(type(TypeKind.LONG, "long"), raw, false));
    final InvokeStaticExpr charPrim = assertInstanceOf(
      InvokeStaticExpr.class,
      conversion.convert(type(TypeKind.CHAR, "char"), raw, false)
    );
    assertEquals("parseChar", charPrim.name());
    assertNotNull(conversion.convert(type(TypeKind.FLOAT, "float"), raw, false));
    assertNotNull(conversion.convert(type(TypeKind.DOUBLE, "double"), raw, false));

    final TypeMirror voidType = type(TypeKind.VOID, "void");
    when(types.erasure(voidType)).thenAnswer(invocation -> voidType);
    assertNotNull(conversion.convert(voidType, raw, false));

    assertNotNull(conversion.convert(declared(types, "java.lang.Boolean"), raw, false));
    assertNotNull(conversion.convert(declared(types, "java.lang.Byte"), raw, false));
    assertNotNull(conversion.convert(declared(types, "java.lang.Short"), raw, false));
    assertNotNull(conversion.convert(declared(types, "java.lang.Integer"), raw, false));
    assertNotNull(conversion.convert(declared(types, "java.lang.Long"), raw, false));
    assertNotNull(conversion.convert(declared(types, "java.lang.Character"), raw, false));
    assertNotNull(conversion.convert(declared(types, "java.lang.Float"), raw, false));
    assertNotNull(conversion.convert(declared(types, "java.lang.Double"), raw, false));

    assertEquals("parseUuid", assertInstanceOf(InvokeStaticExpr.class, conversion.convert(declared(types, "java.util.UUID"), raw, false)).name());
    assertEquals("parse", assertInstanceOf(InvokeStaticExpr.class, conversion.convert(declared(types, "java.time.LocalDate"), raw, false)).name());
    assertEquals("parse", assertInstanceOf(InvokeStaticExpr.class, conversion.convert(declared(types, "java.time.LocalTime"), raw, false)).name());
    assertEquals("parse", assertInstanceOf(InvokeStaticExpr.class, conversion.convert(declared(types, "java.time.LocalDateTime"), raw, false)).name());
    assertEquals("parse", assertInstanceOf(InvokeStaticExpr.class, conversion.convert(declared(types, "java.time.OffsetDateTime"), raw, false)).name());
    assertEquals("parse", assertInstanceOf(InvokeStaticExpr.class, conversion.convert(declared(types, "java.time.OffsetTime"), raw, false)).name());
    assertEquals("parse", assertInstanceOf(InvokeStaticExpr.class, conversion.convert(declared(types, "java.time.ZonedDateTime"), raw, false)).name());
    assertEquals("parse", assertInstanceOf(InvokeStaticExpr.class, conversion.convert(declared(types, "java.time.Instant"), raw, false)).name());
    assertEquals("parse", assertInstanceOf(InvokeStaticExpr.class, conversion.convert(declared(types, "java.time.Duration"), raw, false)).name());
    assertEquals("parse", assertInstanceOf(InvokeStaticExpr.class, conversion.convert(declared(types, "java.time.Period"), raw, false)).name());
    assertEquals("parseBigDecimal", assertInstanceOf(InvokeStaticExpr.class, conversion.convert(declared(types, "java.math.BigDecimal"), raw, false)).name());
    assertEquals("parseBigInteger", assertInstanceOf(InvokeStaticExpr.class, conversion.convert(declared(types, "java.math.BigInteger"), raw, false)).name());
    assertEquals("create", assertInstanceOf(InvokeStaticExpr.class, conversion.convert(declared(types, "java.net.URI"), raw, false)).name());

    final DeclaredType enumType = declaredKind(types, "io.iridium4j.Status", ElementKind.ENUM);
    assertEquals("parseEnum", assertInstanceOf(InvokeStaticExpr.class, conversion.convert(enumType, raw, false)).name());

    final TypeMirror custom = declared(types, "io.iridium4j.Item");
    when(types.erasure(custom)).thenAnswer(invocation -> custom);
    assertNotNull(conversion.convert(custom, raw, false));
    assertTrue(conversion.requiresJsonContentType(custom));

    final DeclaredType listOfItems = declaredWithArgs(types, "java.util.List", List.of(custom));
    final Expr genericExpr = conversion.convert(listOfItems, raw, true);
    assertInstanceOf(CastExpr.class, genericExpr);
    assertTrue(conversion.requiresJsonContentType(listOfItems));
  }

  @Test
  void wrapsOptional() {
    final Types types = mock(Types.class);
    final RequestConversion conversion = new RequestConversion(types);
    final Expr raw = Expr.lit("1");
    assertNotNull(conversion.optionalWrap(declared(types, "java.lang.Long"), raw));
    assertNotNull(conversion.optionalWrap(declared(types, "java.lang.Integer"), raw));
    assertNotNull(conversion.optionalWrap(declared(types, "java.lang.Double"), raw));
    assertNotNull(conversion.optionalWrap(declared(types, "java.lang.Float"), raw));
    assertNotNull(conversion.optionalWrap(declared(types, "java.lang.Boolean"), raw));
    assertNotNull(conversion.optionalWrap(declared(types, "java.lang.Short"), raw));
    assertNotNull(conversion.optionalWrap(declared(types, "java.lang.Byte"), raw));
    assertNotNull(conversion.optionalWrap(declared(types, "java.lang.String"), raw));
    assertNotNull(conversion.optionalWrap(declared(types, "java.util.UUID"), raw));
    assertNotNull(conversion.optionalWrap(declared(types, "java.time.LocalDate"), raw));
    assertNotNull(conversion.optionalWrap(type(TypeKind.INT, "int"), raw));
  }

  private static DeclaredType declared(final Types types, final String qualified) {
    return declaredKind(types, qualified, ElementKind.CLASS);
  }

  private static DeclaredType declaredKind(final Types types, final String qualified, final ElementKind kind) {
    final DeclaredType type = mock(DeclaredType.class);
    when(type.getKind()).thenAnswer(invocation -> TypeKind.DECLARED);
    when(type.toString()).thenAnswer(invocation -> qualified);
    when(type.getTypeArguments()).thenAnswer(invocation -> List.of());
    final TypeElement element = mock(TypeElement.class);
    final Name name = mock(Name.class);
    when(name.toString()).thenAnswer(invocation -> qualified);
    when(element.getQualifiedName()).thenAnswer(invocation -> name);
    when(element.getKind()).thenAnswer(invocation -> kind);
    when(type.asElement()).thenAnswer(invocation -> element);
    when(types.asElement(type)).thenAnswer(invocation -> element);
    return type;
  }

  private static DeclaredType declaredWithArgs(
    final Types types,
    final String qualified,
    final List<TypeMirror> args
  ) {
    final DeclaredType type = declared(types, qualified);
    when(type.getTypeArguments()).thenAnswer(invocation -> args);
    return type;
  }

  private static TypeMirror type(final TypeKind kind, final String text) {
    final TypeMirror type = mock(TypeMirror.class);
    when(type.getKind()).thenAnswer(invocation -> kind);
    when(type.toString()).thenAnswer(invocation -> text);
    return type;
  }
}
