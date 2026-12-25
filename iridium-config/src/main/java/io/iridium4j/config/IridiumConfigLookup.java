package io.iridium4j.config;

import io.iridium4j.codegen.ServiceProvider;
import io.iridium4j.core.annotation.Internal;
import io.iridium4j.core.config.ConfigLookup;

/**
 * {@link ConfigLookup} implementation backed by {@link Config}.
 */
@Internal
@ServiceProvider
public final class IridiumConfigLookup implements ConfigLookup {

  @Override
  public String string(final String key, final String fallback) {
    return Config.string(key, fallback).unwrap();
  }

  @Override
  public int integer(final String key, final int fallback) {
    return Config.integer(key, fallback).unwrap();
  }

  @Override
  public boolean bool(final String key, final boolean fallback) {
    return Config.bool(key, fallback).unwrap();
  }
}
