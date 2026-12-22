#!/usr/bin/env python3
"""Move Java classes to the package layout of docs/06-engineering/02-conventions.md.

    python3 scripts/move_packages.py --phase 1   # tests next to the class they test
    python3 scripts/move_packages.py --phase 2   # domain/ and tenancy/
    python3 scripts/move_packages.py --phase 3   # controller/ and service/ by business area
    add --dry to only list what would change

Moves the files with git, then fixes package lines, imports, fully qualified names and the
paths written in docs and scripts. Classes that no longer exist are skipped, and a second run
changes nothing. A branch that still uses the old packages can run it after merging the move.

It only moves text around: compile afterwards. Members that were package-private and are now
used across packages show up as compile errors and have to be made public by hand.
"""

import argparse
import re
import subprocess
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
BASE = "com.company.logicstic"
TREES = [ROOT / "src/main/java", ROOT / "src/test/java"]
TEXT_ROOTS = ["docs", "scripts", "postman", ".github", "config", "src/main/resources", "src/test/resources",
              "README.md", "AGENTS.md", "CLAUDE.md", "pom.xml"]

# phase -> [(from package, to package, class names)], packages relative to BASE
PHASES = {
    1: [
        ("api.response", "dto", "ApiResponseTests"),
        ("controller", "ai.dispatch", "AiDispatchControllerValidationTest"),
        ("controller", "integration", "OperationsDashboardReportPostgresTest"),
        ("exception", "integration", "DatabaseFailuresUniqueMappingPostgresTest"),
        ("service.calculation", "service.accessorial", "DetentionPrecisionTest"),
        ("service.calculation", "service.cost", "CostAllocatorTest ExpenseApprovalServiceTest"),
        ("service.calculation", "service.payroll", """
            AccessorialDriverPayCalculatorTest DriverPayPolicyResolverTest DriverPayPolicyServiceTest
            MileagePayCalculatorTest PayPeriodServiceTest PayrollGrossCalculatorTest
            PayrollReconciliationServiceTest PayrollWorkflowTest PayslipPdfRendererTest
            PercentagePayCalculatorTest SettlementReconciliationServiceTest WorkPayCalculatorTest"""),
        ("service.calculation", "service.payroll.payment", """
            PayrollCallbackTenantScopeTest PayrollManualBankReconciliationTest PayrollPaymentDispatchTest
            PayrollPaymentOutcomeTest"""),
        ("service.calculation", "service.payroll.policy", "PayrollJurisdictionResolverTest"),
        ("service.calculation", "service.payroll.tax", "PayrollTaxPortsTest"),
        ("service.calculation", "service.profitability", """
            CostClassificationPolicyTest ProfitabilityCalculatorTest ProfitabilityFactsTest
            ProfitabilityServiceTest"""),
    ],
    2: [
        ("service.billing.domain", "domain.billing", "BillingInvoice TaxAssessment"),
        ("service.profitability", "domain.cost", "CostBehavior"),
        ("service.fleet", "domain.fleet", "FleetHistory"),
        ("service.optimization.domain", "domain.optimization", """
            OptimizationAudit OptimizationEvidence OptimizationQualifiedInput OptimizationScoringPolicy"""),
        ("service.payroll", "domain.payroll", "SettlementActions SettlementActionsTest"),
        ("service.payroll.domain", "domain.payroll", "PayrollJurisdiction PayrollPolicy WorkerClassification"),
        ("service.rating.domain", "domain.rating", """
            AcceptedRatingSnapshot ContractMileageEvidence FuelIndexObservation FuelSurchargeResult
            IndexBasedFscPolicy RateMatchContext RateRule RatingAccessorialInput RatingContract RatingInputs
            RatingLine RatingMethod RatingMileageBasis RatingMileageComponent RatingPreview RatingPricingDate
            RatingQuote ResolvedRatingMileage"""),
        ("config", "tenancy", """
            ControlPlaneTransactionConfiguration ControlPlaneTransactionConfigurationTest TenancyProperties
            TenancyPropertiesTest TenantContext TenantDataSourceConfiguration TenantJpaConfiguration
            TenantJwtClaimFilter TenantJwtClaimFilterTests TenantMigrationBootstrapConfiguration
            TenantMigrationLocationsTest TenantRoutingDataSource TenantRoutingDataSourceTests
            TenantScopeRegressionTest"""),
        ("dto", "tenancy", "TenantMigrationReport TenantRegistryRecord"),
        ("service", "tenancy", """
            RegistryV2MigrationContractTest TenantCredentialCipher TenantDataSourceService
            TenantMigrationService TenantRegistryService TenantRegistryServiceTransactionTest"""),
    ],
    3: [
        ("controller", "controller.billing", """
            BillingController InvoiceController InvoiceLineController PaymentController
            TaxAssessmentController"""),
        ("controller", "controller.cost", "AccessorialController ExpenseApprovalController ShipmentCostController"),
        ("controller", "controller.customer", "CustomerController"),
        ("controller", "controller.driver", """
            DriverAccidentController DriverAttendanceController DriverAttendanceControllerValidationTest
            DriverBankAccountController DriverCertificationController DriverController
            DriverDependentController DriverEmergencyContactController DriverHealthCheckController
            DriverInsuranceController DriverLicenseController DriverOperationalStatusController
            DriverProfileController DriverProfileSummaryController DriverViolationController
            EmploymentContractController"""),
        ("controller", "controller.employee", "EmployeeController RoleController"),
        ("controller", "controller.fleet", "FleetHistoryController TruckController"),
        ("controller", "controller.load", """
            ContainerController InspectionController LoadController LoadItemController
            LoadOperationalController LoadPickupBusinessDateController LoadRequestValidationTest
            LoadTimelineController LoadTrackingController TerminalController"""),
        ("controller", "controller.optimization", """
            OptimizationPolicyController OptimizationQualifiedInputController OptimizationRunController"""),
        ("controller", "controller.payroll", """
            DriverPayPolicyController DriverSettlementController DriverSettlementValidationTest
            PayPeriodController PayrollCallbackController PayrollConfigurationController
            PayrollPaymentController PayrollRunController PayslipController"""),
        ("controller", "controller.rating", """
            RatePolicyController RatingController RatingMileageController RatingQuoteController"""),
        ("controller", "controller.report", "ReportController ReportControllerWebMvcTest"),
        ("controller", "controller.system", """
            ApiEnumController CurrentUserController DocumentController HealthController HealthControllerTest
            InternalBuildController NotificationController"""),
        ("controller", "controller.trip", """
            RoutePlanController RoutePlanControllerTest TripController TripExecutionController
            TripPlanningController"""),
        ("service", "service.billing", """
            InvoiceService InvoiceServiceLegacyPayrollTest InvoiceServiceTotalTest PaymentIntegrityTest
            PaymentService"""),
        ("service.accessorial", "service.cost", "AccessorialService DetentionCalculator DetentionPrecisionTest"),
        ("service", "service.customer", "CustomerService"),
        ("service", "service.driver", """
            DriverAccidentService DriverAccidentServiceTest DriverAttendanceMigrationContractTest
            DriverAttendanceService DriverAttendanceServiceTest DriverBankAccountService
            DriverBankAccountServiceTest DriverCertificationService DriverDependentService
            DriverDependentServiceTest DriverEmergencyContactService DriverEmergencyContactServiceTest
            DriverExpiryService DriverExpiryServiceTest DriverExpiryStatusCalculator
            DriverExpiryStatusCalculatorTest DriverHealthCheckService DriverInsuranceService
            DriverInsuranceServiceTest DriverLicenseService DriverLicenseServiceTest
            DriverOperationalStatusService DriverOperationalStatusServiceTest DriverProfileExpiryReminderJob
            DriverProfileExpiryReminderJobTest DriverProfileService DriverProfileServiceTest
            DriverProfileSummaryService DriverService DriverServiceSearchTest DriverViolationService
            DriverViolationServiceTest EmploymentContractService EmploymentContractServiceTest"""),
        ("service", "service.employee", "EmployeeService EmployeeServiceDriverTypeTest RoleService"),
        ("service", "service.fleet", "TruckService TruckServiceDriverTypeTest"),
        ("service", "service.load", """
            ContainerService InspectionService LoadCreationService LoadExceptionService
            LoadExceptionServiceTest LoadItemService LoadItemServiceTest LoadOperationalReadService
            LoadRequestValidator LoadRequestValidatorTest LoadService LoadServiceBusinessValidationTest
            LoadTimelineService LoadTimelineServiceTest TerminalService TerminalServiceTest"""),
        ("service", "service.system", """
            CurrentUserService CurrentUserServiceTest DocumentService NotificationService
            NotificationWriter"""),
        ("service", "service.trip", """
            TripExecutionService TripExecutionServiceTest TripService TripStopPlanningService
            TripStopPlanningServiceTest"""),
    ],
}

