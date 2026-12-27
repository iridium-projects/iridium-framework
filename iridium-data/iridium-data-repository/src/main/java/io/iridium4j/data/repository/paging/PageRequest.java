package io.iridium4j.data.repository.paging;

import lombok.NonNull;

/**
 * Pagination parameters specifying a zero-based page index, page size, and
 * optional {@link Sort}.
 *
 * @param page the zero-based page index
 * @param size the positive number of items per page
 * @param sort the sort specification
 */
public record PageRequest(int page, int size, @NonNull Sort sort) {

  /**
   * Validates that {@code page} is non-negative and {@code size} is positive.
   *
   * @param page the zero-based page index
   * @param size the page size
   * @param sort the sort specification
   */
  public PageRequest {
    if (page < 0) {
      throw new IllegalArgumentException("page must be >= 0");
    }
    if (size <= 0) {
      throw new IllegalArgumentException("size must be > 0");
    }
  }

  /**
   * Creates an unsorted page request.
   *
   * @param page the zero-based page index
   * @param size the positive page size
   * @return a new page request
   */
  public static PageRequest of(final int page, final int size) {
    return new PageRequest(page, size, Sort.unsorted());
  }

  /**
   * Creates a sorted page request.
   *
   * @param page the zero-based page index
   * @param size the positive page size
   * @param sort the sort specification
   * @return a new page request
   */
  public static PageRequest of(final int page, final int size, final @NonNull Sort sort) {
    return new PageRequest(page, size, sort);
  }

  /**
   * Returns the zero-based row offset for this page request.
   *
   * @return {@code (long) page * size}
   */
  public long offset() {
    return (long) this.page * this.size;
  }

  /**
   * Returns a request for the next page with the same size and sort.
   *
   * @return the next page request
   * @throws ArithmeticException if incrementing {@link #page()} overflows {@code int}
   */
  public PageRequest next() {
    return new PageRequest(Math.addExact(this.page, 1), this.size, this.sort);
  }

  /**
   * Returns a request for the previous page, or this request if already on page {@code 0}.
   *
   * @return the previous page request, or {@code this}
   */
  public PageRequest previous() {
    return this.page == 0 ? this : new PageRequest(this.page - 1, this.size, this.sort);
  }
}
