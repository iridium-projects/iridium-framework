package cc.asylum.iridium.data.migration.format;

import cc.asylum.iridium.core.result.Result;
import cc.asylum.iridium.data.migration.Migration;
import lombok.NonNull;

import java.util.ArrayList;
import java.util.List;

/**
 * Adapts Iridium {@link Migration}s into the native representation expected by
 * a specific {@link cc.asylum.iridium.data.migration.backend.MigrationBackend}
 * (for example, Flyway or Liquibase).
 *
 * <p>Backends provide an implementation of this interface to translate Iridium's
 * backend-agnostic migration format into their own executable model without
 * coupling application migrations to any particular migration engine.
 *
 * @param <T> the backend-specific migration representation
 */
@FunctionalInterface
public interface MigrationFormatAdapter<T> {

  /**
   * Adapts a single Iridium migration into the backend's native format.
   *
   * @param migration the Iridium migration to adapt
   * @return the adapted backend representation, or an error if adaptation fails
   */
  Result<T, Exception> adapt(final Migration migration);

  /**
   * Adapts an ordered list of Iridium migrations into the backend's native format.
   *
   * <p>The default implementation adapts each migration in order and stops at
   * the first failure. Backends that need batch-level conversion may override
   * this method while preserving input order.
   *
   * @param migrations the Iridium migrations to adapt
   * @return an immutable list of adapted migrations in the same order, or the first error
   */
  default Result<List<T>, Exception> adaptAll(final @NonNull List<Migration> migrations) {
    return Result.of(() -> {
      final List<T> adapted = new ArrayList<>(migrations.size());

      for (final Migration migration : migrations) {
        final Result<T, Exception> result = adapt(migration);
        if (result.isErr()) {
          throw result.unwrapErr();
        }

        adapted.add(result.unwrap());
      }

      return List.copyOf(adapted);
    });
  }
}
