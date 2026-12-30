package io.iridium4j.validation.processor;

import io.iridium4j.codegen.Processing;
import io.iridium4j.codegen.code.Blocks;
import io.iridium4j.codegen.code.Exprs;
import io.iridium4j.codegen.code.Types;
import io.iridium4j.codegen.model.Diagnostics;
import io.iridium4j.codegen.model.MergedAnnotation;
import io.iridium4j.codegen.model.MergedAnnotations;
import io.iridium4j.codegen.model.Mirrors;
import io.iridium4j.codegen.model.TypeMirrors;
import io.iridium4j.codegen.write.SourceWriter;
import io.iridium4j.core.annotation.Internal;
import io.iridium4j.core.result.Result;
import io.iridium4j.core.util.HtmlUtils;
import io.iridium4j.core.util.StringUtils;
import io.iridium4j.forgery.expr.Expr;
import io.iridium4j.forgery.model.TypeRef;
import io.iridium4j.forgery.stmt.Block;
import io.iridium4j.forgery.stmt.Stmt;
import io.iridium4j.validation.ConstraintViolation;
import io.iridium4j.validation.Escaper;
import io.iridium4j.validation.Valid;
import io.iridium4j.validation.Validation;
import io.iridium4j.validation.Validator;
import io.iridium4j.validation.annotation.Constraint;
import io.iridium4j.validation.annotation.Email;
import io.iridium4j.validation.annotation.EscapeHtml;
import io.iridium4j.validation.annotation.Pattern;
import io.iridium4j.validation.processor.check.ConstraintCheck;
import io.iridium4j.validation.processor.check.ConstraintChecks;
import io.iridium4j.validation.processor.check.TextChecks;
import io.iridium4j.validation.processor.check.ValidatedField;
import io.iridium4j.validation.processor.check.Violations;

import javax.annotation.processing.Filer;
import javax.annotation.processing.Messager;
import javax.lang.model.element.AnnotationMirror;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.RecordComponentElement;
import javax.lang.model.element.TypeElement;
import javax.lang.model.type.ArrayType;
import javax.lang.model.type.DeclaredType;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import javax.lang.model.type.WildcardType;
import javax.lang.model.util.Elements;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Generates a {@link Validator} implementation for a type by emitting checks
 * for each of its constrained, {@link Valid}, inherited, or {@link EscapeHtml}
 * fields. This is an internal code-generation helper.
 */
@Internal
public final class ValidatorWriter {

  private static final Set<String> SINGLE_VALUE_CONTAINERS = Set.of(
    "java.lang.Iterable",
    "java.util.Collection",
    "java.util.List",
    "java.util.Set",
    "java.util.Queue",
    "java.util.Deque",
    "java.util.ArrayList",
    "java.util.LinkedList",
    "java.util.HashSet",
    "java.util.LinkedHashSet",
    "java.util.TreeSet",
    "java.util.Optional"
  );

  private static final Set<String> MAP_CONTAINERS = Set.of(
    "java.util.Map",
    "java.util.HashMap",
    "java.util.LinkedHashMap",
    "java.util.TreeMap",
    "java.util.SortedMap",
    "java.util.NavigableMap",
    "java.util.concurrent.ConcurrentHashMap"
  );

  private final javax.lang.model.util.Types types;
  private final Elements elements;
  private final Messager messager;
  private final List<ConstraintCheck> checks;

  /**
   * Creates a writer using the check set built from the given utilities.
   *
   * @param types    the type utilities
   * @param elements the element utilities
   * @param messager the diagnostics sink
   */
  public ValidatorWriter(final javax.lang.model.util.Types types, final Elements elements, final Messager messager) {
    this.types = types;
    this.elements = elements;
    this.messager = messager;
    this.checks = ConstraintChecks.all(types, elements, messager);
  }

