package io.iridium4j.cache;

import io.iridium4j.codegen.test.CompilationResult;
import io.iridium4j.codegen.test.CompilationTester;
import io.iridium4j.codegen.test.SourceFile;
import io.iridium4j.core.bean.BeanPool;
import io.iridium4j.core.bean.BeanRegistrar;
import io.iridium4j.core.processor.bean.BeanProcessor;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class CacheIntegrationTest {

  @Test
  void cachesEvictsSupportsComposedMetaAnnotationAndAllowsOverridingBackend() throws Exception {
    try (final CompilationResult result = CompilationTester.compile(
      new BeanProcessor(),
      SourceFile.of("app.UserCache", """
        package app;
        import io.iridium4j.cache.Cacheable;
        import java.lang.annotation.*;
        @Target({ElementType.METHOD, ElementType.TYPE})
        @Retention(RetentionPolicy.RUNTIME)
        @Cacheable(cache = "users", key = "user:{id}", ttl = 60)
        public @interface UserCache {}
        """),
      SourceFile.of("app.UserRepository", """
        package app;
        import io.iridium4j.cache.CacheEvict;
        import io.iridium4j.cache.Cacheable;
        import io.iridium4j.core.component.Component;
        import java.util.concurrent.atomic.AtomicInteger;
        @Component
        public class UserRepository {
          public final AtomicInteger calls = new AtomicInteger();

          @UserCache
          public String findUser(final String id) {
            return "user-" + id + "#" + this.calls.incrementAndGet();
          }

          @CacheEvict(cache = "users", key = "user:{id}")
          public void evictUser(final String id) {
          }

          @CacheEvict(cache = "users", allEntries = true)
          public void clearAll() {
          }

          @Cacheable(cache = "items")
          public String findItem(final String tenant, final int code) {
            return tenant + "-" + code + "#" + this.calls.incrementAndGet();
          }
        }
        """)
    )) {
      result.assertSucceeded();
      final List<BeanRegistrar> compiledRegistrars = result.loadServices(BeanRegistrar.class);
      assertEquals(1, compiledRegistrars.size());

      // Run with default InMemoryCacheBackend loaded from iridium-cache's own BeanRegistrar!
      final BeanPool pool = BeanPool.create();
      pool.loadRegistrars(CacheBackend.class.getClassLoader());
      compiledRegistrars.getFirst().register(pool);
      pool.ready();

      assertInstanceOf(InMemoryCacheBackend.class, pool.get(CacheBackend.class));

      final Class<?> repoClass = result.loadClass("app.UserRepository");
      final Object repo = pool.get(repoClass);
      final AtomicInteger calls = (AtomicInteger) repoClass.getField("calls").get(repo);

      // Composed @UserCache with {id} key interpolation
      assertEquals("user-42#1", repoClass.getMethod("findUser", String.class).invoke(repo, "42"));
      assertEquals("user-42#1", repoClass.getMethod("findUser", String.class).invoke(repo, "42"));
      assertEquals(1, calls.get());

      // Single-key eviction via @CacheEvict
      repoClass.getMethod("evictUser", String.class).invoke(repo, "42");
      assertEquals("user-42#2", repoClass.getMethod("findUser", String.class).invoke(repo, "42"));
      assertEquals(2, calls.get());

      // allEntries = true eviction
      repoClass.getMethod("clearAll").invoke(repo);
      assertEquals("user-42#3", repoClass.getMethod("findUser", String.class).invoke(repo, "42"));

      // Default argument-joined key
      assertEquals("acme-7#4", repoClass.getMethod("findItem", String.class, int.class).invoke(repo, "acme", 7));
      assertEquals("acme-7#4", repoClass.getMethod("findItem", String.class, int.class).invoke(repo, "acme", 7));
      assertEquals(4, calls.get());
    }
  }

  @Test
  void customCacheBackendComponentShadowsDefaultInMemoryBackend() throws Exception {
    try (final CompilationResult result = CompilationTester.compile(
      new BeanProcessor(),
      SourceFile.of("app.CustomCacheBackend", """
        package app;
        import io.iridium4j.cache.CacheBackend;
        import io.iridium4j.cache.CacheEntry;
        import io.iridium4j.core.component.Component;
        import java.util.Optional;
        import java.util.concurrent.atomic.AtomicInteger;
        @Component
        public class CustomCacheBackend implements CacheBackend {
          public final AtomicInteger puts = new AtomicInteger();
          @Override
          public <T> Optional<CacheEntry<T>> get(final String cache, final String key) {
            return Optional.empty();
          }
          @Override
          public <T> void put(final CacheEntry<T> entry) {
            this.puts.incrementAndGet();
          }
          @Override
          public void evict(final String cache, final String key) {}
          @Override
          public void clear(final String cache) {}
        }
        """),
      SourceFile.of("app.CachedService", """
        package app;
        import io.iridium4j.cache.Cacheable;
        import io.iridium4j.core.component.Component;
        @Component
        public class CachedService {
          @Cacheable(cache = "demo", key = "{k}")
          public String compute(final String k) { return "v:" + k; }
        }
        """)
    )) {
      result.assertSucceeded();
      final BeanPool pool = BeanPool.create();
      pool.loadRegistrars(CacheBackend.class.getClassLoader());
      result.loadServices(BeanRegistrar.class).forEach(r -> r.register(pool));
      pool.ready();

      final Class<?> customClass = result.loadClass("app.CustomCacheBackend");
      final CacheBackend activeBackend = pool.get(CacheBackend.class);
      assertTrue(customClass.isInstance(activeBackend), "Expected CustomCacheBackend to shadow InMemoryCacheBackend");

      final Class<?> serviceClass = result.loadClass("app.CachedService");
      final Object service = pool.get(serviceClass);
      assertEquals("v:a", serviceClass.getMethod("compute", String.class).invoke(service, "a"));
      final AtomicInteger puts = (AtomicInteger) customClass.getField("puts").get(activeBackend);
      assertEquals(1, puts.get());
    }
  }

  @Test
  void inMemoryCacheBackendExpiresEntriesBasedOnTtl() {
    final InMemoryCacheBackend backend = new InMemoryCacheBackend();
    backend.put(new CacheEntry<>("c", "expired", "old", Instant.now().minusSeconds(1)));
    backend.put(new CacheEntry<>("c", "fresh", "new", Instant.now().plusSeconds(60)));

    assertEquals(Optional.empty(), backend.get("c", "expired"));
    assertEquals("new", backend.get("c", "fresh").orElseThrow().value());
  }
}
