package io.iridium4j.core.processor.bean;

import io.iridium4j.codegen.Register;
import io.iridium4j.core.processor.Mirrors;
import org.junit.jupiter.api.Test;

import javax.annotation.processing.Filer;
import javax.annotation.processing.Messager;
import javax.annotation.processing.ProcessingEnvironment;
import javax.annotation.processing.RoundEnvironment;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.*;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.util.Elements;
import javax.lang.model.util.Types;
import javax.tools.FileObject;
import javax.tools.JavaFileObject;
import javax.tools.StandardLocation;
import java.io.StringWriter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

final class BeanProcessorTest {

  @Test
  void registersConstructedAndSuffixedBeans() throws Exception {
    final Elements elements = mock(Elements.class);
    final BeanProcessor processor = new BeanProcessor();
    processor.init(environment(elements));
    assertEquals(Set.of("*"), processor.getSupportedAnnotationTypes());
    assertEquals(SourceVersion.latestSupported(), processor.getSupportedSourceVersion());

    final Element packageRoot = mock(Element.class);
    when(packageRoot.getKind()).thenAnswer(invocation -> ElementKind.PACKAGE);
    final TypeElement plain = type("Plain", "app.Plain", null);
    final TypeElement widget = type("Widget", "app.Widget", "");
    final TypeElement again = type("Widget", "app.Again", "");
    final TypeElement suffixed = type("View", "app.View", "Impl");
    pack(elements, plain, "app");
    pack(elements, widget, "app");
    pack(elements, again, "app");
    pack(elements, suffixed, "app");
    final ExecutableElement constructor = mock(ExecutableElement.class);
    when(constructor.getKind()).thenAnswer(invocation -> ElementKind.CONSTRUCTOR);
    when(constructor.getParameters()).thenAnswer(invocation -> List.of());
    when(widget.getEnclosedElements()).thenAnswer(invocation -> List.<Element>of(constructor));
    when(again.getEnclosedElements()).thenAnswer(invocation -> List.of());
    when(suffixed.getEnclosedElements()).thenAnswer(invocation -> List.of());

    final RoundEnvironment round = mock(RoundEnvironment.class);
    when(round.processingOver()).thenAnswer(invocation -> false);
    when(round.getRootElements()).thenAnswer(invocation -> Set.<Element>of(packageRoot, plain, widget, again, suffixed));
    when(round.getElementsAnnotatedWith(any(Class.class))).thenAnswer(invocation -> Set.of());
    assertFalse(processor.process(Set.of(), round));

    when(round.getRootElements()).thenAnswer(invocation -> Set.of());
    assertFalse(processor.process(Set.of(), round));
    when(round.processingOver()).thenAnswer(invocation -> true);
    assertFalse(processor.process(Set.of(), round));
  }

  @Test
  void registersConcreteSubtypesOfInheritedRegisterAnnotation() throws Exception {
    final Elements elements = mock(Elements.class);
    final Types types = mock(Types.class);
    final StringWriter generated = new StringWriter();
    final ProcessingEnvironment env = environment(elements, types, generated);

    final BeanProcessor processor = new BeanProcessor();
    processor.init(env);

    final TypeElement iface = type("Api", "app.Api", "", true);
    when(iface.getKind()).thenAnswer(invocation -> ElementKind.INTERFACE);

    final TypeElement impl = type("ApiImpl", "app.ApiImpl", null);
    when(impl.getModifiers()).thenAnswer(invocation -> Set.of(Modifier.PUBLIC));
    final ExecutableElement constructor = mock(ExecutableElement.class);
    when(constructor.getKind()).thenAnswer(invocation -> ElementKind.CONSTRUCTOR);
    when(constructor.getParameters()).thenAnswer(invocation -> List.of());
    when(impl.getEnclosedElements()).thenAnswer(invocation -> List.<Element>of(constructor));

    final TypeElement abstractImpl = type("AbstractApi", "app.AbstractApi", null);
    when(abstractImpl.getModifiers()).thenAnswer(invocation -> Set.of(Modifier.PUBLIC, Modifier.ABSTRACT));

    final DeclaredType ifaceType = mock(DeclaredType.class);
    when(ifaceType.asElement()).thenAnswer(invocation -> iface);
    when(ifaceType.toString()).thenAnswer(invocation -> "app.Api");
    when(types.directSupertypes(impl.asType())).thenAnswer(invocation -> List.of(ifaceType));
    when(types.directSupertypes(abstractImpl.asType())).thenAnswer(invocation -> List.of(ifaceType));
    when(types.directSupertypes(ifaceType)).thenAnswer(invocation -> List.of());

    pack(elements, iface, "app");
    pack(elements, impl, "app");
    pack(elements, abstractImpl, "app");

    final RoundEnvironment round = mock(RoundEnvironment.class);
    when(round.processingOver()).thenAnswer(invocation -> false);
    when(round.getRootElements()).thenAnswer(invocation -> Set.<Element>of(iface, impl, abstractImpl));
    when(round.getElementsAnnotatedWith(any(Class.class))).thenAnswer(invocation -> Set.of());
    assertFalse(processor.process(Set.of(), round));

    when(round.processingOver()).thenAnswer(invocation -> true);
    assertFalse(processor.process(Set.of(), round));

    final String source = generated.toString();
    org.junit.jupiter.api.Assertions.assertTrue(source.contains("author = \"iridium-core\""));
    assertFalse(source.contains("date = \""));
    org.junit.jupiter.api.Assertions.assertTrue(source.contains("\"apiImpl\""));
    assertFalse(source.contains("\"abstractApi\""));
    assertFalse(source.contains("\"api\""));
  }

