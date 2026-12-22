package com.company.logicstic.controller.payroll;

import com.company.logicstic.dto.payroll.PayrollPaymentEventView;
import com.company.logicstic.service.payroll.payment.PayrollCallbackService;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/payroll/provider-callbacks")
@RequiredArgsConstructor
public class PayrollCallbackController {

    private final PayrollCallbackService callbacks;

    @PostMapping("/{provider}")
    public PayrollPaymentEventView receive(
            @PathVariable String provider,
            @RequestBody String originalBody,
            @RequestHeader Map<String, String> headers) {
        return callbacks.receive(provider, originalBody, headers);
    }
}
