package io.iridium4j.core.processor.bean;

import io.iridium4j.forgery.model.TypeRef;
import io.iridium4j.codegen.*;
import io.iridium4j.codegen.bean.BeanContributor;
import io.iridium4j.codegen.bean.BeanGenerationContext;
import io.iridium4j.codegen.bean.BeanGenerationListener;
import io.iridium4j.codegen.bean.BeanMetadata;
import io.iridium4j.codegen.bean.BeanRegistration;
import io.iridium4j.codegen.code.Exprs;
import io.iridium4j.codegen.code.Types;
import io.iridium4j.codegen.model.Diagnostics;
import io.iridium4j.codegen.model.Elements;
import io.iridium4j.codegen.model.MergedAnnotation;
import io.iridium4j.codegen.model.MergedAnnotations;
import io.iridium4j.codegen.model.Mirrors;
import io.iridium4j.codegen.write.Registrar;
import io.iridium4j.core.bean.BeanPool;
import io.iridium4j.core.bean.BeanRegistrar;
import io.iridium4j.core.util.ListUtils;
import io.iridium4j.core.util.ServiceUtils;
import io.iridium4j.forgery.expr.Expr;

import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import java.util.*;

/**
 * Annotation processor that generates the {@link BeanRegistrar} for the bean pool.
 *
 * <p>It discovers {@code @Register} types (including concrete subtypes of
 * {@code @Register(inherited = true)} annotations), orders them by constructor
 * dependencies, and delegates additional bean creation to
 * {@link BeanContributor} implementations. Registrations are accumulated across
 * processing rounds and written once during {@link #finish(Processing)}.
 */
@ServiceProvider
public final class BeanProcessor extends Processor {

  private final Registrar registrar = Registrar.of("BeanRegistrarGenerated", BeanRegistrar.class, BeanPool.class, "pool", "iridium-core");
  private final Set<String> claimed = new LinkedHashSet<>();
  private final BeanMetadata metadata = new BeanMetadata();
  private final List<TypeElement> roots = new ArrayList<>();

  /**
   * Returns the supported annotation pattern.
   *
   * @return a set containing the wildcard {@code "*"}
   */
  @Override
  public Set<String> getSupportedAnnotationTypes() {
    return Set.of("*");
  }

  /**
   * Accumulates bean registrations for the current processing round.
   *
   * @param processing the current processing context
   */
  @Override
  protected void process(final Processing processing) {
    final var roundRoots = Elements.rootTypes(processing.round(), ElementKind.CLASS, ElementKind.RECORD, ElementKind.INTERFACE);
    roots.addAll(roundRoots);

    final BeanRegistration registration = new BeanRegistration(processing, registrar, claimed, metadata);
    final List<BeanContributor> contributors = contributors();

    contributors.stream().filter(BeanProcessor::beforeComponents).forEach(contributor -> contributor.contribute(registration));
    registerAnnotated(registration);
    contributors.stream().filter(contributor -> !beforeComponents(contributor)).forEach(contributor -> contributor.contribute(registration));
  }

  /**
   * Writes the generated registrar once all processing rounds have completed.
   *
   * @param processing the final processing context
   */
  @Override
  protected void finish(final Processing processing) {
    if (registrar.empty()) {
      return;
    }

    final String pkg = Elements.generatedPackage(processing, this.roots, "bean");
    final Element[] origins = this.roots.toArray(new Element[0]);
    this.registrar.write(processing, pkg, origins);

    final String registrarFqcn = pkg == null || pkg.isEmpty()
        ? "BeanRegistrarGenerated"
        : pkg + ".BeanRegistrarGenerated";
    final BeanGenerationContext context = new BeanGenerationContext(
        processing,
        pkg == null ? "" : pkg,
        registrarFqcn,
        metadata,
        List.copyOf(roots));
    for (final BeanGenerationListener listener : listeners()) {
      listener.onGenerated(context);
    }
  }

