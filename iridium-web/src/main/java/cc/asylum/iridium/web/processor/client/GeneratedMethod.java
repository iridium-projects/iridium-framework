package cc.asylum.iridium.web.processor.client;

import cc.asylum.forgery.member.MethodBuilder;

import java.util.function.Consumer;

/**
 * A generated client method described by its name and builder customization.
 *
 * @param name the generated method name
 * @param configure callback that configures the method builder
 */
public record GeneratedMethod(String name, Consumer<MethodBuilder> configure) {
}
