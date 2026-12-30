package io.iridium4j.security.processor;

import io.iridium4j.codegen.Processing;
import io.iridium4j.codegen.model.Diagnostics;
import io.iridium4j.codegen.model.MergedAnnotation;
import io.iridium4j.codegen.model.MergedAnnotations;
import io.iridium4j.codegen.model.TypeMirrors;
import io.iridium4j.security.annotation.Authenticated;
import io.iridium4j.security.annotation.Public;
import io.iridium4j.security.annotation.RoleRule;
import io.iridium4j.security.annotation.SecurityHeaders;
import io.iridium4j.security.annotation.SecurityPolicy;
import io.iridium4j.security.model.RoleMatch;
import io.iridium4j.security.model.SecurityHeaderSpec;
import io.iridium4j.security.spi.AccessPolicy;
import io.iridium4j.security.spi.Role;

import javax.lang.model.element.AnnotationValue;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.ArrayType;
import javax.lang.model.type.TypeMirror;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Resolves direct and composed security meta-annotations on controllers,
 * handler methods, and stereotype annotations via {@link MergedAnnotations} to
 * collect and validate security rules at compile time.
 */
final class SecurityRuleCollector {

  private final Processing processing;

  SecurityRuleCollector(final Processing processing) {
    this.processing = processing;
  }

  /**
   * Collects and validates security rules declared directly or via composed
   * meta-annotations on {@code target}.
   *
   * @param target the annotated element (controller, method, or stereotype annotation)
   * @return the collected rule specification
   */
  SecurityRuleSpec.Collected collect(final Element target) {
    final MergedAnnotations merged = MergedAnnotations.from(this.processing, target);
    final CollectorState state = new CollectorState();

    state.publicEndpoint = merged.isPresent(Public.class);
    state.authenticated = merged.isPresent(Authenticated.class);

    for (final MergedAnnotation policy : merged.all(SecurityPolicy.class)) {
      this.readSecurityPolicy(target, policy.typeMirrors("value"), state);
    }

    final List<MergedAnnotation> headersList = merged.all(SecurityHeaders.class);
    for (int i = headersList.size() - 1; i >= 0; i--) {
      state.headers = state.headers.merge(this.readSecurityHeaders(headersList.get(i)));
    }

    for (final MergedAnnotation roleRule : merged.all(RoleRule.class)) {
      final MergedAnnotation usage = roleRule.metaSource();
      if (usage == null || usage.annotationType() == null) {
        continue;
      }
      this.readRoleRuleUsage(target, usage.annotationType(), usage, roleRule, state);
    }

    if (state.publicEndpoint && state.hasAuthRules()) {
      Diagnostics.error(
        this.processing.messager(),
        target,
        "@Public cannot be combined with authentication, role, or policy rules on the same declaration"
      );
      state.hasError = true;
    }

    return new SecurityRuleSpec.Collected(
      state.publicEndpoint,
      state.authenticated,
      List.copyOf(state.roleEntries),
      List.copyOf(state.policyEntries.values()),
      state.headers,
      state.hasError
    );
  }

  /**
   * Merges controller-level and method-level rules, applying method-level
   * {@code @Public} overrides and composing headers and authorization rules.
   *
   * @param controllerRules rules collected from the controller type
   * @param methodRules     rules collected from the handler method
   * @return the effective rules for the route
   */
  SecurityRuleSpec.Collected merge(
    final SecurityRuleSpec.Collected controllerRules,
    final SecurityRuleSpec.Collected methodRules
  ) {
    final SecurityHeaderSpec headers = controllerRules.headers().merge(methodRules.headers());
    final boolean hasError = controllerRules.hasError() || methodRules.hasError();

    if (methodRules.publicEndpoint()) {
      return new SecurityRuleSpec.Collected(true, false, List.of(), List.of(), headers, hasError);
    }

    if (controllerRules.publicEndpoint() && !methodRules.hasAuthRules()) {
      return new SecurityRuleSpec.Collected(true, false, List.of(), List.of(), headers, hasError);
    }

    final List<SecurityRuleSpec.RoleEntry> roles = new ArrayList<>();
    roles.addAll(controllerRules.roleEntries());
    roles.addAll(methodRules.roleEntries());

    final Map<String, SecurityRuleSpec.PolicyEntry> policies = new LinkedHashMap<>();
    for (final SecurityRuleSpec.PolicyEntry entry : controllerRules.policyEntries()) {
      policies.put(entry.policyType().getQualifiedName().toString(), entry);
    }
    for (final SecurityRuleSpec.PolicyEntry entry : methodRules.policyEntries()) {
      policies.put(entry.policyType().getQualifiedName().toString(), entry);
    }

    final boolean authenticated = controllerRules.authenticated() || methodRules.authenticated();
    return new SecurityRuleSpec.Collected(
      false,
      authenticated,
      List.copyOf(roles),
      List.copyOf(policies.values()),
      headers,
      hasError
    );
  }

