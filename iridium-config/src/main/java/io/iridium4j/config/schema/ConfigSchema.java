package io.iridium4j.config.schema;

import io.iridium4j.config.ConfigurationProperties;
import io.iridium4j.config.Default;
import io.iridium4j.config.Value;
import io.iridium4j.config.processor.ConfigBinding;
import io.iridium4j.config.source.Keys;
import io.iridium4j.core.bean.Bean;
import io.iridium4j.core.component.Inject;
import io.iridium4j.validation.annotation.Nullable;

import java.lang.annotation.Annotation;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Parameter;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;

/**
 * Runtime-accessible schema of configuration properties and objects declared by
 * a set of {@code @ConfigurationProperties} types and components using
 * {@code @Value}.
 *
 * <p>Uses standard Java runtime reflection over already-discovered bean classes
 * (all Iridium config annotations retain {@code RUNTIME} visibility and classes
 * are compiled with {@code -parameters}).
 *
 * @param properties deduplicated configuration properties
 * @param objects deduplicated root and nested configuration objects
 * @param mapPrefixes prefixes bound as {@code Map<String, T>}
 */
public record ConfigSchema(
    List<ConfigProperty> properties,
    List<ConfigObject> objects,
    Set<String> mapPrefixes
) {
  /**
   * Normalizes collection fields to immutable copies.
   */
  public ConfigSchema {
    properties = properties == null ? List.of() : List.copyOf(properties);
    objects = objects == null ? List.of() : List.copyOf(objects);
    mapPrefixes = mapPrefixes == null ? Set.of() : Set.copyOf(mapPrefixes);
  }

  /**
   * Inspects a single class for configuration bindings.
   *
   * @param type the class to inspect
   * @return the extracted configuration schema
   */
  public static ConfigSchema inspect(final Class<?> type) {
    return inspect(List.of(type));
  }

  /**
   * Inspects a collection of classes (typically from {@code BeanPool.definitions()})
   * and returns the merged, deduplicated configuration schema.
   *
   * @param types the classes to inspect
   * @return the extracted configuration schema
   */
  public static ConfigSchema inspect(final Collection<Class<?>> types) {
    final Map<String, ConfigProperty> properties = new LinkedHashMap<>();
    final Map<String, ConfigObject> objects = new LinkedHashMap<>();
    final Set<String> mapPrefixes = new LinkedHashSet<>();

    for (final Class<?> type : types) {
      if (type == null) {
        continue;
      }
      final ConfigurationProperties configProps = type.getAnnotation(ConfigurationProperties.class);
      if (configProps != null) {
        inspectConfigurationProperties(type, configProps, properties, objects, mapPrefixes);
      } else {
        inspectStandaloneValues(type, properties, objects, mapPrefixes);
      }
    }

    return new ConfigSchema(
        List.copyOf(properties.values()),
        List.copyOf(objects.values()),
        Set.copyOf(mapPrefixes));
  }

  private static void inspectConfigurationProperties(
      final Class<?> type,
      final ConfigurationProperties configProps,
      final Map<String, ConfigProperty> properties,
      final Map<String, ConfigObject> objects,
      final Set<String> mapPrefixes
  ) {
    if (type.isInterface() || Modifier.isAbstract(type.getModifiers()) || type.getTypeParameters().length > 0) {
      return;
    }
    final String prefix = configProps.value().trim();
    addObject(objects, new ConfigObject(prefix, type.getName(), false, true, List.of()));
    walkConfigObject(type, prefix, null, List.of(), properties, objects, mapPrefixes, new LinkedHashSet<>());
  }

  private static void walkConfigObject(
      final Class<?> type,
      final String prefix,
      final String indexedPrefix,
      final List<String> conditionalPrefixes,
      final Map<String, ConfigProperty> properties,
      final Map<String, ConfigObject> objects,
      final Set<String> mapPrefixes,
      final Set<String> visiting
  ) {
    final String fqcn = type.getName();
    if (!visiting.add(fqcn)) {
      return;
    }
    try {
      final RecordComponent[] recordComponents = type.isRecord() ? type.getRecordComponents() : new RecordComponent[0];
      final Constructor<?> constructor = configConstructor(type, recordComponents.length);
      if (constructor == null) {
        return;
      }
      final Parameter[] parameters = constructor.getParameters();
      final RecordComponent[] components = parameters.length == recordComponents.length
        ? recordComponents
        : new RecordComponent[0];
      for (int i = 0; i < parameters.length; i++) {
        final Parameter parameter = parameters[i];
        final RecordComponent component = i < components.length ? components[i] : null;
        final String property = component != null ? component.getName() : parameter.getName();
        if (component == null && property.matches("arg\\d+")) {
          continue;
        }

        final Value valueAnn = annotation(parameter, component, Value.class);
        final Default defaultAnn = annotation(parameter, component, Default.class);
        final boolean nullable = annotation(parameter, component, Nullable.class) != null;

        final String key;
        final String fallback;
        final ConfigSourceKind sourceKind;
        String effectiveIndexed = indexedPrefix;

        if (valueAnn == null) {
          key = Keys.join(prefix, property);
          fallback = defaultAnn == null ? null : defaultAnn.value();
          sourceKind = ConfigSourceKind.CONFIGURATION_PROPERTIES;
        } else {
          final Matcher matcher = matchPlaceholder(valueAnn.value());
          if (matcher == null) {
            continue;
          }
          key = matcher.group(1).trim();
          fallback = matcher.group(2) != null
              ? matcher.group(2)
              : (defaultAnn == null ? null : defaultAnn.value());
          sourceKind = ConfigSourceKind.VALUE;
          effectiveIndexed = null;
        }

        final Type genericType = component != null ? component.getGenericType() : parameter.getParameterizedType();
        recordProperty(
            genericType,
            key,
            fqcn + "#" + property,
            sourceKind,
            fallback,
            nullable,
            false,
            conditionalPrefixes,
            effectiveIndexed,
            properties,
            objects,
            mapPrefixes,
            visiting);
      }
    } finally {
      visiting.remove(fqcn);
    }
  }

  private static void inspectStandaloneValues(
      final Class<?> type,
      final Map<String, ConfigProperty> properties,
      final Map<String, ConfigObject> objects,
      final Set<String> mapPrefixes
  ) {
    final String fqcn = type.getName();
    for (final Constructor<?> constructor : type.getDeclaredConstructors()) {
      inspectParameters(fqcn, constructor.getParameters(), properties, objects, mapPrefixes);
    }
    for (final Method method : type.getDeclaredMethods()) {
      if (method.isAnnotationPresent(Bean.class) || hasValueParameter(method.getParameters())) {
        inspectParameters(fqcn, method.getParameters(), properties, objects, mapPrefixes);
      }
    }
  }

  private static void inspectParameters(
      final String ownerClass,
      final Parameter[] parameters,
      final Map<String, ConfigProperty> properties,
      final Map<String, ConfigObject> objects,
      final Set<String> mapPrefixes
  ) {
    for (final Parameter parameter : parameters) {
      final Value valueAnn = parameter.getAnnotation(Value.class);
      if (valueAnn == null) {
        continue;
      }
      final Matcher matcher = matchPlaceholder(valueAnn.value());
      if (matcher == null) {
        continue;
      }
      final String key = matcher.group(1).trim();
      final Default defaultAnn = parameter.getAnnotation(Default.class);
      final String fallback = matcher.group(2) != null
          ? matcher.group(2)
          : (defaultAnn == null ? null : defaultAnn.value());
      final boolean nullable = parameter.getAnnotation(Nullable.class) != null;

      recordProperty(
          parameter.getParameterizedType(),
          key,
          ownerClass + "#" + parameter.getName(),
          ConfigSourceKind.VALUE,
          fallback,
          nullable,
          false,
          List.of(),
          null,
          properties,
          objects,
          mapPrefixes,
          new LinkedHashSet<>());
    }
  }

  private static void recordProperty(
      final Type genericType,
      final String key,
      final String owner,
      final ConfigSourceKind sourceKind,
      final String fallback,
      final boolean nullable,
      final boolean optional,
      final List<String> conditionalPrefixes,
      final String indexedPrefix,
      final Map<String, ConfigProperty> properties,
      final Map<String, ConfigObject> objects,
      final Set<String> mapPrefixes,
      final Set<String> visiting
  ) {
    final Class<?> raw = rawClass(genericType);
    if (raw == null) {
      return;
    }

    if (raw == Optional.class && genericType instanceof final ParameterizedType parameterized
        && parameterized.getActualTypeArguments().length == 1) {
      recordProperty(
          parameterized.getActualTypeArguments()[0],
          key,
          owner,
          sourceKind,
          fallback,
          false,
          true,
          conditionalPrefixes,
          indexedPrefix,
          properties,
          objects,
          mapPrefixes,
          visiting);
      return;
    }

    final ConfigValueType scalar = scalarType(raw);
    if (scalar != null) {
      final List<String> enumValues = scalar == ConfigValueType.ENUM ? enumConstants(raw) : List.of();
      final boolean required = fallback == null && !nullable && !optional;
      addProperty(properties, new ConfigProperty(
          key,
          owner,
          sourceKind,
          scalar,
          null,
          required,
          fallback,
          nullable,
          optional,
          enumValues,
          conditionalPrefixes,
          indexedPrefix));
      return;
    }

    if ((raw == List.class || raw == Set.class)
        && genericType instanceof final ParameterizedType parameterized
        && parameterized.getActualTypeArguments().length == 1) {
      final Type itemType = parameterized.getActualTypeArguments()[0];
      final Class<?> itemClass = rawClass(itemType);
      if (itemClass == null) {
        return;
      }
      final ConfigValueType colType = raw == Set.class ? ConfigValueType.SET : ConfigValueType.LIST;
      final ConfigValueType itemScalar = scalarType(itemClass);
      if (itemScalar != null) {
        final List<String> enumValues = itemScalar == ConfigValueType.ENUM ? enumConstants(itemClass) : List.of();
        addProperty(properties, new ConfigProperty(
            key,
            owner,
            sourceKind,
            colType,
            itemScalar,
            false,
            null,
            nullable,
            optional,
            enumValues,
            conditionalPrefixes,
            indexedPrefix));
        return;
      }
      if (!itemClass.isEnum() && indexedPrefix == null) {
        walkConfigObject(itemClass, "", key, conditionalPrefixes, properties, objects, mapPrefixes, visiting);
      }
      return;
    }

    if (raw == Map.class
        && genericType instanceof final ParameterizedType parameterized
        && parameterized.getActualTypeArguments().length == 2) {
      final Class<?> valueClass = rawClass(parameterized.getActualTypeArguments()[1]);
      if (valueClass == null) {
        return;
      }
      final ConfigValueType valueScalar = scalarType(valueClass);
      if (valueScalar == null) {
        return;
      }
      final List<String> enumValues = valueScalar == ConfigValueType.ENUM ? enumConstants(valueClass) : List.of();
      if (indexedPrefix == null) {
        mapPrefixes.add(key);
      }
      addProperty(properties, new ConfigProperty(
          key,
          owner,
          sourceKind,
          ConfigValueType.MAP,
          valueScalar,
          false,
          null,
          nullable,
          optional,
          enumValues,
          conditionalPrefixes,
          indexedPrefix));
      return;
    }

    if (raw.isPrimitive() || raw.isArray() || raw.isInterface() || Modifier.isAbstract(raw.getModifiers())) {
      return;
    }

    if (indexedPrefix == null) {
      addObject(objects, new ConfigObject(key, owner, !nullable, false, conditionalPrefixes));
      final List<String> nextConditionals;
      if (nullable) {
        final List<String> copy = new ArrayList<>(conditionalPrefixes);
        copy.add(key);
        nextConditionals = List.copyOf(copy);
      } else {
        nextConditionals = conditionalPrefixes;
      }
      walkConfigObject(raw, key, null, nextConditionals, properties, objects, mapPrefixes, visiting);
    } else {
      walkConfigObject(raw, key, indexedPrefix, conditionalPrefixes, properties, objects, mapPrefixes, visiting);
    }
  }

  private static void addProperty(final Map<String, ConfigProperty> properties, final ConfigProperty property) {
    final String indexed = property.indexedPrefix() == null ? "" : Keys.canonical(property.indexedPrefix());
    final String key = property.key() == null ? "" : Keys.canonical(property.key());
    final String owner = property.owner() == null ? "" : property.owner();
    properties.putIfAbsent(indexed + "|" + key + "|" + owner, property);
  }

  private static void addObject(final Map<String, ConfigObject> objects, final ConfigObject object) {
    final String prefix = object.prefix() == null ? "" : Keys.canonical(object.prefix());
    final String owner = object.owner() == null ? "" : object.owner();
    objects.putIfAbsent(prefix + "|" + owner, object);
  }

  private static boolean hasValueParameter(final Parameter[] parameters) {
    for (final Parameter parameter : parameters) {
      if (parameter.isAnnotationPresent(Value.class)) {
        return true;
      }
    }
    return false;
  }

  private static Constructor<?> configConstructor(final Class<?> type, final int recordComponentCount) {
    final Constructor<?>[] constructors = type.getDeclaredConstructors();
    final List<Constructor<?>> injected = new ArrayList<>();
    for (final Constructor<?> constructor : constructors) {
      if (constructor.isAnnotationPresent(Inject.class)) {
        injected.add(constructor);
      }
    }

    if (injected.size() > 1) {
      return null;
    }

    if (injected.size() == 1) {
      final Constructor<?> target = injected.getFirst();
      return Modifier.isPrivate(target.getModifiers()) ? null : target;
    }

    if (type.isRecord()) {
      for (final Constructor<?> constructor : constructors) {
        if (constructor.getParameterCount() == recordComponentCount) {
          return constructor;
        }
      }
      return null;
    }

    return constructors.length == 1 ? constructors[0] : null;
  }

  private static <A extends Annotation> A annotation(
      final Parameter parameter,
      final RecordComponent component,
      final Class<A> type
  ) {
    final A onParam = parameter.getAnnotation(type);
    if (onParam != null) {
      return onParam;
    }
    return component == null ? null : component.getAnnotation(type);
  }

  private static Class<?> rawClass(final Type type) {
    if (type instanceof final Class<?> clazz) {
      return clazz;
    }
    if (type instanceof final ParameterizedType parameterized && parameterized.getRawType() instanceof final Class<?> clazz) {
      return clazz;
    }
    return null;
  }

  private static ConfigValueType scalarType(final Class<?> type) {
    if (type == String.class) {
      return ConfigValueType.STRING;
    }
    if (type == boolean.class || type == Boolean.class) {
      return ConfigValueType.BOOLEAN;
    }
    if (type == int.class || type == Integer.class) {
      return ConfigValueType.INT;
    }
    if (type == long.class || type == Long.class) {
      return ConfigValueType.LONG;
    }
    if (type == double.class || type == Double.class) {
      return ConfigValueType.DOUBLE;
    }
    if (type == float.class || type == Float.class) {
      return ConfigValueType.FLOAT;
    }
    if (type == short.class || type == Short.class) {
      return ConfigValueType.SHORT;
    }
    if (type == byte.class || type == Byte.class) {
      return ConfigValueType.BYTE;
    }
    if (type.isEnum()) {
      return ConfigValueType.ENUM;
    }
    return null;
  }

  private static List<String> enumConstants(final Class<?> enumType) {
    final Object[] constants = enumType.getEnumConstants();
    if (constants == null) {
      return List.of();
    }
    final List<String> names = new ArrayList<>(constants.length);
    for (final Object constant : constants) {
      names.add(((Enum<?>) constant).name());
    }
    return List.copyOf(names);
  }

  private static Matcher matchPlaceholder(final String raw) {
    final Matcher matcher = ConfigBinding.PLACEHOLDER.matcher(raw.trim());
    if (!matcher.matches() || matcher.group(1).isBlank()) {
      return null;
    }
    return matcher;
  }
}
