package io.iridium4j.test;

import io.iridium4j.core.bean.BeanPool;
import io.iridium4j.core.context.ApplicationContext;
import io.iridium4j.core.context.ContextCustomizer;
import io.iridium4j.test.state.ManagedState;
import org.jspecify.annotations.NonNull;
import org.junit.jupiter.api.extension.AfterAllCallback;
import org.junit.jupiter.api.extension.AfterEachCallback;
import org.junit.jupiter.api.extension.BeforeAllCallback;
import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.ParameterContext;
import org.junit.jupiter.api.extension.ParameterResolutionException;
import org.junit.jupiter.api.extension.ParameterResolver;
import org.junit.platform.commons.support.AnnotationSupport;
import org.mockito.Mockito;

import java.lang.annotation.Annotation;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.*;

/**
 * Thin JUnit 5 extension backing {@link ApplicationTest}.
 *
 * <p>Delegates module-specific configuration (HTTP servers, WebSocket servers,
 * event recording, configuration overrides) to {@link ContextCustomizer}
 * providers discovered via {@link ServiceLoader}.
 */
public final class ApplicationTestExtension
  implements BeforeAllCallback,
  AfterAllCallback,
  BeforeEachCallback,
  AfterEachCallback,
  ParameterResolver {

  private static final ExtensionContext.Namespace NAMESPACE = ExtensionContext.Namespace.create(ApplicationTestExtension.class);
  private static final String CLASS_STATE = "class-state";
  private static final String METHOD_STATE = "method-state";

  @Override
  public void beforeAll(final ExtensionContext extensionContext) {
    final Class<?> testClass = extensionContext.getRequiredTestClass();
    final ApplicationTest annotation = this.findApplicationTest(testClass);
    if (annotation == null || annotation.lifecycle() != TestLifecycle.PER_CLASS) {
      return;
    }

    if (this.hasInstanceTestBeans(testClass)) {
      return;
    }

    final ManagedState state = this.startContext(testClass, null, null, annotation);
    this.classStore(extensionContext).put(CLASS_STATE, state);
  }

  @Override
  public void beforeEach(final ExtensionContext extensionContext) {
    final Class<?> testClass = extensionContext.getRequiredTestClass();
    final Method testMethod = extensionContext.getRequiredTestMethod();
    final Object testInstance = extensionContext.getRequiredTestInstance();
    final ApplicationTest annotation = this.findApplicationTest(testClass);
    if (annotation == null) {
      return;
    }

    final ManagedState active;
    if (annotation.lifecycle() == TestLifecycle.PER_METHOD
      || this.hasMethodCustomizerAnnotation(testMethod)) {
      active = this.startContext(testClass, testMethod, testInstance, annotation);
      this.methodStore(extensionContext).put(METHOD_STATE, active);
    } else {
      ManagedState classState = this.classStore(extensionContext).get(CLASS_STATE, ManagedState.class);

      if (classState == null) {
        classState = this.startContext(testClass, null, testInstance, annotation);
        this.classStore(extensionContext).put(CLASS_STATE, classState);
      }

      active = classState;
    }

    this.injectFields(testInstance, active);
  }

  @Override
  public void afterEach(final @NonNull ExtensionContext extensionContext) {
    final ManagedState methodState = this.methodStore(extensionContext).remove(METHOD_STATE, ManagedState.class);
    if (methodState != null) {
      methodState.close();
      return;
    }

    final ManagedState classState = this.classStore(extensionContext).get(CLASS_STATE, ManagedState.class);
    if (classState != null) {
      classState.resetForNextTest();
    }
  }

  @Override
  public void afterAll(final @NonNull ExtensionContext extensionContext) {
    final ManagedState classState = this.classStore(extensionContext).remove(CLASS_STATE, ManagedState.class);
    if (classState != null) {
      classState.close();
    }
  }

  @Override
  public boolean supportsParameter(
    final @NonNull ParameterContext parameterContext,
    final @NonNull ExtensionContext extensionContext
  ) throws ParameterResolutionException {
    final ManagedState active = this.activeState(extensionContext);
    if (active == null) {
      return false;
    }

    final Class<?> type = parameterContext.getParameter().getType();
    if (type == ApplicationContext.class || type == BeanPool.class) {
      return true;
    }
    return active.context().beans().findDefinition(type).isPresent();
  }

  @Override
  public Object resolveParameter(
    final @NonNull ParameterContext parameterContext,
    final @NonNull ExtensionContext extensionContext
  ) throws ParameterResolutionException {
    final ManagedState active = this.activeState(extensionContext);

    if (active == null) {
      throw new ParameterResolutionException("No active ApplicationContext for parameter " + parameterContext.getParameter());
    }

    final Class<?> type = parameterContext.getParameter().getType();
    if (type == ApplicationContext.class) {
      return active.context();
    }

    if (type == BeanPool.class) {
      return active.context().beans();
    }

    return active.context().get(type);
  }

  private ManagedState startContext(
    final Class<?> testClass,
    final Method testMethod,
    final Object testInstance,
    final ApplicationTest annotation
  ) {
    final ApplicationContext.Builder builder = ApplicationContext.builder()
      .classLoader(testClass.getClassLoader());

    if (annotation.profiles().length > 0) {
      builder.profiles(annotation.profiles());
    }
    for (final String rawProperty : annotation.properties()) {
      this.applyInlineProperty(builder, rawProperty);
    }

    for (final ContextCustomizer customizer : ServiceLoader.load(ContextCustomizer.class, testClass.getClassLoader())) {
      customizer.customize(testClass, testMethod, builder);
    }

    final List<BeanOverride> testBeans = this.collectTestBeans(testClass, testInstance);
    final Map<Field, Object> mockFields = new LinkedHashMap<>();
    final List<Field> spyFields = new ArrayList<>();
    for (final Field field : this.collectFields(testClass)) {
      if (field.isAnnotationPresent(MockBean.class)) {
        mockFields.put(field, Mockito.mock(field.getType()));
      } else if (field.isAnnotationPresent(SpyBean.class)) {
        spyFields.add(field);
      }
    }

    if (!testBeans.isEmpty() || !mockFields.isEmpty()) {
      builder.customizeBeans(pool -> {
        for (final BeanOverride testBean : testBeans) {
          replaceUnchecked(pool, testBean.type(), testBean.instance());
        }
        for (final Map.Entry<Field, Object> entry : mockFields.entrySet()) {
          replaceUnchecked(pool, entry.getKey().getType(), entry.getValue());
        }
      });
    }

    final List<Object> mocksToReset = new ArrayList<>(mockFields.values());
    final Map<Field, Object> spyInstances = new LinkedHashMap<>();
    if (!spyFields.isEmpty()) {
      builder.customizeBeans(pool -> {
        for (final Field field : spyFields) {
          final Object real = pool.get(field.getType());
          final Object spy = Mockito.spy(real);
          replaceUnchecked(pool, field.getType(), spy);
          spyInstances.put(field, spy);
          mocksToReset.add(spy);
        }
      });
    }

    final ApplicationContext context = builder.start();
    return new ManagedState(context, mockFields, spyInstances, mocksToReset);
  }

  private void injectFields(final Object target, final ManagedState state) {
    for (final Field field : this.collectFields(target.getClass())) {
      if (field.isAnnotationPresent(MockBean.class)) {
        this.setField(field, target, state.mockFields().get(field));
      } else if (field.isAnnotationPresent(SpyBean.class)) {
        this.setField(field, target, state.spyFields().get(field));
      } else if (field.isAnnotationPresent(InjectBean.class)) {
        final InjectBean inject = field.getAnnotation(InjectBean.class);
        final Object value = this.resolveFieldValue(state.context(), field, inject);
        this.setField(field, target, value);
      }
    }
  }

  private Object resolveFieldValue(
    final ApplicationContext context,
    final Field field,
    final InjectBean inject
  ) {
    final String name = inject.value();
    if (!name.isBlank()) {
      final Object named = context.get(name);
      if (named == null) {
        throw new IllegalStateException(
          "No bean named '" + name + "' found for @InjectBean field " + field.getDeclaringClass().getSimpleName()
            + "." + field.getName()
        );
      }
      return named;
    }

    final Class<?> type = field.getType();
    if (type == ApplicationContext.class) {
      return context;
    }
    if (type == BeanPool.class) {
      return context.beans();
    }
    return context.get(type);
  }

  private void setField(final Field field, final Object target, final Object value) {
    try {
      field.setAccessible(true);
      field.set(target, value);
    } catch (final IllegalAccessException failure) {
      throw new IllegalStateException(
        "Failed to inject field " + field.getDeclaringClass().getSimpleName() + "." + field.getName(),
        failure
      );
    }
  }

  private List<BeanOverride> collectTestBeans(final Class<?> testClass, final Object testInstance) {
    final List<BeanOverride> overrides = new ArrayList<>();
    for (final Field field : this.collectFields(testClass)) {
      if (!field.isAnnotationPresent(TestBean.class)) {
        continue;
      }
      final boolean isStatic = Modifier.isStatic(field.getModifiers());
      if (!isStatic && testInstance == null) {
        continue;
      }
      try {
        field.setAccessible(true);
        final Object value = field.get(isStatic ? null : testInstance);
        if (value == null) {
          throw new IllegalStateException("@TestBean field " + field.getName() + " must not be null");
        }
        overrides.add(new BeanOverride(field.getType(), value));
      } catch (final IllegalAccessException failure) {
        throw new IllegalStateException("Failed to read @TestBean field " + field.getName(), failure);
      }
    }

    for (final Method method : this.collectMethods(testClass)) {
      if (!method.isAnnotationPresent(TestBean.class)) {
        continue;
      }
      if (method.getParameterCount() != 0) {
        throw new IllegalStateException("@TestBean method " + method.getName() + " must take no parameters");
      }
      final boolean isStatic = Modifier.isStatic(method.getModifiers());
      if (!isStatic && testInstance == null) {
        continue;
      }
      try {
        method.setAccessible(true);
        final Object value = method.invoke(isStatic ? null : testInstance);
        if (value == null) {
          throw new IllegalStateException("@TestBean method " + method.getName() + " must not return null");
        }
        overrides.add(new BeanOverride(method.getReturnType(), value));
      } catch (final Exception failure) {
        throw new IllegalStateException("Failed to invoke @TestBean method " + method.getName(), failure);
      }
    }

    return overrides;
  }

  private boolean hasInstanceTestBeans(final Class<?> testClass) {
    for (final Field field : this.collectFields(testClass)) {
      if (field.isAnnotationPresent(TestBean.class) && !Modifier.isStatic(field.getModifiers())) {
        return true;
      }
    }
    for (final Method method : this.collectMethods(testClass)) {
      if (method.isAnnotationPresent(TestBean.class) && !Modifier.isStatic(method.getModifiers())) {
        return true;
      }
    }
    return false;
  }

  private boolean hasMethodCustomizerAnnotation(final Method testMethod) {
    for (final Annotation annotation : testMethod.getAnnotations()) {
      final String pkg = annotation.annotationType().getPackageName();
      if (!pkg.startsWith("org.junit") && !pkg.startsWith("java.lang")) {
        return true;
      }
    }
    return false;
  }

  private ApplicationTest findApplicationTest(final Class<?> testClass) {
    final Optional<ApplicationTest> found = AnnotationSupport.findAnnotation(testClass, ApplicationTest.class);
    if (found.isPresent()) {
      return found.get();
    }
    for (Class<?> enclosing = testClass.getEnclosingClass(); enclosing != null; enclosing = enclosing.getEnclosingClass()) {
      final Optional<ApplicationTest> onEnclosing = AnnotationSupport.findAnnotation(enclosing, ApplicationTest.class);
      if (onEnclosing.isPresent()) {
        return onEnclosing.get();
      }
    }
    return null;
  }

  private void applyInlineProperty(final ApplicationContext.Builder builder, final String raw) {
    final int eq = raw.indexOf('=');
    if (eq <= 0) {
      throw new IllegalArgumentException(
        "@ApplicationTest property '" + raw + "' must be in 'key=value' format"
      );
    }
    final String key = raw.substring(0, eq).trim();
    final String value = raw.substring(eq + 1);
    if (key.isEmpty()) {
      throw new IllegalArgumentException(
        "@ApplicationTest property '" + raw + "' must have a non-blank key"
      );
    }
    builder.property(key, value);
  }

  private List<Field> collectFields(final Class<?> type) {
    final List<Class<?>> hierarchy = this.hierarchy(type);
    final List<Field> fields = new ArrayList<>();
    for (int i = hierarchy.size() - 1; i >= 0; i--) {
      fields.addAll(Arrays.asList(hierarchy.get(i).getDeclaredFields()));
    }
    return fields;
  }

  private List<Method> collectMethods(final Class<?> type) {
    final List<Class<?>> hierarchy = this.hierarchy(type);
    final List<Method> methods = new ArrayList<>();
    for (int i = hierarchy.size() - 1; i >= 0; i--) {
      methods.addAll(Arrays.asList(hierarchy.get(i).getDeclaredMethods()));
    }

    return methods;
  }

  private List<Class<?>> hierarchy(final Class<?> type) {
    final List<Class<?>> classes = new ArrayList<>();
    for (Class<?> current = type; current != null && current != Object.class; current = current.getSuperclass()) {
      classes.add(current);
    }
    return classes;
  }

  private ManagedState activeState(final ExtensionContext extensionContext) {
    final ManagedState methodState = this.methodStore(extensionContext).get(METHOD_STATE, ManagedState.class);
    if (methodState != null) {
      return methodState;
    }

    return this.classStore(extensionContext).get(CLASS_STATE, ManagedState.class);
  }

  private ExtensionContext.Store classStore(final ExtensionContext context) {
    ExtensionContext current = context;
    while (current.getTestMethod().isPresent() && current.getParent().isPresent()) {
      current = current.getParent().get();
    }
    return current.getStore(NAMESPACE);
  }

  private ExtensionContext.Store methodStore(final ExtensionContext context) {
    return context.getStore(NAMESPACE);
  }

  @SuppressWarnings("unchecked")
  private static <T> void replaceUnchecked(final BeanPool pool, final Class<?> type, final Object instance) {
    pool.replace((Class<T>) type, (T) instance);
  }

  private record BeanOverride(Class<?> type, Object instance) {
  }
}
