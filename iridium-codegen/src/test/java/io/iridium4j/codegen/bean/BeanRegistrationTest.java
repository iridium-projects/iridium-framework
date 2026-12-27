package io.iridium4j.codegen.bean;

import io.iridium4j.codegen.code.Types;
import io.iridium4j.forgery.expr.Expr;
import io.iridium4j.forgery.expr.NewExpr;
import io.iridium4j.codegen.Processing;
import io.iridium4j.codegen.write.Registrar;
import org.junit.jupiter.api.Test;

import javax.annotation.processing.Messager;
import javax.annotation.processing.RoundEnvironment;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Name;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import javax.tools.Diagnostic;
import java.lang.annotation.Annotation;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

final class BeanRegistrationTest {

  @Test
  void namesClaimsAndRegistration() {
    final Messager messager = mock(Messager.class);
    final RoundEnvironment round = mock(RoundEnvironment.class);
    final TypeElement type = mock(TypeElement.class);
    final ExecutableElement method = mock(ExecutableElement.class);
    when(type.getKind()).thenAnswer(invocation -> ElementKind.CLASS);
    when(method.getKind()).thenAnswer(invocation -> ElementKind.METHOD);
    when(round.getElementsAnnotatedWith(Marker.class)).thenAnswer(invocation -> java.util.Set.<Element>of(type, method));
    final Processing processing = new Processing(mock(javax.lang.model.util.Types.class), mock(javax.lang.model.util.Elements.class), messager, mock(javax.annotation.processing.Filer.class), round);
    final Registrar registrar = Registrar.of("Reg", Runnable.class, Object.class, "pool");
    final BeanRegistration registration = new BeanRegistration(processing, registrar);

    assertEquals(Set.of(type), registration.types(Marker.class, ElementKind.CLASS));
    assertEquals(Set.of(method), registration.methods(Marker.class));
    final Name simple = mock(Name.class);
    when(simple.toString()).thenAnswer(invocation -> "Widget");
    when(type.getSimpleName()).thenAnswer(invocation -> simple);
    assertEquals("widget", registration.beanName(type));
    assertTrue(registration.claim(type, "widget"));
    assertTrue(registration.claimed("widget"));
    assertFalse(registration.claim(type, "widget"));
    assertFalse(registration.claimed("other"));
    verify(messager).printMessage(Diagnostic.Kind.ERROR, "duplicate bean name 'widget'", type);

    registration.put("widget", Expr.nil());
    registration.nest(types -> {
    });
    registration.error(type, "boom");
    assertNotNull(registration.pool());
    verify(messager).printMessage(Diagnostic.Kind.ERROR, "boom", type);
  }

  @Test
  void argsAndConstruct() {
    final Messager messager = mock(Messager.class);
    final Processing processing = new Processing(mock(javax.lang.model.util.Types.class), mock(javax.lang.model.util.Elements.class), messager, mock(javax.annotation.processing.Filer.class), mock(RoundEnvironment.class));
    final Registrar registrar = Registrar.of("Reg", Runnable.class, Object.class, "pool");
    final BeanRegistration registration = new BeanRegistration(processing, registrar);
    assertTrue(registration.args(null).isEmpty());

    final ExecutableElement executable = mock(ExecutableElement.class);
    final VariableElement parameter = mock(VariableElement.class);
    final DeclaredType type = mock(DeclaredType.class);
    when(type.getKind()).thenAnswer(invocation -> TypeKind.DECLARED);
    when(type.toString()).thenAnswer(invocation -> "java.lang.String");
    when(type.asElement()).thenAnswer(invocation -> mock(Element.class));
    when(type.getTypeArguments()).thenAnswer(invocation -> java.util.List.<TypeMirror>of());
    when(parameter.asType()).thenAnswer(invocation -> type);
    final Name simple = mock(Name.class);
    when(simple.contentEquals("bound")).thenAnswer(invocation -> false);
    when(parameter.getSimpleName()).thenAnswer(invocation -> simple);
    when(executable.getParameters()).thenAnswer(invocation -> java.util.List.<VariableElement>of(parameter));
    assertEquals(1, registration.args(executable).size());
    assertEquals(1, registration.args(executable, registrar.pool()).size());

    final TypeElement missing = mock(TypeElement.class);
    when(missing.getEnclosedElements()).thenAnswer(invocation -> java.util.List.<Element>of());
    assertInstanceOf(io.iridium4j.forgery.expr.NullExpr.class, registration.construct(missing));
    verify(messager).printMessage(Diagnostic.Kind.ERROR, "type must have exactly one constructor", missing);

    final TypeElement owner = mock(TypeElement.class);
    final Name qualified = mock(Name.class);
    when(qualified.toString()).thenAnswer(invocation -> "app.Widget");
    when(owner.getQualifiedName()).thenAnswer(invocation -> qualified);
    final ExecutableElement constructor = mock(ExecutableElement.class);
    when(constructor.getKind()).thenAnswer(invocation -> ElementKind.CONSTRUCTOR);
    when(constructor.getParameters()).thenAnswer(invocation -> java.util.List.<VariableElement>of());
    when(owner.getEnclosedElements()).thenAnswer(invocation -> java.util.List.<Element>of(constructor));
    final DeclaredType ownerType = mock(DeclaredType.class);
    when(ownerType.getKind()).thenAnswer(invocation -> TypeKind.DECLARED);
    when(ownerType.asElement()).thenAnswer(invocation -> owner);
    when(ownerType.getTypeArguments()).thenAnswer(invocation -> java.util.List.<TypeMirror>of());
    when(owner.asType()).thenAnswer(invocation -> ownerType);
    assertInstanceOf(NewExpr.class, registration.construct(owner));
  }

