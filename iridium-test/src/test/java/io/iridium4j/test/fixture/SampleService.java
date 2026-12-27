package io.iridium4j.test.fixture;

import io.iridium4j.core.component.Component;
import io.iridium4j.event.EventBus;

@Component
public class SampleService {

  private final SampleConfig config;
  private final SampleRepository repository;
  private final EventBus eventBus;

  public SampleService(
      final SampleConfig config,
      final SampleRepository repository,
      final EventBus eventBus
  ) {
    this.config = config;
    this.repository = repository;
    this.eventBus = eventBus;
  }

  public String greet(final String name) {
    final String message = this.config.greeting() + ", " + name + this.repository.suffix();
    this.eventBus.publish(new SampleEvent(message));
    return message;
  }
}
