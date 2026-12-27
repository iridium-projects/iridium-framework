package io.iridium4j.data.repository.paging;

import lombok.NonNull;

import java.util.List;
import java.util.function.Function;

/**
 * Immutable page of query results together with its paging metadata.
 *
 * @param content the page contents, defensively copied
 * @param page    the zero-based page index
 * @param size    the page size
 * @param total   the total number of matching rows across all pages
 * @param <T>     the element type
 */
public record Page<T>(
    @NonNull List<T> content,
    int page,
    int size,
    long total) {

  /**
   * Validates the paging metadata and defensively copies {@code content}.
   *
   * @param content the page contents
   * @param page    the zero-based page index
   * @param size    the positive page size
   * @param total   the non-negative total element count
   */
  public Page {
    content = List.copyOf(content);

    if (page < 0) {
      throw new IllegalArgumentException("page must be >= 0");
    }
    if (size <= 0) {
      throw new IllegalArgumentException("size must be > 0");
    }
    if (total < 0) {
      throw new IllegalArgumentException("total must be >= 0");
    }
  }

  /**
   * Returns an empty page matching the given {@link PageRequest}.
   *
   * @param request the page request
   * @param <T>     the element type
   * @return an empty page with total {@code 0}
   */
  public static <T> Page<T> empty(final @NonNull PageRequest request) {
    return new Page<>(List.of(), request.page(), request.size(), 0L);
  }

  /**
   * Returns the total number of pages for the configured page size.
   *
   * @return the total page count
   */
  public long totalPages() {
    return this.total == 0L ? 0L : (this.total - 1L) / this.size + 1L;
  }

  /**
   * Returns whether there is a subsequent page after this one.
   *
   * @return {@code true} when another page exists
   */
  public boolean hasNext() {
    return (long) this.page + 1L < this.totalPages();
  }

  /**
   * Returns whether there is a preceding page before this one.
   *
   * @return {@code true} when {@link #page()} is greater than {@code 0}
   */
  public boolean hasPrevious() {
    return this.page > 0;
  }

  /**
   * Returns whether this page contains no elements.
   *
   * @return {@code true} when {@link #content()} is empty
   */
  public boolean isEmpty() {
    return this.content.isEmpty();
  }

  /**
   * Transforms each element of this page using the given mapper while
   * preserving paging metadata.
   *
   * @param mapper the element transformation function
   * @param <U>    the target element type
   * @return a new page with mapped elements
   */
  public <U> Page<U> map(final @NonNull Function<? super T, ? extends U> mapper) {
    final List<U> mapped = this.content.stream().<U>map(mapper).toList();

    return new Page<>(mapped, this.page, this.size, this.total);
  }
}
