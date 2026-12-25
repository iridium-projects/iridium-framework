package io.iridium4j.codegen;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

@AnalyzeClasses(packages = "io.iridium4j.codegen", importOptions = ImportOption.DoNotIncludeTests.class)
final class ArchitectureTest {

  @ArchTest
  static final ArchRule codegenDoesNotDependOnRuntimeModules = noClasses()
      .that().resideInAPackage("io.iridium4j.codegen..")
      .should().dependOnClassesThat().resideInAnyPackage(
          "io.iridium4j.core..",
          "io.iridium4j.web..",
          "io.iridium4j.config..",
          "io.iridium4j.log..")
      .because("iridium-codegen is a compile-time module");
}
