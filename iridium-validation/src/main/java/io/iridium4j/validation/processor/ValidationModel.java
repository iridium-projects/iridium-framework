package io.iridium4j.validation.processor;

import io.iridium4j.codegen.Processing;
import io.iridium4j.codegen.code.Exprs;
import io.iridium4j.codegen.code.Types;
import io.iridium4j.codegen.model.Diagnostics;
import io.iridium4j.codegen.model.Elements;
import io.iridium4j.codegen.write.Registrar;
import io.iridium4j.forgery.model.TypeRef;
import io.iridium4j.validation.Valid;
import io.iridium4j.validation.ValidationRegistrar;
import io.iridium4j.validation.ValidatorRegistry;
import io.iridium4j.validation.annotation.*;

import javax.annotation.processing.RoundEnvironment;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Accumulates validated types across rounds and writes the generated {@link
 * ValidationRegistrar} that registers their generated validators.
 */
public final class ValidationModel {

  private static final String REGISTRAR = "ValidationRegistrarGenerated";

  private final Map<TypeElement, TypeRef> generatedValidators = new LinkedHashMap<>();
  private final Set<String> processed = new LinkedHashSet<>();
  private boolean written;

  /**
   * Returns the canonical names of the supported constraint and cascading
   * validation annotations.
   *
   * @return the supported annotation type names
   */
  public static Set<String> annotations() {
    return Stream.of(
        AssertFalse.class, AssertTrue.class, Digits.class, Email.class, EscapeHtml.class,
        Future.class, Max.class, Min.class, Negative.class, NegativeOrZero.class,
        NotBlank.class, NotEmpty.class, NotNull.class, Past.class, Pattern.class,
        Positive.class, PositiveOrZero.class, Size.class, Valid.class)
      .map(Class::getCanonicalName)
      .collect(Collectors.toUnmodifiableSet());
  }

  /**
   * Writes validators for the validated top-level and nested types found in
   * the current round.
   *
   * @param processing the current processing context
   */
  public void round(final Processing processing) {
    final var writer = new ValidatorWriter(processing.types(), processing.elements(), processing.messager());
    final List<TypeElement> candidates = this.collectTypes(processing.round());
    for (final TypeElement type : candidates) {
      final String key = type.getQualifiedName() != null ? type.getQualifiedName().toString() : type.toString();
      if (!this.processed.add(key)) {
        continue;
      }

      if (!writer.hasValidatedFields(type)) {
        continue;
      }

      if (!this.isPublicHierarchy(type)) {
        if (writer.hasExplicitAnnotations(type)) {
          Diagnostics.error(
            processing.messager(),
            type,
            "Validated types and their enclosing types must be public"
          );
        }
        continue;
      }

      final String validatorPkg = Elements.generatedPackageForType(processing, type, "validation");
      final String validatorName = Elements.generatedNamePrefix(type) + "Validator";
      if (writer.write(processing.filer(), validatorPkg, type, validatorName)) {
        this.generatedValidators.put(type, Types.of(validatorPkg, validatorName));
      }
    }
  }

  /**
   * Writes the aggregated registrar for all validated types.
   *
   * @param processing the current processing context
   */
  public void finish(final Processing processing) {
    if (this.generatedValidators.isEmpty() || this.written) {
      return;
    }

    this.written = true;
    final String registrarPkg = Elements.generatedPackage(processing, this.generatedValidators.keySet(), "validation");
    final Registrar registrar = Registrar.of(
      REGISTRAR,
      ValidationRegistrar.class,
      ValidatorRegistry.class,
      "registry",
      "iridium-validation"
    );
    for (final Map.Entry<TypeElement, TypeRef> entry : this.generatedValidators.entrySet()) {
      registrar.line(registrar.pool().invoke(
        "register",
        Exprs.classLit(entry.getKey()),
        Exprs.new_(entry.getValue())
      ));
    }

    registrar.write(processing.filer(), registrarPkg, this.generatedValidators.keySet().toArray(new TypeElement[0]));
  }

  private List<TypeElement> collectTypes(final RoundEnvironment round) {
    final List<TypeElement> collected = new ArrayList<>();
    for (final Element root : round.getRootElements()) {
      if (root instanceof final TypeElement type) {
        this.collectTypeHierarchy(type, collected);
      }
    }
    return collected;
  }

  private void collectTypeHierarchy(final TypeElement type, final List<TypeElement> collected) {
    final ElementKind kind = type.getKind();
    if (kind == ElementKind.CLASS || kind == ElementKind.RECORD) {
      collected.add(type);
    }

    final List<? extends Element> enclosed = type.getEnclosedElements();
    if (enclosed == null) {
      return;
    }

    for (final Element member : enclosed) {
      if (member instanceof final TypeElement nested) {
        this.collectTypeHierarchy(nested, collected);
      }
    }
  }

  private boolean isPublicHierarchy(final TypeElement type) {
    if (type.getEnclosingElement() == null) {
      return true;
    }

    Element current = type;
    while (current instanceof final TypeElement currentType) {
      final Set<Modifier> modifiers = currentType.getModifiers();
      if (modifiers == null || !modifiers.contains(Modifier.PUBLIC)) {
        return false;
      }
      current = currentType.getEnclosingElement();
    }

    return true;
  }
}