  /**
   * Reports whether the given type (or any superclass) directly declares at
   * least one {@link Constraint}, {@link Valid}, or {@link EscapeHtml}
   * annotation on a non-static field.
   *
   * @param type the type to inspect
   * @return {@code true} if the type carries explicit validation annotations
   */
  public boolean hasExplicitAnnotations(final TypeElement type) {
    for (final TypeElement owner : this.hierarchy(type)) {
      final List<? extends Element> enclosedElements = owner.getEnclosedElements();
      if (enclosedElements == null) {
        continue;
      }

      for (final Element enclosed : enclosedElements) {
        if (enclosed.getKind() != ElementKind.FIELD || this.isStatic(enclosed)) {
          continue;
        }

        final TypeMirror fieldType = this.resolveFieldType(type, enclosed);
        if (Mirrors.hasMeta(enclosed, Constraint.class)
          || this.hasEscapeHtml(enclosed)
          || this.hasValidAnnotation(enclosed, fieldType)) {
          return true;
        }
      }
    }

    return false;
  }

  /**
   * Reports whether the given type declares or inherits any constrained,
   * {@link Valid}, cascaded-DTO, or {@link EscapeHtml} fields without emitting
   * compiler diagnostics.
   *
   * @param type the type to inspect
   * @return {@code true} if the type requires a generated validator
   */
  public boolean hasValidatedFields(final TypeElement type) {
    if (this.hasExplicitAnnotations(type)) {
      return true;
    }

    if (type.getKind() != ElementKind.RECORD) {
      return false;
    }

    for (final TypeElement owner : this.hierarchy(type)) {
      final List<? extends Element> enclosedElements = owner.getEnclosedElements();
      if (enclosedElements == null) {
        continue;
      }

      for (final Element enclosed : enclosedElements) {
        if (enclosed.getKind() != ElementKind.FIELD || this.isStatic(enclosed)) {
          continue;
        }

        final TypeMirror fieldType = this.resolveFieldType(type, enclosed);
        if (this.isFieldRelevant(enclosed, fieldType, true)) {
          return true;
        }
      }
    }

    return false;
  }

  /**
   * Writes a validator for the given type using {@code processing}.
   *
   * @param processing the current processing context
   * @param pkg        the target package
   * @param type       the type to validate
   * @param name       the generated validator class name
   * @return {@code true} if a validator was generated
   */
  public boolean write(final Processing processing, final String pkg, final TypeElement type, final String name) {
    final FieldCollection collected = this.collectFields(type);
    if (collected.hasError() || collected.fields().isEmpty()) {
      return false;
    }

    SourceWriter.writeJava(processing, pkg, name, "iridium-validation", generated -> this.generate(generated, type, collected), type);
    return true;
  }

  /**
   * Writes a validator for the given type.
   *
   * @param filer the filer used to emit sources
   * @param pkg   the target package
   * @param type  the type to validate
   * @param name  the generated validator class name
   * @return {@code true} if a validator was generated
   */
  public boolean write(final Filer filer, final String pkg, final TypeElement type, final String name) {
    final FieldCollection collected = this.collectFields(type);
    if (collected.hasError() || collected.fields().isEmpty()) {
      return false;
    }

    SourceWriter.writeJava(filer, pkg, name, "iridium-validation", generated -> this.generate(generated, type, collected), type);
    return true;
  }

