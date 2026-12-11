package cc.asylum.iridium.event;

import cc.asylum.iridium.config.Value;
import cc.asylum.iridium.core.component.Component;
import cc.asylum.iridium.core.hook.OnShutdown;
import cc.asylum.iridium.core.result.Err;
import cc.asylum.iridium.core.result.Ok;
import cc.asylum.iridium.core.result.Result;
import cc.asylum.iridium.core.result.Unit;
import cc.asylum.iridium.event.exception.QueueOverflowException;
import cc.asylum.iridium.event.exception.UnknownEventException;
import cc.asylum.iridium.event.worker.EventDelivery;
import cc.asylum.iridium.event.worker.EventWorker;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Dispatches events to the handlers registered on their event definitions.
 * Events are spread across a fixed set of lock-free lanes and processed by a
 * pool of worker threads.
 */
@Component
public final class EventBus {

  private static final int LANES = 4;
  private static final Result<Unit, QueueOverflowException> PUBLISHED = new Ok<>(Unit.INSTANCE);
  private static final Result<Unit, QueueOverflowException> FULL = new Err<>(new QueueOverflowException());
  private static final Result<Unit, Exception> NULL_EVENT = new Err<>(new NullPointerException("event"));
  private static final Result<Unit, Exception> UNKNOWN = new Err<>(new UnknownEventException(Object.class));

  private final EventLane[] lanes = new EventLane[LANES];
  private final EventWorker[] workers;
  private final int[] parked = new int[LANES];
  private final AtomicInteger lane = new AtomicInteger();
  private final Map<Class<?>, EventDefinition<?>> definitions = new IdentityHashMap<>();
  private volatile boolean running = true;

  /**
   * Creates an event bus and starts its worker threads.
   *
   * @param queueSlots slots per lane; must be a power of two
   * @param workers number of workers, defaulting to the available processors
   */
  public EventBus(
      final @Value("${iridium.event.queueSlots:4096}") int queueSlots,
      final @Value("${iridium.event.workers:0}") int workers) {
    for (int i = 0; i < LANES; i++) {
      lanes[i] = new EventLane(queueSlots);
    }
    this.workers = start(workers < 1 ? Runtime.getRuntime().availableProcessors() : workers);
  }

  /**
   * Registers the definition used to dispatch events of its type.
   *
   * @param definition the event definition
   * @param <E> the event type
   */
  public <E> void register(final EventDefinition<E> definition) {
    definitions.put(definition.type(), definition);
  }

  /**
   * Publishes an event using the definition registered for its runtime type.
   *
   * @param event the event to publish
   * @return success, or an error when the event is null, unknown or the queue is
   *     full
   */
  public Result<Unit, Exception> publish(final Object event) {
    if (event == null) {
      return NULL_EVENT;
    }

    final EventDefinition<?> definition = definitions.get(event.getClass());
    if (definition == null) {
      return UNKNOWN;
    }

    return offer(definition, event);
  }

  /**
   * Publishes an event with an explicit definition.
   *
   * @param definition the event definition
   * @param event the event to publish
   * @param <E> the event type
   * @return success, or a queue overflow error
   */
  public <E> Result<Unit, QueueOverflowException> publish(final EventDefinition<E> definition, final E event) {
    return offer(definition, event);
  }

  @SuppressWarnings({ "unchecked", "rawtypes" })
  private Result offer(final EventDefinition<?> definition, final Object event) {
    final int index = laneIndex();
    if (!running || !lanes[index].offer(definition, event)) {
      return FULL;
    }

    if (parked[index] != 0) {
      workers[index].wake();
    }
    return PUBLISHED;
  }

  /**
   * Polls the lane assigned to a worker into the given delivery.
   *
   * @param worker the worker index
   * @param delivery the delivery to fill
   * @return {@code true} when an event was polled
   */
  public boolean poll(final int worker, final EventDelivery<?> delivery) {
    return lanes[worker & (LANES - 1)].poll(delivery);
  }

  /**
   * Marks the worker's lane as parked before it waits for events.
   *
   * @param worker the worker index
   */
  public void arrived(final int worker) {
    parked[worker & (LANES - 1)] = 1;
  }

  /**
   * Marks the worker's lane as no longer parked.
   *
   * @param worker the worker index
   */
  public void left(final int worker) {
    parked[worker & (LANES - 1)] = 0;
  }

  /**
   * Stops the workers and drains the remaining events.
   */
  @OnShutdown
  public void stop() {
    running = false;
    for (final EventWorker worker : workers) {
      worker.stop();
    }

    for (final EventWorker worker : workers) {
      worker.join();
    }

    final EventDelivery<?> left = new EventDelivery<>();
    boolean drained;
    do {
      drained = false;
      for (int i = 0; i < workers.length; i++) {
        while (poll(i, left)) {
          left.dispatch();
          drained = true;
        }
      }
    } while (drained);
  }

  private int laneIndex() {
    final Integer owned = Lane.local(this);
    if (owned != null) {
      return owned;
    }

    final int claimed = lane.getAndIncrement() & (LANES - 1);
    Lane.bind(this, claimed);
    return claimed;
  }

  private EventWorker[] start(final int count) {
    final EventWorker[] started = new EventWorker[count];
    for (int i = 0; i < count; i++) {
      final EventWorker worker = new EventWorker(this, i);
      final Thread thread = new Thread(worker, "iridium-event-" + i);
      thread.setDaemon(true);
      worker.bind(thread);
      thread.start();
      started[i] = worker;
    }

    return started;
  }

  private static final class Lane extends ThreadLocal<Integer> {

    private static final Lane INDEX = new Lane();
    private static final ThreadLocal<EventBus> OWNER = new ThreadLocal<>();

    static Integer local(final EventBus bus) {
      return OWNER.get() == bus ? INDEX.get() : null;
    }

    static void bind(final EventBus bus, final int lane) {
      OWNER.set(bus);
      INDEX.set(lane);
    }
  }
}
