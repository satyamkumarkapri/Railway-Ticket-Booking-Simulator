package com.railway.infrastructure.architecture;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchRule;
import org.junit.jupiter.api.Test;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

/**
 * Enforces modular monolith dependency boundaries, domain purity, and cycle freedom.
 */
class ArchitectureBoundaryTest {

    private static final JavaClasses CLASSES = new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .importPackages("com.railway");

    @Test
    void domainLayerMustNotDependOnInfrastructureJpaOrSpring() {
        ArchRule rule = noClasses()
                .that().resideInAnyPackage("com.railway.domain..", "com.railway.payment.domain..")
                .should().dependOnClassesThat()
                .resideInAnyPackage(
                        "com.railway.infrastructure..",
                        "jakarta.persistence..",
                        "org.springframework..",
                        "org.hibernate.."
                );
        rule.check(CLASSES);
    }

    @Test
    void coreServicesAndPaymentModuleMustNotDependOnInfrastructureAdapters() {
        ArchRule rule = noClasses()
                .that().resideInAnyPackage("com.railway.service..", "com.railway.allocator..", "com.railway.payment..")
                .should().dependOnClassesThat()
                .resideInAnyPackage("com.railway.infrastructure..");
        rule.check(CLASSES);
    }

    @Test
    void publicApiAndDomainServicesMustNotExposeJpaEntities() {
        ArchRule rule = noClasses()
                .that().resideInAnyPackage("com.railway.infrastructure.api..", "com.railway.service..", "com.railway.repository..")
                .should().dependOnClassesThat()
                .resideInAnyPackage("com.railway.infrastructure.persistence.entity..");
        rule.check(CLASSES);
    }

    @Test
    void infrastructureSubpackagesHaveNoCycles() {
        slices().matching("com.railway.infrastructure.(*)..")
                .should().beFreeOfCycles();
    }
}
