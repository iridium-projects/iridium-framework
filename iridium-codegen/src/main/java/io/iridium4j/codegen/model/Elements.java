package io.iridium4j.codegen.model;

import io.iridium4j.codegen.Processing;

import javax.annotation.processing.RoundEnvironment;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.PackageElement;
import javax.lang.model.element.TypeElement;
import java.lang.annotation.Annotation;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Deque;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * Utility helpers for working with annotation-processing elements and packages.
 *
 * <p>All methods are stateless; the class is a static utility holder.
 */
public final class Elements {

  /**
   * Compiler option ({@code -Airidium.codegen.scope=<scope>}) inserted after
   * {@code .gen} in generated package names so test-source-set registrars never
   * shadow main-source-set registrars on the same classpath.
   */
  public static final String CODEGEN_SCOPE_OPTION = "iridium.codegen.scope";

  /**
   * Compiler option ({@code -Airidium.codegen.module=<module>}) identifying the
   * Gradle/Maven module being compiled so generated registrars in separate
   * modules that share a common package prefix never collide on the classpath.
   */
  public static final String CODEGEN_MODULE_OPTION = "iridium.codegen.module";

  /**
   * Compiler option ({@code -Airidium.codegen.timestamps=true}) opting into
   * emitting ISO-8601 timestamps in {@code @Generated(date = ...)} attributes.
   * Disabled by default for reproducible, deterministic builds.
   */
  public static final String CODEGEN_TIMESTAMPS_OPTION = "iridium.codegen.timestamps";

  private Elements() {
  }

  /**
   * Reports whether {@value #CODEGEN_TIMESTAMPS_OPTION} is enabled on the
   * current processing context.
   *
   * @param processing the annotation-processing context (may be {@code null})
   * @return {@code true} when timestamps should be emitted in {@code @Generated}
   */
  public static boolean includeTimestamps(final Processing processing) {
    return processing != null && "true".equalsIgnoreCase(processing.option(CODEGEN_TIMESTAMPS_OPTION));
  }

  /**
   * Returns the root package used for generated sources.
   *
   * @return the root package name
   */
  public static String rootPackage() {
    return "io.iridium4j";
  }

  /**
   * Returns the qualified package name of an element.
   *
   * @param elements the element utilities
   * @param element  the element whose package is queried
   * @return the package name
   */
  public static String packageOf(final javax.lang.model.util.Elements elements, final Element element) {
    return elements.getPackageOf(element).getQualifiedName().toString();
  }

  /**
   * Chooses a generated package name from a set of originating elements.
   *
   * <p>The common package prefix is used, suffixed with {@code .gen}; when the
   * origins share no package the root package's {@code .gen} package is used.
   *
   * @param elements the element utilities
   * @param origins  the originating elements
   * @return the generated package name
   */
  public static String generatedPackage(
    final javax.lang.model.util.Elements elements,
    final Collection<? extends Element> origins
  ) {
    final Set<String> packages = new LinkedHashSet<>();
    for (final Element origin : origins) {
      packages.add(packageOf(elements, origin));
    }

    final String prefix = commonPrefix(packages);
    return prefix.isEmpty() ? rootPackage() + ".gen" : prefix + ".gen";
  }

  /**
   * Chooses a generated subpackage name from a set of originating elements.
   *
   * <p>The base package from {@link #generatedPackage(javax.lang.model.util.Elements, Collection)}
   * is suffixed with {@code .<subpackage>} when {@code subpackage} is non-blank.
   *
   * @param elements   the element utilities
   * @param origins    the originating elements
   * @param subpackage the subpackage segment(s) under {@code .gen}
   * @return the generated package name
   */
  public static String generatedPackage(
    final javax.lang.model.util.Elements elements,
    final Collection<? extends Element> origins,
    final String subpackage
  ) {
    final String base = generatedPackage(elements, origins);
    if (subpackage == null || subpackage.isBlank()) {
      return base;
    }
    return base + "." + subpackage;
  }

  /**
   * Chooses a generated package name from a set of originating elements,
   * incorporating {@value #CODEGEN_SCOPE_OPTION} when configured via processor
   * options.
   *
   * @param processing the current annotation-processing context
   * @param origins    the originating elements
   * @return the generated package name
   */
  public static String generatedPackage(
    final Processing processing,
    final Collection<? extends Element> origins
  ) {
    return generatedPackage(processing, origins, null);
  }

