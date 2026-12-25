package io.iridium4j.web;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

@AnalyzeClasses(packages = "io.iridium4j.web", importOptions = ImportOption.DoNotIncludeTests.class)
final class ArchitectureTest {

  @ArchTest
  static final ArchRule webDoesNotDependOnAvaje = noClasses()
      .that().resideInAPackage("io.iridium4j.web..")
      .should().dependOnClassesThat().resideInAPackage("io.avaje..")
      .because("iridium-web must use iridium-serialization instead of Avaje directly");
}
