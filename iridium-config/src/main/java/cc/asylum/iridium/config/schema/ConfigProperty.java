package cc.asylum.iridium.config.schema;

import java.util.List;

/**
 * Describes a single configuration property or collection entry declared via
 * {@code @ConfigurationProperties} or {@code @Value}.
 *
 * @param key dotted key path, or relative suffix when {@code indexedPrefix} is non-null
 * @param owner declaring class and parameter/component (e.g. {@code FooConfig#port})
 * @param sourceKind whether declared via {@code @ConfigurationProperties} or {@code @Value}
 * @param valueType expected value type
 * @param itemType scalar element/value type for {@code LIST}, {@code SET}, or {@code MAP}, or {@code null}
 * @param required whether absence is an error (when conditional prefixes are satisfied)
 * @param defaultValue declared fallback value, or {@code null}
 * @param nullable whether annotated with {@code @Nullable}
 * @param optional whether wrapped in {@code Optional<T>}
 * @param enumValues valid enum constant names when {@code valueType} or {@code itemType} is {@code ENUM}
 * @param conditionalPrefixes parent {@code @Nullable} nested prefixes that must all be present before checking
 * @param indexedPrefix when non-null, this property belongs to each {@code indexedPrefix[i]} entry
 */
public record ConfigProperty(
    String key,
    String owner,
    ConfigSourceKind sourceKind,
    ConfigValueType valueType,
    ConfigValueType itemType,
    boolean required,
    String defaultValue,
    boolean nullable,
    boolean optional,
    List<String> enumValues,
    List<String> conditionalPrefixes,
    String indexedPrefix
) {
  /**
   * Normalizes list fields to immutable lists.
   */
  public ConfigProperty {
    enumValues = enumValues == null ? List.of() : List.copyOf(enumValues);
    conditionalPrefixes = conditionalPrefixes == null ? List.of() : List.copyOf(conditionalPrefixes);
  }
}
