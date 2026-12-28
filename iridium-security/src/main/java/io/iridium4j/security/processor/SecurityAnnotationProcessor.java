package io.iridium4j.security.processor;

import io.iridium4j.codegen.Processing;
import io.iridium4j.codegen.Processor;
import io.iridium4j.codegen.ServiceProvider;
import io.iridium4j.security.annotation.Authenticated;
import io.iridium4j.security.annotation.Public;
import io.iridium4j.security.annotation.RoleRule;
import io.iridium4j.security.annotation.SecurityPolicy;

import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.TypeElement;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Compile-time annotation processor validating custom security meta-annotation
 * definitions ({@link RoleRule}, {@link SecurityPolicy}, {@link Public}, and
 * {@link Authenticated}) before they are applied to controllers.
 */
@ServiceProvider(isolating = true)
public final class SecurityAnnotationProcessor extends Processor {

  @Override
  public Set<String> getSupportedAnnotationTypes() {
    return Set.of(
      RoleRule.class.getCanonicalName(),
      SecurityPolicy.class.getCanonicalName(),
      Public.class.getCanonicalName(),
      Authenticated.class.getCanonicalName()
    );
  }

  @Override
  protected void process(final Processing processing) {
    final SecurityRuleCollector collector = new SecurityRuleCollector(processing);

    for (final Element element : processing.round().getElementsAnnotatedWith(RoleRule.class)) {
      if (element instanceof final TypeElement type) {
        collector.validateRoleRuleDefinition(type);
      }
    }

    final Set<TypeElement> stereotypes = new LinkedHashSet<>();
    this.collectAnnotatedAnnotations(processing, Public.class, stereotypes);
    this.collectAnnotatedAnnotations(processing, Authenticated.class, stereotypes);
    this.collectAnnotatedAnnotations(processing, SecurityPolicy.class, stereotypes);

    for (final TypeElement stereotype : stereotypes) {
      collector.collect(stereotype);
    }
  }

  private void collectAnnotatedAnnotations(
    final Processing processing,
    final Class<? extends java.lang.annotation.Annotation> annotation,
    final Set<TypeElement> out
  ) {
    for (final Element element : processing.round().getElementsAnnotatedWith(annotation)) {
      if (element instanceof final TypeElement type && type.getKind() == ElementKind.ANNOTATION_TYPE) {
        out.add(type);
      }
    }
  }
}
