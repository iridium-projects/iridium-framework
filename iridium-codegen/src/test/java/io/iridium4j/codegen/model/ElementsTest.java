package io.iridium4j.codegen.model;

import io.iridium4j.codegen.Processing;
import org.junit.jupiter.api.Test;

import javax.annotation.processing.RoundEnvironment;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Name;
import javax.lang.model.element.PackageElement;
import javax.lang.model.element.TypeElement;
import java.lang.annotation.Annotation;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

final class ElementsTest {

  @Test
  void packagesAndPrefixes() {
    assertEquals("io.iridium4j", Elements.rootPackage());
    final javax.lang.model.util.Elements utils = mock(javax.lang.model.util.Elements.class);
    final Element element = mock(Element.class);
    final PackageElement pkg = mock(PackageElement.class);
    final Name name = mock(Name.class);
    when(name.toString()).thenAnswer(invocation -> "a.b");
    when(pkg.getQualifiedName()).thenAnswer(invocation -> name);
    when(utils.getPackageOf(element)).thenAnswer(invocation -> pkg);
    assertEquals("a.b", Elements.packageOf(utils, element));
    assertEquals("", Elements.commonPrefix(Set.of()));
    assertEquals("a.b", Elements.commonPrefix(Set.of("a.b")));
    assertEquals("a.b", Elements.commonPrefix("a.b.c", "a.b.d"));
    assertEquals("", Elements.commonPrefix("a.b", "x.y"));
    assertEquals("a", Elements.commonPrefix("a", "a.b"));
    assertEquals("io.iridium4j.gen", Elements.generatedPackage(utils, List.of()));
  }

  @Test
  void generatedPackageUsesCommonPrefix() {
    final javax.lang.model.util.Elements utils = mock(javax.lang.model.util.Elements.class);
    final Element left = packaged(utils, "app.web");
    final Element right = packaged(utils, "app.api");
    assertEquals("app.gen", Elements.generatedPackage(utils, List.of(left, right)));
    assertEquals("app.gen.bean", Elements.generatedPackage(utils, List.of(left, right), "bean"));
    assertEquals("app.gen", Elements.generatedPackage(utils, List.of(left, right), ""));
    assertEquals("app.gen", Elements.generatedPackage(utils, List.of(left, right), null));

    final Processing scoped = new Processing(
      null, utils, null, null, null, Map.of(Elements.CODEGEN_SCOPE_OPTION, "test")
    );
    final String scopedNoSub = Elements.generatedPackage(scoped, List.of(left, right));
    assertTrue(scopedNoSub.matches("app\\.gen\\.test\\._m[0-9a-f]{8}"), scopedNoSub);
    final String scopedWeb = Elements.generatedPackage(scoped, List.of(left, right), "web");
    assertEquals(scopedNoSub + ".web", scopedWeb);
    assertEquals(scopedWeb, Elements.generatedPackage(scoped, List.of(right, left), "web"));

    final Processing unscoped = new Processing(
      null, utils, null, null, null, Map.of()
    );
    final String unscopedWeb = Elements.generatedPackage(unscoped, List.of(left, right), "web");
    assertTrue(unscopedWeb.matches("app\\.gen\\._m[0-9a-f]{8}\\.web"), unscopedWeb);
    assertEquals("io.iridium4j.gen.web", Elements.generatedPackage(unscoped, List.of(), "web"));
  }

