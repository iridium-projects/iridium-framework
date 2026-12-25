package io.iridium4j.log;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

@AnalyzeClasses(packages = "io.iridium4j.log", importOptions = ImportOption.DoNotIncludeTests.class)
final class ArchitectureTest {

  @ArchTest
  static final ArchRule logDoesNotDependOnWeb = noClasses()
      .that().resideInAPackage("io.iridium4j.log..")
      .should().dependOnClassesThat().resideInAPackage("io.iridium4j.web..")
      .because("iridium-log must not depend on iridium-web");
}
