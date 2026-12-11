package cc.asylum.iridium.web.processor.route;

/**
 * The HTTP method and path declared by a controller mapping annotation.
 *
 * @param httpMethod the HTTP method name
 * @param path the route path relative to the controller prefix
 */
public record MethodMapping(String httpMethod, String path) {
}
