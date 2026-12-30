package io.iridium4j.validation.processor;

import io.iridium4j.codegen.Processing;
import io.iridium4j.codegen.Processor;
import io.iridium4j.codegen.ServiceProvider;

import java.util.Set;

/**
 * Annotation processor that generates validators for types carrying Iridium
 * constraint annotations and registers them with {@link
 * io.iridium4j.validation.Validation}.
 */
@ServiceProvider
public final class ValidationProcessor extends Processor {

  private final ValidationModel model = new ValidationModel();

  /**
   * Returns the wildcard pattern so composed and custom {@code @Constraint}
   * stereotypes trigger validator generation automatically.
   *
   * @return {@code Set.of("*")}
   */
  @Override
  public Set<String> getSupportedAnnotationTypes() {
    return Set.of("*");
  }

  /**
   * Delegates each round to the {@link ValidationModel}.
   *
   * @param processing the current processing context
   */
  @Override
  protected void process(final Processing processing) {
    this.model.round(processing);
  }

  /**
   * Writes the generated registrar after the last round.
   *
   * @param processing the current processing context
   */
  @Override
  protected void finish(final Processing processing) {
    this.model.finish(processing);
  }
}
