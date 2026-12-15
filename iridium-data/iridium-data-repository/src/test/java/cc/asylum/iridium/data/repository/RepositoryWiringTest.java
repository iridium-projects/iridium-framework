package cc.asylum.iridium.data.repository;

import cc.asylum.iridium.core.result.Result;
import cc.asylum.iridium.core.result.ThrowingSupplier;
import cc.asylum.iridium.data.entity.validation.EntityValidationException;
import cc.asylum.iridium.data.repository.paging.Page;
import cc.asylum.iridium.data.repository.paging.PageRequest;
import cc.asylum.iridium.data.repository.paging.Sort;
import cc.asylum.iridium.data.specification.JoinType;
import cc.asylum.iridium.data.specification.Specification;
import cc.asylum.iridium.data.specification.annotation.Join;
import cc.asylum.iridium.data.specification.annotation.Spec;
import cc.asylum.iridium.data.specification.op.Equal;
import cc.asylum.iridium.data.specification.op.Like;
import lombok.NonNull;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class RepositoryWiringTest {

  @Join(path = "roles", alias = "r", type = JoinType.LEFT)
  @Spec(path = "email", spec = Like.class)
  @Spec(path = "active", spec = Equal.class, constVal = "true")
  interface ActiveUserSpec extends Specification<User> {
  }

  @FunctionalInterface
  interface PredicateSpec extends Specification<User>, Predicate<User> {
  }

  @Test
  void wiresEntitySpecificationAndRepositoryAbstractionsTogether() {
    final InMemoryUserRepository repo = new InMemoryUserRepository();
    repo.saveAll(List.of(
        new User(1L, "alice@example.com", true),
        new User(2L, "bob@example.com", false),
        new User(3L, "carol@example.com", true))).unwrap();

    assertEquals(3L, repo.count().unwrap());
    assertTrue(repo.existsById(1L).unwrap());
    assertFalse(repo.existsById(99L).unwrap());

    final PredicateSpec activeOnly = User::active;
    assertEquals(2L, repo.count(activeOnly).unwrap());
    assertTrue(repo.exists(activeOnly).unwrap());
    assertEquals("alice@example.com", repo.findOne(activeOnly).unwrap().orElseThrow().email());

    final Page<User> firstPage = repo.findPage(activeOnly, PageRequest.of(0, 1)).unwrap();
    assertEquals(1, firstPage.content().size());
    assertEquals(2L, firstPage.total());
    assertTrue(firstPage.hasNext());

    assertEquals(1, repo.deleteById(2L).unwrap());
    assertEquals(2L, repo.count().unwrap());
    assertTrue(repo.transaction(() -> {}).isOk());
    assertTrue(ActiveUserSpec.class.isAnnotationPresent(Join.class));
  }

  @Test
  void saveValidatedRejectsInvalidEntitiesBeforePersisting() {
    final InMemoryUserRepository repo = new InMemoryUserRepository();

    final Result<User, Exception> saved =
        repo.saveValidated(new User(1L, "alice@example.com", true));
    assertTrue(saved.isOk());

    final Result<User, Exception> rejected =
        repo.saveValidated(new User(2L, "not-an-email", true));
    assertTrue(rejected.isErr());
    assertInstanceOf(EntityValidationException.class, rejected.unwrapErr());
    assertEquals(1L, repo.count().unwrap());

    final Result<List<User>, Exception> rejectedBatch = repo.saveAllValidated(List.of(
        new User(3L, "bob@example.com", true),
        new User(4L, "", false)));
    assertTrue(rejectedBatch.isErr());
    assertInstanceOf(EntityValidationException.class, rejectedBatch.unwrapErr());
    assertEquals(1L, repo.count().unwrap());
  }

  private static final class InMemoryUserRepository implements SpecificationRepository<User, Long> {

    private final Map<Long, User> store = new LinkedHashMap<>();

    @Override
    public Class<User> entityType() {
      return User.class;
    }

    @Override
    public <T> Result<T, Exception> transaction(final ThrowingSupplier<T, Exception> block) {
      return Result.of(block);
    }

    @Override
    public Result<Optional<User>, Exception> findById(final Long id) {
      return Result.ok(Optional.ofNullable(store.get(id)));
    }

    @Override
    public Result<List<User>, Exception> findByIds(final Iterable<Long> ids) {
      final List<User> found = new ArrayList<>();
      for (final Long id : ids) {
        final User user = store.get(id);
        if (user != null) {
          found.add(user);
        }
      }
      return Result.ok(List.copyOf(found));
    }

    @Override
    public Result<List<User>, Exception> findAll() {
      return Result.ok(List.copyOf(store.values()));
    }

    @Override
    public Result<Long, Exception> count() {
      return Result.ok((long) store.size());
    }

    @Override
    public Result<User, Exception> save(final User entity) {
      store.put(entity.id(), entity);
      return Result.ok(entity);
    }

    @Override
    public Result<List<User>, Exception> saveAll(final Iterable<User> entities) {
      final List<User> saved = new ArrayList<>();
      for (final User entity : entities) {
        store.put(entity.id(), entity);
        saved.add(entity);
      }
      return Result.ok(List.copyOf(saved));
    }

    @Override
    public Result<Integer, Exception> deleteById(final Long id) {
      return Result.ok(store.remove(id) != null ? 1 : 0);
    }

    @Override
    public Result<Integer, Exception> deleteByIds(final Iterable<Long> ids) {
      int deleted = 0;
      for (final Long id : ids) {
        if (store.remove(id) != null) {
          deleted++;
        }
      }
      return Result.ok(deleted);
    }

    @Override
    public Result<List<User>, Exception> findAll(
        final Specification<User> specification,
        final @NonNull Sort sort) {
      return Result.ok(filter(specification));
    }

    @Override
    public Result<Optional<User>, Exception> findOne(final Specification<User> specification) {
      return Result.ok(filter(specification).stream().findFirst());
    }

    @Override
    public Result<Long, Exception> count(final Specification<User> specification) {
      return Result.ok((long) filter(specification).size());
    }

    @Override
    public Result<Page<User>, Exception> findPage(
        final Specification<User> specification,
        final @NonNull PageRequest pageRequest) {
      final List<User> matched = filter(specification);
      final int start = (int) Math.min(pageRequest.offset(), matched.size());
      final int end = Math.min(start + pageRequest.size(), matched.size());
      return Result.ok(new Page<>(matched.subList(start, end), pageRequest.page(), pageRequest.size(), matched.size()));
    }

    private List<User> filter(final Specification<User> specification) {
      if (specification instanceof PredicateSpec predicate) {
        return store.values().stream().filter(predicate).toList();
      }
      return List.copyOf(store.values());
    }
  }
}
