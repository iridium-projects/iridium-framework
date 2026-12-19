package cc.asylum.iridium.core.processor.bean;

import cc.asylum.forgery.model.TypeRef;
import cc.asylum.iridium.codegen.*;
import cc.asylum.iridium.codegen.bean.BeanContributor;
import cc.asylum.iridium.codegen.bean.BeanGenerationContext;
import cc.asylum.iridium.codegen.bean.BeanGenerationListener;
import cc.asylum.iridium.codegen.bean.BeanMetadata;
import cc.asylum.iridium.codegen.bean.BeanRegistration;
import cc.asylum.iridium.codegen.code.Exprs;
import cc.asylum.iridium.codegen.code.Types;
import cc.asylum.iridium.codegen.model.Elements;
import cc.asylum.iridium.codegen.model.Mirrors;
import cc.asylum.iridium.codegen.write.Registrar;
import cc.asylum.iridium.core.bean.BeanPool;
import cc.asylum.iridium.core.bean.BeanRegistrar;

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

  private final Registrar registrar = Registrar.of("BeanRegistrarGenerated", BeanRegistrar.class, BeanPool.class, "pool");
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

    final String pkg = Elements.generatedPackage(processing.elements(), roots, "bean");
    final Element[] origins = roots.toArray(new Element[0]);
    registrar.write(processing.filer(), pkg, origins);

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
      if (!(element instanceof final TypeElement type)) {
        continue;
      }

      final Register register = Mirrors.meta(type, Register.class);
      if (register != null) {
        if (register.suffix().isEmpty()) {
          if (type.getKind() == ElementKind.INTERFACE || type.getModifiers().contains(Modifier.ABSTRACT)) {
            continue;
          }
          constructed.add(type);
        } else {
          suffixed.add(type);
        }
        continue;
      }

      if (type.getKind() == ElementKind.CLASS && !type.getModifiers().contains(Modifier.ABSTRACT)) {
        final Register inherited = Mirrors.inheritedMeta(
            registration.processing.types(),
            type,
            Register.class,
            Register::inherited);
        if (inherited != null) {
          constructed.add(type);
        }
      }
    }

    for (final TypeElement type : BeanOrder.sort(constructed)) {
      registration.register(type);
    }

    for (final TypeElement type : suffixed) {
      final Register register = Mirrors.meta(type, Register.class);
      if (register == null) {
        throw new NullPointerException("register annotation is null for " + type);
      }

      final TypeRef generatedType = Types.of(type.getQualifiedName() + register.suffix());
      registration.register(type, registration.beanName(type), generatedType, Exprs.new_(generatedType));
    }
  }

  private static List<BeanGenerationListener> listeners() {
    return ServiceLoader.load(BeanGenerationListener.class, BeanGenerationListener.class.getClassLoader())
        .stream()
        .map(ServiceLoader.Provider::get)
        .toList();
  }

  private static List<BeanContributor> contributors() {
    final List<BeanContributor> loaded = ServiceLoader.load(BeanContributor.class, BeanContributor.class.getClassLoader())
        .stream()
        .map(ServiceLoader.Provider::get)
        .toList();
    return sort(loaded);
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

    final List<BeanContributor> ordered = new ArrayList<>();
    final Set<BeanContributor> placed = Collections.newSetFromMap(new IdentityHashMap<>());
    while (placed.size() < contributors.size()) {
      boolean progressed = false;
      for (final BeanContributor contributor : contributors) {
        if (placed.contains(contributor) || !placed.containsAll(deps.get(contributor))) {
          continue;
        }

        ordered.add(contributor);
        placed.add(contributor);
        progressed = true;
      }

      if (!progressed) {
        contributors.stream().filter(contributor -> !placed.contains(contributor)).forEach(ordered::add);
        break;
      }
    }
    return ordered;
  }
}
