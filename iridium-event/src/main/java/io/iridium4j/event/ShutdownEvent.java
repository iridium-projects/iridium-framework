package io.iridium4j.event;

/**
 * Event published synchronously when the application is shutting down.
 *
 * <p>Subscribers run in ascending {@link Subscribe#priority()} order before
 * the {@link EventBus} drains and stops its worker threads.
 */
@Event
public record ShutdownEvent() {
}
