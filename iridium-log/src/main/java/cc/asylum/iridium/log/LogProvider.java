package cc.asylum.iridium.log;

import org.slf4j.ILoggerFactory;
import org.slf4j.IMarkerFactory;
import org.slf4j.helpers.BasicMarkerFactory;
import org.slf4j.helpers.BasicMDCAdapter;
import org.slf4j.spi.MDCAdapter;
import org.slf4j.spi.SLF4JServiceProvider;

/**
 * SLF4J {@link SLF4JServiceProvider} that wires the Iridium logger factory,
 * basic marker factory, and MDC adapter into SLF4J.
 */
public final class LogProvider implements SLF4JServiceProvider {

  private final IMarkerFactory markers = new BasicMarkerFactory();
  private final MDCAdapter mdc = new BasicMDCAdapter();
  private LoggerFactory factory;

  /**
   * Initializes the provider by creating its {@link LoggerFactory}.
   */
  @Override
  public void initialize() {
    factory = new LoggerFactory();
  }

  /**
   * Returns the logger factory, which is non-null after {@link #initialize()}.
   *
   * @return the logger factory
   */
  @Override
  public ILoggerFactory getLoggerFactory() {
    return factory;
  }

  /**
   * Returns the basic marker factory.
   *
   * @return the marker factory
   */
  @Override
  public IMarkerFactory getMarkerFactory() {
    return markers;
  }

  /**
   * Returns the basic MDC adapter.
   *
   * @return the MDC adapter
   */
  @Override
  public MDCAdapter getMDCAdapter() {
    return mdc;
  }

  /**
   * Returns the requested SLF4J API version.
   *
   * @return the API version string
   */
  @Override
  public String getRequestedApiVersion() {
    return "2.0";
  }
}
