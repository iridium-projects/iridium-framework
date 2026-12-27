package io.iridium4j.web.processor.route;

import io.iridium4j.codegen.Processing;
import io.iridium4j.core.component.Middleware;
import io.iridium4j.web.controller.Blocking;
import io.iridium4j.web.controller.RestController;
import io.iridium4j.web.middleware.MiddlewareHandler;
import io.iridium4j.web.processor.MirrorSupport;
import org.junit.jupiter.api.Test;

import javax.annotation.processing.Filer;
import javax.annotation.processing.Messager;
import javax.annotation.processing.RoundEnvironment;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Name;
import javax.lang.model.element.PackageElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.util.Elements;
import javax.lang.model.util.Types;
import javax.tools.FileObject;
import javax.tools.JavaFileObject;
import java.io.StringWriter;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

final class WebModelGenerateTest {

  @Test
  void generatesControllersAndMiddlewares() throws Exception {
    final Types types = mock(Types.class);
    final Elements elements = mock(Elements.class);
    final Messager messager = mock(Messager.class);
    final Filer filer = mock(Filer.class);
    final JavaFileObject file = mock(JavaFileObject.class);
    final StringWriter javaOut = new StringWriter();
    when(file.openWriter()).thenAnswer(invocation -> javaOut);
    when(filer.createSourceFile(anyString(), nullable(Element.class))).thenAnswer(invocation -> file);
    when(filer.createSourceFile(anyString(), any(Element[].class))).thenAnswer(invocation -> file);
    when(filer.createResource(any(), anyString(), anyString(), any(Element[].class))).thenAnswer(invocation -> {
      final FileObject resource = mock(FileObject.class);
      when(resource.openWriter()).thenAnswer(call -> new StringWriter());
      return resource;
    });

    final TypeElement controller = type("Users", ElementKind.CLASS);
    when(controller.getAnnotation(RestController.class)).thenAnswer(invocation -> rest(""));
    when(controller.getAnnotationMirrors()).thenAnswer(invocation -> List.of());
    when(controller.getEnclosedElements()).thenAnswer(invocation -> List.<Element>of(handler("list")));
    when(controller.asType()).thenAnswer(invocation -> typeMirror("io.iridium4j.Users"));

    final TypeElement middleware = type("Auth", ElementKind.CLASS);
    when(middleware.getAnnotation(Middleware.class)).thenAnswer(invocation -> middleware(-10));
    when(middleware.getAnnotation(Blocking.class)).thenAnswer(invocation -> blocking());
    when(middleware.getAnnotation(RestController.class)).thenAnswer(invocation -> null);
    when(middleware.getAnnotationMirrors()).thenAnswer(invocation -> List.of());
    final TypeMirror middlewareType = typeMirror(MiddlewareHandler.class.getCanonicalName());
    when(middleware.asType()).thenAnswer(invocation -> middlewareType);
    assignable(types, elements, middlewareType);
    when(middleware.getEnclosedElements()).thenAnswer(invocation -> List.<Element>of(constructor()));

    final TypeElement broken = type("Broken", ElementKind.CLASS);
    when(broken.getAnnotation(Middleware.class)).thenAnswer(invocation -> middleware(0));
    when(broken.getAnnotation(RestController.class)).thenAnswer(invocation -> null);
    final TypeMirror brokenType = typeMirror("io.iridium4j.Broken");
    when(broken.asType()).thenAnswer(invocation -> brokenType);
    when(types.isAssignable(brokenType, middlewareType)).thenAnswer(invocation -> true);
    when(broken.getEnclosedElements()).thenAnswer(invocation -> List.<Element>of());

    final TypeElement record = type("Row", ElementKind.RECORD);
    when(record.getAnnotation(RestController.class)).thenAnswer(invocation -> null);
    when(record.getAnnotation(Middleware.class)).thenAnswer(invocation -> null);

    final RoundEnvironment round = mock(RoundEnvironment.class);
    when(round.getRootElements()).thenAnswer(invocation -> Set.<Element>of(controller, middleware, broken, record));
    packageOf(elements, controller, middleware, broken, record);
    WebModel.generate(new Processing(types, elements, messager, filer, round));
    final String source = javaOut.toString();
    assertTrue(source.contains("author = \"iridium-web\""));
    assertTrue(source.contains("date = \""));
    assertTrue(source.contains("register(Router router, BeanPool pool)"));
    assertTrue(source.contains("router.use("));
    assertTrue(source.contains(", true, -10)"));
    assertFalse(source.contains("Broken"));

    when(round.getRootElements()).thenAnswer(invocation -> Set.<Element>of());
    WebModel.generate(new Processing(types, elements, messager, filer, round));
  }

