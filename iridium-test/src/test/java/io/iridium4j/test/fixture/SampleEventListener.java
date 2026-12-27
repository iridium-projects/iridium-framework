package io.iridium4j.test.fixture;

import io.iridium4j.core.component.Component;
import io.iridium4j.event.Subscribe;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

@Component
public final class SampleEventListener {

  private final List<SampleEvent> seen = new CopyOnWriteArrayList<>();

  @Subscribe
  public void onSample(final SampleEvent event) {
    this.seen.add(event);
  }

  public List<SampleEvent> seen() {
    return List.copyOf(this.seen);
  }
}
