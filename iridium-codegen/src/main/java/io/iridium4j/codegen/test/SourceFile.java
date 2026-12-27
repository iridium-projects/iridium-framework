package io.iridium4j.codegen.test;

import lombok.NonNull;

/**
 * In-memory Java source unit passed to {@link CompilationTester}.
 *
 * @param qualifiedName fully qualified type name (e.g. {@code app.Hello})
 * @param content       Java source code
 */
public record SourceFile(
  @NonNull String qualifiedName,
  @NonNull String content
) {

  /**
   * Creates a {@link SourceFile}.
   *
   * @param qualifiedName fully qualified type name
   * @param content       Java source text
   * @return a new source file
   */
  public static SourceFile of(final String qualifiedName, final String content) {
    return new SourceFile(qualifiedName, content);
  }

  /**
   * Returns the relative path under a source root (e.g. {@code app/Hello.java}).
   *
   * @return the relative source path
   */
  public String relativePath() {
    return this.qualifiedName.replace('.', '/') + ".java";
  }
}
