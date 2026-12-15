package cc.asylum.iridium.data.repository;

import cc.asylum.iridium.core.result.Result;
import cc.asylum.iridium.data.repository.paging.Page;
import cc.asylum.iridium.data.repository.paging.PageRequest;
import cc.asylum.iridium.data.repository.paging.Sort;
import cc.asylum.iridium.data.specification.Specification;
import lombok.NonNull;

import java.util.List;
import java.util.Optional;

/**
 * {@link CrudRepository} adding dynamic {@link Specification}-based querying,
 * sorting, counting, and pagination.
 *
 * @param <E>  the managed entity type
 * @param <ID> the entity primary key type
 */
public interface SpecificationRepository<E, ID> extends CrudRepository<E, ID> {

  /**
   * Finds all entities matching the given specification.
   *
   * @param specification the filter specification, or {@code null} to match all
   * @return the matching entities, or an error
   */
  default Result<List<E>, Exception> findAll(final Specification<E> specification) {
    return this.findAll(specification, Sort.unsorted());
  }

  /**
   * Finds all entities matching the given specification, ordered by {@code sort}.
   *
   * @param specification the filter specification, or {@code null} to match all
   * @param sort          the sort order
   * @return the matching entities, or an error
   */
  Result<List<E>, Exception> findAll(final Specification<E> specification, final @NonNull Sort sort);

  /**
   * Finds a single entity matching the given specification.
   *
   * @param specification the filter specification, or {@code null} to match all
   * @return the matching entity, empty if none, or an error
   */
  Result<Optional<E>, Exception> findOne(final Specification<E> specification);

  /**
   * Counts all entities matching the given specification.
   *
   * @param specification the filter specification, or {@code null} to count all
   * @return the matching count, or an error
   */
  Result<Long, Exception> count(final Specification<E> specification);

  /**
   * Reports whether at least one entity matches the given specification.
   *
   * @param specification the filter specification, or {@code null} to check any row
   * @return {@code true} if at least one entity matches, or an error
   */
  default Result<Boolean, Exception> exists(final Specification<E> specification) {
    return this.count(specification).map(total -> total > 0L);
  }

  /**
   * Fetches one page of entities matching the given specification.
   *
   * @param specification the filter specification, or {@code null} to match all
   * @param pageRequest   the pagination and sort parameters
   * @return the requested page, or an error
   */
  Result<Page<E>, Exception> findPage(
      final Specification<E> specification,
      final @NonNull PageRequest pageRequest);

  /**
   * Fetches one page of all entities managed by this repository.
   *
   * @param pageRequest the pagination and sort parameters
   * @return the requested page, or an error
   */
  default Result<Page<E>, Exception> findPage(final @NonNull PageRequest pageRequest) {
    return this.findPage(null, pageRequest);
  }
}
