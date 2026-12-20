package cc.asylum.iridium.web.view;

import cc.asylum.iridium.core.bean.BeanPool;
import cc.asylum.iridium.core.component.Component;

import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Pre-cached registry of HTML views discovered from classpath resources at
 * startup.
 *
 * <p>Each view is an {@code index.html} file inside a folder under the views
 * root (by default {@code views/<name>/index.html}).
 */
@Component
public final class Views {

  /** Default classpath folder scanned for views. */
  public static final String DEFAULT_ROOT = "views";

  private String root;
  private Map<String, byte[]> cache;

  /**
   * Scans and pre-caches all views under {@value #DEFAULT_ROOT}.
   */
  public Views() {
    this.root = DEFAULT_ROOT;
    this.cache = ViewScanner.scan(DEFAULT_ROOT, null);
  }

  /**
   * Creates a view registry for a custom classpath root folder.
   *
   * @param root the classpath root folder
   * @return the populated view registry
   */
  public static Views of(final String root) {
    return of(root, null);
  }

  /**
   * Creates a view registry for a custom classpath root folder and class loader.
   *
   * @param root the classpath root folder
   * @param classLoader the class loader to scan, or {@code null} for default
   * @return the populated view registry
   */
  public static Views of(final String root, final ClassLoader classLoader) {
    final Views views = new Views();
    views.root = ViewPaths.normalize(root);
    views.cache = ViewScanner.scan(views.root, classLoader);
    return views;
  }

  /**
   * Returns the {@link Views} bean from {@link BeanPool} when present, or a
   * shared default instance otherwise.
   *
   * @return the active view registry
   */
  public static Views current() {
    return BeanPool.instance().find(Views.class).orElseGet(Default::instance);
  }

  public Set<String> names() {
    return Collections.unmodifiableSet(cache.keySet());
  }

  public boolean exists(final String name) {
    return cache.containsKey(ViewPaths.normalize(name));
  }

  public View get(final String name) {
    final View view = View.of(name);
    loadBytes(view);
    return view;
  }

  public Optional<String> find(final String name) {
    return findBytes(name).map(bytes -> new String(bytes, StandardCharsets.UTF_8));
  }

  public String load(final String name) {
    return new String(loadBytes(name), StandardCharsets.UTF_8);
  }

  public String load(final View view) {
    return load(Objects.requireNonNull(view, "view").name());
  }

  public Optional<byte[]> findBytes(final String name) {
    return Optional.ofNullable(cache.get(ViewPaths.normalize(name)));
  }

  public byte[] loadBytes(final String name) {
    final String normalized = ViewPaths.normalize(name);
    final byte[] bytes = cache.get(normalized);
    if (bytes == null) {
      throw new ViewNotFoundException(normalized, ViewPaths.resourcePath(root, normalized));
    }
    return bytes;
  }

  public byte[] loadBytes(final View view) {
    return loadBytes(Objects.requireNonNull(view, "view").name());
  }

  private static final class Default {
    private static final Views INSTANCE = new Views();

    private static Views instance() {
      return INSTANCE;
    }
  }
}
