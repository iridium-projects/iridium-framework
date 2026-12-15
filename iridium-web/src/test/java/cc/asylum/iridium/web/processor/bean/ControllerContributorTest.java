package cc.asylum.iridium.web.processor.bean;

import cc.asylum.iridium.codegen.Processing;
import cc.asylum.iridium.codegen.Register;
import cc.asylum.iridium.codegen.bean.BeanRegistration;
import cc.asylum.iridium.codegen.write.Registrar;
import cc.asylum.iridium.core.bean.BeanPool;
import cc.asylum.iridium.web.controller.RestController;
import cc.asylum.iridium.web.processor.MirrorSupport;
import org.junit.jupiter.api.Test;

import javax.annotation.processing.Filer;
import javax.annotation.processing.Messager;
import javax.annotation.processing.RoundEnvironment;
import javax.lang.model.element.AnnotationMirror;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.util.Elements;
import javax.lang.model.util.Types;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

final class ControllerContributorTest {

  @Test
  void registersConcreteImplementationOfControllerInterface() {
    final TypeElement implementation = implementation("HelloControllerImpl", "app.HelloControllerImpl");
    final DeclaredType controller = controller("app.HelloController");

    final TypeMirror implementationType = MirrorSupport.declared("app.HelloControllerImpl");

    final Types types = mock(Types.class);
    when(implementation.asType()).thenAnswer(_ -> implementationType);
    when(types.directSupertypes(implementationType)).thenAnswer(_ -> List.of(controller));

    final BeanRegistration registration = registration(types, implementation);

    new ControllerContributor().contribute(registration);

    assertTrue(registration.claimed("helloControllerImpl"));
  }

  @Test
  void leavesImplementationThatIsAlreadyABeanAlone() {
    final TypeElement implementation = implementation("HelloControllerImpl", "app.HelloControllerImpl");
    final AnnotationMirror register = mock(AnnotationMirror.class);
    final DeclaredType annotationType = mock(DeclaredType.class);
    final TypeElement annotationElement = mock(TypeElement.class);
    when(annotationElement.getAnnotation(Register.class)).thenAnswer(_ -> register());
    when(annotationType.asElement()).thenAnswer(_ -> annotationElement);
    when(register.getAnnotationType()).thenAnswer(_ -> annotationType);
    when(implementation.getAnnotationMirrors()).thenAnswer(_ -> List.of(register));

    final BeanRegistration registration = registration(mock(Types.class), implementation);

    new ControllerContributor().contribute(registration);

    assertFalse(registration.claimed("helloControllerImpl"));
  }

  @Test
  void ignoresClassesThatDoNotImplementAController() {
    final TypeElement implementation = implementation("GreetingService", "app.GreetingService");
    final TypeMirror implementationType = MirrorSupport.declared("app.GreetingService");
    final DeclaredType service = MirrorSupport.declared("app.GreetingService");

    final Types types = mock(Types.class);
    when(implementation.asType()).thenAnswer(_ -> implementationType);
    when(types.directSupertypes(implementationType)).thenAnswer(_ -> List.of(service));
    when(types.directSupertypes(service)).thenAnswer(_ -> List.of());

    final BeanRegistration registration = registration(types, implementation);

    new ControllerContributor().contribute(registration);

    assertFalse(registration.claimed("greetingService"));
  }

  private static BeanRegistration registration(final Types types, final Element... roots) {
    final RoundEnvironment round = mock(RoundEnvironment.class);
    when(round.getRootElements()).thenAnswer(_ -> Set.of(roots));

    final Processing processing = new Processing(
        types,
        mock(Elements.class),
        mock(Messager.class),
        mock(Filer.class),
        round);

    return new BeanRegistration(
        processing,
        Registrar.of("Reg", Runnable.class, BeanPool.class, "pool"));
  }

  private static TypeElement implementation(final String simple, final String qualified) {
    final TypeElement type = mock(TypeElement.class);
    when(type.getKind()).thenAnswer(_ -> ElementKind.CLASS);
    when(type.getSimpleName()).thenAnswer(_ -> MirrorSupport.name(simple));
    when(type.getQualifiedName()).thenAnswer(_ -> MirrorSupport.name(qualified));
    when(type.getEnclosedElements()).thenAnswer(_ -> List.of(constructor()));
    return type;
  }

  private static DeclaredType controller(final String qualified) {
    final DeclaredType type = MirrorSupport.declared(qualified);
    final TypeElement element = (TypeElement) type.asElement();
    when(element.getKind()).thenAnswer(_ -> ElementKind.INTERFACE);
    when(element.getAnnotation(RestController.class)).thenAnswer(_ -> rest(qualified));
    return type;
  }

  private static ExecutableElement constructor() {
    final ExecutableElement constructor = mock(ExecutableElement.class);
    when(constructor.getKind()).thenAnswer(_ -> ElementKind.CONSTRUCTOR);
    when(constructor.getParameters()).thenAnswer(_ -> List.of());
    return constructor;
  }

  private static RestController rest(final String prefix) {
    return new RestController() {
      @Override
      public String value() {
        return prefix;
      }

      @Override
      public Class<? extends java.lang.annotation.Annotation> annotationType() {
        return RestController.class;
      }
    };
  }

  private static Register register() {
    return new Register() {
      @Override
      public String suffix() {
        return "";
      }

      @Override
      public Class<? extends java.lang.annotation.Annotation> annotationType() {
        return Register.class;
      }
    };
  }
}
