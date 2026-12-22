package com.company.logicstic.service.payroll;

import com.company.logicstic.dto.payroll.PayslipView;
import com.company.logicstic.entity.Payslip;
import com.company.logicstic.exception.BadRequestException;
import com.company.logicstic.exception.ResourceNotFoundException;
import com.company.logicstic.repository.EmployeeRepository;
import com.company.logicstic.repository.PayrollRunItemRepository;
import com.company.logicstic.repository.PayrollRunRepository;
import com.company.logicstic.repository.PayslipRepository;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@Service
@RequiredArgsConstructor
public class PayslipService {
    private final PayrollRunRepository runs;
    private final PayrollRunItemRepository items;
    private final PayslipRepository payslips;
    private final EmployeeRepository employees;
    private final PayrollReconciliationService reconciliation;
    private final PayslipPdfRenderer renderer;
    private final ObjectMapper json;
    private final Clock clock;

    @Transactional
    public List<PayslipView> issue(UUID runId, UUID actor) {
        if (actor == null || !employees.existsById(actor)) {
            throw new BadRequestException("PAYSLIP_ACTOR_REQUIRED", "Persisted payroll actor required");
        }
        var run = runs.findByIdForUpdate(runId).orElseThrow(() -> new BadRequestException("Payroll run not found"));
        if (!Set.of("LOCKED", "PAYMENT_SCHEDULED", "COMPLETED").contains(run.getStatus())) {
            throw new BadRequestException("PAYSLIP_PAYROLL_NOT_LOCKED", "Payslips require locked payroll");
        }
        var sourceItems = items.findByPayrollRunIdOrderById(runId);
        reconciliation.requireFinalizable(run, sourceItems);
        var result = new ArrayList<PayslipView>();
        for (var item : sourceItems) {
            var existing = payslips.findByItemId(item.getId());
            if (existing.isPresent()) {
                result.add(view(existing.get()));
                continue;
            }
            var issued = OffsetDateTime.now(clock).truncatedTo(ChronoUnit.MICROS);
            var snapshot = new LinkedHashMap<String, Object>();
            snapshot.put("driverId", item.getDriver().getId());
            snapshot.put(
                    "employeeName",
                    item.getDriver().getFirstName() + " " + item.getDriver().getLastName());
            snapshot.put("payrollRunId", runId);
            snapshot.put("runNumber", run.getRunNumber());
            snapshot.put("payrollItemId", item.getId());
            snapshot.put("periodStart", run.getPayPeriod().getStartDate());
            snapshot.put("periodEnd", run.getPayPeriod().getEndDate());
            snapshot.put("currency", item.getCurrency());
            snapshot.put("issuedAt", issued);
            snapshot.put("issuedBy", actor);
            snapshot.put("incomeTaxAmount", item.getIncomeTaxAmount());
            snapshot.put("insuranceAmount", item.getInsuranceAmount());
            snapshot.put("approvedAt", run.getApprovedAt());
            snapshot.put("approvedBy", run.getApprovedBy());
            snapshot.put("lockedAt", run.getLockedAt());
            snapshot.put("lockedBy", run.getLockedBy());
            snapshot.put("calculation", json.readTree(item.getCalculationSnapshotJson()));
            String data = json.writeValueAsString(snapshot);
            byte[] pdf = renderer.render(json.readTree(data));
            var slip = new Payslip();
            slip.setItem(item);
            slip.setDriver(item.getDriver());
            slip.setSnapshotJson(data);
            slip.setIssuedAt(issued);
            slip.setIssuedBy(actor);
            slip.setPdfContent(pdf);
            slip.setRendererVersion(renderer.version());
            try {
                slip.setPdfSha256(HexFormat.of()
                        .formatHex(MessageDigest.getInstance("SHA-256").digest(pdf)));
            } catch (NoSuchAlgorithmException e) {
                throw new IllegalStateException(e);
            }
            payslips.saveAndFlush(slip);
            result.add(view(slip));
        }
        return List.copyOf(result);
    }

    @Transactional(readOnly = true)
    public PayslipView get(UUID id, UUID employee, boolean payrollRole) {
        return view(authorized(id, employee, payrollRole));
    }

    @Transactional(readOnly = true)
    public byte[] pdf(UUID id, UUID employee, boolean payrollRole) {
        var slip = authorized(id, employee, payrollRole);
        if (slip.getPdfContent() == null) {
            throw new BadRequestException(
                    "PAYSLIP_PDF_UNAVAILABLE", "Historical payslip has no persisted PDF artifact");
        }
        return slip.getPdfContent().clone();
    }

    private Payslip authorized(UUID id, UUID employee, boolean payrollRole) {
        var slip = payslips.findById(id).orElseThrow(() -> new ResourceNotFoundException("Payslip not found"));
        if (!payrollRole && !slip.getDriver().getId().equals(employee)) {
            throw new ResourceNotFoundException("Payslip not found");
        }
        return slip;
    }

    private PayslipView view(Payslip slip) {
        return new PayslipView(
                slip.getId(),
                slip.getItem().getId(),
                slip.getDriver().getId(),
                slip.getIssuedAt(),
                slip.getIssuedBy(),
                slip.getSnapshotJson(),
                "/api/payslips/" + slip.getId() + "/pdf",
                slip.getRendererVersion(),
                slip.getPdfSha256());
    }
}
