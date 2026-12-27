package io.iridium4j.test.fixture;

import io.iridium4j.event.Event;

@Event
public record SampleEvent(String message) {
}