  @Test
  void disambiguatesModulesSharingCommonPrefixAndHonorsModuleOption() {
    final javax.lang.model.util.Elements utils = mock(javax.lang.model.util.Elements.class);
    final TypeElement billingSvc = typed(utils, "com.acme.billing", "com.acme.billing.BillingService", "BillingService", null);
    final TypeElement billingRepo = typed(utils, "com.acme.data", "com.acme.data.BillingRepo", "BillingRepo", null);
    final TypeElement shippingSvc = typed(utils, "com.acme.shipping", "com.acme.shipping.ShippingService", "ShippingService", null);
    final TypeElement shippingRepo = typed(utils, "com.acme.events", "com.acme.events.ShippingRepo", "ShippingRepo", null);

    final Processing noOption = new Processing(null, utils, null, null, null, Map.of());
    final String billingPkg = Elements.generatedPackage(noOption, List.of(billingSvc, billingRepo), "bean");
    final String shippingPkg = Elements.generatedPackage(noOption, List.of(shippingSvc, shippingRepo), "bean");
    assertTrue(billingPkg.matches("com\\.acme\\.gen\\._m[0-9a-f]{8}\\.bean"), billingPkg);
    assertTrue(shippingPkg.matches("com\\.acme\\.gen\\._m[0-9a-f]{8}\\.bean"), shippingPkg);
    assertNotEquals(billingPkg, shippingPkg);
    assertEquals(billingPkg, Elements.generatedPackage(noOption, List.of(billingRepo, billingSvc), "bean"));

    final Processing moduleA = new Processing(
      null, utils, null, null, null, Map.of(Elements.CODEGEN_MODULE_OPTION, ":billing-service")
    );
    final Processing moduleB = new Processing(
      null, utils, null, null, null, Map.of(Elements.CODEGEN_MODULE_OPTION, ":billing:service")
    );
    final Processing digitModule = new Processing(
      null, utils, null, null, null, Map.of(Elements.CODEGEN_MODULE_OPTION, "2fa-service")
    );
    final Processing symbolModule = new Processing(
      null, utils, null, null, null, Map.of(Elements.CODEGEN_MODULE_OPTION, "---")
    );

    final String pkgA = Elements.generatedPackage(moduleA, List.of(billingSvc, billingRepo), "bean");
    final String pkgB = Elements.generatedPackage(moduleB, List.of(billingSvc, billingRepo), "bean");
    final String pkgDigit = Elements.generatedPackage(digitModule, List.of(billingSvc, billingRepo), "bean");
    final String pkgSymbol = Elements.generatedPackage(symbolModule, List.of(billingSvc, billingRepo), "bean");

    assertTrue(pkgA.matches("com\\.acme\\.gen\\.billing_service_[0-9a-f]{8}\\.bean"), pkgA);
    assertTrue(pkgB.matches("com\\.acme\\.gen\\.billing_service_[0-9a-f]{8}\\.bean"), pkgB);
    assertNotEquals(pkgA, pkgB);
    assertTrue(pkgDigit.matches("com\\.acme\\.gen\\._2fa_service_[0-9a-f]{8}\\.bean"), pkgDigit);
    assertTrue(pkgSymbol.matches("com\\.acme\\.gen\\._m[0-9a-f]{8}\\.bean"), pkgSymbol);
    assertTrue(SourceVersion.isName(pkgA));
    assertTrue(SourceVersion.isName(pkgDigit));
    assertTrue(SourceVersion.isName(pkgSymbol));
  }

  @Test
  void generatedPackageForTypeAndNamePrefix() {
    final javax.lang.model.util.Elements utils = mock(javax.lang.model.util.Elements.class);
    final TypeElement outer = typed(utils, "com.acme.api", "com.acme.api.Outer", "Outer", null);
    final TypeElement nested = typed(utils, "com.acme.api", "com.acme.api.Outer.User", "User", outer);
    final TypeElement deep = typed(utils, "com.acme.api", "com.acme.api.Outer.User.Id", "Id", nested);
    final TypeElement defaultPkgType = typed(utils, "", "RootType", "RootType", null);

    final Processing plain = new Processing(null, utils, null, null, null, Map.of());
    final Processing scoped = new Processing(
      null, utils, null, null, null, Map.of(Elements.CODEGEN_SCOPE_OPTION, "test")
    );

    assertEquals("com.acme.api.gen.serialization.json", Elements.generatedPackageForType(plain, nested, "serialization.json"));
    assertEquals("com.acme.api.gen.test.serialization.json", Elements.generatedPackageForType(scoped, nested, "serialization.json"));
    assertEquals("com.acme.api.gen", Elements.generatedPackageForType(plain, outer, null));
    assertEquals("io.iridium4j.gen.serialization.json", Elements.generatedPackageForType(plain, defaultPkgType, "serialization.json"));

    assertEquals("Outer", Elements.generatedNamePrefix(outer));
    assertEquals("Outer_User", Elements.generatedNamePrefix(nested));
    assertEquals("Outer_User_Id", Elements.generatedNamePrefix(deep));
  }

  @Test
  void decapitalize() {
    assertNull(Elements.decapitalize(null));
    assertEquals("", Elements.decapitalize(""));
    assertEquals("widget", Elements.decapitalize("Widget"));
    assertEquals("a", Elements.decapitalize("A"));
  }

