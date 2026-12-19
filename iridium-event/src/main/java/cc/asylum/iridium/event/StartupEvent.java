package cc.asylum.iridium.event;

/**
 * Event published synchronously when the application has started and routes
 * have been registered.
 */
@Event
public record StartupEvent() {
}
