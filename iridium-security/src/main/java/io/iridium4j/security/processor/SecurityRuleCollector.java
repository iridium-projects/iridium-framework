package io.iridium4j.security.processor;

import io.iridium4j.codegen.Processing;
import io.iridium4j.codegen.model.Diagnostics;
import io.iridium4j.codegen.model.Mirrors;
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

import javax.lang.model.element.AnnotationMirror;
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
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Walks direct and composed meta-annotations on controllers, handler methods,
 * and annotation types to collect and validate security rules at compile time.
 */
final class SecurityRuleCollector {

  private static final String PUBLIC_NAME = Public.class.getCanonicalName();
  private static final String AUTHENTICATED_NAME = Authenticated.class.getCanonicalName();
  private static final String POLICY_NAME = SecurityPolicy.class.getCanonicalName();
  private static final String HEADERS_NAME = SecurityHeaders.class.getCanonicalName();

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
    final CollectorState state = new CollectorState();
    this.visitAnnotations(target, target.getAnnotationMirrors(), new HashSet<>(), state);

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

  private void visitAnnotations(
    final Element reportTarget,
    final List<? extends AnnotationMirror> mirrors,
    final Set<String> visiting,
    final CollectorState state
  ) {
    if (mirrors == null || mirrors.isEmpty()) {
      return;
    }

    for (final AnnotationMirror mirror : mirrors) {
      final Element annotationElement = mirror.getAnnotationType().asElement();
      if (!(annotationElement instanceof final TypeElement annotationType)) {
        continue;
      }

      final String fqcn = annotationType.getQualifiedName().toString();
      if (fqcn.startsWith("java.lang.annotation.") || fqcn.startsWith("io.iridium4j.codegen.")) {
        continue;
      }

      if (PUBLIC_NAME.equals(fqcn)) {
        state.publicEndpoint = true;
        continue;
      }

      if (AUTHENTICATED_NAME.equals(fqcn)) {
        state.authenticated = true;
        continue;
      }

      if (POLICY_NAME.equals(fqcn)) {
        this.readSecurityPolicy(reportTarget, mirror, state);
        continue;
      }

      if (HEADERS_NAME.equals(fqcn)) {
        state.headers = state.headers.merge(this.readSecurityHeaders(mirror));
        continue;
      }

      final AnnotationMirror roleRuleMirror = Mirrors.of(annotationType, RoleRule.class);
      if (roleRuleMirror != null) {
        this.readRoleRuleUsage(reportTarget, annotationType, mirror, roleRuleMirror, state);
      }

      if (visiting.add(fqcn)) {
        final CollectorState nested = new CollectorState();
        this.visitAnnotations(reportTarget, annotationType.getAnnotationMirrors(), visiting, nested);
        visiting.remove(fqcn);
        state.mergeNested(nested);
      }
    }
  }

  private void readRoleRuleUsage(
    final Element reportTarget,
    final TypeElement annotationType,
    final AnnotationMirror usageMirror,
    final AnnotationMirror roleRuleMirror,
    final CollectorState state
  ) {
    if (!this.validateRoleRuleDefinition(annotationType)) {
      state.hasError = true;
      return;
    }

    final RoleMatch match = this.readRoleMatch(roleRuleMirror);
    final Object rawValue = this.readMemberWithDefaults(usageMirror, "value");
    final List<VariableElement> constants = this.extractEnumConstants(rawValue);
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
    final AnnotationMirror mirror,
    final CollectorState state
  ) {
    final Object rawValue = this.readMemberWithDefaults(mirror, "value");
    final List<TypeMirror> types = this.extractTypeMirrors(rawValue);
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

  private SecurityHeaderSpec readSecurityHeaders(final AnnotationMirror mirror) {
    return new SecurityHeaderSpec(
      Mirrors.string(mirror, "contentSecurityPolicy", ""),
      Mirrors.string(mirror, "frameOptions", ""),
      Mirrors.string(mirror, "contentTypeOptions", ""),
      Mirrors.string(mirror, "referrerPolicy", ""),
      Mirrors.string(mirror, "strictTransportSecurity", ""),
      Mirrors.string(mirror, "permissionsPolicy", "")
    );
  }

  private RoleMatch readRoleMatch(final AnnotationMirror roleRuleMirror) {
    final Object value = this.readMemberWithDefaults(roleRuleMirror, "match");
    if (value instanceof final VariableElement constant) {
      return RoleMatch.valueOf(constant.getSimpleName().toString());
    }

    return RoleMatch.ANY;
  }

  private Object readMemberWithDefaults(final AnnotationMirror mirror, final String name) {
    if (this.processing.elements() != null) {
      final Object resolved = Mirrors.member(this.processing.elements(), mirror, name);
      if (resolved != null) {
        return resolved;
      }
    }

    return Mirrors.memberValue(mirror, name);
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

  private List<TypeMirror> extractTypeMirrors(final Object rawValue) {
    if (rawValue instanceof final TypeMirror typeMirror) {
      return List.of(typeMirror);
    }

    if (!(rawValue instanceof final List<?> items)) {
      return List.of();
    }

    final List<TypeMirror> types = new ArrayList<>(items.size());
    for (final Object item : items) {
      if (item instanceof final AnnotationValue annotationValue
        && annotationValue.getValue() instanceof final TypeMirror typeMirror) {
        types.add(typeMirror);
      } else if (item instanceof final TypeMirror typeMirror) {
        types.add(typeMirror);
      }
    }

    return types;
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

    private void mergeNested(final CollectorState nested) {
      this.publicEndpoint |= nested.publicEndpoint;
      this.authenticated |= nested.authenticated;
      this.roleEntries.addAll(nested.roleEntries);
      this.policyEntries.putAll(nested.policyEntries);
      this.headers = nested.headers.merge(this.headers);
      this.hasError |= nested.hasError;
    }
  }
}
