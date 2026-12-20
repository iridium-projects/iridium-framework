package cc.asylum.iridium.web.view;

/**
 * Thrown when a requested HTML view cannot be resolved from the classpath.
 */
public final class ViewNotFoundException extends RuntimeException {

  private final String viewName;

  /**
   * Creates an exception for a missing view.
   *
   * @param viewName the normalized view name
   * @param resourcePath the classpath resource path that was checked
   */
  public ViewNotFoundException(final String viewName, final String resourcePath) {
    super("View '" + viewName + "' not found at classpath resource '" + resourcePath + "'");
    this.viewName = viewName;
  }

  /**
   * @return the requested view name
   */
  public String viewName() {
    return viewName;
  }
}
