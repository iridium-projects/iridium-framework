package io.iridium4j.codegen;

import org.junit.jupiter.api.Test;

import javax.annotation.processing.Filer;
import javax.annotation.processing.Messager;
import javax.annotation.processing.ProcessingEnvironment;
import javax.annotation.processing.RoundEnvironment;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.TypeElement;
import javax.lang.model.util.Elements;
import javax.lang.model.util.Types;
import javax.tools.Diagnostic;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

final class ProcessorTest {

  @Test
  void initProcessAndFinish() {
    final ProcessingEnvironment environment = mock(ProcessingEnvironment.class);
    final Elements elements = mock(Elements.class);
    final Types types = mock(Types.class);
    final Filer filer = mock(Filer.class);
    final Messager messager = mock(Messager.class);
    when(environment.getElementUtils()).thenAnswer(invocation -> elements);
    when(environment.getTypeUtils()).thenAnswer(invocation -> types);
    when(environment.getFiler()).thenAnswer(invocation -> filer);
    when(environment.getMessager()).thenAnswer(invocation -> messager);
    when(environment.getLocale()).thenAnswer(invocation -> java.util.Locale.ROOT);
    when(environment.getOptions()).thenAnswer(invocation -> java.util.Map.of());
    when(environment.getSourceVersion()).thenAnswer(invocation -> SourceVersion.latestSupported());

    final Probe probe = new Probe();
    probe.init(environment);
    assertSame(elements, probe.elements);
    assertSame(types, probe.types);
    assertSame(filer, probe.filer);
    assertSame(messager, probe.messager);
    assertEquals(SourceVersion.latestSupported(), probe.getSupportedSourceVersion());
    assertTrue(probe.getSupportedOptions().contains(io.iridium4j.codegen.model.Elements.CODEGEN_SCOPE_OPTION));
    assertTrue(probe.getSupportedOptions().contains(io.iridium4j.codegen.model.Elements.CODEGEN_MODULE_OPTION));

    final RoundEnvironment round = mock(RoundEnvironment.class);
    when(round.processingOver()).thenAnswer(invocation -> false);
    assertFalse(probe.process(Set.<TypeElement>of(), round));
    assertEquals(1, probe.processed);

    when(round.processingOver()).thenAnswer(invocation -> true);
    assertFalse(probe.process(Set.<TypeElement>of(), round));
    assertEquals(1, probe.finished);

    new Processor() {
      @Override
      protected void process(final Processing processing) {
      }
    }.finish(new Processing(types, elements, messager, filer, round));
  }

  @Test
  void convertsRuntimeExceptionsIntoCompilerErrorDiagnostics() {
    final ProcessingEnvironment environment = mock(ProcessingEnvironment.class);
    final Messager messager = mock(Messager.class);
    when(environment.getElementUtils()).thenAnswer(invocation -> mock(Elements.class));
    when(environment.getTypeUtils()).thenAnswer(invocation -> mock(Types.class));
    when(environment.getFiler()).thenAnswer(invocation -> mock(Filer.class));
    when(environment.getMessager()).thenAnswer(invocation -> messager);
    when(environment.getLocale()).thenAnswer(invocation -> java.util.Locale.ROOT);
    when(environment.getOptions()).thenAnswer(invocation -> java.util.Map.of());
    when(environment.getSourceVersion()).thenAnswer(invocation -> SourceVersion.latestSupported());

    final FailingProcessor processor = new FailingProcessor();
    processor.init(environment);

    final RoundEnvironment round = mock(RoundEnvironment.class);
    when(round.processingOver()).thenAnswer(invocation -> false);
    assertFalse(processor.process(Set.of(), round));
    verify(messager).printMessage(eq(Diagnostic.Kind.ERROR), contains("Iridium annotation processor FailingProcessor failed: IllegalStateException: boom in process"));

    when(round.processingOver()).thenAnswer(invocation -> true);
    assertFalse(processor.process(Set.of(), round));
    verify(messager).printMessage(eq(Diagnostic.Kind.ERROR), contains("Iridium annotation processor FailingProcessor failed: IllegalArgumentException: boom in finish"));
  }

  private static final class FailingProcessor extends Processor {

    @Override
    protected void process(final Processing processing) {
      throw new IllegalStateException("boom in process");
    }

    @Override
    protected void finish(final Processing processing) {
      throw new IllegalArgumentException("boom in finish");
    }
  }

  private static class Probe extends Processor {

    private int processed;
    private int finished;

    @Override
    protected void process(final Processing processing) {
      processed++;
    }

    @Override
    protected void finish(final Processing processing) {
      finished++;
    }
  }
}
