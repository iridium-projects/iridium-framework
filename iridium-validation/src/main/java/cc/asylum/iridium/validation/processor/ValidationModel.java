package cc.asylum.iridium.validation.processor;

import cc.asylum.iridium.codegen.Processing;
import cc.asylum.iridium.codegen.code.Exprs;
import cc.asylum.iridium.codegen.code.Types;
import cc.asylum.iridium.codegen.model.Elements;
import cc.asylum.iridium.codegen.write.Registrar;
import cc.asylum.iridium.validation.ValidationRegistrar;
import cc.asylum.iridium.validation.ValidatorRegistry;
import cc.asylum.iridium.validation.annotation.*;

import javax.annotation.processing.Filer;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.TypeElement;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Accumulates validated types across rounds and writes the generated {@link
 * ValidationRegistrar} that registers their generated validators.
 */
public final class ValidationModel {

  private static final String REGISTRAR = "ValidationRegistrarGenerated";

  private final Set<TypeElement> validated = new LinkedHashSet<>();
  private String pkg;
  private boolean written;

  /**
   * Returns the canonical names of the supported constraint annotations.
   *
   * @return the supported annotation type names
   */
  public static Set<String> annotations() {
    return Stream.of(
        AssertFalse.class, AssertTrue.class, Digits.class, Email.class, EscapeHtml.class,
        Future.class, Max.class, Min.class, Negative.class, NegativeOrZero.class,
        NotBlank.class, NotEmpty.class, NotNull.class, Past.class, Pattern.class,
        Positive.class, PositiveOrZero.class, Size.class)
      .map(Class::getCanonicalName)
      .collect(Collectors.toUnmodifiableSet());
  }

  /**
   * Writes validators for the validated types found in the current round.
   *
   * @param processing the current processing context
   */
  public void round(final Processing processing) {
    if (pkg == null) {
      pkg = Elements.generatedPackage(
        processing.elements(),
        Elements.rootTypes(processing.round(), ElementKind.CLASS, ElementKind.RECORD, ElementKind.INTERFACE),
        "validation");
    }

    final var writer = new ValidatorWriter(processing.types(), processing.elements(), processing.messager());
    for (final TypeElement type : Elements.rootTypes(processing.round(), ElementKind.CLASS, ElementKind.RECORD)) {
      if (writer.write(processing.filer(), pkg, type, type.getSimpleName() + "Validator")) {
        validated.add(type);
      }
    }
  }

  /**
   * Writes the aggregated registrar for all validated types.
   *
   * @param filer the filer used to emit the registrar
   */
  public void finish(final Filer filer) {
    if (validated.isEmpty() || written) {
      return;
    }

    written = true;
    final Registrar registrar = Registrar.of(REGISTRAR, ValidationRegistrar.class, ValidatorRegistry.class, "registry", "iridium-validation");
    for (final TypeElement type : validated) {
      registrar.line(registrar.pool().invoke(
        "register",
        Exprs.classLit(type),
        Exprs.new_(Types.of(pkg, type.getSimpleName() + "Validator"))));
    }

    registrar.write(filer, pkg, validated.toArray(new TypeElement[0]));
  }
}
