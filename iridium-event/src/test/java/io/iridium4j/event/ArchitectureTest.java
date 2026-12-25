package io.iridium4j.event;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

@AnalyzeClasses(packages = "io.iridium4j.event", importOptions = ImportOption.DoNotIncludeTests.class)
final class ArchitectureTest {

  @ArchTest
  static final ArchRule eventDoesNotDependOnTheTestStack = noClasses()
      .should().dependOnClassesThat().resideInAnyPackage("org.junit..", "org.openjdk.jmh..", "org.openjdk.jcstress..")
      .because("production code must not depend on the test stack");
}