IMPORT = re.compile(r"^import (?!static )([\w.]+)\.(\w+|\*);\n", re.M)
JAVADOC_REFERENCE = re.compile(r"(?:\{@(?:link|linkplain|value)\s+|@see\s+|@throws\s+|@exception\s+)([A-Z]\w*)")


def mask(source):
    """The source with strings and comments blanked out, so that only code is left."""
    token = re.compile(r'//[^\n]*|/\*.*?\*/|"""(?:\\.|.)*?"""|"(?:\\.|[^"\\\n])*"|\'(?:\\.|[^\'\\\n])*\'', re.S)
    return token.sub(lambda hit: re.sub(r"[^\n]", " ", hit[0]), source)


def full(package):
    return f"{BASE}.{package}" if package else BASE


def folder(package):
    return package.replace(".", "/")


def java_files():
    """Every Java file with the package its folder stands for, relative to BASE."""
    base = Path(*BASE.split("."))
    for tree in TREES:
        for path in sorted((tree / base).rglob("*.java")):
            yield path, ".".join(path.parent.relative_to(tree / base).parts)


def write(path, text, dry):
    if text == path.read_text(encoding="utf-8"):
        return False
    if not dry:
        path.write_text(text, encoding="utf-8")
    return True


def rename_references(text, moves):
    """Replace fully qualified names and file paths of the moved classes."""
    for name, (old, new) in moves.items():
        text = re.sub(rf"\b{re.escape(full(old))}\.{name}\b", f"{full(new)}.{name}", text)
        text = re.sub(rf"(?<![\w-])((?:src/(?:main|test)/java/)?{folder(BASE)}/){re.escape(folder(old))}/{name}\b",
                      rf"\g<1>{folder(new)}/{name}", text)
        text = re.sub(rf"(?<![\w/.-]){re.escape(folder(old))}/{name}\b", f"{folder(new)}/{name}", text)
    return text