  private FieldCollection collectFields(final TypeElement source) {
    final List<FieldSpec> specs = new ArrayList<>();
    final Set<String> directEscapeFields = new LinkedHashSet<>();
    final Set<String> nestedEscapeFields = new LinkedHashSet<>();
    final boolean record = source.getKind() == ElementKind.RECORD;
    boolean hasError = false;

    for (final TypeElement owner : this.hierarchy(source)) {
      final List<? extends Element> enclosedElements = owner.getEnclosedElements();
      if (enclosedElements == null) {
        continue;
      }

      for (final Element enclosed : enclosedElements) {
        if (enclosed.getKind() != ElementKind.FIELD || this.isStatic(enclosed)) {
          continue;
        }

        final TypeMirror fieldType = this.resolveFieldType(source, enclosed);
        final boolean primitive = fieldType != null && fieldType.getKind() != null && fieldType.getKind().isPrimitive();
        final boolean hasConstraint = Mirrors.hasMeta(enclosed, Constraint.class);
        final boolean hasDirectEscape = this.hasEscapeHtml(enclosed);
        final boolean hasValid = this.hasValidAnnotation(enclosed, fieldType);
        final boolean implicitNested = record || hasValid;
        final boolean nestedConstraints = implicitNested && fieldType != null && !primitive && this.typeHasConstraints(fieldType, new HashSet<>());
        final boolean nestedEscape = implicitNested && fieldType != null && !primitive && this.hasNestedEscapeHtml(fieldType, new HashSet<>());

        if (!hasConstraint && !hasDirectEscape && !hasValid && !nestedConstraints && !nestedEscape) {
          continue;
        }

        final String fieldName = enclosed.getSimpleName().toString();
        if (hasDirectEscape) {
          if (!record) {
            Diagnostics.error(
              this.messager,
              enclosed,
              "@EscapeHtml is only supported on record components; class '" + source.getQualifiedName() + "' cannot be HTML-escaped"
            );
            hasError = true;
            continue;
          }

          final String qualified = TypeMirrors.qualified(this.types, fieldType);
          if (!"java.lang.String".equals(qualified)) {
            Diagnostics.error(
              this.messager,
              enclosed,
              "@EscapeHtml can only be applied to java.lang.String components, found '" + qualified + "'"
            );
            hasError = true;
            continue;
          }

          directEscapeFields.add(fieldName);
        }

        if (nestedEscape) {
          if (!record) {
            Diagnostics.error(
              this.messager,
              enclosed,
              "@EscapeHtml is only supported on record components; class '" + source.getQualifiedName()
                + "' cannot escape nested @EscapeHtml field '" + fieldName + "'"
            );
            hasError = true;
            continue;
          }

          final Optional<TypeElement> nonRecordHolder = this.findNonRecordEscapeHolder(fieldType, new HashSet<>());
          if (nonRecordHolder.isPresent()) {
            Diagnostics.error(
              this.messager,
              enclosed,
              "@EscapeHtml is only supported on record components; nested class '"
                + nonRecordHolder.get().getQualifiedName() + "' cannot be HTML-escaped"
            );
            hasError = true;
            continue;
          }

          nestedEscapeFields.add(fieldName);
        }

        final Expr accessor = this.accessor(source, owner, enclosed, fieldName, record);
        if (accessor == null) {
          hasError = true;
          continue;
        }

        final boolean cascade = fieldType != null && !primitive && (hasValid || nestedConstraints);
        specs.add(new FieldSpec(new ValidatedField(fieldName, fieldType, enclosed, accessor), cascade));
      }
    }

    return new FieldCollection(specs, directEscapeFields, nestedEscapeFields, hasError);
  }

  private boolean isFieldRelevant(final Element enclosed, final TypeMirror fieldType, final boolean allowImplicitNested) {
    if (Mirrors.hasMeta(enclosed, Constraint.class)
      || this.hasEscapeHtml(enclosed)
      || this.hasValidAnnotation(enclosed, fieldType)) {
      return true;
    }

    if (!allowImplicitNested || fieldType == null || fieldType.getKind() == null || fieldType.getKind().isPrimitive()) {
      return false;
    }

    return this.typeHasConstraints(fieldType, new HashSet<>())
      || this.hasNestedEscapeHtml(fieldType, new HashSet<>());
  }

