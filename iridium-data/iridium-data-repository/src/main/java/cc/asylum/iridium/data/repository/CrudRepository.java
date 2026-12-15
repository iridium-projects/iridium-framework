package cc.asylum.iridium.data.repository;

import cc.asylum.iridium.core.result.Result;

import java.util.List;
import java.util.Optional;

/**
 * {@link Repository} adding standard create, read, update, and delete operations.
 *
 * @param <E>  the managed entity type
 * @param <ID> the entity primary key type
 */
public interface CrudRepository<E, ID> extends Repository<E, ID> {

  /**
   * Finds an entity by its primary key.
   *
   * @param id the primary key
   * @return the matching entity, empty if not found, or an error
   */
  Result<Optional<E>, Exception> findById(final ID id);

  /**
   * Finds all entities whose primary keys appear in {@code ids}.
   *
   * @param ids the primary keys to look up
   * @return the matching entities, or an error
   */
  Result<List<E>, Exception> findByIds(final Iterable<ID> ids);

  /**
   * Returns every entity of this repository's type.
   *
   * @return all entities, or an error
   */
  Result<List<E>, Exception> findAll();

  /**
   * Counts all entities of this repository's type.
   *
   * @return the total entity count, or an error
   */
  Result<Long, Exception> count();

  /**
   * Reports whether an entity with the given primary key exists.
   *
   * @param id the primary key
   * @return {@code true} if present, {@code false} otherwise, or an error
   */
  default Result<Boolean, Exception> existsById(final ID id) {
    return findById(id).map(Optional::isPresent);
  }

  /**
   * Persists a new or updated entity.
   *
   * @param entity the entity to save
   * @return the saved entity, or an error
   */
  Result<E, Exception> save(final E entity);

  /**
   * Persists all entities in the given iterable.
   *
   * @param entities the entities to save
   * @return the saved entities in iteration order, or an error
   */
  Result<List<E>, Exception> saveAll(final Iterable<E> entities);

  /**
   * Deletes the entity with the given primary key.
   *
   * @param id the primary key
   * @return the number of affected rows, or an error
   */
  Result<Integer, Exception> deleteById(final ID id);

  /**
   * Deletes all entities whose primary keys appear in {@code ids}.
   *
   * @param ids the primary keys to delete
   * @return the number of affected rows, or an error
   */
  Result<Integer, Exception> deleteByIds(final Iterable<ID> ids);
}