def fix_imports(source, old_package, new_package, before, after):
    """Keep every simple class name in the file pointing at the class it meant before the move.

    before and after map (package, class) and class to the location of each class.
    """
    code = mask(source)
    body = IMPORT.sub("", code)
    names = set(re.findall(r"(?<![\w.$])([A-Z]\w*)", body)) | set(JAVADOC_REFERENCE.findall(source))
    declared = set(re.findall(r"\b(?:class|record|enum|interface)\s+(\w+)", code))
    single = {hit[2] for hit in IMPORT.finditer(code) if hit[2] != "*"}
    wildcards = [hit[1][len(BASE) + 1:] for hit in IMPORT.finditer(code)
                 if hit[2] == "*" and hit[1].startswith(BASE + ".")]

    needed, still_used = set(), set()
    for name in names - declared - single:
        origin = next((package for package in [old_package, *wildcards] if (package, name) in before), None)
        if origin is None:
            continue
        target = after[name]
        if target == origin and origin != old_package:
            still_used.add(origin)
        elif target != new_package:
            needed.add(name)

    # A wildcard goes when its last used class moved away; one that never matched a class
    # (for example the nested types of an outer class) is left alone.
    for package in wildcards:
        moved_away = any(origin == package and after[name] != package for origin, name in before)
        if moved_away and package not in still_used:
            source = source.replace(f"import {full(package)}.*;\n", "", 1)
    # Imports that the move made redundant: the class is now in the package of this file.
    source = IMPORT.sub(lambda hit: "" if hit[2] != "*" and hit[1].startswith(BASE)
                        and after.get(hit[2]) == new_package
                        and (old_package != new_package or (new_package, hit[2]) not in before) else hit[0], source)
    for name in sorted(needed):
        source = add_import(source, f"import {full(after[name])}.{name};\n")
    return source


