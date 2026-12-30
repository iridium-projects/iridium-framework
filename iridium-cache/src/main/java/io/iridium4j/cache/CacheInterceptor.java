package io.iridium4j.cache;

import io.iridium4j.core.aop.InvocationContext;
import io.iridium4j.core.aop.MethodInterceptor;
import io.iridium4j.core.component.Component;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

/**
 * {@link MethodInterceptor} backing {@link Cacheable}.
 */
@Component
public final class CacheInterceptor implements MethodInterceptor {

  private final CacheBackend backend;

  /**
   * Creates a cache interceptor backed by {@code backend}.
   *
   * @param backend the active cache storage backend
   */
  public CacheInterceptor(final CacheBackend backend) {
    this.backend = Objects.requireNonNull(backend, "backend must not be null");
  }

  @Override
  public Object intercept(final InvocationContext context) throws Exception {
    final Cacheable cacheable = context.findAnnotation(Cacheable.class);
    if (cacheable == null) {
      return context.proceed();
    }

    final String cache = cacheable.cache();
    final String key = CacheKeys.resolve(cacheable.key(), context);
    final Optional<CacheEntry<Object>> hit = this.backend.get(cache, key);
    if (hit.isPresent()) {
      return hit.get().value();
    }

    final Object computed = context.proceed();
    final Instant expiresAt = cacheable.ttl() > 0 ? Instant.now().plusSeconds(cacheable.ttl()) : null;
    this.backend.put(new CacheEntry<>(cache, key, computed, expiresAt));
    return computed;
  }
}