  /**
   * Validates that an annotation type annotated with {@link RoleRule} declares
   * a valid {@code value()} member returning an {@code enum} (or array of
   * {@code enum}) implementing {@link Role}.
   *
   * @param annotationType the {@code @interface} type element
   * @return {@code true} if valid, {@code false} if a compile error was emitted
   */
  boolean validateRoleRuleDefinition(final TypeElement annotationType) {
    if (annotationType.getKind() != ElementKind.ANNOTATION_TYPE) {
      Diagnostics.error(
        this.processing.messager(),
        annotationType,
        "@RoleRule may only be placed on annotation (@interface) declarations"
      );
      return false;
    }

    final ExecutableElement valueMember = this.findValueMember(annotationType);
    if (valueMember == null) {
      Diagnostics.error(
        this.processing.messager(),
        annotationType,
        "@RoleRule annotation '" + annotationType.getSimpleName()
          + "' must declare a value() member returning an enum (or enum array) implementing "
          + Role.class.getCanonicalName()
      );
      return false;
    }

    final TypeMirror candidate = this.unwrapArray(valueMember.getReturnType());
    final Optional<TypeElement> enumElement = TypeMirrors.asTypeElement(this.processing.types(), candidate);
    if (enumElement.isEmpty() || enumElement.get().getKind() != ElementKind.ENUM) {
      Diagnostics.error(
        this.processing.messager(),
        valueMember,
        "@RoleRule annotation '" + annotationType.getSimpleName()
          + "' value() must return an enum (or enum array) implementing " + Role.class.getCanonicalName()
          + ", but found " + valueMember.getReturnType()
      );
      return false;
    }

    if (!TypeMirrors.isAssignable(this.processing.types(), this.processing.elements(), candidate, Role.class)) {
      Diagnostics.error(
        this.processing.messager(),
        valueMember,
        "@RoleRule enum '" + enumElement.get().getQualifiedName()
          + "' must implement " + Role.class.getCanonicalName()
      );
      return false;
    }

    return true;
  }

  private void readRoleRuleUsage(
    final Element reportTarget,
    final TypeElement annotationType,
    final MergedAnnotation usage,
    final MergedAnnotation roleRule,
    final CollectorState state
  ) {
    if (!this.validateRoleRuleDefinition(annotationType)) {
      state.hasError = true;
      return;
    }

    final RoleMatch match = roleRule.enumValue("match", RoleMatch.class).orElse(RoleMatch.ANY);
    final List<VariableElement> constants = this.extractEnumConstants(usage.getValue("value"));
    if (constants.isEmpty()) {
      Diagnostics.error(
        this.processing.messager(),
        reportTarget,
        "@" + annotationType.getSimpleName() + " must specify at least one role"
      );
      state.hasError = true;
      return;
    }

    final Optional<TypeElement> enumType = TypeMirrors.asTypeElement(
      this.processing.types(),
      constants.getFirst().asType()
    );
    if (enumType.isEmpty()) {
      state.hasError = true;
      return;
    }

    final List<String> names = constants.stream()
      .map(constant -> constant.getSimpleName().toString())
      .distinct()
      .toList();
    state.roleEntries.add(new SecurityRuleSpec.RoleEntry(enumType.get(), names, match));
  }

