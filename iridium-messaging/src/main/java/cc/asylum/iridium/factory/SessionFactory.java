package cc.asylum.iridium.factory;

import cc.asylum.iridium.Session;import cc.asylum.iridium.core.result.Result;

/**
 * Creates new {@link Session} instances for a messaging transport.
 *
 * <p>Implementations may perform connection setup and are expected to be
 * thread-safe if shared across threads.
 *
 * @param <T> the concrete session type produced by this factory
 */
public interface SessionFactory<T extends Session>  {

  /**
   * Opens a new session.
   *
   * @return a successful result containing the session, or a failed result
   *     describing why the session could not be created
   */
  Result<T, Exception> create();
}