  private List<TypeElement> hierarchy(final TypeElement type) {
    final Deque<TypeElement> chain = new ArrayDeque<>();
    final Set<String> visited = new HashSet<>();
    TypeElement current = type;

    while (current != null) {
      final String key = current.getQualifiedName() != null ? current.getQualifiedName().toString() : current.toString();
      if (!visited.add(key)) {
        break;
      }

      chain.addFirst(current);
      final TypeMirror superclass = current.getSuperclass();
      if (superclass == null || superclass.getKind() != TypeKind.DECLARED) {
        break;
      }

      final Optional<TypeElement> superElement = this.asTypeElement(superclass);
      if (superElement.isEmpty()) {
        break;
      }

      final TypeElement superType = superElement.get();
      if (superType.getQualifiedName() != null
        && ("java.lang.Object".contentEquals(superType.getQualifiedName())
          || "java.lang.Record".contentEquals(superType.getQualifiedName()))) {
        break;
      }

      current = superType;
    }

    return new ArrayList<>(chain);
  }

  private Expr accessor(
    final TypeElement source,
    final TypeElement owner,
    final Element field,
    final String name,
    final boolean record
  ) {
    if (record) {
      return Violations.VALUE.invoke(name);
    }

    final String cap = StringUtils.capitalize(name);
    if (this.hasGetter(source, "get" + cap)) {
      return Violations.VALUE.invoke("get" + cap);
    }

    if (this.hasGetter(source, "is" + cap)) {
      return Violations.VALUE.invoke("is" + cap);
    }

    final Set<Modifier> modifiers = field.getModifiers();
    final boolean inaccessible = (modifiers != null && (modifiers.contains(Modifier.PRIVATE) || modifiers.contains(Modifier.PROTECTED)))
      || (owner.getEnclosingElement() != null && (modifiers == null || !modifiers.contains(Modifier.PUBLIC)));
    if (inaccessible) {
      Diagnostics.error(
        this.messager,
        field,
        "Field '" + name + "' on '" + owner.getQualifiedName()
          + "' is not accessible from the generated validator; add a public getter or make the field public"
      );
      return null;
    }

    return Violations.VALUE.field(name);
  }

  private boolean hasGetter(final TypeElement owner, final String name) {
    for (final TypeElement current : this.hierarchy(owner)) {
      final List<? extends Element> enclosedElements = current.getEnclosedElements();
      if (enclosedElements == null) {
        continue;
      }

      for (final Element enclosed : enclosedElements) {
        if (enclosed.getKind() != ElementKind.METHOD || !enclosed.getSimpleName().contentEquals(name)) {
          continue;
        }

        final ExecutableElement method = (ExecutableElement) enclosed;
        if (!method.getParameters().isEmpty()) {
          continue;
        }

        final Set<Modifier> modifiers = method.getModifiers();
        if (modifiers != null && (modifiers.contains(Modifier.PRIVATE) || modifiers.contains(Modifier.STATIC))) {
          continue;
        }

        if (current.getEnclosingElement() != null && (modifiers == null || !modifiers.contains(Modifier.PUBLIC))) {
          continue;
        }

        return true;
      }
    }

    return false;
  }