  /**
   * Chooses a generated subpackage name from a set of originating elements,
   * incorporating {@value #CODEGEN_SCOPE_OPTION} immediately after {@code .gen}
   * and a deterministic module segment before {@code subpackage} so separate
   * modules sharing a common package prefix do not emit colliding registrars.
   *
   * <p>When {@value #CODEGEN_MODULE_OPTION} is set, the module segment is
   * derived from its sanitized value and an 8-character SHA-256 hex suffix.
   * Otherwise, a deterministic {@code _m<8hex>} segment is hashed from the
   * sorted canonical origin keys.
   *
   * @param processing the current annotation-processing context
   * @param origins    the originating elements
   * @param subpackage the subpackage segment(s) under {@code .gen} (optional)
   * @return the generated package name
   */
  public static String generatedPackage(
    final Processing processing,
    final Collection<? extends Element> origins,
    final String subpackage
  ) {
    String pkg = generatedPackage(processing.elements(), origins);
    pkg = appendScope(pkg, processing);

    final String module = moduleSegment(processing, origins);
    if (module != null && !module.isEmpty()) {
      pkg = pkg + "." + module;
    }

    if (subpackage != null && !subpackage.isBlank()) {
      pkg = pkg + "." + subpackage;
    }
    return pkg;
  }

  /**
   * Chooses a per-type generated package name rooted at the declaring package
   * of {@code type} (falling back to {@link #rootPackage()} for the unnamed
   * package), followed by {@code .gen}, an optional scope segment from
   * {@value #CODEGEN_SCOPE_OPTION}, and an optional {@code subpackage}.
   *
   * @param processing the current annotation-processing context
   * @param type       the target element whose package anchors the output
   * @param subpackage the subpackage segment(s) under {@code .gen} (optional)
   * @return the generated package name for the type
   */
  public static String generatedPackageForType(
    final Processing processing,
    final Element type,
    final String subpackage
  ) {
    final String ownerPackage = packageOf(processing.elements(), type);
    String pkg = (ownerPackage.isEmpty() ? rootPackage() : ownerPackage) + ".gen";
    pkg = appendScope(pkg, processing);

    if (subpackage != null && !subpackage.isBlank()) {
      pkg = pkg + "." + subpackage;
    }
    return pkg;
  }

  /**
   * Builds a collision-free simple-name prefix for a type by joining its
   * enclosing {@link TypeElement} simple names with {@code "_"}.
   *
   * <p>For example, top-level {@code User} yields {@code "User"} and nested
   * {@code Outer.User} yields {@code "Outer_User"}.
   *
   * @param type the type element
   * @return the joined type-name prefix
   */
  public static String generatedNamePrefix(final TypeElement type) {
    Objects.requireNonNull(type, "type must not be null");
    final Deque<String> parts = new ArrayDeque<>();
    Element current = type;
    while (current instanceof final TypeElement enclosing) {
      parts.addFirst(enclosing.getSimpleName().toString());
      current = enclosing.getEnclosingElement();
    }
    return String.join("_", parts);
  }

  private static String appendScope(final String basePkg, final Processing processing) {
    final String scope = processing.option(CODEGEN_SCOPE_OPTION);
    if (scope == null || scope.isBlank()) {
      return basePkg;
    }

    final String trimmed = scope.trim();
    if (!SourceVersion.isName(trimmed)) {
      throw new IllegalArgumentException(
        "Invalid " + CODEGEN_SCOPE_OPTION + " value '" + scope + "': must be a valid Java package segment"
      );
    }
    return basePkg + "." + trimmed;
  }

  private static String moduleSegment(
    final Processing processing,
    final Collection<? extends Element> origins
  ) {
    final String module = processing.option(CODEGEN_MODULE_OPTION);
    if (module != null && !module.isBlank()) {
      return sanitizeModuleSegment(module);
    }

    if (origins == null || origins.isEmpty()) {
      return null;
    }

    final Set<String> keys = new TreeSet<>();
    for (final Element origin : origins) {
      final String key = canonicalOriginKey(processing.elements(), origin);
      if (key != null && !key.isEmpty()) {
        keys.add(key);
      }
    }

    if (keys.isEmpty()) {
      return null;
    }

    return "_m" + sha256Prefix(String.join("\n", keys));
  }