def add_import(source, line):
    """Insert an import in order among the project's own imports."""
    if line in source:
        return source
    own = [hit for hit in IMPORT.finditer(source) if hit[1].startswith(BASE)]
    for hit in own:
        if hit[0] > line:
            return source[:hit.start()] + line + source[hit.start():]
    if own:
        return source[:own[-1].end()] + line + source[own[-1].end():]
    package = re.search(r"^package [^\n]+\n", source, re.M)
    rest = source[package.end():]
    return source[:package.end()] + "\n" + line + (rest if rest.startswith("\n") else "\n" + rest)


def run(phase, dry):
    listed = {name: (old, new) for old, new, names in PHASES[phase] for name in names.split()}
    location = {path.stem: (path, package) for path, package in java_files()}
    moving = {}
    for name, (old, new) in listed.items():
        if name not in location:
            print(f"không thấy, bỏ qua: {name}")
        elif location[name][1] == old:
            moving[name] = new
        elif location[name][1] != new:
            print(f"đang ở {location[name][1]}, bỏ qua: {name}")

    before = {(package, name) for name, (_, package) in location.items()}
    # Files merged after the move may still expect a class in its old package.
    before |= {(old, name) for name, (old, _) in listed.items() if name in location}
    after = {name: moving.get(name, package) for name, (_, package) in location.items()}
    edited = 0
    for name, (path, package) in location.items():
        source = path.read_text(encoding="utf-8")
        text = fix_imports(source, package, after[name], before, after)
        text = rename_references(text, listed)
        text = re.sub(r"^package [\w.]+;", f"package {full(after[name])};", text, count=1, flags=re.M)
        edited += write(path, text, dry)
    for root in TEXT_ROOTS:
        start = ROOT / root
        for path in [start] if start.is_file() else sorted(start.rglob("*")):
            if not path.is_file() or path == Path(__file__).resolve() or "__pycache__" in path.parts:
                continue
            try:
                source = path.read_text(encoding="utf-8")
            except UnicodeDecodeError:
                continue
            edited += write(path, rename_references(source, listed), dry)

    for name, new in moving.items():
        path, package = location[name]
        target = path.parents[len(package.split("."))] / folder(new) / path.name
        print(f"{package}.{name} -> {new}")
        if not dry:
            target.parent.mkdir(parents=True, exist_ok=True)
            subprocess.run(["git", "mv", str(path), str(target)], cwd=ROOT, check=True)
            if not any(path.parent.iterdir()):
                path.parent.rmdir()
    print(f"{'sẽ ' if dry else ''}dời {len(moving)} file, sửa {edited} file")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--phase", type=int, choices=sorted(PHASES), required=True)
    parser.add_argument("--dry", action="store_true", help="list the changes without making them")
    options = parser.parse_args()
    run(options.phase, options.dry)
