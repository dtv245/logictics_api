package com.company.logicstic.controller.load;

import static org.hamcrest.Matchers.hasItem;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.logicstic.exception.GlobalExceptionHandler;
import com.company.logicstic.service.load.LoadCreationService;
import com.company.logicstic.service.load.LoadService;
import com.company.logicstic.service.rating.LoadPricingGuard;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class LoadRequestValidationTest {
    private final LoadService loadService = mock(LoadService.class);
    private final LoadPricingGuard pricingGuard = mock(LoadPricingGuard.class);
    private final LoadCreationService creation = mock(LoadCreationService.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new LoadController(loadService, pricingGuard, creation))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    @ParameterizedTest
    @MethodSource("invalidBodies")
    void invalidLoadRequestReturns400WithoutCallingService(String method, String path, String field, String json)
            throws Exception {
        RequestBuilder request = "POST".equals(method)
                ? post(path).contentType("application/json").content(json)
                : put(path, UUID.randomUUID()).contentType("application/json").content(json);

        mvc.perform(request)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[*].field", hasItem(field)));
        verifyNoInteractions(loadService, pricingGuard, creation);
    }

    private static Stream<Arguments> invalidBodies() {
        Stream.Builder<Arguments> cases = Stream.builder();
        for (String method : new String[] {"POST", "PUT"}) {
            String path = "POST".equals(method) ? "/api/loads" : "/api/loads/{id}";
            invalid(cases, method, path, "deliveryCostAmount", "10000000000000000.00");
            invalid(cases, method, path, "deliveryCostAmount", "1.234");
            invalid(cases, method, path, "deliveryCostAmount", "null");
            invalid(cases, method, path, "deliveryCostCurrency", "\"US1\"");
            invalid(cases, method, path, "deliveryCostCurrency", "\"USDX\"");
            invalid(cases, method, path, "deliveryCostCurrency", "\"\"");
            invalid(cases, method, path, "deliveryCostCurrency", "null");
            invalid(cases, method, path, "notes", "\"" + "x".repeat(2001) + "\"");
            invalid(cases, method, path, "unNumber", "\"" + "x".repeat(17) + "\"");
            invalid(cases, method, path, "externalSourceId", "\"" + "x".repeat(101) + "\"");
            invalid(cases, method, path, "externalBrokerReference", "\"" + "x".repeat(101) + "\"");
            cases.add(
                    Arguments.of(
                            method,
                            path,
                            "requestedDeliveryDate",
                            "{\"requestedPickupDate\":\"2026-11-04T08:00:00Z\",\"requestedDeliveryDate\":\"2026-11-03T08:00:00Z\"}"));
            cases.add(
                    Arguments.of(
                            method,
                            path,
                            "requestedDeliveryDate",
                            "{\"requestedPickupDate\":\"2026-11-04T08:00:00Z\",\"requestedDeliveryDate\":\"2026-11-04T08:00:00Z\"}"));
        }
        return cases.build();
    }

    private static void invalid(
            Stream.Builder<Arguments> cases, String method, String path, String field, String value) {
        cases.add(Arguments.of(method, path, field, "{\"" + field + "\":" + value + "}"));
    }
}