  private void registerAnnotated(final BeanRegistration registration) {
    final Set<TypeElement> constructed = new LinkedHashSet<>();
    final List<TypeElement> suffixed = new ArrayList<>();

    for (final Element element : registration.processing.round().getRootElements()) {
      if (element instanceof final TypeElement type) {
        this.collectAnnotated(type, false, registration, constructed, suffixed);
      }
    }

    for (final TypeElement type : BeanOrder.sort(constructed)) {
      final String name = registration.beanName(type);
      final TypeRef beanType = Types.of(type);
      final boolean defaultBean = ConditionExpressions.isDefaultBean(registration.processing, type);
      final Optional<Expr> condition = ConditionExpressions.buildConditionPredicate(registration.processing, type);
      final Expr factory = InterceptorProxyGenerator.generateIfNeeded(registration.processing, registration, type)
        .orElseGet(() -> registration.construct(type));

      if (condition.isPresent()) {
        registration.registerConditional(type, name, beanType, defaultBean, condition.get(), factory);
      } else if (defaultBean) {
        registration.registerDefault(type, name, beanType, factory);
      } else {
        registration.register(type, name, beanType, factory);
      }
    }

    for (final TypeElement type : suffixed) {
      final MergedAnnotations merged = MergedAnnotations.from(registration.processing, type);
      final Optional<MergedAnnotation> mergedRegister = merged.get(Register.class);
      final Register directRegister = Mirrors.meta(type, Register.class);
      final String suffix = mergedRegister.map(ann -> ann.string("suffix")).filter(s -> !s.isEmpty())
        .orElseGet(() -> directRegister != null ? directRegister.suffix() : "");
      if (suffix.isEmpty()) {
        throw new NullPointerException("register annotation is null for " + type);
      }
      final String subpackage = mergedRegister.map(ann -> ann.string("generatedSubpackage")).filter(s -> !s.isEmpty())
        .orElseGet(() -> directRegister != null && directRegister.generatedSubpackage() != null ? directRegister.generatedSubpackage() : "");

      final String ownerPackage = Elements.packageOf(registration.processing.elements(), type);
      final String targetPackage = subpackage.isEmpty()
        ? ownerPackage
        : (ownerPackage.isEmpty() ? subpackage : ownerPackage + "." + subpackage);
      final TypeRef generatedType = Types.of(targetPackage, type.getSimpleName() + suffix);
      final String name = registration.beanName(type);
      final boolean defaultBean = ConditionExpressions.isDefaultBean(registration.processing, type);
      final Optional<Expr> condition = ConditionExpressions.buildConditionPredicate(registration.processing, type);
      final Expr factory = Exprs.new_(generatedType);

      if (condition.isPresent()) {
        registration.registerConditional(type, name, generatedType, defaultBean, condition.get(), factory);
      } else if (defaultBean) {
        registration.registerDefault(type, name, generatedType, factory);
      } else {
        registration.register(type, name, generatedType, factory);
      }
    }
  }

  private void collectAnnotated(
    final TypeElement type,
    final boolean nested,
    final BeanRegistration registration,
    final Set<TypeElement> constructed,
    final List<TypeElement> suffixed
  ) {
    final Register register = Mirrors.meta(type, Register.class);
    if (register != null) {
      if (nested && type.getKind() == ElementKind.CLASS && !type.getModifiers().contains(Modifier.STATIC)) {
        Diagnostics.error(
          registration.processing.messager(),
          type,
          "Nested @Register class '" + type.getQualifiedName() + "' must be static"
        );
      } else if (register.suffix().isEmpty()) {
        if (type.getKind() != ElementKind.INTERFACE && !type.getModifiers().contains(Modifier.ABSTRACT)) {
          constructed.add(type);
        }
      } else {
        suffixed.add(type);
      }
    } else if (type.getKind() == ElementKind.CLASS && !type.getModifiers().contains(Modifier.ABSTRACT)) {
      final Register inherited = Mirrors.inheritedMeta(
        registration.processing.types(),
        type,
        Register.class,
        Register::inherited
      );
      if (inherited != null) {
        if (nested && !type.getModifiers().contains(Modifier.STATIC)) {
          Diagnostics.error(
            registration.processing.messager(),
            type,
            "Nested @Register class '" + type.getQualifiedName() + "' must be static"
          );
        } else {
          constructed.add(type);
        }
      }
    }

    final List<? extends Element> enclosed = type.getEnclosedElements();
    if (enclosed == null || enclosed.isEmpty()) {
      return;
    }

    for (final Element member : enclosed) {
      if (member instanceof final TypeElement nestedType) {
        this.collectAnnotated(nestedType, true, registration, constructed, suffixed);
      }
    }
  }

  private static List<BeanGenerationListener> listeners() {
    return ServiceUtils.loadAll(BeanGenerationListener.class, BeanGenerationListener.class.getClassLoader());
  }

  private static List<BeanContributor> contributors() {
    return sort(ServiceUtils.loadAll(BeanContributor.class, BeanContributor.class.getClassLoader()));
  }

  private static boolean beforeComponents(final BeanContributor contributor) {
    final ServiceProvider serviceProvider = contributor.getClass().getAnnotation(ServiceProvider.class);
    if (serviceProvider == null) {
      return false;
    }
    for (final Class<?> target : serviceProvider.before()) {
      if (target == BeanContributor.class) {
        return true;
      }
    }
    return false;
  }

  private static List<BeanContributor> sort(final List<BeanContributor> contributors) {
    final Map<BeanContributor, Set<BeanContributor>> deps = new IdentityHashMap<>();
    for (final BeanContributor contributor : contributors) {
      deps.put(contributor, Collections.newSetFromMap(new IdentityHashMap<>()));
    }

    for (final BeanContributor contributor : contributors) {
      final ServiceProvider serviceProvider = contributor.getClass().getAnnotation(ServiceProvider.class);
      if (serviceProvider == null) {
        continue;
      }

      // If A declares after = B, A depends on B (B must run before A).
      for (final Class<?> predecessor : serviceProvider.after()) {
        for (final BeanContributor candidate : contributors) {
          if (candidate != contributor && candidate.getClass() == predecessor) {
            deps.get(contributor).add(candidate);
          }
        }
      }

      // If A declares before = B, B depends on A (A must run before B).
      for (final Class<?> successor : serviceProvider.before()) {
        for (final BeanContributor candidate : contributors) {
          if (candidate != contributor && candidate.getClass() == successor) {
            deps.get(candidate).add(contributor);
          }
        }
      }
    }

    return ListUtils.topologicalSort(contributors, deps);
  }
}