  private static String canonicalOriginKey(
    final javax.lang.model.util.Elements elements,
    final Element origin
  ) {
    if (origin == null) {
      return null;
    }

    if (origin instanceof final TypeElement type && type.getQualifiedName() != null) {
      final String qualified = type.getQualifiedName().toString();
      if (!qualified.isEmpty()) {
        return qualified;
      }
    }

    if (elements == null) {
      return null;
    }

    final PackageElement pkg = elements.getPackageOf(origin);
    if (pkg == null || pkg.getQualifiedName() == null) {
      return null;
    }

    return pkg.getQualifiedName().toString();
  }

  private static String sanitizeModuleSegment(final String rawModule) {
    final String hash = sha256Prefix(rawModule);
    final String lower = rawModule.toLowerCase(Locale.ROOT);
    final StringBuilder sanitized = new StringBuilder();
    boolean lastUnderscore = false;
    for (int i = 0; i < lower.length(); i++) {
      final char ch = lower.charAt(i);
      if ((ch >= 'a' && ch <= 'z') || (ch >= '0' && ch <= '9')) {
        sanitized.append(ch);
        lastUnderscore = false;
      } else if (!sanitized.isEmpty() && !lastUnderscore) {
        sanitized.append('_');
        lastUnderscore = true;
      }
    }

    int end = sanitized.length();
    while (end > 0 && sanitized.charAt(end - 1) == '_') {
      end--;
    }

    final String prefix = sanitized.substring(0, end);
    if (prefix.isEmpty()) {
      return "_m" + hash;
    }

    return Character.isDigit(prefix.charAt(0))
      ? "_" + prefix + "_" + hash
      : prefix + "_" + hash;
  }

  private static String sha256Prefix(final String input) {
    try {
      final MessageDigest digest = MessageDigest.getInstance("SHA-256");
      final byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
      return HexFormat.of().formatHex(hash, 0, 4);
    } catch (final NoSuchAlgorithmException failure) {
      throw new IllegalStateException("SHA-256 algorithm is unavailable", failure);
    }
  }

  /**
   * Computes the common package prefix of a set of package names.
   *
   * @param packages the package names
   * @return the shared prefix, or an empty string if there is none
   */
  public static String commonPrefix(final Set<String> packages) {
    String prefix = null;
    for (final String pkg : packages) {
      prefix = prefix == null ? pkg : commonPrefix(prefix, pkg);
    }

    return prefix == null ? "" : prefix;
  }

  /**
   * Computes the common dotted package prefix of two package names.
   *
   * @param a the first package name
   * @param b the second package name
   * @return the shared prefix, or an empty string if there is none
   */
  public static String commonPrefix(final String a, final String b) {
    final String[] left = a.split("\\.");
    final String[] right = b.split("\\.");
    final int length = Math.min(left.length, right.length);
    int i = 0;
    while (i < length && left[i].equals(right[i])) {
      i++;
    }

    return String.join(".", Arrays.copyOf(left, i));
  }

  /**
   * Lower-cases the first character of a name.
   *
   * @param name the name to convert
   * @return the decapitalized name, or the input if it is null or empty
   */
  public static String decapitalize(final String name) {
    if (name == null || name.isEmpty()) {
      return name;
    }
    return Character.toLowerCase(name.charAt(0)) + name.substring(1);
  }

  /**
   * Returns the root types of a round filtered by element kind.
   *
   * @param roundEnv the current round environment
   * @param kinds    the accepted element kinds
   * @return the matching root types
   */
  public static List<TypeElement> rootTypes(final RoundEnvironment roundEnv, final ElementKind... kinds) {
    final Set<ElementKind> allowed = Set.of(kinds);
    final List<TypeElement> result = new ArrayList<>();
    for (final Element root : roundEnv.getRootElements()) {
      if (allowed.contains(root.getKind())) {
        result.add((TypeElement) root);
      }
    }

    return result;
  }

