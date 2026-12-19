package cc.asylum.iridium.codegen.bean;

/**
 * Compile-time specification of a bean pool dependency lookup.
 *
 * @param lookup lookup strategy name ({@code SINGLE}, {@code OPTIONAL}, or {@code ALL})
 * @param type fully qualified requested type name
 */
public record BeanDependencySpec(String lookup, String type) {
}
