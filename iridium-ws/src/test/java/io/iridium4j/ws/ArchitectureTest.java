package io.iridium4j.ws;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

@AnalyzeClasses(packages = "io.iridium4j", importOptions = ImportOption.DoNotIncludeTests.class)
final class ArchitectureTest {

  @ArchTest
  static final ArchRule wsDoesNotDependOnAvaje = noClasses()
      .that().resideInAnyPackage("io.iridium4j.ws..", "io.iridium4j.session..")
      .should().dependOnClassesThat().resideInAPackage("io.avaje..")
      .because("iridium-ws must use iridium-serialization instead of Avaje directly");
}
