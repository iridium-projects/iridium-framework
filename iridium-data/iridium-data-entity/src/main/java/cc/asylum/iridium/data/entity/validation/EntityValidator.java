package cc.asylum.iridium.data.entity.validation;

import cc.asylum.iridium.core.result.Result;
import cc.asylum.iridium.validation.ConstraintViolation;
import cc.asylum.iridium.validation.Validation;
import lombok.NonNull;

import java.util.ArrayList;
import java.util.List;

/**
 * Validates and escapes persistent entities using {@link Validation}.
 */
public final class EntityValidator {

  private EntityValidator() {
  }

  /**
   * Validates an entity against its registered Iridium constraint annotations.
   *
   * @param entity the entity to validate
   * @param <E>    the entity type
   * @return the validated entity, or the collected {@link ConstraintViolation}s
   */
  public static <E> Result<E, List<ConstraintViolation>> validate(final E entity) {
    return Validation.validate(entity);
  }

  /**
   * Validates an entity and converts any constraint violations into an
   * {@link EntityValidationException}.
   *
   * @param entity the entity to validate
   * @param <E>    the entity type
   * @return the validated entity, or an {@link EntityValidationException}
   */
  public static <E> Result<E, Exception> validateOrFail(final E entity) {
    return Result.of(() -> {
      final Result<E, List<ConstraintViolation>> result = Validation.validate(entity);
      if (result.isErr()) {
        throw new EntityValidationException(result.unwrapErr());
      }

      return result.unwrap();
    });
  }

  /**
   * Validates every entity in the given iterable, collecting all violations across
   * all elements before failing with an {@link EntityValidationException}.
   *
   * @param entities the entities to validate
   * @param <E>      the entity type
   * @return an immutable list of validated entities, or an {@link EntityValidationException}
   */
  public static <E> Result<List<E>, Exception> validateAll(final @NonNull Iterable<E> entities) {
    return Result.of(() -> {
      final List<E> valid = new ArrayList<>();
      final List<ConstraintViolation> violations = new ArrayList<>();

      for (final E entity : entities) {
        final Result<E, List<ConstraintViolation>> result = Validation.validate(entity);
        if (result.isErr()) {
          violations.addAll(result.unwrapErr());
        } else {
          valid.add(result.unwrap());
        }
      }

      if (!violations.isEmpty()) {
        throw new EntityValidationException(violations);
      }

      return List.copyOf(valid);
    });
  }

  /**
   * Applies any registered {@link cc.asylum.iridium.validation.Escaper} to the entity.
   *
   * @param entity the entity to escape
   * @param <E>    the entity type
   * @return the escaped entity, or {@code null} if {@code entity} is {@code null}
   */
  public static <E> E escape(final E entity) {
    return Validation.escape(entity);
  }
}
