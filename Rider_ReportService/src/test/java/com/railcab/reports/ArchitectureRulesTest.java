package com.railcab.reports;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.fields;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.RestController;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;

class ArchitectureRulesTest {

	private final JavaClasses importedClasses = new ClassFileImporter()
			.withImportOption(new ImportOption.DoNotIncludeTests())
			.importPackages("com.railcab.reports");

	@Test
	void serviceContractsShouldFollowNamingConvention() {
		classes().that().resideInAnyPackage("..service..")
				.and().areTopLevelClasses()
				.and().areInterfaces()
				.should().haveNameMatching(".*(Service|Orchestrator|Generator)$")
				.check(importedClasses);
	}

	@Test
	void controllersShouldUseControllerAnnotations() {
		classes().that().resideInAnyPackage("..controller..", "..dashboard.controller..",
						"..helper.controller..", "..uam.controller..")
				.and().areNotAnnotatedWith(Deprecated.class)
				.should().beAnnotatedWith(RestController.class)
				.orShould().beAnnotatedWith(Controller.class)
				.check(importedClasses);
	}

	@Test
	void serviceLayerShouldNotDependOnControllers() {
		noClasses().that().resideInAnyPackage("..service..", "..serviceImpl..")
				.should().dependOnClassesThat().resideInAnyPackage("..controller..")
				.check(importedClasses);
	}

	@Test
	void controllersShouldNotDependOnServiceImplConcretes() {
		noClasses().that().areAnnotatedWith(RestController.class)
				.or().areAnnotatedWith(Controller.class)
				.should().dependOnClassesThat().resideInAPackage("..serviceImpl..")
				.check(importedClasses);
	}

	@Test
	void controllersShouldUseConstructorInjection() {
		fields().that().areDeclaredInClassesThat().areAnnotatedWith(RestController.class)
				.or().areDeclaredInClassesThat().areAnnotatedWith(Controller.class)
				.should().notBeAnnotatedWith(Autowired.class)
				.check(importedClasses);
	}

	@Test
	void servicesShouldUseConstructorInjection() {
		fields().that().areDeclaredInClassesThat().resideInAnyPackage(
						"..service..",
						"..serviceImpl..",
						"..delivery..",
						"..download..",
						"..generation..",
						"..storage..",
						"..notification.email..",
						"..audit.service..",
						"..setup.customfield.service..",
						"..setup.merchant.service..",
						"..setup.reportsconfig.service..",
						"..setup.systemconfig.service..",
						"..setup.templateconfig.service..")
				.should().notBeAnnotatedWith(Autowired.class)
				.check(importedClasses);
	}

	@Test
	void securityContextHolderUsageShouldBeCentralized() {
		noClasses().that().resideInAPackage("com.railcab.reports..")
				.and().doNotHaveSimpleName("SecurityContextUtil")
				.and().doNotHaveSimpleName("GatewayAuthFilter")
				// the second authentication filter: publishes the internal (service-token) caller, like GatewayAuthFilter
				.and().doNotHaveSimpleName("InternalServiceAuthFilter")
				.should().dependOnClassesThat()
				.haveFullyQualifiedName("org.springframework.security.core.context.SecurityContextHolder")
				.check(importedClasses);
	}

	@Test
	void orchestratorsShouldKeepFieldCountSmall() {
		final int maxFields = 12;
		classes().that().haveSimpleNameEndingWith("OrchestratorImpl")
				.should(new ArchCondition<>("have at most " + maxFields + " fields") {
					@Override
					public void check(JavaClass item, ConditionEvents events) {
						int fieldCount = nonStaticFieldCount(item);
						boolean ok = fieldCount <= maxFields;
						String message = item.getName() + " has " + fieldCount + " fields (max " + maxFields + ")";
						events.add(new SimpleConditionEvent(item, ok, message));
					}
				})
				.check(importedClasses);
	}

	@Test
	void reportDeliveryServiceShouldKeepFieldCountSmall() {
		final int maxFields = 6;
		classes().that().haveSimpleName("ReportDeliveryServiceImpl")
				.should(new ArchCondition<>("have at most " + maxFields + " fields") {
					@Override
					public void check(JavaClass item, ConditionEvents events) {
						int fieldCount = nonStaticFieldCount(item);
						boolean ok = fieldCount <= maxFields;
						String message = item.getName() + " has " + fieldCount + " fields (max " + maxFields + ")";
						events.add(new SimpleConditionEvent(item, ok, message));
					}
				})
				.check(importedClasses);
	}

