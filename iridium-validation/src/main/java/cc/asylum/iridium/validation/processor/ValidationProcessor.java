package cc.asylum.iridium.validation.processor;

import cc.asylum.iridium.codegen.Processing;
import cc.asylum.iridium.codegen.Processor;
import cc.asylum.iridium.codegen.ServiceProvider;

import java.util.Set;

/**
 * Annotation processor that generates validators for types carrying Iridium
 * constraint annotations and registers them with {@link
 * cc.asylum.iridium.validation.Validation}.
 */
@ServiceProvider
public final class ValidationProcessor extends Processor {

  private final ValidationModel model = new ValidationModel();

  /**
   * Returns the supported constraint annotation names.
   *
   * @return the supported annotation types
   */
  @Override
  public Set<String> getSupportedAnnotationTypes() {
    return ValidationModel.annotations();
  }

  /**
   * Delegates each round to the {@link ValidationModel}.
   *
   * @param processing the current processing context
   */
  @Override
  protected void process(final Processing processing) {
    model.round(processing);
  }

  /**
   * Writes the generated registrar after the last round.
   *
   * @param processing the current processing context
   */
  @Override
  protected void finish(final Processing processing) {
    model.finish(processing.filer());
  }
}
