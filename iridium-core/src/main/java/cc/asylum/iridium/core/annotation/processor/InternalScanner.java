package cc.asylum.iridium.core.annotation.processor;

import cc.asylum.iridium.core.annotation.Internal;
import com.sun.source.tree.IdentifierTree;
import com.sun.source.tree.MemberSelectTree;
import com.sun.source.util.TreePathScanner;
import com.sun.source.util.Trees;

import javax.annotation.processing.ProcessingEnvironment;
import javax.lang.model.element.Element;
import javax.lang.model.element.TypeElement;
import javax.tools.Diagnostic;
import java.util.HashSet;
import java.util.Set;

/**
 * Tree scanner that detects references to {@link Internal} types.
 *
 * <p>Scans identifiers and member selections within a compilation root and
 * emits a warning for each distinct internal type encountered at most once.
 */
final class InternalScanner extends TreePathScanner<Void, Void> {

  private final Trees trees;
  private final ProcessingEnvironment processingEnv;
  private final Element root;
  private final Set<String> seen = new HashSet<>();

  /**
   * Creates a scanner for the given compilation root.
   *
   * @param trees the tree API used to resolve elements
   * @param processingEnv the current processing environment
   * @param root the root element the warnings are reported against
   */
  public InternalScanner(
    final Trees trees,
    final ProcessingEnvironment processingEnv,
    final Element root
  ) {
    this.trees = trees;
    this.processingEnv = processingEnv;
    this.root = root;
  }

  /**
   * Checks identifiers for internal type references.
   *
   * @param node the identifier being visited
   * @param unused unused scanner parameter
   * @return the result of visiting child nodes
   */
  @Override
  public Void visitIdentifier(final IdentifierTree node, final Void unused) {
    checkType();
    return super.visitIdentifier(node, unused);
  }

  /**
   * Checks member selections for internal type references.
   *
   * @param node the member select being visited
   * @param unused unused scanner parameter
   * @return the result of visiting child nodes
   */
  @Override
  public Void visitMemberSelect(final MemberSelectTree node, final Void unused) {
    checkType();
    return super.visitMemberSelect(node, unused);
  }

  private void checkType() {
    final Element element = trees.getElement(getCurrentPath());
    if (element instanceof final TypeElement type && type.getAnnotation(Internal.class) != null && seen.add(type.getQualifiedName().toString())) {
      processingEnv.getMessager().printMessage(
        Diagnostic.Kind.WARNING,
        "Usage of internal type '%s' may change or be removed without notice.".formatted(type.getQualifiedName()),
        root);
    }
  }
}
