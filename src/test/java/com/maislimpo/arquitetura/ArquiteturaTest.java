package com.maislimpo.arquitetura;

import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.Architectures.layeredArchitecture;
import static com.tngtech.archunit.library.GeneralCodingRules.NO_CLASSES_SHOULD_ACCESS_STANDARD_STREAMS;
import static com.tngtech.archunit.library.GeneralCodingRules.NO_CLASSES_SHOULD_THROW_GENERIC_EXCEPTIONS;
import static com.tngtech.archunit.library.GeneralCodingRules.NO_CLASSES_SHOULD_USE_FIELD_INJECTION;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;
import static com.tngtech.archunit.library.freeze.FreezingArchRule.freeze;

import org.junit.jupiter.api.Test;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;

/**
 * Regras com freeze(...) tem violacoes antigas guardadas em src/test/resources/archunit_store:
 * as antigas sao toleradas, qualquer violacao nova quebra o build.
 */
class ArquiteturaTest {

    private static final JavaClasses CLASSES = new ClassFileImporter()
            .withImportOption(new ImportOption.DoNotIncludeTests()).importPackages("com.maislimpo");

    @Test
    void camadas() {
        ArchRule regra = layeredArchitecture().consideringOnlyDependenciesInLayers()
            .layer("Controller").definedBy("..controller..")
            .layer("Service").definedBy("..service..")
            .layer("Repository").definedBy("..repository..")
            .whereLayer("Controller").mayNotBeAccessedByAnyLayer()
            .whereLayer("Service").mayOnlyBeAccessedByLayers("Controller")
            .whereLayer("Repository").mayOnlyBeAccessedByLayers("Service");
        regra.check(CLASSES);
    }

    @Test
    void entidadesIndependentes() {
        ArchRule regra = noClasses().that().resideInAPackage("..entity..")
            .should().dependOnClassesThat().resideInAnyPackage("..service..", "..controller..", "..DTO..");
        regra.check(CLASSES);
    }

    @Test
    void semCiclos() {
        ArchRule regra = slices().matching("com.maislimpo.(*)..").should().beFreeOfCycles();
        regra.check(CLASSES);
    }

    @Test
    void nomesController() {
        ArchRule regra = classes().that().resideInAPackage("..controller..").and().areTopLevelClasses()
            .should().haveSimpleNameEndingWith("Controller");
        regra.check(CLASSES);
    }

    @Test
    void nomesService() {
        ArchRule regra = classes().that().resideInAPackage("..service..").and().areTopLevelClasses()
            .should().haveSimpleNameEndingWith("Service");
        regra.check(CLASSES);
    }

    @Test
    void nomesRepository() {
        ArchRule regra = classes().that().resideInAPackage("..repository..").and().areTopLevelClasses()
            .should().haveSimpleNameEndingWith("Repository");
        regra.check(CLASSES);
    }

    @Test
    void nomesExcecoes() {
        ArchRule regra = classes().that().areAssignableTo(Throwable.class)
            .should().haveSimpleNameEndingWith("Exception").andShould().resideInAPackage("..exception..");
        regra.check(CLASSES);
    }

    @Test
    void controllersNaoDevolvemEntidades() {
        ArchRule regra = freeze(methods()
            .that().areDeclaredInClassesThat(resideInAPackage("..controller..")).and().arePublic()
            .should(declararRetornoSemEntidade()));
        regra.check(CLASSES);
    }

    @Test
    void semInjecaoPorCampo() {
        ArchRule regra = freeze(NO_CLASSES_SHOULD_USE_FIELD_INJECTION);
        regra.check(CLASSES);
    }

    @Test
    void semSaidaPadrao() {
        ArchRule regra = freeze(NO_CLASSES_SHOULD_ACCESS_STANDARD_STREAMS);
        regra.check(CLASSES);
    }

    @Test
    void semExcecoesGenericas() {
        ArchRule regra = freeze(NO_CLASSES_SHOULD_THROW_GENERIC_EXCEPTIONS);
        regra.check(CLASSES);
    }

    /** ResponseEntity&lt;?&gt; tambem e recusado: o "?" esconde uma entidade do compilador e desta regra. */
    private static ArchCondition<JavaMethod> declararRetornoSemEntidade() {
        return new ArchCondition<>("declarar um DTO como retorno (sem entidade JPA e sem '?')") {
            @Override
            public void check(JavaMethod metodo, ConditionEvents eventos) {
                String tipo = metodo.reflect().getGenericReturnType().getTypeName();
                if (tipo.contains("com.maislimpo.entity") || tipo.contains("?")) {
                    eventos.add(SimpleConditionEvent.violated(metodo, metodo.getFullName() + " devolve " + tipo));
                }
            }
        };
    }
}
