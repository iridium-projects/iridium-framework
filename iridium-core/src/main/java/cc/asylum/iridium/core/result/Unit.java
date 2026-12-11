package cc.asylum.iridium.core.result;

/**
 * A value-less type used to represent the result of operations lacking a value.
 */
public record Unit() {

  /**
   * The shared {@code Unit} instance.
   */
  public static final Unit INSTANCE = new Unit();
}
