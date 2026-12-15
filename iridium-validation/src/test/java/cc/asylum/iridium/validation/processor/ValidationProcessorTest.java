package cc.asylum.iridium.validation.processor;

import cc.asylum.iridium.codegen.Processing;
import cc.asylum.iridium.validation.annotation.NotNull;
import org.junit.jupiter.api.Test;

import javax.annotation.processing.Filer;
import javax.annotation.processing.Messager;
import javax.annotation.processing.RoundEnvironment;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.PackageElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.util.Elements;
import javax.lang.model.util.Types;
import javax.tools.FileObject;
import javax.tools.JavaFileObject;
import javax.tools.StandardLocation;
import java.io.StringWriter;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

final class ValidationProcessorTest {

  @Test
  void processAndFinishWriteRegistrar() throws Exception {
    final Elements elements = mock(Elements.class);
    final Types types = mock(Types.class);
    final Filer filer = filer();
    final Messager messager = mock(Messager.class);
    final ValidationProcessor processor = new ValidationProcessor();
    assertEquals(18, processor.getSupportedAnnotationTypes().size());
    assertEquals(SourceVersion.latestSupported(), processor.getSupportedSourceVersion());

    final TypeElement type = mock(TypeElement.class);
    when(type.getKind()).thenAnswer(_ -> ElementKind.CLASS);
    when(type.getSimpleName()).thenAnswer(_ -> Mirrors.name("Widget"));
    when(type.getQualifiedName()).thenAnswer(_ -> Mirrors.name("app.Widget"));
    when(type.asType()).thenAnswer(_ -> Mirrors.declared("app.Widget"));
    final VariableElement field = mock(VariableElement.class);
    when(field.getKind()).thenAnswer(_ -> ElementKind.FIELD);
    when(field.getSimpleName()).thenAnswer(_ -> Mirrors.name("name"));
    when(field.asType()).thenAnswer(_ -> Mirrors.declared("java.lang.String"));
    when(field.getAnnotation(NotNull.class)).thenAnswer(_ -> notNull());
    Mirrors.constrain(field, NotNull.class);
    when(type.getEnclosedElements()).thenAnswer(_ -> List.<Element>of(field));
    final PackageElement pkg = mock(PackageElement.class);
    when(pkg.getQualifiedName()).thenAnswer(_ -> Mirrors.name("app"));
    when(elements.getPackageOf(type)).thenAnswer(_ -> pkg);

    final RoundEnvironment round = mock(RoundEnvironment.class);
    when(round.getRootElements()).thenAnswer(_ -> Set.<Element>of(type));
    processor.process(new Processing(types, elements, messager, filer, round));
    processor.finish(new Processing(types, elements, messager, filer, round));
    processor.finish(new Processing(types, elements, messager, filer, round));
  }

  private static Filer filer() throws Exception {
    final Filer filer = mock(Filer.class);
    final JavaFileObject file = mock(JavaFileObject.class);
    when(file.openWriter()).thenAnswer(_ -> new StringWriter());
    when(filer.createSourceFile(anyString(), any(Element[].class))).thenAnswer(_ -> file);
    final FileObject resource = mock(FileObject.class);
    when(resource.openWriter()).thenAnswer(_ -> new StringWriter());
    when(filer.createResource(any(StandardLocation.class), anyString(), anyString(), any(Element[].class)))
        .thenAnswer(_ -> resource);
    return filer;
  }

  private static NotNull notNull() {
    return new NotNull() {
      @Override
      public Class<? extends java.lang.annotation.Annotation> annotationType() {
        return NotNull.class;
      }
    };
  }
}
