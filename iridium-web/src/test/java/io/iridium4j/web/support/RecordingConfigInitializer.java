package io.iridium4j.web.support;

import io.iridium4j.core.config.ConfigInitializer;

public final class RecordingConfigInitializer implements ConfigInitializer {

  public static volatile String[] seen;

  @Override
  public void prepare(final String[] args) {
    seen = args;
  }
}
