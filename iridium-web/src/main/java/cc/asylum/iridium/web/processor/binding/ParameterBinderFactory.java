package cc.asylum.iridium.web.processor.binding;

import cc.asylum.iridium.core.annotation.Internal;
import cc.asylum.iridium.web.processor.binding.convert.RequestValues;

import javax.annotation.processing.Messager;
import javax.lang.model.util.Elements;
import javax.lang.model.util.Types;

/**
 * Service-provider factory for {@link ParameterBinder} implementations.
 */
@Internal
public interface ParameterBinderFactory {

  /**
   * Creates a binder usable during route generation.
   *
   * @param types the annotation-processing type utilities
   * @param elements the annotation-processing element utilities
   * @param messager the diagnostic messager
   * @param values helper for reading request values
   * @return the parameter binder
   */
  ParameterBinder create(
    final Types types,
    final Elements elements,
    final Messager messager,
    final RequestValues values);
}
