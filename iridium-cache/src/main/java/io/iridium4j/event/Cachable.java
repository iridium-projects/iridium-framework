package io.iridium4j.event;

/**
 * Marks a declaration whose result is cached under a named cache and key.
 */
public @interface Cachable {

  /**
   * Time-to-live for cached entries in seconds; a negative value indicates no
   * explicit expiration.
   *
   * @return the time-to-live in seconds, defaulting to {@code -1}
   */
  int ttl() default -1;

  /**
   * Key identifying the entry within the target cache.
   *
   * @return the cache entry key
   */
  String key();

  /**
   * Name of the cache backing this entry.
   *
   * @return the cache name
   */
  String cache();

}
