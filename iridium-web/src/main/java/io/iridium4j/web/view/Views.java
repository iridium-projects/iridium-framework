package io.iridium4j.web.view;

import io.iridium4j.core.bean.BeanPool;
import io.iridium4j.core.component.Component;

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

  /**
   * Returns an unmodifiable set of all discovered view names.
   *
   * @return the discovered view names
   */
  public Set<String> names() {
    return Collections.unmodifiableSet(cache.keySet());
  }

  /**
   * Reports whether a view with the given name exists in this registry.
   *
   * @param name the view name
   * @return {@code true} when the view is present
   */
  public boolean exists(final String name) {
    return cache.containsKey(ViewPaths.normalize(name));
  }

  /**
   * Resolves a {@link View} reference after verifying that the view exists.
   *
   * @param name the view name
   * @return the resolved view reference
   * @throws ViewNotFoundException if no view exists with the given name
   */
  public View get(final String name) {
    final View view = View.of(name);
    loadBytes(view);
    return view;
  }

  /**
   * Looks up a view's UTF-8 HTML content by name.
   *
   * @param name the view name
   * @return the view's HTML content, or empty when not found
   */
  public Optional<String> find(final String name) {
    return findBytes(name).map(bytes -> new String(bytes, StandardCharsets.UTF_8));
  }

  /**
   * Loads a view's UTF-8 HTML content by name.
   *
   * @param name the view name
   * @return the view's HTML content
   * @throws ViewNotFoundException if no view exists with the given name
   */
  public String load(final String name) {
    return new String(loadBytes(name), StandardCharsets.UTF_8);
  }

  /**
   * Loads a view's UTF-8 HTML content.
   *
   * @param view the view reference
   * @return the view's HTML content
   * @throws ViewNotFoundException if the view does not exist in this registry
   */
  public String load(final View view) {
    return load(Objects.requireNonNull(view, "view").name());
  }

  /**
   * Looks up a view's raw HTML bytes by name.
   *
   * @param name the view name
   * @return the view's raw bytes, or empty when not found
   */
  public Optional<byte[]> findBytes(final String name) {
    return Optional.ofNullable(cache.get(ViewPaths.normalize(name)));
  }

  /**
   * Loads a view's raw HTML bytes by name.
   *
   * @param name the view name
   * @return the view's raw bytes
   * @throws ViewNotFoundException if no view exists with the given name
   */
  public byte[] loadBytes(final String name) {
    final String normalized = ViewPaths.normalize(name);
    final byte[] bytes = cache.get(normalized);
    if (bytes == null) {
      throw new ViewNotFoundException(normalized, ViewPaths.resourcePath(root, normalized));
    }
    return bytes;
  }

  /**
   * Loads a view's raw HTML bytes.
   *
   * @param view the view reference
   * @return the view's raw bytes
   * @throws ViewNotFoundException if the view does not exist in this registry
   */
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
