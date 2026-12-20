package cc.asylum.iridium.log;

import cc.asylum.iridium.config.ConfigurationProperties;
import cc.asylum.iridium.validation.annotation.Nullable;

import java.util.Map;

/**
 * Configuration properties for log levels under {@code iridium.log}.
 *
 * <p>Example {@code application.yaml}:
 * <pre>{@code
 * iridium:
 *   log:
 *     root: INFO
 *     level:
 *       cc.asylum.iridium: DEBUG
 *       com.example.app: TRACE
 * }</pre>
 *
 * <p>A {@code root} entry inside {@code iridium.log.level} is also supported.
 *
 * @param root optional root log level
 * @param level per-logger log levels (supports dotted logger names and {@code root})
 */
@ConfigurationProperties("iridium.log")
public record LogConfig(
    @Nullable String root,
    Map<String, String> level) {
}
