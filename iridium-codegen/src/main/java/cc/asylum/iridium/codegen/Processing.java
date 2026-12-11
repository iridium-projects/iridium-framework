package cc.asylum.iridium.codegen;

import javax.annotation.processing.Filer;
import javax.annotation.processing.Messager;
import javax.annotation.processing.RoundEnvironment;
import javax.lang.model.util.Elements;
import javax.lang.model.util.Types;

/**
 * Immutable bundle of annotation-processing services passed to processors.
 *
 * @param types the type utilities for the current compilation
 * @param elements the element utilities for the current compilation
 * @param messager the reporter for diagnostics
 * @param filer the source and resource file creator
 * @param round the current processing round
 */
public record Processing(
    Types types,
    Elements elements,
    Messager messager,
    Filer filer,
    RoundEnvironment round
) {
}