  /**
   * Returns all root and nested types discovered in a processing round,
   * filtered by element kind.
   *
   * @param roundEnv the current round environment
   * @param kinds    the accepted element kinds (defaults to class, interface,
   *                 record, and enum when empty)
   * @return the matching types in encounter order
   */
  public static List<TypeElement> allTypes(final RoundEnvironment roundEnv, final ElementKind... kinds) {
    final Set<ElementKind> allowed = kinds == null || kinds.length == 0
      ? Set.of(ElementKind.CLASS, ElementKind.INTERFACE, ElementKind.RECORD, ElementKind.ENUM)
      : Set.of(kinds);
    final List<TypeElement> result = new ArrayList<>();
    if (roundEnv == null) {
      return result;
    }
    final Set<? extends Element> roots = roundEnv.getRootElements();
    if (roots == null) {
      return result;
    }
    for (final Element root : roots) {
      collectNestedTypes(root, allowed, result);
    }
    return result;
  }

  private static void collectNestedTypes(
    final Element element,
    final Set<ElementKind> allowed,
    final List<TypeElement> out
  ) {
    if (!(element instanceof final TypeElement type)) {
      return;
    }
    if (allowed.contains(type.getKind())) {
      out.add(type);
    }
    final List<? extends Element> enclosed = type.getEnclosedElements();
    if (enclosed == null) {
      return;
    }
    for (final Element child : enclosed) {
      if (child instanceof TypeElement) {
        collectNestedTypes(child, allowed, out);
      }
    }
  }

  /**
   * Returns all root and nested types in the current round carrying the given
   * annotation directly or transitively via composed meta-annotations.
   *
   * @param processing the current annotation-processing context
   * @param annotation the annotation type to match transitively
   * @param kinds      accepted element kinds (defaults to class, interface,
   *                   record, and enum when empty)
   * @return matching types in encounter order
   */
  public static Set<TypeElement> typesWithAnnotation(
    final Processing processing,
    final Class<? extends Annotation> annotation,
    final ElementKind... kinds
  ) {
    final Set<TypeElement> result = new LinkedHashSet<>();
    if (processing == null || annotation == null) {
      return result;
    }
    for (final TypeElement type : allTypes(processing.round(), kinds)) {
      if (MergedAnnotations.from(processing, type).isPresent(annotation)) {
        result.add(type);
      }
    }
    return result;
  }

  /**
   * Returns all types annotated with the given annotation.
   *
   * @param roundEnv   the current round environment
   * @param annotation the annotation type to match
   * @param kind       the element kind the types must have
   * @param <A>        the annotation type
   * @return the matching types, in encounter order
   */
  public static <A extends Annotation> Set<TypeElement> annotatedTypes(
    final RoundEnvironment roundEnv,
    final Class<A> annotation,
    final ElementKind kind
  ) {
    return roundEnv.getElementsAnnotatedWith(annotation).stream()
      .filter(element -> element.getKind() == kind)
      .map(TypeElement.class::cast)
      .collect(Collectors.toCollection(LinkedHashSet::new));
  }

  /**
   * Returns all methods annotated with the given annotation.
   *
   * @param roundEnv   the current round environment
   * @param annotation the annotation type to match
   * @param <A>        the annotation type
   * @return the matching methods, in encounter order
   */
  public static <A extends Annotation> Set<ExecutableElement> annotatedMethods(
    final RoundEnvironment roundEnv,
    final Class<A> annotation
  ) {
    return roundEnv.getElementsAnnotatedWith(annotation).stream()
      .filter(element -> element.getKind() == ElementKind.METHOD)
      .map(ExecutableElement.class::cast)
      .collect(Collectors.toCollection(LinkedHashSet::new));
  }

  /**
   * Returns all constructors declared on a type.
   *
   * @param type the type to inspect
   * @return the declared constructors, in encounter order
   */
  public static List<ExecutableElement> constructors(final TypeElement type) {
    return type.getEnclosedElements()
      .stream()
      .filter(element -> element.getKind() == ElementKind.CONSTRUCTOR)
      .map(ExecutableElement.class::cast)
      .toList();
  }

  /**
   * Returns the sole constructor of a type.
   *
   * @param type the type to inspect
   * @return the single constructor, or {@code null} if the type has zero or
   * multiple constructors
   */
  public static ExecutableElement constructor(final TypeElement type) {
    final List<ExecutableElement> constructors = constructors(type);

    return constructors.size() == 1 ? constructors.getFirst() : null;
  }
}
