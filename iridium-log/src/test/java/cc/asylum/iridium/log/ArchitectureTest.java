package cc.asylum.iridium.log;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

@AnalyzeClasses(packages = "cc.asylum.iridium.log", importOptions = ImportOption.DoNotIncludeTests.class)
final class ArchitectureTest {

  @ArchTest
  static final ArchRule logDoesNotDependOnWeb = noClasses()
      .that().resideInAPackage("cc.asylum.iridium.log..")
      .should().dependOnClassesThat().resideInAPackage("cc.asylum.iridium.web..")
      .because("iridium-log must not depend on iridium-web");
}