  @Test
  void bindWithoutProvidersIsEmpty() {
    final Processing processing = new Processing(mock(javax.lang.model.util.Types.class), mock(javax.lang.model.util.Elements.class), mock(Messager.class), mock(javax.annotation.processing.Filer.class), mock(RoundEnvironment.class));
    final BeanRegistration registration = new BeanRegistration(processing, Registrar.of("Reg", Runnable.class, Object.class, "pool"));
    assertTrue(registration.bind(mock(VariableElement.class)).isEmpty());
  }

  @Test
  void argsSupportsListAndOptionalInjection() {
    final Processing processing = new Processing(mock(javax.lang.model.util.Types.class), mock(javax.lang.model.util.Elements.class), mock(Messager.class), mock(javax.annotation.processing.Filer.class), mock(RoundEnvironment.class));
    final Registrar registrar = Registrar.of("Reg", Runnable.class, Object.class, "pool");
    final BeanRegistration registration = new BeanRegistration(processing, registrar);

    final DeclaredType itemType = mock(DeclaredType.class);
    final TypeElement itemElement = mock(TypeElement.class);
    final Name itemName = mock(Name.class);
    when(itemName.toString()).thenAnswer(invocation -> "app.Plugin");
    when(itemElement.getQualifiedName()).thenAnswer(invocation -> itemName);
    when(itemType.getKind()).thenAnswer(invocation -> TypeKind.DECLARED);
    when(itemType.asElement()).thenAnswer(invocation -> itemElement);
    when(itemType.getTypeArguments()).thenAnswer(invocation -> List.<TypeMirror>of());

    final VariableElement listParam = parameterWithType("java.util.List", itemType);
    final VariableElement optionalParam = parameterWithType("java.util.Optional", itemType);
    final ExecutableElement executable = mock(ExecutableElement.class);
    when(executable.getParameters()).thenAnswer(invocation -> List.of(listParam, optionalParam));

    final List<Expr> args = registration.args(executable);
    assertEquals(2, args.size());
    assertTrue(args.get(0).toString().contains("all"));
    assertTrue(args.get(1).toString().contains("find"));
  }

