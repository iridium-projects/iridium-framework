package cc.asylum.iridium.web.processor.binding.convert;

/**
 * Describes a static parse method used to convert a raw string value.
 *
 * @param owner the class declaring the parse method
 * @param method the parse method name
 */
public record ParsedConversion(Class<?> owner, String method) {
}
