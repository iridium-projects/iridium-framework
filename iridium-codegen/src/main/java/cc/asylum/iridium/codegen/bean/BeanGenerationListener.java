package cc.asylum.iridium.codegen.bean;

/**
 * Compile-time listener notified after {@code BeanProcessor} writes a generated
 * bean registrar.
 *
 * <p>Implementations are discovered via {@link java.util.ServiceLoader} on the
 * annotation processor classpath, allowing external tooling (such as bean-graph
 * or IDE analyzers) to consume compile-time bean metadata without being
 * compiled into runtime artifacts.
 */
public interface BeanGenerationListener {

  /**
   * Called once all processing rounds have completed and the registrar has been
   * written.
   *
   * @param context the immutable generation context
   */
  void onGenerated(final BeanGenerationContext context);
}