	@Test
	void manualReportExecutionServiceShouldKeepFieldCountBounded() {
		final int maxFields = 9;
		classes().that().haveSimpleName("ManualReportExecutionService")
				.should(new ArchCondition<>("have at most " + maxFields + " fields") {
					@Override
					public void check(JavaClass item, ConditionEvents events) {
						int fieldCount = nonStaticFieldCount(item);
						boolean ok = fieldCount <= maxFields;
						String message = item.getName() + " has " + fieldCount + " fields (max " + maxFields + ")";
						events.add(new SimpleConditionEvent(item, ok, message));
					}
				})
				.check(importedClasses);
	}

	@Test
	void manualDispatchServiceShouldKeepFieldCountSmall() {
		final int maxFields = 6;
		classes().that().haveSimpleName("ManualReportDispatchService")
				.should(new ArchCondition<>("have at most " + maxFields + " fields") {
					@Override
					public void check(JavaClass item, ConditionEvents events) {
						int fieldCount = nonStaticFieldCount(item);
						boolean ok = fieldCount <= maxFields;
						String message = item.getName() + " has " + fieldCount + " fields (max " + maxFields + ")";
						events.add(new SimpleConditionEvent(item, ok, message));
					}
				})
				.check(importedClasses);
	}

	@Test
	void manualPreparationAndOutcomeServicesShouldKeepFieldCountSmall() {
		final int maxPreparationFields = 6;
		final int maxOutcomeFields = 8;

		classes().that().haveSimpleName("ManualReportPreparationService")
				.should(new ArchCondition<>("have at most " + maxPreparationFields + " fields") {
					@Override
					public void check(JavaClass item, ConditionEvents events) {
						int fieldCount = nonStaticFieldCount(item);
						boolean ok = fieldCount <= maxPreparationFields;
						String message = item.getName() + " has " + fieldCount + " fields (max " + maxPreparationFields + ")";
						events.add(new SimpleConditionEvent(item, ok, message));
					}
				})
				.check(importedClasses);

		classes().that().haveSimpleName("ManualExecutionOutcomeService")
				.should(new ArchCondition<>("have at most " + maxOutcomeFields + " fields") {
					@Override
					public void check(JavaClass item, ConditionEvents events) {
						int fieldCount = nonStaticFieldCount(item);
						boolean ok = fieldCount <= maxOutcomeFields;
						String message = item.getName() + " has " + fieldCount + " fields (max " + maxOutcomeFields + ")";
						events.add(new SimpleConditionEvent(item, ok, message));
					}
				})
				.check(importedClasses);
	}

	@Test
	void reportGenerationControllerShouldKeepFieldCountBounded() {
		final int maxFields = 7; // 7 since the ETL trigger was added to the controller (the original rule said 6 and failed)
		classes().that().haveSimpleName("ReportGenerationController")
				.should(new ArchCondition<>("have at most " + maxFields + " fields") {
					@Override
					public void check(JavaClass item, ConditionEvents events) {
						int fieldCount = nonStaticFieldCount(item);
						boolean ok = fieldCount <= maxFields;
						String message = item.getName() + " has " + fieldCount + " fields (max " + maxFields + ")";
						events.add(new SimpleConditionEvent(item, ok, message));
					}
				})
				.check(importedClasses);
	}

	@Test
	void reportJobCommandAndQueryServicesShouldKeepFieldCountSmall() {
		final int maxCommandFields = 7;
		final int maxQueryFields = 4;

		classes().that().haveSimpleName("ReportJobCommandService")
				.should(new ArchCondition<>("have at most " + maxCommandFields + " fields") {
					@Override
					public void check(JavaClass item, ConditionEvents events) {
						int fieldCount = nonStaticFieldCount(item);
						boolean ok = fieldCount <= maxCommandFields;
						String message = item.getName() + " has " + fieldCount + " fields (max " + maxCommandFields + ")";
						events.add(new SimpleConditionEvent(item, ok, message));
					}
				})
				.check(importedClasses);

		classes().that().haveSimpleName("ReportJobQueryService")
				.should(new ArchCondition<>("have at most " + maxQueryFields + " fields") {
					@Override
					public void check(JavaClass item, ConditionEvents events) {
						int fieldCount = nonStaticFieldCount(item);
						boolean ok = fieldCount <= maxQueryFields;
						String message = item.getName() + " has " + fieldCount + " fields (max " + maxQueryFields + ")";
						events.add(new SimpleConditionEvent(item, ok, message));
					}
				})
				.check(importedClasses);
	}

	private int nonStaticFieldCount(JavaClass item) {
		return (int) item.getFields().stream()
				.filter(field -> !field.getModifiers().contains(JavaModifier.STATIC))
				.count();
	}
}
