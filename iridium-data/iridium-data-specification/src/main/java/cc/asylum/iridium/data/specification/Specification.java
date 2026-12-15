package cc.asylum.iridium.data.specification;

/**
 * Marker interface for query specifications resolved from controller parameters
 * and passed to repositories.
 *
 * <p>Custom specification interfaces may extend this interface and declare
 * specification annotations directly on the type, or concrete filter operator
 * types may implement it for use with
 * {@link cc.asylum.iridium.data.specification.annotation.Spec#spec()}.
 *
 * @param <T> the queried entity type
 */
public interface Specification<T> {
}
