package cc.asylum.iridium.codegen.bean;

/**
 * Callback that contributes beans to a generated registrar.
 *
 * <p>Implementations are typically discovered with
 * {@link java.util.ServiceLoader} so framework modules can extend bean
 * generation without modifying the processor.
 */
public interface BeanContributor {

  /**
   * Adds registrations for this contributor's beans.
   *
   * @param registration the mutable registration context
   */
  void contribute(final BeanRegistration registration);
}
