package io.iridium4j.cache;

import java.time.Instant;
import java.util.Objects;

/**
 * Immutable entry stored in a {@link CacheBackend}.
 *
 * @param cache     the cache name
 * @param key       the entry key
 * @param value     the cached value (may be {@code null})
 * @param expiresAt expiration instant, or {@code null} when the entry does not expire
 * @param <T>       the cached value type
 */
public record CacheEntry<T>(String cache, String key, T value, Instant expiresAt) {

  /**
   * Validates that {@code cache} and {@code key} are non-null.
   */
  public CacheEntry {
    Objects.requireNonNull(cache, "cache must not be null");
    Objects.requireNonNull(key, "key must not be null");
  }

  /**
   * Reports whether this entry has expired at {@code now}.
   *
   * @param now the current instant
   * @return {@code true} if {@code expiresAt} is non-null and not after {@code now}
   */
  public boolean isExpired(final Instant now) {
    return this.expiresAt != null && !this.expiresAt.isAfter(now);
  }
}
