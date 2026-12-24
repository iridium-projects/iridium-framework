package cc.asylum.iridium.core.bean;

/**
 * Immutable metadata describing a bean registered in a {@link BeanPool}.
 *
 * @param name the registered bean name
 * @param type the declared bean type
 * @param instantiated whether the bean has already been instantiated
 */
public record BeanDefinition(String name, Class<?> type, boolean instantiated) {

  /**
   * Returns whether this bean's declared type is assignable to {@code target}.
   *
   * @param target the target class or interface
   * @return {@code true} when {@code target.isAssignableFrom(type)}
   */
  public boolean isAssignableTo(final Class<?> target) {
    return target.isAssignableFrom(type);
  }
}
