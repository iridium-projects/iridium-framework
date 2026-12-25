package io.iridium4j.config;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

@AnalyzeClasses(packages = "io.iridium4j.config", importOptions = ImportOption.DoNotIncludeTests.class)
final class ArchitectureTest {

  @ArchTest
  static final ArchRule configDoesNotDependOnWeb = noClasses()
      .that().resideInAPackage("io.iridium4j.config..")
      .should().dependOnClassesThat().resideInAPackage("io.iridium4j.web..")
      .because("iridium-config must not depend on iridium-web");
}