  @Test
  void ordersAndRegistersMultiConstructorBeanUsingInjectConstructor() throws Exception {
    final Elements elements = mock(Elements.class);
    final Types types = mock(Types.class);
    final StringWriter generated = new StringWriter();
    final ProcessingEnvironment env = environment(elements, types, generated);

    final BeanProcessor processor = new BeanProcessor();
    processor.init(env);

    final TypeElement dep = type("ClockService", "app.ClockService", "");
    final ExecutableElement depCtor = mock(ExecutableElement.class);
    when(depCtor.getKind()).thenAnswer(invocation -> ElementKind.CONSTRUCTOR);
    when(depCtor.getParameters()).thenAnswer(invocation -> List.of());
    when(depCtor.getAnnotationMirrors()).thenAnswer(invocation -> List.of());
    when(dep.getEnclosedElements()).thenAnswer(invocation -> List.<Element>of(depCtor));

    final TypeElement service = type("OrderService", "app.OrderService", "");
    final ExecutableElement fallbackCtor = mock(ExecutableElement.class);
    when(fallbackCtor.getKind()).thenAnswer(invocation -> ElementKind.CONSTRUCTOR);
    when(fallbackCtor.getParameters()).thenAnswer(invocation -> List.of());
    when(fallbackCtor.getAnnotationMirrors()).thenAnswer(invocation -> List.of());

    final VariableElement depParam = mock(VariableElement.class);
    when(depParam.asType()).thenAnswer(invocation -> dep.asType());
    when(depParam.getAnnotationMirrors()).thenAnswer(invocation -> List.of());

    final ExecutableElement injectCtor = mock(ExecutableElement.class);
    when(injectCtor.getKind()).thenAnswer(invocation -> ElementKind.CONSTRUCTOR);
    when(injectCtor.getParameters()).thenAnswer(invocation -> List.of(depParam));
    when(injectCtor.getAnnotationMirrors()).thenAnswer(invocation -> List.of());
    when(injectCtor.getAnnotation(io.iridium4j.core.component.Inject.class)).thenAnswer(
      invocation -> new io.iridium4j.core.component.Inject() {
        @Override
        public Class<? extends java.lang.annotation.Annotation> annotationType() {
          return io.iridium4j.core.component.Inject.class;
        }
      }
    );
    when(service.getEnclosedElements()).thenAnswer(invocation -> List.<Element>of(fallbackCtor, injectCtor));

    pack(elements, service, "app");
    pack(elements, dep, "app");

    final RoundEnvironment round = mock(RoundEnvironment.class);
    when(round.processingOver()).thenAnswer(invocation -> false);
    when(round.getRootElements()).thenAnswer(invocation -> Set.<Element>of(service, dep));
    when(round.getElementsAnnotatedWith(any(Class.class))).thenAnswer(invocation -> Set.of());
    assertFalse(processor.process(Set.of(), round));

    when(round.processingOver()).thenAnswer(invocation -> true);
    assertFalse(processor.process(Set.of(), round));

    final String source = generated.toString();
    final int depIndex = source.indexOf("\"clockService\"");
    final int serviceIndex = source.indexOf("\"orderService\"");
    org.junit.jupiter.api.Assertions.assertTrue(depIndex >= 0);
    org.junit.jupiter.api.Assertions.assertTrue(serviceIndex > depIndex);
    org.junit.jupiter.api.Assertions.assertTrue(source.contains("new OrderService(pool.get(ClockService.class))"));
  }

