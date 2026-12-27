package io.iridium4j.test.fixture;

import io.iridium4j.config.ConfigurationProperties;
import io.iridium4j.config.Default;

@ConfigurationProperties("sample")
public final class SampleConfig {

  private final String greeting;

  public SampleConfig(@Default("hello") final String greeting) {
    this.greeting = greeting;
  }

  public String greeting() {
    return this.greeting;
  }
}