  private void generate(
    final io.iridium4j.forgery.type.ClassBuilder type,
    final TypeElement source,
    final FieldCollection collected
  ) {
    final TypeRef typeName = Types.of(source.asType());
    final TypeRef violations = Types.list(Types.of(ConstraintViolation.class));
    final List<ValidatedField> fields = collected.fields().stream().map(FieldSpec::field).toList();
    final Map<String, String> patterns = this.patterns(fields);
    final List<Stmt> body = new ArrayList<>();
    body.add(Blocks.declare(violations, "violations", Exprs.new_(Types.parameterized(ArrayList.class, Types.of(ConstraintViolation.class)))));
    body.add(Blocks.ifThen(
      Violations.VALUE.eq(Expr.nil()),
      Violations.add(Expr.lit(""), Expr.lit("must not be null"), Expr.nil()),
      Blocks.ret(this.err())
    ));

    for (final FieldSpec spec : collected.fields()) {
      final ValidatedField field = spec.field();
      for (final ConstraintCheck check : this.checks) {
        body.addAll(check.emit(field, patterns));
      }

      if (spec.cascade()) {
        body.add(this.cascade(field));
      }
    }

    body.add(Blocks.ifThen(Violations.LIST.invoke("isEmpty"), Blocks.ret(Exprs.invokeStatic(Result.class, "ok", Violations.VALUE))));
    body.add(Blocks.ret(this.err()));

    type.implements_(Types.parameterized(Validator.class, typeName));
    type.method("validate", method -> {
      method.public_().overrides();
      method.parameter(typeName, "value");
      method.returns(Types.parameterized(Result.class, typeName, violations));
      method.body(block -> Blocks.addAll(block, body));
    });

    for (final Map.Entry<String, String> pattern : patterns.entrySet()) {
      type.field(java.util.regex.Pattern.class, pattern.getKey(), field -> field
        .private_().static_().final_()
        .init(Exprs.invokeStatic(java.util.regex.Pattern.class, "compile", Expr.lit(pattern.getValue()))));
    }

    final boolean hasEscape = !collected.directEscapeFields().isEmpty() || !collected.nestedEscapeFields().isEmpty();
    if (hasEscape && source.getKind() == ElementKind.RECORD) {
      type.implements_(Types.parameterized(Escaper.class, typeName));
      type.method("escape", method -> {
        method.public_().overrides();
        method.parameter(typeName, "value");
        method.returns(typeName);
        method.body(block -> {
          block.if_(Violations.VALUE.eq(Expr.nil()), then -> then.return_(Expr.nil()));
          block.return_(Exprs.new_(typeName, this.escapeArgs(source, collected)));
        });
      });
    }
  }

  private Stmt cascade(final ValidatedField field) {
    return Blocks.expr(Expr.template(
      "$T.cascade($L, $S, $L, $N)",
      Validation.class,
      field.accessor(),
      field.name(),
      Violations.isSensitive(field),
      "violations"
    ));
  }

  private List<Expr> escapeArgs(final TypeElement type, final FieldCollection collected) {
    final List<Expr> args = new ArrayList<>();
    for (final RecordComponentElement component : type.getRecordComponents()) {
      final String componentName = component.getSimpleName().toString();
      final Expr read = Violations.VALUE.invoke(componentName);
      if (collected.directEscapeFields().contains(componentName)) {
        args.add(Exprs.invokeStatic(HtmlUtils.class, "escape", read));
      } else if (collected.nestedEscapeFields().contains(componentName)) {
        args.add(Exprs.invokeStatic(Validation.class, "escape", read));
      } else {
        args.add(read);
      }
    }

    return args;
  }

  private Map<String, String> patterns(final List<ValidatedField> fields) {
    final Map<String, String> patterns = new LinkedHashMap<>();
    int index = 0;
    for (final ValidatedField field : fields) {
      final MergedAnnotations merged = MergedAnnotations.from(this.elements, field.element());
      final List<MergedAnnotation> mergedPatterns = merged.all(Pattern.class);
      if (!mergedPatterns.isEmpty()) {
        int sub = 0;
        for (final MergedAnnotation mergedPattern : mergedPatterns) {
          final String regexp = mergedPattern.string("regexp");
          if (!patterns.containsValue(regexp)) {
            patterns.put("PATTERN_" + index + (sub == 0 ? "" : "_" + sub), regexp);
          }
          sub++;
        }
      } else {
        final Pattern pattern = field.element().getAnnotation(Pattern.class);
        if (pattern != null && !patterns.containsValue(pattern.regexp())) {
          patterns.put("PATTERN_" + index, pattern.regexp());
        }
      }

      if (merged.isPresent(Email.class) || field.element().getAnnotation(Email.class) != null) {
        if (!patterns.containsValue(TextChecks.EMAIL_REGEX)) {
          patterns.put("EMAIL_" + index, TextChecks.EMAIL_REGEX);
        }
      }

      index++;
    }

    return patterns;
  }

