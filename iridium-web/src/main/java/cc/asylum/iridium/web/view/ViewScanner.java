package cc.asylum.iridium.web.view;

import cc.asylum.iridium.core.annotation.Internal;
import io.github.classgraph.ClassGraph;
import io.github.classgraph.ScanResult;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Scans the classpath for view {@code index.html} resources and loads their
 * bytes into memory.
 */
@Internal
final class ViewScanner {

  private ViewScanner() {
  }

  static Map<String, byte[]> scan(final String root, final ClassLoader classLoader) {
    final Map<String, byte[]> discovered = new ConcurrentHashMap<>();
    final ClassGraph graph = new ClassGraph().acceptPaths(root);
    if (classLoader != null) {
      graph.overrideClassLoaders(classLoader);
    }

    try (final ScanResult result = graph.scan()) {
      result.getResourcesWithLeafName(ViewPaths.INDEX_FILE)
        .forEachByteArrayIgnoringIOException((resource, bytes) ->
          ViewPaths.extractName(root, resource.getPath())
            .ifPresent(name -> discovered.putIfAbsent(name, bytes)));
    }

    return discovered;
  }
}
