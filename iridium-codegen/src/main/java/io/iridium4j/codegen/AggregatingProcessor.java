package io.iridium4j.codegen;

import javax.annotation.processing.ProcessingEnvironment;
import javax.lang.model.element.Element;
import javax.lang.model.element.Name;
import javax.lang.model.element.TypeElement;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Base class for aggregating annotation processors that collect elements across
 * multiple processing rounds and emit generated output once in
 * {@link #finish(Processing)}.
 *
 * <p>Provides built-in deduplication ({@link #markProcessed(String)}) and
 * originating element tracking ({@link #addOrigin(Element)}) so subclasses do
 * not duplicate multi-round state management or collide on generated registrar
 * files.
 */
public abstract class AggregatingProcessor extends Processor {

  private final Set<Element> originatingElements = new LinkedHashSet<>();
  private final Set<String> processedKeys = new LinkedHashSet<>();
  private boolean written;

  @Override
  public synchronized void init(final ProcessingEnvironment processingEnv) {
    super.init(processingEnv);
    this.originatingElements.clear();
    this.processedKeys.clear();
    this.written = false;
  }

  @Override
  protected final void process(final Processing processing) {
    this.collect(processing);
  }

  @Override
  protected final void finish(final Processing processing) {
    if (this.written) {
      return;
    }
    this.written = true;
    this.write(processing);
  }

  /**
   * Collects elements discovered during a non-final processing round.
   *
   * @param processing the current processing context
   */
  protected abstract void collect(final Processing processing);

  /**
   * Emits aggregated generated sources or resources once all rounds have
   * completed.
   *
   * @param processing the final processing context
   */
  protected abstract void write(final Processing processing);

  /**
   * Records an originating element for incremental compilation tracking.
   *
   * @param element the originating element (ignored if {@code null})
   */
  protected final void addOrigin(final Element element) {
    if (element != null) {
      this.originatingElements.add(element);
    }
  }

  /**
   * Marks {@code key} as processed.
   *
   * @param key unique deduplication key
   * @return {@code true} if {@code key} had not been seen previously
   */
  protected final boolean markProcessed(final String key) {
    return key != null && this.processedKeys.add(key);
  }

  /**
   * Marks {@code type} as processed using its qualified name.
   *
   * @param type the type element
   * @return {@code true} if {@code type} had not been seen previously
   */
  protected final boolean markProcessed(final TypeElement type) {
    if (type == null) {
      return false;
    }
    final Name name = type.getQualifiedName();
    return name != null && this.processedKeys.add(name.toString());
  }

  /**
   * Reports whether any originating elements have been recorded.
   *
   * @return {@code true} if at least one origin was recorded
   */
  protected final boolean hasOrigins() {
    return !this.originatingElements.isEmpty();
  }

  /**
   * Returns an unmodifiable view of all recorded originating elements.
   *
   * @return recorded originating elements
   */
  protected final Set<Element> origins() {
    return Collections.unmodifiableSet(this.originatingElements);
  }

  /**
   * Returns all recorded originating elements as an array suitable for
   * {@link javax.annotation.processing.Filer} and
   * {@link io.iridium4j.codegen.write.SourceWriter}.
   *
   * @return array of originating elements
   */
  protected final Element[] originsArray() {
    return this.originatingElements.toArray(Element[]::new);
  }
}