  private boolean hasEscapeHtml(final Element element) {
    return element.getAnnotation(EscapeHtml.class) != null
      || MergedAnnotations.from(this.elements, element).isPresent(EscapeHtml.class);
  }

  private boolean hasValidAnnotation(final Element element, final TypeMirror type) {
    if (element.getAnnotation(Valid.class) != null
      || MergedAnnotations.from(this.elements, element).isPresent(Valid.class)) {
      return true;
    }

    return this.hasTypeUseValid(type);
  }

  private boolean hasTypeUseValid(final TypeMirror type) {
    if (type == null) {
      return false;
    }

    if (type.getAnnotation(Valid.class) != null) {
      return true;
    }

    final List<? extends AnnotationMirror> mirrors = type.getAnnotationMirrors();
    if (mirrors != null) {
      for (final AnnotationMirror mirror : mirrors) {
        final Element annElement = mirror.getAnnotationType().asElement();
        if (annElement instanceof final TypeElement typeElement
          && typeElement.getQualifiedName() != null
          && Valid.class.getCanonicalName().contentEquals(typeElement.getQualifiedName())) {
          return true;
        }
      }
    }

    if (type instanceof final ArrayType arrayType) {
      return this.hasTypeUseValid(arrayType.getComponentType());
    }

    if (type instanceof final DeclaredType declared) {
      final List<? extends TypeMirror> args = declared.getTypeArguments();
      if (args != null) {
        for (final TypeMirror arg : args) {
          if (this.hasTypeUseValid(this.unwrapWildcard(arg))) {
            return true;
          }
        }
      }
    }

    return false;
  }

  private boolean typeHasConstraints(final TypeMirror type, final Set<String> visited) {
    if (type == null || type.getKind() == null || type.getKind().isPrimitive()) {
      return false;
    }

    final List<TypeMirror> contained = this.unwrapContainedTypes(type);
    if (!contained.isEmpty()) {
      for (final TypeMirror elementType : contained) {
        if (this.typeHasConstraints(elementType, visited)) {
          return true;
        }
      }
      return false;
    }

    final Optional<TypeElement> resolved = this.asTypeElement(type);
    if (resolved.isEmpty()) {
      return false;
    }

    final TypeElement target = resolved.get();
    if (!this.isUserDtoType(target)) {
      return false;
    }

    final String key = target.getQualifiedName().toString();
    if (!visited.add(key)) {
      return false;
    }

    for (final TypeElement owner : this.hierarchy(target)) {
      final List<? extends Element> enclosedElements = owner.getEnclosedElements();
      if (enclosedElements == null) {
        continue;
      }

      for (final Element enclosed : enclosedElements) {
        if (enclosed.getKind() != ElementKind.FIELD || this.isStatic(enclosed)) {
          continue;
        }

        final TypeMirror fieldType = this.resolveFieldType(target, enclosed);
        if (this.hasNonEscapeConstraint(enclosed) || this.hasValidAnnotation(enclosed, fieldType)) {
          return true;
        }

        if (this.typeHasConstraints(fieldType, visited)) {
          return true;
        }
      }
    }

    return false;
  }