  @Test
  void resolvesAndRejectsConstructorsThroughConstructorResolver() {
    final Messager messager = mock(Messager.class);
    final Processing processing = new Processing(
      mock(javax.lang.model.util.Types.class),
      mock(javax.lang.model.util.Elements.class),
      messager,
      mock(javax.annotation.processing.Filer.class),
      mock(RoundEnvironment.class)
    );
    final Registrar registrar = Registrar.of("Reg", Runnable.class, Object.class, "pool");

    final TypeElement target = mock(TypeElement.class);
    final Name qualified = mock(Name.class);
    when(qualified.toString()).thenAnswer(invocation -> "app.Multi");
    when(target.getQualifiedName()).thenAnswer(invocation -> qualified);
    final DeclaredType declared = mock(DeclaredType.class);
    when(declared.getKind()).thenAnswer(invocation -> TypeKind.DECLARED);
    when(declared.asElement()).thenAnswer(invocation -> target);
    when(declared.getTypeArguments()).thenAnswer(invocation -> List.<TypeMirror>of());
    when(target.asType()).thenAnswer(invocation -> declared);

    final ExecutableElement selected = mock(ExecutableElement.class);
    when(selected.getKind()).thenAnswer(invocation -> ElementKind.CONSTRUCTOR);
    when(selected.getParameters()).thenAnswer(invocation -> List.<VariableElement>of());

    final BeanRegistration resolving = new BeanRegistration(
      processing,
      registrar,
      new java.util.LinkedHashSet<>(),
      new BeanMetadata(),
      List.of(),
      List.of(type -> Optional.of(new ConstructorResolver.Resolution.Resolved(selected)))
    );

    assertEquals(Optional.of(selected), resolving.findConstructor(target));
    assertEquals(Optional.of(selected), resolving.resolveConstructor(target));
    assertInstanceOf(NewExpr.class, resolving.construct(target));

    final BeanRegistration rejecting = new BeanRegistration(
      processing,
      registrar,
      new java.util.LinkedHashSet<>(),
      new BeanMetadata(),
      List.of(),
      List.of(type -> Optional.of(new ConstructorResolver.Resolution.Rejected(type, "ambiguous constructors")))
    );

    assertTrue(rejecting.findConstructor(target).isEmpty());
    assertTrue(rejecting.resolveConstructor(target).isEmpty());
    assertInstanceOf(io.iridium4j.forgery.expr.NullExpr.class, rejecting.construct(target));
    verify(messager, org.mockito.Mockito.times(2)).printMessage(Diagnostic.Kind.ERROR, "ambiguous constructors", target);
  }

  @Test
  void recordsHttpClientOriginAndSuperinterfaceSupertypesInRoundOne() {
    final javax.lang.model.util.Types types = mock(javax.lang.model.util.Types.class);
    final javax.lang.model.util.Elements elements = mock(javax.lang.model.util.Elements.class);
    final Processing processing = new Processing(
      types,
      elements,
      mock(Messager.class),
      mock(javax.annotation.processing.Filer.class),
      mock(RoundEnvironment.class)
    );
    final Registrar registrar = Registrar.of("Reg", Runnable.class, Object.class, "pool");
    final BeanMetadata metadata = new BeanMetadata();
    final BeanRegistration registration = new BeanRegistration(processing, registrar, new LinkedHashSet<>(), metadata);

    final TypeElement baseApi = mock(TypeElement.class);
    final Name baseName = mock(Name.class);
    when(baseName.toString()).thenAnswer(invocation -> "com.acme.BaseApi");
    when(baseApi.getQualifiedName()).thenAnswer(invocation -> baseName);
    final DeclaredType baseType = mock(DeclaredType.class);
    when(baseType.getKind()).thenAnswer(invocation -> TypeKind.DECLARED);
    when(baseType.asElement()).thenAnswer(invocation -> baseApi);

    final TypeElement objectElement = mock(TypeElement.class);
    final Name objectName = mock(Name.class);
    when(objectName.toString()).thenAnswer(invocation -> "java.lang.Object");
    when(objectElement.getQualifiedName()).thenAnswer(invocation -> objectName);
    final DeclaredType objectType = mock(DeclaredType.class);
    when(objectType.getKind()).thenAnswer(invocation -> TypeKind.DECLARED);
    when(objectType.asElement()).thenAnswer(invocation -> objectElement);

    final TypeElement userApi = mock(TypeElement.class);
    final Name userApiName = mock(Name.class);
    when(userApiName.toString()).thenAnswer(invocation -> "com.acme.UserApi");
    when(userApi.getQualifiedName()).thenAnswer(invocation -> userApiName);
    final DeclaredType userApiType = mock(DeclaredType.class);
    when(userApiType.getKind()).thenAnswer(invocation -> TypeKind.DECLARED);
    when(userApiType.asElement()).thenAnswer(invocation -> userApi);
    when(userApi.asType()).thenAnswer(invocation -> userApiType);

    when(elements.getTypeElement("com.acme.UserApiClient")).thenAnswer(invocation -> null);
    when(types.directSupertypes(userApiType)).thenAnswer(invocation -> List.of(baseType, objectType));
    when(types.directSupertypes(baseType)).thenAnswer(invocation -> List.of(objectType));

    assertTrue(registration.register(userApi, "userApi", Types.of("com.acme.UserApiClient"), Expr.nil()));

    assertEquals(1, metadata.beans().size());
    final BeanSpec spec = metadata.beans().getFirst();
    assertEquals("userApi", spec.name());
    assertEquals("com.acme.UserApiClient", spec.type());
    assertEquals("component", spec.kind());
    assertEquals(List.of("com.acme.UserApi", "com.acme.BaseApi"), spec.supertypes());
  }