  @Test
  void resolvesNestedSuffixedTypeInDeclaringPackage() throws Exception {
    final Elements elements = mock(Elements.class);
    final Types types = mock(Types.class);
    final StringWriter generated = new StringWriter();
    final ProcessingEnvironment env = environment(elements, types, generated);

    final BeanProcessor processor = new BeanProcessor();
    processor.init(env);

    final TypeElement nestedClient = type("UserApi", "app.Outer.UserApi", "Client");
    when(nestedClient.getKind()).thenAnswer(invocation -> ElementKind.INTERFACE);
    pack(elements, nestedClient, "app");

    final RoundEnvironment round = mock(RoundEnvironment.class);
    when(round.processingOver()).thenAnswer(invocation -> false);
    when(round.getRootElements()).thenAnswer(invocation -> Set.<Element>of(nestedClient));
    when(round.getElementsAnnotatedWith(any(Class.class))).thenAnswer(invocation -> Set.of());
    assertFalse(processor.process(Set.of(), round));

    when(round.processingOver()).thenAnswer(invocation -> true);
    assertFalse(processor.process(Set.of(), round));

    final String source = generated.toString();
    org.junit.jupiter.api.Assertions.assertTrue(source.contains("import app.UserApiClient;"), source);
    org.junit.jupiter.api.Assertions.assertTrue(source.contains("new UserApiClient()"), source);
    assertFalse(source.contains("Outer.UserApiClient"), source);
  }

  @Test
  void discoversStaticNestedBeansAndRejectsNonStaticNestedBean() throws Exception {
    final Elements elements = mock(Elements.class);
    final Types types = mock(Types.class);
    final StringWriter generated = new StringWriter();
    final ProcessingEnvironment env = environment(elements, types, generated);

    final BeanProcessor processor = new BeanProcessor();
    processor.init(env);

    final TypeElement outer = type("Outer", "app.Outer", null);
    final TypeElement staticInner = type("StaticService", "app.Outer.StaticService", "");
    when(staticInner.getModifiers()).thenAnswer(invocation -> Set.of(Modifier.PUBLIC, Modifier.STATIC));
    final ExecutableElement staticCtor = mock(ExecutableElement.class);
    when(staticCtor.getKind()).thenAnswer(invocation -> ElementKind.CONSTRUCTOR);
    when(staticCtor.getParameters()).thenAnswer(invocation -> List.of());
    when(staticInner.getEnclosedElements()).thenAnswer(invocation -> List.<Element>of(staticCtor));

    final TypeElement nonStaticInner = type("InnerService", "app.Outer.InnerService", "");
    when(nonStaticInner.getModifiers()).thenAnswer(invocation -> Set.of(Modifier.PUBLIC));
    when(nonStaticInner.getEnclosedElements()).thenAnswer(invocation -> null);

    when(outer.getEnclosedElements()).thenAnswer(invocation -> List.<Element>of(staticInner, nonStaticInner));

    pack(elements, outer, "app");
    pack(elements, staticInner, "app");
    pack(elements, nonStaticInner, "app");

    final RoundEnvironment round = mock(RoundEnvironment.class);
    when(round.processingOver()).thenAnswer(invocation -> false);
    when(round.getRootElements()).thenAnswer(invocation -> Set.<Element>of(outer));
    when(round.getElementsAnnotatedWith(any(Class.class))).thenAnswer(invocation -> Set.of());
    assertFalse(processor.process(Set.of(), round));

    when(round.processingOver()).thenAnswer(invocation -> true);
    assertFalse(processor.process(Set.of(), round));

    final String source = generated.toString();
    org.junit.jupiter.api.Assertions.assertTrue(source.contains("\"staticService\""), source);
    assertFalse(source.contains("\"innerService\""), source);
    verify(env.getMessager()).printMessage(
      eq(javax.tools.Diagnostic.Kind.ERROR),
      contains("must be static"),
      eq(nonStaticInner)
    );
  }