  private boolean hasNestedEscapeHtml(final TypeMirror type, final Set<String> visited) {
    if (type == null || type.getKind() == null || type.getKind().isPrimitive()) {
      return false;
    }

    final List<TypeMirror> contained = this.unwrapContainedTypes(type);
    if (!contained.isEmpty()) {
      for (final TypeMirror elementType : contained) {
        if (this.hasNestedEscapeHtml(elementType, visited)) {
          return true;
        }
      }
      return false;
    }

    final Optional<TypeElement> resolved = this.asTypeElement(type);
    if (resolved.isEmpty()) {
      return false;
    }

    final TypeElement target = resolved.get();
    if (!this.isUserDtoType(target)) {
      return false;
    }

    final String key = target.getQualifiedName().toString();
    if (!visited.add(key)) {
      return false;
    }

    for (final TypeElement owner : this.hierarchy(target)) {
      final List<? extends Element> enclosedElements = owner.getEnclosedElements();
      if (enclosedElements == null) {
        continue;
      }

      for (final Element enclosed : enclosedElements) {
        if (enclosed.getKind() != ElementKind.FIELD || this.isStatic(enclosed)) {
          continue;
        }

        if (this.hasEscapeHtml(enclosed)) {
          return true;
        }

        final TypeMirror fieldType = this.resolveFieldType(target, enclosed);
        if (this.hasNestedEscapeHtml(fieldType, visited)) {
          return true;
        }
      }
    }

    return false;
  }

  private Optional<TypeElement> findNonRecordEscapeHolder(final TypeMirror type, final Set<String> visited) {
    if (type == null || type.getKind() == null || type.getKind().isPrimitive()) {
      return Optional.empty();
    }

    final List<TypeMirror> contained = this.unwrapContainedTypes(type);
    if (!contained.isEmpty()) {
      for (final TypeMirror elementType : contained) {
        final Optional<TypeElement> found = this.findNonRecordEscapeHolder(elementType, visited);
        if (found.isPresent()) {
          return found;
        }
      }
      return Optional.empty();
    }

    final Optional<TypeElement> resolved = this.asTypeElement(type);
    if (resolved.isEmpty()) {
      return Optional.empty();
    }

    final TypeElement target = resolved.get();
    if (!this.isUserDtoType(target)) {
      return Optional.empty();
    }

    final String key = target.getQualifiedName().toString();
    if (!visited.add(key)) {
      return Optional.empty();
    }

    if (target.getKind() != ElementKind.RECORD) {
      return this.hasNestedEscapeHtml(type, new HashSet<>()) ? Optional.of(target) : Optional.empty();
    }

    for (final TypeElement owner : this.hierarchy(target)) {
      final List<? extends Element> enclosedElements = owner.getEnclosedElements();
      if (enclosedElements == null) {
        continue;
      }

      for (final Element enclosed : enclosedElements) {
        if (enclosed.getKind() != ElementKind.FIELD || this.isStatic(enclosed)) {
          continue;
        }

        final TypeMirror fieldType = this.resolveFieldType(target, enclosed);
        final Optional<TypeElement> found = this.findNonRecordEscapeHolder(fieldType, visited);
        if (found.isPresent()) {
          return found;
        }
      }
    }

    return Optional.empty();
  }

  private boolean hasNonEscapeConstraint(final Element element) {
    final MergedAnnotations merged = MergedAnnotations.from(this.elements, element);
    for (final MergedAnnotation ann : merged.allWithMeta(Constraint.class)) {
      if (!EscapeHtml.class.getCanonicalName().equals(ann.qualifiedName())) {
        return true;
      }
    }

    final List<? extends AnnotationMirror> mirrors = element.getAnnotationMirrors();
    if (mirrors == null) {
      return false;
    }

    for (final AnnotationMirror mirror : mirrors) {
      final Element annElement = mirror.getAnnotationType().asElement();
      if (annElement == null || annElement.getAnnotation(Constraint.class) == null) {
        continue;
      }

      final boolean isEscape = annElement instanceof final TypeElement typeElement
        && typeElement.getQualifiedName() != null
        && EscapeHtml.class.getCanonicalName().contentEquals(typeElement.getQualifiedName());
      if (!isEscape) {
        return true;
      }
    }

    return false;
  }