  @Test
  void recordsSyntheticBeanAndFactoryReturnSupertypesWhenElementNotResolved() {
    final javax.lang.model.util.Types types = mock(javax.lang.model.util.Types.class);
    final javax.lang.model.util.Elements elements = mock(javax.lang.model.util.Elements.class);
    final Processing processing = new Processing(
      types,
      elements,
      mock(Messager.class),
      mock(javax.annotation.processing.Filer.class),
      mock(RoundEnvironment.class)
    );
    final Registrar registrar = Registrar.of("Reg", Runnable.class, Object.class, "pool");
    final BeanMetadata metadata = new BeanMetadata();
    final BeanRegistration registration = new BeanRegistration(processing, registrar, new LinkedHashSet<>(), metadata);

    assertTrue(registration.registerSynthetic(null, "eventBus", String.class, Expr.lit("bus")));
    assertTrue(registration.claimed("eventBus"));
    assertEquals("synthetic", metadata.beans().getFirst().kind());

    final TypeElement contract = mock(TypeElement.class);
    final Name contractName = mock(Name.class);
    when(contractName.toString()).thenAnswer(invocation -> "com.acme.Service");
    when(contract.getQualifiedName()).thenAnswer(invocation -> contractName);
    final DeclaredType contractType = mock(DeclaredType.class);
    when(contractType.asElement()).thenAnswer(invocation -> contract);

    final TypeElement impl = mock(TypeElement.class);
    final Name implName = mock(Name.class);
    when(implName.toString()).thenAnswer(invocation -> "com.acme.ServiceImpl");
    when(impl.getQualifiedName()).thenAnswer(invocation -> implName);
    final DeclaredType implType = mock(DeclaredType.class);
    when(implType.asElement()).thenAnswer(invocation -> impl);
    when(impl.asType()).thenAnswer(invocation -> implType);
    when(types.directSupertypes(implType)).thenAnswer(invocation -> List.of(contractType));
    when(types.directSupertypes(contractType)).thenAnswer(invocation -> List.of());

    final ExecutableElement factoryMethod = mock(ExecutableElement.class);
    when(factoryMethod.getReturnType()).thenAnswer(invocation -> implType);
    when(elements.getTypeElement("com.acme.ServiceImpl")).thenAnswer(invocation -> null);

    assertTrue(registration.register(factoryMethod, "service", Types.of("com.acme.ServiceImpl"), Expr.nil()));
    final BeanSpec factorySpec = metadata.beans().get(1);
    assertEquals("factory", factorySpec.kind());
    assertEquals(List.of("com.acme.Service"), factorySpec.supertypes());
  }

  private static VariableElement parameterWithType(final String rawQualified, final TypeMirror typeArg) {
    final TypeElement rawElement = mock(TypeElement.class);
    final Name rawName = mock(Name.class);
    when(rawName.toString()).thenAnswer(invocation -> rawQualified);
    when(rawElement.getQualifiedName()).thenAnswer(invocation -> rawName);

    final DeclaredType declared = mock(DeclaredType.class);
    when(declared.getKind()).thenAnswer(invocation -> TypeKind.DECLARED);
    when(declared.asElement()).thenAnswer(invocation -> rawElement);
    when(declared.getTypeArguments()).thenAnswer(invocation -> List.of(typeArg));

    final VariableElement param = mock(VariableElement.class);
    when(param.asType()).thenAnswer(invocation -> declared);
    return param;
  }

  private @interface Marker {
  }
}
