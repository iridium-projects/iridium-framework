package cc.asylum.iridium.web.view;

/**
 * Reference to an HTML view stored as {@code index.html} inside a named folder
 * under the view resources root (by default {@code views/<name>/index.html}).
 *
 * @param name the normalized view name (for example {@code "home"} or
 *     {@code "admin/dashboard"})
 */
public record View(String name) {

  /**
   * Validates and normalizes the view name.
   *
   * @param name the raw view name
   */
  public View {
    name = ViewPaths.normalize(name);
  }

  /**
   * Creates a view reference for the given view name.
   *
   * @param name the view name
   * @return the view reference
   */
  public static View of(final String name) {
    return new View(name);
  }

  /**
   * Returns the classpath resource path for this view under the default
   * {@value Views#DEFAULT_ROOT} folder.
   *
   * @return the classpath resource path
   */
  public String resourcePath() {
    return ViewPaths.resourcePath(Views.DEFAULT_ROOT, name);
  }
}