  @Test
  void selectsInjectConstructorForMultiConstructorMiddleware() throws Exception {
    final Types types = mock(Types.class);
    final Elements elements = mock(Elements.class);
    final Messager messager = mock(Messager.class);
    final Filer filer = mock(Filer.class);
    final JavaFileObject file = mock(JavaFileObject.class);
    final StringWriter javaOut = new StringWriter();
    when(file.openWriter()).thenAnswer(invocation -> javaOut);
    when(filer.createSourceFile(anyString(), nullable(Element.class))).thenAnswer(invocation -> file);
    when(filer.createSourceFile(anyString(), any(Element[].class))).thenAnswer(invocation -> file);
    when(filer.createResource(any(), anyString(), anyString(), any(Element[].class))).thenAnswer(invocation -> {
      final FileObject resource = mock(FileObject.class);
      when(resource.openWriter()).thenAnswer(call -> new StringWriter());
      return resource;
    });

    final TypeElement middleware = type("MultiAuth", ElementKind.CLASS);
    when(middleware.getAnnotation(Middleware.class)).thenAnswer(invocation -> middleware(5));
    when(middleware.getAnnotation(RestController.class)).thenAnswer(invocation -> null);
    when(middleware.getAnnotationMirrors()).thenAnswer(invocation -> List.of());
    final TypeMirror middlewareType = typeMirror(MiddlewareHandler.class.getCanonicalName());
    when(middleware.asType()).thenAnswer(invocation -> middlewareType);
    assignable(types, elements, middlewareType);

    final ExecutableElement noArg = constructor();
    final javax.lang.model.element.VariableElement depParam = mock(javax.lang.model.element.VariableElement.class);
    when(depParam.asType()).thenAnswer(invocation -> typeMirror("io.iridium4j.TokenVerifier"));
    when(depParam.getAnnotationMirrors()).thenAnswer(invocation -> List.of());

    final ExecutableElement injected = mock(ExecutableElement.class);
    when(injected.getKind()).thenAnswer(invocation -> ElementKind.CONSTRUCTOR);
    when(injected.getParameters()).thenAnswer(invocation -> List.of(depParam));
    when(injected.getAnnotationMirrors()).thenAnswer(invocation -> List.of());
    when(injected.getAnnotation(io.iridium4j.core.component.Inject.class)).thenAnswer(
      invocation -> new io.iridium4j.core.component.Inject() {
        @Override
        public Class<? extends java.lang.annotation.Annotation> annotationType() {
          return io.iridium4j.core.component.Inject.class;
        }
      }
    );
    when(middleware.getEnclosedElements()).thenAnswer(invocation -> List.<Element>of(noArg, injected));

    final RoundEnvironment round = mock(RoundEnvironment.class);
    when(round.getRootElements()).thenAnswer(invocation -> Set.<Element>of(middleware));
    packageOf(elements, middleware);
    WebModel.generate(new Processing(types, elements, messager, filer, round));

    final String source = javaOut.toString();
    assertTrue(source.contains("router.use("));
    assertTrue(source.contains("pool.get(TokenVerifier.class)"));
    assertTrue(source.contains(", false, 5)"));
  }

  private static void assignable(final Types types, final Elements elements, final TypeMirror type) {
    final TypeElement target = mock(TypeElement.class);
    when(elements.getTypeElement(MiddlewareHandler.class.getCanonicalName())).thenAnswer(invocation -> target);
    when(target.asType()).thenAnswer(invocation -> type);
    when(types.isAssignable(type, type)).thenAnswer(invocation -> true);
  }

  private static void packageOf(final Elements elements, final TypeElement... types) {
    final PackageElement pkg = mock(PackageElement.class);
    when(pkg.getQualifiedName()).thenAnswer(invocation -> name("io.iridium4j.demo"));
    for (final TypeElement type : types) {
      when(elements.getPackageOf(type)).thenAnswer(invocation -> pkg);
    }
  }

  private static ExecutableElement handler(final String simple) {
    final ExecutableElement method = mock(ExecutableElement.class);
    when(method.getKind()).thenAnswer(invocation -> ElementKind.METHOD);
    when(method.getSimpleName()).thenAnswer(invocation -> name(simple));
    when(method.getAnnotationMirrors()).thenAnswer(invocation -> List.of());
    when(method.getParameters()).thenAnswer(invocation -> List.of());
    return method;
  }

  private static ExecutableElement constructor() {
    final ExecutableElement constructor = mock(ExecutableElement.class);
    when(constructor.getKind()).thenAnswer(invocation -> ElementKind.CONSTRUCTOR);
    when(constructor.getParameters()).thenAnswer(invocation -> List.of());
    return constructor;
  }

  private static TypeElement type(final String simple, final ElementKind kind) {
    final TypeElement type = mock(TypeElement.class);
    when(type.getKind()).thenAnswer(invocation -> kind);
    when(type.getSimpleName()).thenAnswer(invocation -> name(simple));
    when(type.getQualifiedName()).thenAnswer(invocation -> name("io.iridium4j." + simple));
    return type;
  }

  private static TypeMirror typeMirror(final String text) {
    return MirrorSupport.declared(text);
  }

  private static Name name(final String text) {
    return MirrorSupport.name(text);
  }

  private static RestController rest(final String value) {
    return new RestController() {
      @Override
      public String value() {
        return value;
      }

      @Override
      public Class<? extends java.lang.annotation.Annotation> annotationType() {
        return RestController.class;
      }
    };
  }

  private static Middleware middleware(final int priority) {
    return new Middleware() {
      @Override
      public int priority() {
        return priority;
      }

      @Override
      public Class<? extends java.lang.annotation.Annotation> annotationType() {
        return Middleware.class;
      }
    };
  }

  private static Blocking blocking() {
    return new Blocking() {
      @Override
      public Class<? extends java.lang.annotation.Annotation> annotationType() {
        return Blocking.class;
      }
    };
  }
}