  private List<TypeMirror> unwrapContainedTypes(final TypeMirror type) {
    if (type.getKind() == TypeKind.ARRAY && type instanceof final ArrayType arrayType) {
      return List.of(arrayType.getComponentType());
    }

    if (type.getKind() != TypeKind.DECLARED || !(type instanceof final DeclaredType declared)) {
      return List.of();
    }

    final List<? extends TypeMirror> args = declared.getTypeArguments();
    if (args == null || args.isEmpty()) {
      return List.of();
    }

    final String fqcn = TypeMirrors.qualified(this.types, type);
    if (this.isMapContainer(type, fqcn) && args.size() >= 2) {
      return List.of(this.unwrapWildcard(args.get(1)));
    }

    if (this.isSingleValueContainer(type, fqcn)) {
      return List.of(this.unwrapWildcard(args.getFirst()));
    }

    return List.of();
  }

  private boolean isMapContainer(final TypeMirror type, final String fqcn) {
    return MAP_CONTAINERS.contains(fqcn) || this.isAssignableErased(type, Map.class);
  }

  private boolean isSingleValueContainer(final TypeMirror type, final String fqcn) {
    return SINGLE_VALUE_CONTAINERS.contains(fqcn)
      || this.isAssignableErased(type, Iterable.class)
      || this.isAssignableErased(type, Optional.class);
  }

  private boolean isAssignableErased(final TypeMirror type, final Class<?> target) {
    final TypeElement targetElement = this.elements.getTypeElement(target.getCanonicalName());
    if (targetElement == null) {
      return false;
    }

    final TypeMirror erasedSource = this.types.erasure(type);
    final TypeMirror erasedTarget = this.types.erasure(targetElement.asType());
    return erasedSource != null && erasedTarget != null && this.types.isAssignable(erasedSource, erasedTarget);
  }

  private TypeMirror unwrapWildcard(final TypeMirror type) {
    if (type instanceof final WildcardType wildcard) {
      if (wildcard.getExtendsBound() != null) {
        return wildcard.getExtendsBound();
      }
      if (wildcard.getSuperBound() != null) {
        return wildcard.getSuperBound();
      }
    }
    return type;
  }

  private boolean isUserDtoType(final TypeElement target) {
    final ElementKind kind = target.getKind();
    if (kind != ElementKind.CLASS && kind != ElementKind.RECORD) {
      return false;
    }

    if (target.getQualifiedName() == null) {
      return false;
    }

    final String name = target.getQualifiedName().toString();
    return !name.startsWith("java.")
      && !name.startsWith("javax.")
      && !name.startsWith("jdk.")
      && !name.startsWith("sun.");
  }

  private Optional<TypeElement> asTypeElement(final TypeMirror type) {
    if (type == null || type.getKind() != TypeKind.DECLARED) {
      return Optional.empty();
    }

    final Optional<TypeElement> viaTypes = TypeMirrors.asTypeElement(this.types, type);
    if (viaTypes.isPresent()) {
      return viaTypes;
    }

    if (type instanceof final DeclaredType declared && declared.asElement() instanceof final TypeElement element) {
      return Optional.of(element);
    }

    return Optional.empty();
  }

  private TypeMirror resolveFieldType(final TypeElement source, final Element field) {
    if (source.asType() instanceof final DeclaredType declared) {
      try {
        final TypeMirror resolved = this.types.asMemberOf(declared, field);
        if (resolved != null) {
          return resolved;
        }
      } catch (final IllegalArgumentException ignored) {
        // Fall back to declared field type for unstubbed mocks or unresolvable members.
      }
    }

    return field.asType();
  }

  private boolean isStatic(final Element element) {
    final Set<Modifier> modifiers = element.getModifiers();
    return modifiers != null && modifiers.contains(Modifier.STATIC);
  }

  private Expr err() {
    return Exprs.invokeStatic(Result.class, "err", Exprs.invokeStatic(List.class, "copyOf", Violations.LIST));
  }

  private record FieldSpec(ValidatedField field, boolean cascade) {
  }

  private record FieldCollection(
    List<FieldSpec> fields,
    Set<String> directEscapeFields,
    Set<String> nestedEscapeFields,
    boolean hasError
  ) {
  }
}
