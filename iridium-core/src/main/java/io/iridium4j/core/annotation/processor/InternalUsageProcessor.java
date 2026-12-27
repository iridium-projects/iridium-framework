package io.iridium4j.core.annotation.processor;

import io.iridium4j.codegen.Generated;
import io.iridium4j.codegen.ServiceProvider;
import io.iridium4j.core.annotation.Internal;
import com.sun.source.util.JavacTask;
import com.sun.source.util.TaskEvent;
import com.sun.source.util.TaskListener;
import com.sun.source.util.TreePath;
import com.sun.source.util.Trees;

import javax.annotation.processing.AbstractProcessor;
import javax.annotation.processing.ProcessingEnvironment;
import javax.annotation.processing.RoundEnvironment;
import javax.annotation.processing.SupportedAnnotationTypes;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.Element;
import javax.lang.model.element.TypeElement;
import java.lang.reflect.Field;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Annotation processor that warns about usage of internal framework types.
 *
 * <p>For every compilation root outside the framework and not marked with
 * {@code @Generated}, the sources are scanned for references to types annotated
 * with {@link Internal}. When running under {@code javac}, scanning is deferred
 * to {@link TaskEvent.Kind#ANALYZE} completion so record constructors and other
 * compiler-synthesized trees are fully attributed first. Matching references
 * produce a warning. Processing is isolating and claims no annotations.
 */
@Internal
@ServiceProvider(isolating = true)
@SupportedAnnotationTypes("*")
public final class InternalUsageProcessor extends AbstractProcessor {

  private static final String ALLOWED_PREFIX = allowedPrefix();

  private final Set<TypeElement> pendingRoots = new LinkedHashSet<>();
  private Trees trees;
  private JavacTask javacTask;

  /**
   * Initializes the processor and resolves the compiler tree and task APIs.
   *
   * @param processingEnv the processing environment supplied by the compiler
   */
  @Override
  public synchronized void init(final ProcessingEnvironment processingEnv) {
    super.init(processingEnv);
    this.trees = null;
    this.javacTask = null;
    this.pendingRoots.clear();

    final ProcessingEnvironment candidate = unwrap(processingEnv);
    if (candidate == null) {
      return;
    }

    this.trees = Trees.instance(candidate);
    try {
      this.javacTask = JavacTask.instance(candidate);
    } catch (final IllegalArgumentException unavailable) {
      this.javacTask = null;
    }

    if (this.javacTask != null) {
      this.javacTask.addTaskListener(new TaskListener() {
        @Override
        public void finished(final TaskEvent event) {
          if (event.getKind() == TaskEvent.Kind.ANALYZE) {
            final TypeElement type = event.getTypeElement();
            if (type != null && InternalUsageProcessor.this.pendingRoots.remove(type)) {
              InternalUsageProcessor.this.scanRoot(type);
            }
          }
        }
      });
    }
  }

  private static ProcessingEnvironment unwrap(final ProcessingEnvironment environment) {
    ProcessingEnvironment candidate = environment;
    for (int depth = 0; depth < 4 && candidate != null; depth++) {
      try {
        Trees.instance(candidate);
        return candidate;
      } catch (final IllegalArgumentException notCompilersOwn) {
        candidate = delegateOf(candidate);
      }
    }

    return null;
  }

  private static ProcessingEnvironment delegateOf(final ProcessingEnvironment environment) {
    try {
      final Field field = environment.getClass().getDeclaredField("delegate");
      field.setAccessible(true);
      final Object delegate = field.get(environment);

      return delegate instanceof final ProcessingEnvironment unwrapped
        ? unwrapped
        : null;
    } catch (final ReflectiveOperationException | SecurityException notUnwrappable) {
      return null;
    }
  }

  /**
   * Returns the latest source version supported by the running compiler.
   *
   * @return the latest supported source version
   */
  @Override
  public SourceVersion getSupportedSourceVersion() {
    return SourceVersion.latestSupported();
  }

  /**
   * Schedules or scans the current round's roots for internal type usage.
   *
   * @param annotations the annotations present in this round, ignored here
   * @param roundEnv    the current round environment
   * @return always {@code false}, so no annotations are claimed
   */
  @Override
  public boolean process(final Set<? extends TypeElement> annotations, final RoundEnvironment roundEnv) {
    if (roundEnv.processingOver() || this.trees == null) {
      return false;
    }

    for (final Element root : roundEnv.getRootElements()) {
      if (this.javacTask != null && root instanceof final TypeElement type) {
        this.pendingRoots.add(type);
      } else {
        this.scanRoot(root);
      }
    }

    return false;
  }

  private void scanRoot(final Element root) {
    final String pkg = this.processingEnv.getElementUtils().getPackageOf(root).getQualifiedName().toString();
    if (pkg.startsWith(ALLOWED_PREFIX) || this.isGenerated(root)) {
      return;
    }

    final TreePath path = this.trees.getPath(root);
    if (path == null) {
      return;
    }

    new InternalScanner(this.trees, this.processingEnv, root).scan(path, null);
  }

  private boolean isGenerated(final Element element) {
    return element.getAnnotation(Generated.class) != null;
  }

  private static String allowedPrefix() {
    final String pkg = Internal.class.getPackageName();
    final int index = pkg.indexOf(".core");
    return index < 0 ? pkg : pkg.substring(0, index);
  }
}