  @Test
  void rootsAndAnnotated() {
    final RoundEnvironment round = mock(RoundEnvironment.class);
    final TypeElement type = mock(TypeElement.class);
    final Element field = mock(Element.class);
    when(type.getKind()).thenAnswer(invocation -> ElementKind.CLASS);
    when(field.getKind()).thenAnswer(invocation -> ElementKind.FIELD);
    when(round.getRootElements()).thenAnswer(invocation -> java.util.Set.<Element>of(type, field));
    assertEquals(List.of(type), Elements.rootTypes(round, ElementKind.CLASS));
    assertTrue(Elements.rootTypes(round).isEmpty());

    final ExecutableElement method = mock(ExecutableElement.class);
    when(method.getKind()).thenAnswer(invocation -> ElementKind.METHOD);
    when(round.getElementsAnnotatedWith(Marker.class)).thenAnswer(invocation -> java.util.Set.<Element>of(type, method));
    assertEquals(Set.of(type), Elements.annotatedTypes(round, Marker.class, ElementKind.CLASS));
    assertEquals(Set.of(method), Elements.annotatedMethods(round, Marker.class));
  }

  @Test
  void constructor() {
    final TypeElement none = mock(TypeElement.class);
    when(none.getEnclosedElements()).thenAnswer(invocation -> java.util.List.<Element>of());
    assertTrue(Elements.constructors(none).isEmpty());
    assertNull(Elements.constructor(none));

    final TypeElement one = mock(TypeElement.class);
    final ExecutableElement constructor = mock(ExecutableElement.class);
    final Element method = mock(Element.class);
    when(constructor.getKind()).thenAnswer(invocation -> ElementKind.CONSTRUCTOR);
    when(method.getKind()).thenAnswer(invocation -> ElementKind.METHOD);
    when(one.getEnclosedElements()).thenAnswer(invocation -> java.util.List.<Element>of(method, constructor));
    assertEquals(List.of(constructor), Elements.constructors(one));
    assertSame(constructor, Elements.constructor(one));

    final TypeElement two = mock(TypeElement.class);
    final ExecutableElement other = mock(ExecutableElement.class);
    when(other.getKind()).thenAnswer(invocation -> ElementKind.CONSTRUCTOR);
    when(two.getEnclosedElements()).thenAnswer(invocation -> java.util.List.<Element>of(constructor, other));
    assertEquals(List.of(constructor, other), Elements.constructors(two));
    assertNull(Elements.constructor(two));
  }

  private static Element packaged(final javax.lang.model.util.Elements utils, final String qualified) {
    final Element element = mock(Element.class);
    final PackageElement pkg = mock(PackageElement.class);
    final Name name = mock(Name.class);
    when(name.toString()).thenAnswer(invocation -> qualified);
    when(pkg.getQualifiedName()).thenAnswer(invocation -> name);
    when(utils.getPackageOf(element)).thenAnswer(invocation -> pkg);
    return element;
  }

  private static TypeElement typed(
    final javax.lang.model.util.Elements utils,
    final String pkgName,
    final String qualifiedName,
    final String simpleName,
    final Element enclosing
  ) {
    final TypeElement type = mock(TypeElement.class);
    final PackageElement pkg = mock(PackageElement.class);
    final Name pkgNameMock = mock(Name.class);
    final Name qualifiedMock = mock(Name.class);
    final Name simpleMock = mock(Name.class);
    when(pkgNameMock.toString()).thenAnswer(invocation -> pkgName);
    when(qualifiedMock.toString()).thenAnswer(invocation -> qualifiedName);
    when(simpleMock.toString()).thenAnswer(invocation -> simpleName);
    when(pkg.getQualifiedName()).thenAnswer(invocation -> pkgNameMock);
    when(utils.getPackageOf(type)).thenAnswer(invocation -> pkg);
    when(type.getQualifiedName()).thenAnswer(invocation -> qualifiedMock);
    when(type.getSimpleName()).thenAnswer(invocation -> simpleMock);
    when(type.getEnclosingElement()).thenAnswer(invocation -> enclosing == null ? pkg : enclosing);
    return type;
  }

  private @interface Marker {
  }
}
