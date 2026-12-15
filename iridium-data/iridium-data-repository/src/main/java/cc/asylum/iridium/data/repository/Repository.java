package cc.asylum.iridium.data.repository;

import cc.asylum.iridium.core.component.Component;
import cc.asylum.iridium.core.result.Result;
import cc.asylum.iridium.core.result.ThrowingSupplier;
import cc.asylum.iridium.core.result.Unit;

/**
 * Base abstraction for a repository managing a single persistent entity type.
 *
 * <p>Concrete persistence backends (such as Jimmer, jOOQ, or JDBC) implement
 * this hierarchy so application code stays independent of any specific ORM.
 *
 * @param <E>  the managed entity type
 * @param <ID> the entity primary key type
 */
@Component
public interface Repository<E, ID> {

  /**
   * Returns the entity class managed by this repository.
   *
   * @return the entity type
   */
  Class<E> entityType();

  /**
   * Executes the given block inside a transaction and returns its outcome.
   *
   * @param block the transactional work to run
   * @param <T>   the return value type
   * @return the produced value, or the exception that aborted the transaction
   */
  <T> Result<T, Exception> transaction(final ThrowingSupplier<T, Exception> block);

  /**
   * Executes the given side-effecting block inside a transaction.
   *
   * @param block the transactional work to run
   * @return {@link Unit#INSTANCE} on commit, or the exception that aborted the transaction
   */
  default Result<Unit, Exception> transaction(final Runnable block) {
    return transaction(() -> {
      block.run();
      return Unit.INSTANCE;
    });
  }
}
