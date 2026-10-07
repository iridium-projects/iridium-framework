package cc.asylum.iridium.event;

import cc.asylum.iridium.config.Value;
import cc.asylum.iridium.core.component.Component;
import cc.asylum.iridium.core.hook.OnShutdown;
import cc.asylum.iridium.core.result.Result;
import cc.asylum.iridium.core.result.Unit;
import cc.asylum.iridium.event.exception.QueueOverflowException;
import cc.asylum.iridium.event.exception.UnknownEventException;
import cc.asylum.iridium.event.worker.EventDelivery;
import cc.asylum.iridium.event.worker.EventWorker;
import cc.asylum.iridium.core.result.Err;
import cc.asylum.iridium.core.result.Ok;
import org.jctools.queues.MpmcArrayQueue;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.IdentityHashMap;
import java.util.Map;

@Component
public final class EventBus {

  private static final Result<Unit, QueueOverflowException> PUBLISHED = new Ok<>(Unit.INSTANCE);
  private static final Result<Unit, QueueOverflowException> FULL = new Err<>(new QueueOverflowException());
  private static final Result<Unit, Exception> NULL_EVENT = new Err<>(new NullPointerException("event"));
  private static final Result<Unit, Exception> UNKNOWN = new Err<>(new UnknownEventException(Object.class));

  private final MpmcArrayQueue<EventDelivery<?>> queue;
  private final EventWorker[] workers;
  private final AtomicInteger parked = new AtomicInteger();
  private final Map<Class<?>, EventDefinition<?>> definitions = new IdentityHashMap<>();
  private volatile boolean running = true;

  public EventBus(
      final @Value("${iridium.event.queueSlots:4096}") int queueSlots,
      final @Value("${iridium.event.workers:0}") int workers) {
    this.queue = new MpmcArrayQueue<>(queueSlots);
    this.workers = start(workers < 1 ? Runtime.getRuntime().availableProcessors() : workers);
  }

  public <E> void register(final EventDefinition<E> definition) {
    definitions.put(definition.type(), definition);
  }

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

  public <E> Result<Unit, QueueOverflowException> publish(final EventDefinition<E> definition, final E event) {
    return offer(definition, event);
  }

  @SuppressWarnings({ "unchecked", "rawtypes" })
  private Result offer(final EventDefinition<?> definition, final Object event) {
    if (!running || !queue.offer(new EventDelivery<>((EventDefinition<Object>) definition, event))) {
      return FULL;
    }
    signal();
    return PUBLISHED;
  }

  public EventDelivery<?> poll() {
    return queue.poll();
  }

  public void arrived() {
    parked.incrementAndGet();
  }

  public void left() {
    parked.decrementAndGet();
  }

  @OnShutdown
  public void stop() {
    running = false;
    for (final EventWorker worker : workers) {
      worker.stop();
    }

    for (final EventWorker worker : workers) {
      worker.join();
    }

    EventDelivery<?> left;
    while ((left = queue.poll()) != null) {
      left.dispatch();
    }
  }

  private void signal() {
    if (parked.get() == 0) {
      return;
    }

    for (final EventWorker worker : workers) {
      if (parked.get() == 0) {
        return;
      }

      worker.wake();
    }
  }

  private EventWorker[] start(final int count) {
    final EventWorker[] started = new EventWorker[count];

    for (int i = 0; i < count; i++) {
      final EventWorker worker = new EventWorker(this);
      final Thread thread = new Thread(worker, "iridium-event-" + i);
      thread.setDaemon(true);
      worker.bind(thread);
      thread.start();
      started[i] = worker;
    }

    return started;
  }
}
