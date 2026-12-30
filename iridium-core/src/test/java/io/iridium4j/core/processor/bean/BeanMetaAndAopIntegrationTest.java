package io.iridium4j.core.processor.bean;

import io.iridium4j.codegen.test.CompilationResult;
import io.iridium4j.codegen.test.CompilationTester;
import io.iridium4j.codegen.test.SourceFile;
import io.iridium4j.core.bean.BeanPool;
import io.iridium4j.core.bean.BeanRegistrar;
import io.iridium4j.core.config.ConfigLookup;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class BeanMetaAndAopIntegrationTest {

  @Test
  void supportsMultiHopMetaAnnotationsAliasForDefaultBeanAndConditions() throws Exception {
    try (final CompilationResult result = CompilationTester.compile(
      new BeanProcessor(),
      SourceFile.of("app.DomainComponent", """
        package app;
        import io.iridium4j.codegen.AliasFor;
        import io.iridium4j.codegen.Register;
        import io.iridium4j.core.component.Component;
        import java.lang.annotation.*;
        @Target({ElementType.TYPE, ElementType.ANNOTATION_TYPE})
        @Retention(RetentionPolicy.RUNTIME)
        @Component
        public @interface DomainComponent {
          @AliasFor(annotation = Register.class, attribute = "value")
          String name() default "";
        }
        """),
      SourceFile.of("app.BillingComponent", """
        package app;
        import io.iridium4j.codegen.AliasFor;
        import java.lang.annotation.*;
        @Target(ElementType.TYPE)
        @Retention(RetentionPolicy.RUNTIME)
        @DomainComponent
        public @interface BillingComponent {
          @AliasFor(annotation = DomainComponent.class, attribute = "name")
          String value() default "";
        }
        """),
      SourceFile.of("app.Storage", """
        package app;
        public interface Storage {
          String kind();
        }
        """),
      SourceFile.of("app.DefaultStorage", """
        package app;
        import io.iridium4j.core.component.Component;
        import io.iridium4j.core.component.DefaultBean;
        @Component
        @DefaultBean
        public class DefaultStorage implements Storage {
          @Override
          public String kind() { return "default"; }
        }
        """),
      SourceFile.of("app.CustomStorage", """
        package app;
        import io.iridium4j.core.condition.RequiresProperty;
        @BillingComponent("billingStorage")
        @RequiresProperty(name = "app.storage.custom", havingValue = "true")
        public class CustomStorage implements Storage {
          @Override
          public String kind() { return "custom"; }
        }
        """),
      SourceFile.of("app.DependentService", """
        package app;
        import io.iridium4j.core.component.Component;
        import io.iridium4j.core.condition.RequiresBean;
        @Component
        @RequiresBean(CustomStorage.class)
        public class DependentService {
          private final Storage storage;
          public DependentService(final Storage storage) { this.storage = storage; }
          public String activeKind() { return this.storage.kind(); }
        }
        """),
      SourceFile.of("app.FallbackHelper", """
        package app;
        import io.iridium4j.core.component.Component;
        import io.iridium4j.core.condition.RequiresMissingBean;
        @Component
        @RequiresMissingBean(CustomStorage.class)
        public class FallbackHelper {
          public String label() { return "fallback-only"; }
        }
        """)
    )) {
      result.assertSucceeded();
      final List<BeanRegistrar> registrars = result.loadServices(BeanRegistrar.class);
      assertEquals(1, registrars.size());
      final BeanRegistrar registrar = registrars.getFirst();

      final Class<?> storageClass = result.loadClass("app.Storage");
      final Class<?> dependentClass = result.loadClass("app.DependentService");
      final Class<?> fallbackClass = result.loadClass("app.FallbackHelper");

      // Case 1: app.storage.custom not set -> DefaultStorage + FallbackHelper active; CustomStorage + DependentService inactive
      final BeanPool pool1 = BeanPool.create();
      registrar.register(pool1);
      pool1.ready();

      final Object storage1 = pool1.get(storageClass);
      assertEquals("default", storageClass.getMethod("kind").invoke(storage1));
      assertTrue(pool1.find(dependentClass).isEmpty());
      assertTrue(pool1.find(fallbackClass).isPresent());
      assertNull(pool1.get("billingStorage"));

      // Case 2: app.storage.custom=true -> CustomStorage shadows DefaultStorage, DependentService active, FallbackHelper inactive
      TestConfigLookup.install(Map.of("app.storage.custom", "true"));
      try {
        final BeanPool pool2 = BeanPool.create();
        registrar.register(pool2);
        pool2.ready();

        final Object storage2 = pool2.get(storageClass);
        assertEquals("custom", storageClass.getMethod("kind").invoke(storage2));
        assertNotNull(pool2.get("billingStorage"));
        final Object dep2 = pool2.get(dependentClass);
        assertEquals("custom", dependentClass.getMethod("activeKind").invoke(dep2));
        assertTrue(pool2.find(fallbackClass).isEmpty());
      } finally {
        TestConfigLookup.clear();
      }
    }
  }

  @Test
  void generatesCompileTimeAopProxyForExplicitAndDynamicBindings() throws Exception {
    try (final CompilationResult result = CompilationTester.compile(
      new BeanProcessor(),
      SourceFile.of("app.Trace", """
        package app;
        import io.iridium4j.core.aop.InterceptorBinding;
        import java.lang.annotation.*;
        @Target({ElementType.TYPE, ElementType.METHOD, ElementType.ANNOTATION_TYPE})
        @Retention(RetentionPolicy.RUNTIME)
        @InterceptorBinding(TraceInterceptor.class)
        public @interface Trace {
          String tag() default "traced";
        }
        """),
      SourceFile.of("app.Audit", """
        package app;
        import io.iridium4j.core.aop.InterceptorBinding;
        import java.lang.annotation.*;
        @Target({ElementType.TYPE, ElementType.METHOD})
        @Retention(RetentionPolicy.RUNTIME)
        @InterceptorBinding
        public @interface Audit {}
        """),
      SourceFile.of("app.TraceInterceptor", """
        package app;
        import io.iridium4j.core.aop.InvocationContext;
        import io.iridium4j.core.aop.MethodInterceptor;
        import io.iridium4j.core.component.Component;
        @Component
        public class TraceInterceptor implements MethodInterceptor {
          @Override
          public Object intercept(final InvocationContext context) throws Exception {
            final Trace trace = context.findAnnotation(Trace.class);
            final Object res = context.proceed();
            return res instanceof String s ? "[" + trace.tag() + ":" + s + "]" : res;
          }
        }
        """),
      SourceFile.of("app.AuditInterceptor", """
        package app;
        import io.iridium4j.core.aop.Interceptor;
        import io.iridium4j.core.aop.InvocationContext;
        import io.iridium4j.core.aop.MethodInterceptor;
        import java.util.ArrayList;
        import java.util.List;
        @Interceptor(value = Audit.class, priority = 10)
        public class AuditInterceptor implements MethodInterceptor {
          public final List<String> events = new ArrayList<>();
          @Override
          public Object intercept(final InvocationContext context) throws Exception {
            this.events.add(context.method().name() + ":" + context.parameterNames());
            return context.proceed();
          }
        }
        """),
      SourceFile.of("app.Greeter", """
        package app;
        import io.iridium4j.core.component.Component;
        import java.io.IOException;
        @Component
        public class Greeter {
          private final String prefix;
          public Greeter() { this.prefix = "hi"; }

          @Trace(tag = "v1")
          @Audit
          public String greet(final String name) {
            return this.prefix + " " + name;
          }

          @Audit
          public void ping(final int count) {
          }

          @Audit
          public String checked(final boolean fail) throws IOException {
            if (fail) {
              throw new IOException("boom");
            }
            return "ok";
          }
        }
        """)
    )) {
      result.assertSucceeded();
      final String proxySource = result.readGeneratedSourceByName("Greeter_Intercepted");
      assertTrue(proxySource.contains("extends Greeter"), proxySource);
      assertTrue(proxySource.contains("package app.gen.aop;"), proxySource);

      final List<BeanRegistrar> registrars = result.loadServices(BeanRegistrar.class);
      final BeanPool pool = BeanPool.create();
      registrars.getFirst().register(pool);
      pool.ready();

      final Class<?> greeterClass = result.loadClass("app.Greeter");
      final Class<?> auditClass = result.loadClass("app.AuditInterceptor");
      final Object greeter = pool.get(greeterClass);
      final Object audit = pool.get(auditClass);

      assertEquals("[v1:hi world]", greeterClass.getMethod("greet", String.class).invoke(greeter, "world"));
      greeterClass.getMethod("ping", int.class).invoke(greeter, 3);
      assertEquals("ok", greeterClass.getMethod("checked", boolean.class).invoke(greeter, false));

      final Method checkedMethod = greeterClass.getMethod("checked", boolean.class);
      final var ex = assertThrows(java.lang.reflect.InvocationTargetException.class, () -> checkedMethod.invoke(greeter, true));
      assertEquals("boom", ex.getCause().getMessage());

      @SuppressWarnings("unchecked")
      final List<String> events = (List<String>) auditClass.getField("events").get(audit);
      assertEquals(4, events.size());
      assertTrue(events.getFirst().startsWith("greet:[name]"), events.toString());
    }
  }

  @Test
  void rejectsFinalClassAndFinalPrivateStaticInterceptedMethods() {
    try (final CompilationResult result = CompilationTester.compile(
      new BeanProcessor(),
      SourceFile.of("app.Tracked", """
        package app;
        import io.iridium4j.core.aop.InterceptorBinding;
        import java.lang.annotation.*;
        @Target({ElementType.TYPE, ElementType.METHOD})
        @Retention(RetentionPolicy.RUNTIME)
        @InterceptorBinding
        public @interface Tracked {}
        """),
      SourceFile.of("app.FinalBean", """
        package app;
        import io.iridium4j.core.component.Component;
        @Component
        public final class FinalBean {
          @Tracked
          public String work() { return "nope"; }
        }
        """),
      SourceFile.of("app.BadMethodsBean", """
        package app;
        import io.iridium4j.core.component.Component;
        @Component
        public class BadMethodsBean {
          @Tracked
          public final String finalMethod() { return "nope"; }
          @Tracked
          private String privateMethod() { return "nope"; }
          @Tracked
          public static String staticMethod() { return "nope"; }
        }
        """)
    )) {
      result.assertFailed();
      result.assertErrorContaining("must not be final or a record");
      result.assertErrorContaining("finalMethod");
      result.assertErrorContaining("privateMethod");
      result.assertErrorContaining("staticMethod");
    }
  }

  @Test
  void beanPoolDefaultBeanShadowingAndSameNameOverrideWorkRegardlessOfOrder() {
    final BeanPool pool1 = BeanPool.create();
    pool1.registerDefault("svc", String.class, () -> "default");
    pool1.register("svc", String.class, () -> "override");
    pool1.ready();
    assertEquals("override", pool1.get(String.class));
    assertEquals(List.of("override"), pool1.all(String.class));

    final BeanPool pool2 = BeanPool.create();
    pool2.register("svc", String.class, () -> "override");
    pool2.registerDefault("svc", String.class, () -> "default");
    pool2.ready();
    assertEquals("override", pool2.get(String.class));
    assertEquals(1, pool2.allDefinitions(String.class).size());

    final BeanPool pool3 = BeanPool.create();
    pool3.registerDefault("defaultSvc", String.class, () -> "default");
    pool3.register("customSvc", String.class, () -> "custom");
    assertEquals(1, pool3.allDefinitions(String.class).size());
    assertTrue(pool3.findDefinition(String.class).isPresent());
    assertEquals("customSvc", pool3.findDefinition(String.class).get().name());
    pool3.ready();
    assertEquals("custom", pool3.get(String.class));
    assertEquals(List.of("custom"), pool3.all(String.class));
  }

  @Test
  void configLookupResolvesPlaceholdersWithDefaultsAndErrorsOnMissingRequired() {
    TestConfigLookup.install(Map.of("host", "api.local", "blankKey", "   "));
    try {
      assertEquals("https://api.local:8080/v1", ConfigLookup.resolvePlaceholders(null, "https://${host}:${port:8080}/v1"));
      assertEquals("/fallback", ConfigLookup.resolvePlaceholders(null, "${blankKey:/fallback}"));
      assertThrows(IllegalStateException.class, () -> ConfigLookup.resolvePlaceholders(null, "${missingKey}"));
      assertFalse(ConfigLookup.findValue(null, "missingKey").isPresent());
    } finally {
      TestConfigLookup.clear();
    }
  }

  /**
   * Test {@link ConfigLookup} registered via META-INF/services in test resources.
   */
  public static final class TestConfigLookup implements ConfigLookup {
    private static final Map<String, String> PROPS = new ConcurrentHashMap<>();

    static void install(final Map<String, String> values) {
      PROPS.clear();
      PROPS.putAll(values);
    }

    static void clear() {
      PROPS.clear();
    }

    @Override
    public String string(final String key, final String fallback) {
      return PROPS.getOrDefault(key, fallback);
    }

    @Override
    public int integer(final String key, final int fallback) {
      final String raw = PROPS.get(key);
      return raw == null ? fallback : Integer.parseInt(raw);
    }

    @Override
    public boolean bool(final String key, final boolean fallback) {
      final String raw = PROPS.get(key);
      return raw == null ? fallback : Boolean.parseBoolean(raw);
    }

    @Override
    public Optional<String> find(final BeanPool pool, final String key) {
      return Optional.ofNullable(PROPS.get(key));
    }
  }
}