  private void readSecurityPolicy(
    final Element reportTarget,
    final List<TypeMirror> types,
    final CollectorState state
  ) {
    if (types.isEmpty()) {
      Diagnostics.error(
        this.processing.messager(),
        reportTarget,
        "@SecurityPolicy must specify at least one AccessPolicy class"
      );
      state.hasError = true;
      return;
    }

    for (final TypeMirror policyMirror : types) {
      final Optional<TypeElement> maybePolicy = TypeMirrors.asTypeElement(this.processing.types(), policyMirror);
      if (maybePolicy.isEmpty()) {
        Diagnostics.error(
          this.processing.messager(),
          reportTarget,
          "@SecurityPolicy references an unresolved type: " + policyMirror
        );
        state.hasError = true;
        continue;
      }

      final TypeElement policyType = maybePolicy.get();
      final boolean concreteClass = policyType.getKind() == ElementKind.CLASS
        && !policyType.getModifiers().contains(Modifier.ABSTRACT);
      if (!concreteClass) {
        Diagnostics.error(
          this.processing.messager(),
          reportTarget,
          "@SecurityPolicy type '" + policyType.getQualifiedName() + "' must be a concrete class"
        );
        state.hasError = true;
        continue;
      }

      if (!TypeMirrors.isAssignable(this.processing.types(), this.processing.elements(), policyMirror, AccessPolicy.class)) {
        Diagnostics.error(
          this.processing.messager(),
          reportTarget,
          "@SecurityPolicy type '" + policyType.getQualifiedName()
            + "' must implement " + AccessPolicy.class.getCanonicalName()
        );
        state.hasError = true;
        continue;
      }

      state.policyEntries.putIfAbsent(
        policyType.getQualifiedName().toString(),
        new SecurityRuleSpec.PolicyEntry(policyType)
      );
    }
  }

  private SecurityHeaderSpec readSecurityHeaders(final MergedAnnotation headers) {
    return new SecurityHeaderSpec(
      headers.string("contentSecurityPolicy", ""),
      headers.string("frameOptions", ""),
      headers.string("contentTypeOptions", ""),
      headers.string("referrerPolicy", ""),
      headers.string("strictTransportSecurity", ""),
      headers.string("permissionsPolicy", "")
    );
  }

  private ExecutableElement findValueMember(final TypeElement annotationType) {
    for (final Element enclosed : annotationType.getEnclosedElements()) {
      if (enclosed instanceof final ExecutableElement method
        && enclosed.getKind() == ElementKind.METHOD
        && method.getSimpleName().contentEquals("value")
        && method.getParameters().isEmpty()) {
        return method;
      }
    }

    return null;
  }

  private TypeMirror unwrapArray(final TypeMirror type) {
    if (type instanceof final ArrayType arrayType) {
      return arrayType.getComponentType();
    }

    return type;
  }

  private List<VariableElement> extractEnumConstants(final Object rawValue) {
    if (rawValue instanceof final VariableElement constant) {
      return List.of(constant);
    }

    if (!(rawValue instanceof final List<?> items)) {
      return List.of();
    }

    final List<VariableElement> constants = new ArrayList<>(items.size());
    for (final Object item : items) {
      if (item instanceof final AnnotationValue annotationValue
        && annotationValue.getValue() instanceof final VariableElement constant) {
        constants.add(constant);
      } else if (item instanceof final VariableElement constant) {
        constants.add(constant);
      }
    }

    return constants;
  }

  private static final class CollectorState {
    private boolean publicEndpoint;
    private boolean authenticated;
    private final List<SecurityRuleSpec.RoleEntry> roleEntries = new ArrayList<>();
    private final Map<String, SecurityRuleSpec.PolicyEntry> policyEntries = new LinkedHashMap<>();
    private SecurityHeaderSpec headers = SecurityHeaderSpec.EMPTY;
    private boolean hasError;

    private boolean hasAuthRules() {
      return this.authenticated || !this.roleEntries.isEmpty() || !this.policyEntries.isEmpty();
    }
  }
}