  private static ProcessingEnvironment environment(final Elements elements) throws Exception {
    return environment(elements, mock(Types.class), new StringWriter());
  }

  private static ProcessingEnvironment environment(final Elements elements, final Types types, final StringWriter javaOut) throws Exception {
    final ProcessingEnvironment environment = mock(ProcessingEnvironment.class);
    final Filer filer = mock(Filer.class);
    final JavaFileObject file = mock(JavaFileObject.class);
    when(file.openWriter()).thenAnswer(invocation -> javaOut);
    when(filer.createSourceFile(anyString(), any(Element[].class))).thenAnswer(invocation -> file);
    final FileObject resource = mock(FileObject.class);
    when(resource.openWriter()).thenAnswer(invocation -> new StringWriter());
    when(filer.createResource(any(StandardLocation.class), anyString(), anyString(), any(Element[].class))).thenAnswer(invocation -> resource);
    final Messager messager = mock(Messager.class);
    when(environment.getElementUtils()).thenAnswer(invocation -> elements);
    when(environment.getTypeUtils()).thenAnswer(invocation -> types);
    when(environment.getFiler()).thenAnswer(invocation -> filer);
    when(environment.getMessager()).thenAnswer(invocation -> messager);
    when(environment.getLocale()).thenAnswer(invocation -> Locale.ROOT);
    when(environment.getOptions()).thenAnswer(invocation -> Map.of());
    when(environment.getSourceVersion()).thenAnswer(invocation -> SourceVersion.latestSupported());
    return environment;
  }

  private static void pack(final Elements elements, final Element element, final String qualified) {
    final PackageElement pkg = mock(PackageElement.class);
    when(pkg.getQualifiedName()).thenAnswer(invocation -> Mirrors.name(qualified));
    when(elements.getPackageOf(element)).thenAnswer(invocation -> pkg);
  }

  private static TypeElement type(final String simple, final String qualified, final String suffix) {
    return type(simple, qualified, suffix, false);
  }

  private static TypeElement type(final String simple, final String qualified, final String suffix, final boolean inherited) {
    final TypeElement type = mock(TypeElement.class);
    when(type.getKind()).thenAnswer(invocation -> ElementKind.CLASS);
    when(type.getSimpleName()).thenAnswer(invocation -> Mirrors.name(simple));
    final Name qualifiedName = Mirrors.name(qualified);
    final var declaredType = Mirrors.declared(qualified);
    when(type.getQualifiedName()).thenAnswer(invocation -> qualifiedName);
    when(type.asType()).thenAnswer(invocation -> declaredType);
    when(type.getEnclosedElements()).thenAnswer(invocation -> List.of());
    if (suffix == null) {
      when(type.getAnnotationMirrors()).thenAnswer(invocation -> List.of());
      return type;
    }
    final AnnotationMirror mirror = mock(AnnotationMirror.class);
    final DeclaredType annotationType = mock(DeclaredType.class);
    final TypeElement annotation = mock(TypeElement.class);
    when(annotation.getAnnotation(Register.class)).thenAnswer(invocation -> register(suffix, inherited));
    when(annotationType.asElement()).thenAnswer(invocation -> annotation);
    when(mirror.getAnnotationType()).thenAnswer(invocation -> annotationType);
    when(type.getAnnotationMirrors()).thenAnswer(invocation -> List.of(mirror));
    return type;
  }

  private static Register register(final String suffix) {
    return register(suffix, false);
  }

  private static Register register(final String suffix, final boolean inherited) {
    return new Register() {
      @Override
      public String value() {
        return "";
      }

      @Override
      public String suffix() {
        return suffix;
      }

      @Override
      public String generatedSubpackage() {
        return "";
      }

      @Override
      public boolean inherited() {
        return inherited;
      }

      @Override
      public Class<? extends java.lang.annotation.Annotation> annotationType() {
        return Register.class;
      }
    };
  }
}
