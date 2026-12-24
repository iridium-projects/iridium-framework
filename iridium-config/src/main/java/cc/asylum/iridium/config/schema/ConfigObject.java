package cc.asylum.iridium.config.schema;

import java.util.List;

/**
 * Describes a root {@code @ConfigurationProperties} object or nested
 * configuration object prefix.
 *
 * @param prefix dotted key prefix
 * @param owner declaring class or parameter/component
 * @param required {@code true} for non-{@code @Nullable} nested objects where {@code Config.present(prefix)} is required
 * @param root {@code true} for top-level {@code @ConfigurationProperties} types
 * @param conditionalPrefixes parent {@code @Nullable} prefixes that must be present before checking
 */
public record ConfigObject(
    String prefix,
    String owner,
    boolean required,
    boolean root,
    List<String> conditionalPrefixes
) {
  /**
   * Normalizes list fields to immutable lists.
   */
  public ConfigObject {
    conditionalPrefixes = conditionalPrefixes == null ? List.of() : List.copyOf(conditionalPrefixes);
  }
}
