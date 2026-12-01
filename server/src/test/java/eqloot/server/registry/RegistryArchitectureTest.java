package eqloot.server.registry;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;

/**
 * The registry's layers (002 plan, "Layers"): the domain is plain Java, and the API types the
 * domain shares with the adapters are too.
 */
class RegistryArchitectureTest {

    private static final String[] FRAMEWORKS = {
            "org.springframework..", "jakarta..", "javax.persistence..", "org.hibernate..", "net.dv8tion.."};

    private static JavaClasses classes;

    @BeforeAll
    static void importClasses() {
        classes = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages("eqloot.server.registry");
    }

    @Test
    void domainDoesNotDependOnFrameworks() {
        noClasses().that().resideInAPackage("eqloot.server.registry.domain..")
                .should().dependOnClassesThat().resideInAnyPackage(FRAMEWORKS)
                .check(classes);
    }

    @Test
    void domainDoesNotDependOnPersistenceOrTheApplicationService() {
        noClasses().that().resideInAPackage("eqloot.server.registry.domain..")
                .should().dependOnClassesThat().resideInAPackage("eqloot.server.registry.persistence..")
                .orShould().dependOnClassesThat().belongToAnyOf(CharacterRegistry.class)
                .check(classes);
    }

    @Test
    void registryApiTypesDoNotDependOnFrameworks() {
        noClasses().that().resideInAPackage("eqloot.server.registry")
                .and().doNotBelongToAnyOf(CharacterRegistry.class)
                .should().dependOnClassesThat().resideInAnyPackage(FRAMEWORKS)
                .orShould().dependOnClassesThat().resideInAPackage("eqloot.server.registry.persistence..")
                .check(classes);
    }
}
