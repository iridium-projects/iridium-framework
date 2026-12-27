package io.iridium4j.codegen.write;

import io.iridium4j.forgery.expr.Expr;
import org.junit.jupiter.api.Test;

import javax.annotation.processing.Filer;
import javax.lang.model.element.Element;
import javax.tools.FileObject;
import javax.tools.JavaFileObject;
import javax.tools.StandardLocation;
import java.io.StringWriter;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

final class RegistrarTest {

  @Test
  void buildsAndWrites() throws Exception {
    final Registrar registrar = Registrar.of("AppRegistrar", Runnable.class, Object.class, "pool", "iridium-test");
    assertTrue(registrar.empty());
    assertNotNull(registrar.pool());
    registrar.put("widget", Expr.nil()).line(Expr.lit(1)).nest(types -> types.nest("Inner", builder -> {
    }));
    assertFalse(registrar.empty());

    final Filer filer = mock(Filer.class);
    final JavaFileObject java = mock(JavaFileObject.class);
    final FileObject service = mock(FileObject.class);
    final StringWriter javaOut = new StringWriter();
    when(filer.createSourceFile(eq("app.AppRegistrar"), any(Element[].class))).thenAnswer(invocation -> java);
    when(java.openWriter()).thenAnswer(invocation -> javaOut);
    when(filer.createResource(eq(StandardLocation.CLASS_OUTPUT), eq(""), eq("META-INF/services/java.lang.Runnable"), any(Element[].class))).thenAnswer(invocation -> service);
    when(service.openWriter()).thenAnswer(invocation -> new StringWriter());
    registrar.write(filer, "app", mock(Element.class));

    final String source = javaOut.toString();
    assertTrue(source.contains("author = \"iridium-test\""));
    assertTrue(source.contains("date = \""));
    final int firstAuthor = source.indexOf("author = \"iridium-test\"");
    assertTrue(source.indexOf("author = \"iridium-test\"", firstAuthor + 1) > firstAuthor);
    final int firstDate = source.indexOf("date = \"");
    assertTrue(source.indexOf("date = \"", firstDate + 1) > firstDate);
  }

  @Test
  void writesTwoParameterRegisterMethod() throws Exception {
    final Registrar registrar = Registrar.of(
        "WebRegistrarGenerated",
        Runnable.class,
        String.class,
        "router",
        Object.class,
        "pool",
        "iridium-web"
    );
    assertNotNull(registrar.secondParameter());
    registrar.line(registrar.pool().invoke("concat", registrar.secondParameter().invoke("toString")));

    final Filer filer = mock(Filer.class);
    final JavaFileObject java = mock(JavaFileObject.class);
    final FileObject service = mock(FileObject.class);
    final StringWriter javaOut = new StringWriter();
    when(filer.createSourceFile(eq("app.WebRegistrarGenerated"), any(Element[].class))).thenAnswer(invocation -> java);
    when(java.openWriter()).thenAnswer(invocation -> javaOut);
    when(filer.createResource(eq(StandardLocation.CLASS_OUTPUT), eq(""), eq("META-INF/services/java.lang.Runnable"), any(Element[].class))).thenAnswer(invocation -> service);
    when(service.openWriter()).thenAnswer(invocation -> new StringWriter());
    registrar.write(filer, "app", mock(Element.class));

    final String source = javaOut.toString();
    assertTrue(source.contains("register(String router, Object pool)"));
  }

  @Test
  void writesRegisterIfAbsentStatement() throws Exception {
    final Registrar registrar = Registrar.of("SyntheticRegistrar", Runnable.class, Object.class, "pool", "iridium-test");
    registrar.registerIfAbsent("eventBus", String.class, Expr.lit("bus"));

    final Filer filer = mock(Filer.class);
    final JavaFileObject java = mock(JavaFileObject.class);
    final FileObject service = mock(FileObject.class);
    final StringWriter javaOut = new StringWriter();
    when(filer.createSourceFile(eq("app.SyntheticRegistrar"), any(Element[].class))).thenAnswer(invocation -> java);
    when(java.openWriter()).thenAnswer(invocation -> javaOut);
    when(filer.createResource(eq(StandardLocation.CLASS_OUTPUT), eq(""), eq("META-INF/services/java.lang.Runnable"), any(Element[].class))).thenAnswer(invocation -> service);
    when(service.openWriter()).thenAnswer(invocation -> new StringWriter());
    registrar.write(filer, "app", mock(Element.class));

    final String source = javaOut.toString();
    assertTrue(source.contains("pool.registerIfAbsent(\"eventBus\", String.class, () -> \"bus\")"), source);
  }
}
