package cc.asylum.iridium.event;

import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Level;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Param;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.TearDown;
import org.openjdk.jmh.annotations.Threads;
import org.openjdk.jmh.annotations.Warmup;
import org.openjdk.jmh.infra.Blackhole;
import org.openjdk.jmh.infra.Control;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

@State(Scope.Benchmark)
@BenchmarkMode(Mode.Throughput)
@OutputTimeUnit(TimeUnit.SECONDS)
@Warmup(iterations = 3, time = 1)
@Measurement(iterations = 5, time = 1)
@Fork(value = 1, jvmArgs = {"-Xms256m", "-Xmx256m", "-XX:+UseParallelGC"})
public class EventBusBenchmark {

  @Param({"1", "4"})
  public int workers;

  @Param({"1", "8"})
  public int handlers;

  private EventBus bus;
  private EventDefinition<Ping> definition;
  private Ping event;

  @Setup
  public void setup() {
    bus = new EventBus(4096, workers);
    definition = definition(handlers, new AtomicInteger());
    bus.register(definition);
    event = new Ping(0);
  }

  @TearDown
  public void tearDown() {
    bus.stop();
  }

  @Benchmark
  public boolean publish() {
    return bus.publish(definition, event).isOk();
  }

  @Benchmark
  @Threads(4)
  public void publishContended(final Control control) {
    if (bus.publish(definition, event).isErr()) {
      control.stopMeasurement = true;
    }
  }

  @Benchmark
  @BenchmarkMode(Mode.AverageTime)
  @OutputTimeUnit(TimeUnit.NANOSECONDS)
  public void publishAverage() {
    bus.publish(definition, event);
  }

  @Benchmark
  public void dispatch(final Blackhole blackhole) {
    definition.dispatch(event);
    blackhole.consume(event);
  }

  @Benchmark
  public void publishLookup() {
    bus.publish(event);
  }

  @State(Scope.Thread)
  public static class Latency {

    private EventBus bus;
    private EventDefinition<Stamp> definition;
    private long arrived;

    @Setup
    public void setup() {
      bus = new EventBus(4096, 1);
      definition = new EventDefinition<>() {
        @Override
        public int id() {
          return 1;
        }

        @Override
        public Class<Stamp> type() {
          return Stamp.class;
        }

        @Override
        @SuppressWarnings("unchecked")
        public EventHandler<Stamp>[] handlers() {
          return new EventHandler[] {(EventHandler<Stamp>) stamp -> arrived = stamp.nanos()};
        }
      };
      bus.register(definition);
    }

    @TearDown
    public void tearDown() {
      bus.stop();
    }

    @Benchmark
    @BenchmarkMode(Mode.SampleTime)
    @OutputTimeUnit(TimeUnit.NANOSECONDS)
    public long publishToHandler() {
      bus.publish(definition, new Stamp(System.nanoTime()));
      while (arrived == 0L) {
        Thread.onSpinWait();
      }

      final long latency = System.nanoTime() - arrived;
      arrived = 0L;
      return latency;
    }
  }

  @State(Scope.Benchmark)
  public static class Drain {

    private EventBus bus;
    private EventDefinition<Ping> definition;
    private final AtomicInteger seen = new AtomicInteger();
    private CountDownLatch done;
    private int batch;

    @Setup(Level.Invocation)
    public void setup() {
      batch = 1024;
      seen.set(0);
      done = new CountDownLatch(batch);
      bus = new EventBus(8192, 1);
      definition = definition(1, seen, done);
      bus.register(definition);
    }

    @TearDown(Level.Invocation)
    public void tearDown() {
      bus.stop();
    }

    @Benchmark
    @BenchmarkMode(Mode.AverageTime)
    @OutputTimeUnit(TimeUnit.MICROSECONDS)
    public void publishAndDrain() throws InterruptedException {
      final Ping ping = new Ping(1);
      for (int i = 0; i < batch; i++) {
        bus.publish(definition, ping);
      }
      done.await();
    }
  }

  private static EventDefinition<Ping> definition(final int handlers, final AtomicInteger seen) {
    return definition(handlers, seen, null);
  }

  @SuppressWarnings("unchecked")
  private static EventDefinition<Ping> definition(
      final int handlers,
      final AtomicInteger seen,
      final CountDownLatch done) {
    final EventHandler<Ping>[] running = new EventHandler[handlers];
    for (int i = 0; i < handlers; i++) {
      running[i] = event -> {
        seen.incrementAndGet();
        if (done != null) {
          done.countDown();
        }
      };
    }

    return new EventDefinition<>() {
      @Override
      public int id() {
        return 0;
      }

      @Override
      public Class<Ping> type() {
        return Ping.class;
      }

      @Override
      public EventHandler<Ping>[] handlers() {
        return running;
      }
    };
  }

  public record Ping(int value) {
  }

  public record Stamp(long nanos) {
  }
}
