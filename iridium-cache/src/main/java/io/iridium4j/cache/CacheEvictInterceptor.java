package io.iridium4j.cache;

import io.iridium4j.core.aop.InvocationContext;
import io.iridium4j.core.aop.MethodInterceptor;
import io.iridium4j.core.component.Component;

import java.util.Objects;

/**
 * {@link MethodInterceptor} backing {@link CacheEvict}.
 */
@Component
public final class CacheEvictInterceptor implements MethodInterceptor {

  private final CacheBackend backend;

  /**
   * Creates a cache eviction interceptor backed by {@code backend}.
   *
   * @param backend the active cache storage backend
   */
  public CacheEvictInterceptor(final CacheBackend backend) {
    this.backend = Objects.requireNonNull(backend, "backend must not be null");
  }

  @Override
  public Object intercept(final InvocationContext context) throws Exception {
    final CacheEvict evict = context.findAnnotation(CacheEvict.class);
    if (evict == null) {
      return context.proceed();
    }

    final Object result = context.proceed();
    if (evict.allEntries()) {
      this.backend.clear(evict.cache());
    } else {
      final String key = CacheKeys.resolve(evict.key(), context);
      this.backend.evict(evict.cache(), key);
    }
    return result;
  }
}
