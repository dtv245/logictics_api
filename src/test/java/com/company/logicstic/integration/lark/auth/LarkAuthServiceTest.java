package com.company.logicstic.integration.lark.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.company.logicstic.entity.Employee;
import com.company.logicstic.entity.EmployeeType;
import com.company.logicstic.entity.LarkUserMapping;
import com.company.logicstic.entity.TenantRole;
import com.company.logicstic.exception.ApiException;
import com.company.logicstic.integration.lark.config.LarkProperties;
import com.company.logicstic.repository.EmployeeRepository;
import com.company.logicstic.repository.LarkUserMappingRepository;
import com.company.logicstic.tenancy.TenantContext;
import com.company.logicstic.tenancy.TenantDataSourceService;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class LarkAuthServiceTest {

    @AfterEach
    void clearTenant() {
        TenantContext.clear();
    }

    @Mock
    private LarkAuthClient authClient;

    @Mock
    private EmployeeRepository employeeRepository;

    @Mock
    private LarkUserMappingRepository larkUserMappingRepository;

    private final ObjectProvider<TenantDataSourceService> noTenants =
            new StaticListableBeanFactory().getBeanProvider(TenantDataSourceService.class);

    private LarkProperties properties;
    private LarkAuthService authService;

    @BeforeEach
    void setUp() {
        properties = new LarkProperties(
                true,
                "cli_test_123",
                "sec_test_secret",
                "http://localhost:5173/auth/callback",
                "https://open.larksuite.com",
                "my-super-secret-jwt-key-with-more-than-256-bits-length!",
                "https://open.larksuite.com",
                Duration.ofHours(8),
                Duration.ofMinutes(15),
                "test-tenant");

        authService = new LarkAuthService(
                properties,
                authClient,
                employeeRepository,
                larkUserMappingRepository,
                noTenants,
                new InMemoryOAuthStateStore());
    }

    @Test
    @DisplayName("createState and validateState should succeed with matching returnTo")
    void stateValidation_success() {
        String returnTo = "/dashboard/loads";
        String state = authService.createState(returnTo);

        assertThat(state).isNotBlank();
        String validatedReturnTo = authService.validateState(state);
        assertThat(validatedReturnTo).isEqualTo(returnTo);
    }

    @Test
    @DisplayName("validateState with invalid state should throw BadRequest")
    void stateValidation_tampered_throwsBadRequest() {
        assertThatThrownBy(() -> authService.validateState("invalid_tampered_state"))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void expiredStateIsRejected() {
        String state = authService.createState("/dashboard");
        assertThatThrownBy(() -> authService.validateStateAt(
                        state,
                        System.currentTimeMillis() + properties.stateTtl().toMillis() + 1))
                .isInstanceOf(ApiException.class)
                .satisfies(
                        error -> assertThat(((ApiException) error).getMessage()).contains("expired"));
    }

    @Test
    void stateCanOnlyBeConsumedOnce() {
        String state = authService.createState("/dashboard");
        assertThat(authService.validateState(state)).isEqualTo("/dashboard");
        assertThatThrownBy(() -> authService.validateState(state))
                .isInstanceOf(ApiException.class)
                .satisfies(
                        error -> assertThat(((ApiException) error).getMessage()).contains("already been used"));
    }

    @Test
    void externalReturnToIsRejected() {
        assertThatThrownBy(() -> authService.createState("https://attacker.example/"))
                .isInstanceOf(ApiException.class)
                .satisfies(
                        error -> assertThat(((ApiException) error).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
    }

    @Test
    void issuedJwtContainsConfiguredIssuerAndExpiration() {
        String token = authService.createInternalToken(
                "subject",
                "employee@company.test",
                "test-tenant",
                List.of("DISPATCHER"),
                "Employee",
                UUID.randomUUID());

        Claims claims = authService.validateInternalToken(token);

        assertThat(claims.getIssuer()).isEqualTo(properties.jwtIssuer());
        assertThat(claims.getExpiration()).isNotNull();
    }

    @Test
    void jwtWithWrongIssuerIsRejected() {
        assertThatThrownBy(() -> authService.validateInternalToken(signedJwt("https://attacker.example", true, null)))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void jwtWithMissingIssuerIsRejected() {
        assertThatThrownBy(() -> authService.validateInternalToken(signedJwt(null, true, null)))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void jwtWithoutExpirationIsRejected() {
        assertThatThrownBy(() -> authService.validateInternalToken(signedJwt(properties.jwtIssuer(), false, null)))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void expiredJwtIsRejected() {
        assertThatThrownBy(() -> authService.validateInternalToken(signedJwt(
                        properties.jwtIssuer(), true, Date.from(Instant.now().minusSeconds(60)))))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void mappingFailureLogDoesNotContainLarkOpenId() {
        String openId = "sensitive-open-id-001";
        String email = "unmapped@company.test";
        stubUser(new LarkUserResponse(openId, null, null, email, null, "Unmapped", null, null, null));
        given(larkUserMappingRepository.findByOpenIdWithEmployee(openId)).willReturn(Optional.empty());
        given(larkUserMappingRepository.findAllByEmailWithEmployee(email)).willReturn(List.of());

        Logger logger = (Logger) LoggerFactory.getLogger(LarkAuthService.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            assertNotLinked();
        } finally {
            logger.detachAppender(appender);
            appender.stop();
        }

        assertThat(appender.list)
                .extracting(ILoggingEvent::getFormattedMessage)
                .noneMatch(message -> message.contains(openId));
    }

    @Test
    void concurrentBindingLogDoesNotContainLarkOpenId() {
        String openId = "sensitive-race-open-id-002";
        String email = "race@company.test";
        stubUser(new LarkUserResponse(openId, null, null, email, null, "Race", null, null, null));
        LarkUserMapping mapping = new LarkUserMapping();
        mapping.setId(UUID.randomUUID());
        mapping.setEmployee(createEmployee(email, "ACTIVE", "DISPATCHER"));
        mapping.setEmail(email);
        given(larkUserMappingRepository.findByOpenIdWithEmployee(openId))
                .willReturn(Optional.empty(), Optional.empty());
        given(larkUserMappingRepository.findAllByEmailWithEmployee(email)).willReturn(List.of(mapping));
        doThrow(new DataIntegrityViolationException("duplicate binding"))
                .when(larkUserMappingRepository)
                .bindFirstOpenIdIfMissing(mapping.getId(), openId, null, null, email);

        Logger logger = (Logger) LoggerFactory.getLogger(LarkAuthService.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            assertNotLinked();
        } finally {
            logger.detachAppender(appender);
            appender.stop();
        }

        assertThat(appender.list)
                .extracting(ILoggingEvent::getFormattedMessage)
                .noneMatch(message -> message.contains(openId));
    }

    @Test
    void invalidStateNeverExchangesCodeOrIssuesInternalToken() {
        assertThatThrownBy(() -> authService.handleCallback("code", "tampered", null, null, "/"))
                .isInstanceOf(ApiException.class);
        verifyNoInteractions(authClient, employeeRepository, larkUserMappingRepository);
    }

    @Test
    void replayedStateNeverExchangesCodeOrIssuesInternalToken() {
        String state = authService.createState("/");
        authService.validateState(state);
        assertThatThrownBy(() -> authService.handleCallback("code", state, null, null, null))
                .isInstanceOf(ApiException.class)
                .satisfies(
                        error -> assertThat(((ApiException) error).getMessage()).contains("already been used"));
        verifyNoInteractions(authClient, employeeRepository, larkUserMappingRepository);
    }

    @Test
    void missingCodeWithValidStateDoesNotExchangeCodeOrIssueInternalToken() {
        String state = authService.createState("/");
        assertThatThrownBy(() -> authService.handleCallback(" ", state, null, null, null))
                .isInstanceOf(ApiException.class)
                .satisfies(
                        error -> assertThat(((ApiException) error).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
        verifyNoInteractions(authClient, employeeRepository, larkUserMappingRepository);
    }

    @Test
    @DisplayName("Existing mapping -> login success without querying employee by email")
    void existingMapping_loginSuccess() {
        String state = authService.createState("/dashboard");
        String openId = "ou_existing_user";

        LarkTokenResponse tokenResponse = createTokenResponse(openId, "unmatched@lark.com");
        given(authClient.exchangeCodeForToken(anyString(), anyString())).willReturn(tokenResponse);
        given(authClient.extractUser(tokenResponse))
                .willReturn(new LarkUserResponse(
                        openId, "on_123", "usr_123", "unmatched@lark.com", null, "Existing User", null, null, null));

        Employee employee = createEmployee("linked.employee@company.com", "ACTIVE", "DISPATCHER");
        LarkUserMapping existingMapping = new LarkUserMapping();
        existingMapping.setOpenId(openId);
        existingMapping.setEmployee(employee);
        existingMapping.setEmail("linked.employee@company.com");

        given(larkUserMappingRepository.findByOpenIdWithEmployee(openId)).willReturn(Optional.of(existingMapping));

        LarkAuthService.LarkLoginResult result =
                authService.handleCallback("auth_code_123", state, null, null, "/dashboard");

        assertThat(result).isNotNull();
        assertThat(result.accessToken()).isNotBlank();
        assertThat(result.email()).isEqualTo("linked.employee@company.com");
        assertThat(result.roles()).contains("DISPATCHER");
        assertThat(result.employeeId()).isEqualTo(employee.getId());

        verifyNoInteractions(employeeRepository);
    }

    @Test
    @DisplayName("Existing mapping takes precedence over email lookup even if Lark email differs")
    void existingMapping_precedenceOverEmail() {
        String state = authService.createState("/dashboard");
        String openId = "ou_precedence_user";

        LarkTokenResponse tokenResponse = createTokenResponse(openId, "changed_lark_email@domain.com");
        given(authClient.exchangeCodeForToken(anyString(), anyString())).willReturn(tokenResponse);
        given(authClient.extractUser(tokenResponse))
                .willReturn(new LarkUserResponse(
                        openId, "on_123", "usr_123", "changed_lark_email@domain.com", null, "Name", null, null, null));

        Employee mappedEmployee = createEmployee("original@company.com", "ACTIVE", "ADMIN");
        LarkUserMapping mapping = new LarkUserMapping();
        mapping.setOpenId(openId);
        mapping.setEmployee(mappedEmployee);
        mapping.setEmail("original@company.com");

        given(larkUserMappingRepository.findByOpenIdWithEmployee(openId)).willReturn(Optional.of(mapping));

        LarkAuthService.LarkLoginResult result = authService.handleCallback("code_123", state, null, null, null);

        assertThat(result.email()).isEqualTo("original@company.com");
        assertThat(result.roles()).contains("ADMIN");
        verifyNoInteractions(employeeRepository);
    }

    @Test
    @DisplayName("An employee email match without a pre-created mapping is rejected")
    void emailMatchWithoutMapping_isRejected() {
        String email = "dispatcher@company.com";
        String openId = "ou_unmapped_employee";
        stubUser(new LarkUserResponse(openId, null, "usr_unmapped", email, null, "Employee", null, null, null));
        given(larkUserMappingRepository.findAllByEmailWithEmployee(email)).willReturn(List.of());

        assertNotLinked();

        verifyNoInteractions(employeeRepository);
        verify(larkUserMappingRepository, never())
                .bindFirstOpenIdIfMissing(any(), anyString(), any(), any(), anyString());
    }

    @Test
    @DisplayName("A pre-created email mapping without open_id is bound on first login")
    void precreatedEmailMapping_bindsOpenIdAndLogsIn() {
        String email = "dispatcher@company.com";
        String openId = "ou_precreated_user";
        String unionId = "on_precreated_user";
        stubUser(new LarkUserResponse(openId, unionId, "usr_precreated", email, null, "Dispatcher", null, null, null));
        Employee employee = createEmployee(email, "ACTIVE", "DISPATCHER");
        LarkUserMapping mapping = new LarkUserMapping();
        mapping.setId(UUID.randomUUID());
        mapping.setEmployee(employee);
        mapping.setEmail(email);
        given(larkUserMappingRepository.findAllByEmailWithEmployee(email)).willReturn(List.of(mapping));
        given(larkUserMappingRepository.bindFirstOpenIdIfMissing(
                        mapping.getId(), openId, unionId, "usr_precreated", email))
                .willReturn(1);

        LarkAuthService.LarkLoginResult result =
                authService.handleCallback("code", authService.createState("/operations"), null, null, null);

        assertThat(result.employeeId()).isEqualTo(employee.getId());
        assertThat(result.roles()).contains("DISPATCHER");
        verify(larkUserMappingRepository)
                .bindFirstOpenIdIfMissing(mapping.getId(), openId, unionId, "usr_precreated", email);
        verifyNoInteractions(employeeRepository);
    }

    @Test
    void mappedDriverIsForbiddenWithClearLoginError() {
        String openId = "ou_mapped_driver";
        stubUser(new LarkUserResponse(openId, null, null, "driver@company.com", null, "Driver", null, null, null));
        Employee driver = createEmployee("driver@company.com", "ACTIVE", "DRIVER");
        LarkUserMapping mapping = new LarkUserMapping();
        mapping.setOpenId(openId);
        mapping.setEmployee(driver);
        mapping.setEmail(driver.getEmail());
        given(larkUserMappingRepository.findByOpenIdWithEmployee(openId)).willReturn(Optional.of(mapping));

        assertThatThrownBy(() -> authService.handleCallback("code", authService.createState("/"), null, null, null))
                .isInstanceOf(ApiException.class)
                .satisfies(error -> {
                    ApiException apiError = (ApiException) error;
                    assertThat(apiError.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(apiError.getCode()).isEqualTo("DRIVER_LOGIN_NOT_ALLOWED");
                    assertThat(apiError.getMessage()).contains("Driver records cannot sign in through Lark");
                });
        verify(larkUserMappingRepository, never())
                .bindFirstOpenIdIfMissing(any(), anyString(), any(), any(), anyString());
    }

    @Test
    void duplicatePrecreatedEmailMappingsAreRejected() {
        String email = "duplicate-mapping@company.com";
        stubUser(new LarkUserResponse("ou_duplicate_mapping", null, null, email, null, "Duplicate", null, null, null));
        LarkUserMapping first = new LarkUserMapping();
        first.setEmployee(createEmployee(email, "ACTIVE", "DISPATCHER"));
        first.setEmail(email);
        LarkUserMapping second = new LarkUserMapping();
        second.setEmployee(createEmployee(email, "ACTIVE", "ACCOUNTANT"));
        second.setEmail(email);
        given(larkUserMappingRepository.findAllByEmailWithEmployee(email)).willReturn(List.of(first, second));

        assertNotLinked();
        verify(larkUserMappingRepository, never())
                .bindFirstOpenIdIfMissing(any(), anyString(), any(), any(), anyString());
    }

    @Test
    @DisplayName("Existing mapping + inactive mapped employee -> 403 LARK_EMPLOYEE_NOT_LINKED")
    void existingMapping_inactiveEmployee_throws403() {
        String state = authService.createState("/dashboard");
        String openId = "ou_mapped_inactive";

        LarkTokenResponse tokenResponse = createTokenResponse(openId, "any@lark.com");
        given(authClient.exchangeCodeForToken(anyString(), anyString())).willReturn(tokenResponse);
        given(authClient.extractUser(tokenResponse))
                .willReturn(new LarkUserResponse(openId, null, null, "any@lark.com", null, "User", null, null, null));

        Employee employee = createEmployee("emp@company.com", "TERMINATED", "DISPATCHER");
        LarkUserMapping mapping = new LarkUserMapping();
        mapping.setOpenId(openId);
        mapping.setEmployee(employee);

        given(larkUserMappingRepository.findByOpenIdWithEmployee(openId)).willReturn(Optional.of(mapping));

        assertThatThrownBy(() -> authService.handleCallback("code", state, null, null, null))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException apiEx = (ApiException) ex;
                    assertThat(apiEx.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(apiEx.getCode()).isEqualTo("LARK_EMPLOYEE_NOT_LINKED");
                });
    }

    @Test
    @DisplayName("No mapping + null/blank email -> no auto-link, 403 LARK_EMPLOYEE_NOT_LINKED")
    void noMapping_nullOrBlankEmail_throws403() {
        String state = authService.createState("/dashboard");
        String openId = "ou_no_email";

        LarkTokenResponse tokenResponse = createTokenResponse(openId, null);
        given(authClient.exchangeCodeForToken(anyString(), anyString())).willReturn(tokenResponse);
        given(authClient.extractUser(tokenResponse))
                .willReturn(new LarkUserResponse(openId, null, null, null, "   ", "No Email", null, null, null));

        given(larkUserMappingRepository.findByOpenIdWithEmployee(openId)).willReturn(Optional.empty());

        assertThatThrownBy(() -> authService.handleCallback("code", state, null, null, null))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    ApiException apiEx = (ApiException) ex;
                    assertThat(apiEx.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(apiEx.getCode()).isEqualTo("LARK_EMPLOYEE_NOT_LINKED");
                });

        verifyNoInteractions(employeeRepository);
    }

    @Test
    @DisplayName("Concurrent first-open-id binding reloads only the same mapped employee")
    void concurrentFirstOpenIdBinding_reloadsMatchingMapping() {
        String email = "race@company.com";
        String openId = "ou_race";
        stubUser(new LarkUserResponse(openId, null, null, email, null, "Race User", null, null, null));
        Employee employee = createEmployee(email, "ACTIVE", "DISPATCHER");
        LarkUserMapping precreated = new LarkUserMapping();
        precreated.setId(UUID.randomUUID());
        precreated.setEmployee(employee);
        precreated.setEmail(email);
        LarkUserMapping concurrent = new LarkUserMapping();
        concurrent.setOpenId(openId);
        concurrent.setEmployee(employee);
        concurrent.setEmail(email);
        given(larkUserMappingRepository.findByOpenIdWithEmployee(openId))
                .willReturn(Optional.empty())
                .willReturn(Optional.of(concurrent));
        given(larkUserMappingRepository.findAllByEmailWithEmployee(email)).willReturn(List.of(precreated));
        given(larkUserMappingRepository.bindFirstOpenIdIfMissing(precreated.getId(), openId, null, null, email))
                .willReturn(0);

        var result = authService.handleCallback("code", authService.createState("/"), null, null, null);

        assertThat(result.employeeId()).isEqualTo(employee.getId());
    }

    @Test
    @DisplayName("A first-login binding completed before the email lookup resolves to the same employee")
    void concurrentFirstOpenIdBindingVisibleBeforeEmailFallback_reloadsMatchingMapping() {
        String email = "race-visible@company.com";
        String openId = "ou_race_visible";
        stubUser(new LarkUserResponse(openId, null, null, email, null, "Race User", null, null, null));
        Employee employee = createEmployee(email, "ACTIVE", "DISPATCHER");
        LarkUserMapping bound = new LarkUserMapping();
        bound.setId(UUID.randomUUID());
        bound.setOpenId(openId);
        bound.setEmployee(employee);
        bound.setEmail(email);

        given(larkUserMappingRepository.findByOpenIdWithEmployee(openId))
                .willReturn(Optional.empty())
                .willReturn(Optional.of(bound));
        given(larkUserMappingRepository.findAllByEmailWithEmployee(email)).willReturn(List.of(bound));

        var result = authService.handleCallback("code", authService.createState("/"), null, null, null);

        assertThat(result.employeeId()).isEqualTo(employee.getId());
        verify(larkUserMappingRepository, never())
                .bindFirstOpenIdIfMissing(any(), anyString(), any(), any(), anyString());
    }

    @Test
    @DisplayName("Login without persistent mapping repository fails closed")
    void loginWithoutMappingRepository_throws403() {
        LarkAuthService minimalService = new LarkAuthService(
                properties, authClient, employeeRepository, null, noTenants, new InMemoryOAuthStateStore());

        String state = minimalService.createState("/minimal");
        String email = "minimal@company.com";
        String openId = "ou_minimal";

        LarkTokenResponse tokenResponse = createTokenResponse(openId, email);
        given(authClient.exchangeCodeForToken(anyString(), anyString())).willReturn(tokenResponse);
        given(authClient.extractUser(tokenResponse))
                .willReturn(new LarkUserResponse(openId, null, null, email, null, "Minimal", null, null, null));

        assertThatThrownBy(() -> minimalService.handleCallback("code", state, null, null, "/minimal"))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(((ApiException) ex).getCode()).isEqualTo("LARK_EMPLOYEE_NOT_LINKED");
                });
        verifyNoInteractions(employeeRepository);
    }

    @Test
    void callbackCannotTransferAnEmployeeRoleToAnotherTokenTenant() {
        String email = "admin@fixture.test";
        Employee employee = createEmployee(email, "ACTIVE", "ADMIN");
        var response = new LarkTokenResponse(0, "success", null);

        lenient()
                .when(authClient.exchangeCodeForToken(anyString(), anyString()))
                .thenReturn(response);
        lenient()
                .when(authClient.extractUser(response))
                .thenReturn(
                        new LarkUserResponse("fixture-subject", null, null, email, null, "Fixture", null, null, null));

        String state = authService.createState("/");
        TenantContext.setTenantId("another-physical-tenant");
        assertThatThrownBy(() -> authService.handleCallback("fixture-code", state, null, null, null))
                .isInstanceOf(ApiException.class)
                .satisfies(error -> assertThat(((ApiException) error).getCode()).isEqualTo("IDENTITY_TENANT_MISMATCH"));
        verifyNoInteractions(authClient, employeeRepository, larkUserMappingRepository);
        assertThat(TenantContext.getTenantId()).contains("another-physical-tenant");
    }

    @Test
    void unionMappingIsUsedWithoutEmailAndAfterMissingOpenMapping() {
        var user = new LarkUserResponse(" new-open ", " existing-union ", null, null, null, "Mapped", null, null, null);
        stubUser(user);
        Employee employee = createEmployee("mapped@company.test", "ACTIVE", "DISPATCHER");
        var mapping = new LarkUserMapping();
        mapping.setId(UUID.randomUUID());
        mapping.setEmployee(employee);
        mapping.setEmail("mapped@company.test");
        given(larkUserMappingRepository.findByUnionIdWithEmployee("existing-union"))
                .willReturn(Optional.of(mapping));
        given(larkUserMappingRepository.bindFirstOpenIdIfMissing(
                        mapping.getId(), "new-open", "existing-union", null, "mapped@company.test"))
                .willReturn(1);

        var result = authService.handleCallback("code", authService.createState("/"), null, null, null);

        assertThat(result.employeeId()).isEqualTo(employee.getId());
        verify(larkUserMappingRepository).findByOpenIdWithEmployee("new-open");
        verifyNoInteractions(employeeRepository);
        verify(larkUserMappingRepository, never()).saveAndFlush(any());
    }

    @Test
    void openMappingWinsBeforeUnionMapping() {
        stubUser(new LarkUserResponse("open", "union", null, null, null, "Mapped", null, null, null));
        Employee employee = createEmployee("mapped@company.test", "ACTIVE", "DISPATCHER");
        var mapping = new LarkUserMapping();
        mapping.setEmployee(employee);
        given(larkUserMappingRepository.findByOpenIdWithEmployee("open")).willReturn(Optional.of(mapping));

        assertThat(authService
                        .handleCallback("code", authService.createState("/"), null, null, null)
                        .employeeId())
                .isEqualTo(employee.getId());
        verify(larkUserMappingRepository, never()).findByUnionIdWithEmployee(anyString());
        verifyNoInteractions(employeeRepository);
    }

    @Test
    void emailAndIdentifiersAreNormalizedBeforeBindingPrecreatedMapping() {
        stubUser(new LarkUserResponse(
                " open ", " union ", " user ", "  Mixed@Company.TEST  ", null, "New", null, null, null));
        Employee employee = createEmployee("mixed@company.test", "ACTIVE", "DISPATCHER");
        LarkUserMapping mapping = new LarkUserMapping();
        mapping.setId(UUID.randomUUID());
        mapping.setEmployee(employee);
        mapping.setEmail(" Mixed@Company.TEST ");
        given(larkUserMappingRepository.findAllByEmailWithEmployee("mixed@company.test"))
                .willReturn(List.of(mapping));
        given(larkUserMappingRepository.bindFirstOpenIdIfMissing(
                        mapping.getId(), "open", "union", "user", "mixed@company.test"))
                .willReturn(1);

        authService.handleCallback("code", authService.createState("/"), null, null, null);

        verify(larkUserMappingRepository)
                .bindFirstOpenIdIfMissing(mapping.getId(), "open", "union", "user", "mixed@company.test");
        verifyNoInteractions(employeeRepository);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t\r\n"})
    void absentEmailIsForbidden(String email) {
        stubUser(new LarkUserResponse("open", null, null, email, null, "No email", null, null, null));
        assertNotLinked();
        verifyNoInteractions(employeeRepository);
        verify(larkUserMappingRepository, never()).saveAndFlush(any());
    }

    @Test
    void missingStableIdentifiersCannotCreateUnusableMapping() {
        stubUser(new LarkUserResponse(
                null, " ", "user-only", "employee@company.test", null, "No stable id", null, null, null));
        LarkUserMapping mapping = new LarkUserMapping();
        mapping.setId(UUID.randomUUID());
        mapping.setEmployee(createEmployee("employee@company.test", "ACTIVE", "DISPATCHER"));
        mapping.setEmail("employee@company.test");
        given(larkUserMappingRepository.findAllByEmailWithEmployee("employee@company.test"))
                .willReturn(List.of(mapping));
        assertNotLinked();
        verify(larkUserMappingRepository, never()).saveAndFlush(any());
    }

    @Test
    void concurrentConflictWithoutActiveWinnerIsForbidden() {
        stubUser(new LarkUserResponse("race", null, null, "race@company.test", null, "Race", null, null, null));
        LarkUserMapping mapping = new LarkUserMapping();
        mapping.setId(UUID.randomUUID());
        mapping.setEmployee(createEmployee("race@company.test", "ACTIVE", "DISPATCHER"));
        mapping.setEmail("race@company.test");
        given(larkUserMappingRepository.findAllByEmailWithEmployee("race@company.test"))
                .willReturn(List.of(mapping));
        given(larkUserMappingRepository.bindFirstOpenIdIfMissing(
                        mapping.getId(), "race", null, null, "race@company.test"))
                .willReturn(0);
        assertNotLinked();
    }

    private void assertNotLinked() {
        String state = authService.createState("/");
        assertThatThrownBy(() -> authService.handleCallback("code", state, null, null, null))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> {
                    assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(((ApiException) ex).getCode()).isEqualTo("LARK_EMPLOYEE_NOT_LINKED");
                });
    }

    private void stubUser(LarkUserResponse user) {
        var token = new LarkTokenResponse(0, "success", null);
        given(authClient.exchangeCodeForToken(anyString(), anyString())).willReturn(token);
        given(authClient.extractUser(token)).willReturn(user);
    }

    private String signedJwt(String issuer, boolean includeExpiration, Date expiration) {
        var builder = Jwts.builder().subject("subject");
        if (issuer != null) {
            builder.issuer(issuer);
        }
        if (includeExpiration) {
            builder.expiration(expiration == null ? Date.from(Instant.now().plusSeconds(300)) : expiration);
        }
        return builder.signWith(Keys.hmacShaKeyFor(properties.jwtSecret().getBytes(StandardCharsets.UTF_8)))
                .compact();
    }

    private Employee createEmployee(String email, String status, String roleName) {
        Employee employee = new Employee();
        employee.setId(UUID.randomUUID());
        employee.setEmail(email);
        employee.setFirstName("First");
        employee.setLastName("Last");
        employee.setStatus(status);
        employee.setEmployeeType("DRIVER".equalsIgnoreCase(roleName) ? EmployeeType.DRIVER : EmployeeType.OFFICE_STAFF);

        if (roleName != null) {
            TenantRole role = new TenantRole();
            role.setName(roleName);
            employee.setRole(role);
        }
        return employee;
    }

    private LarkTokenResponse createTokenResponse(String openId, String email) {
        LarkTokenResponse.LarkTokenData tokenData = new LarkTokenResponse.LarkTokenData(
                "u-mock-access-token",
                "Bearer",
                7200L,
                "ur-mock-refresh",
                2592000L,
                openId,
                "on_" + openId,
                "usr_123",
                "Mock User",
                "Mock",
                "https://avatar.com/mock.jpg",
                email,
                null,
                "+123456789");
        return new LarkTokenResponse(0, "success", tokenData);
    }

    @Test
    void revalidationRejectsDisabledEmployeeEvenWhileTokenIsNotExpired() {
        UUID employeeId = UUID.randomUUID();
        Employee employee = employee(employeeId, "user@example.test", "ACTIVE", "DISPATCHER");
        employee.setStatus("INACTIVE");
        when(employeeRepository.findByIdWithRole(employeeId)).thenReturn(Optional.of(employee));

        assertThatThrownBy(() -> authService.validateCurrentIdentity(
                        claims(employeeId, "user@example.test"), List.of("DISPATCHER")))
                .isInstanceOf(ApiException.class)
                .satisfies(
                        error -> assertThat(((ApiException) error).getCode()).isEqualTo("IDENTITY_EMPLOYEE_INACTIVE"));
    }

    @Test
    void revalidationRejectsDeletedEmployee() {
        UUID employeeId = UUID.randomUUID();
        when(employeeRepository.findByIdWithRole(employeeId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.validateCurrentIdentity(
                        claims(employeeId, "user@example.test"), List.of("DISPATCHER")))
                .isInstanceOf(ApiException.class)
                .satisfies(
                        error -> assertThat(((ApiException) error).getCode()).isEqualTo("IDENTITY_EMPLOYEE_NOT_FOUND"));
    }

    @Test
    void revalidationRejectsRoleRemovedAfterTokenWasIssued() {
        UUID employeeId = UUID.randomUUID();
        Employee employee = employee(employeeId, "user@example.test", "ACTIVE", "ACCOUNTANT");
        when(employeeRepository.findByIdWithRole(employeeId)).thenReturn(Optional.of(employee));

        assertThatThrownBy(() -> authService.validateCurrentIdentity(
                        claims(employeeId, "user@example.test"), List.of("DISPATCHER")))
                .isInstanceOf(ApiException.class)
                .satisfies(error -> assertThat(((ApiException) error).getCode()).isEqualTo("IDENTITY_ROLE_CHANGED"));
    }

    @Test
    void revalidationAcceptsCurrentActiveEmployeeAndRole() {
        UUID employeeId = UUID.randomUUID();
        Employee employee = employee(employeeId, "user@example.test", "ACTIVE", "DISPATCHER");
        when(employeeRepository.findByIdWithRole(employeeId)).thenReturn(Optional.of(employee));

        authService.validateCurrentIdentity(claims(employeeId, "user@example.test"), List.of("DISPATCHER"));

        verify(employeeRepository).findByIdWithRole(employeeId);
    }

    @Test
    void revalidationSkipsTokensWithoutEmployeeClaim() {
        Claims claims = mock(Claims.class);
        when(claims.get("employee_id", String.class)).thenReturn(null);

        authService.validateCurrentIdentity(claims, List.of("DISPATCHER"));

        verifyNoInteractions(employeeRepository);
    }

    @Test
    void sharedStateStoreRejectsReplayAcrossServiceInstances() {
        var store = new InMemoryOAuthStateStore();
        var first = new LarkAuthService(
                properties, authClient, employeeRepository, larkUserMappingRepository, noTenants, store);
        var second = new LarkAuthService(
                properties, authClient, employeeRepository, larkUserMappingRepository, noTenants, store);
        String state = first.createState("/dashboard");

        assertThat(second.validateState(state)).isEqualTo("/dashboard");
        assertThatThrownBy(() -> first.validateState(state))
                .isInstanceOf(ApiException.class)
                .satisfies(
                        error -> assertThat(((ApiException) error).getMessage()).contains("already been used"));
    }

    private Claims claims(UUID employeeId, String email) {
        Claims claims = mock(Claims.class);
        when(claims.get("employee_id", String.class)).thenReturn(employeeId.toString());
        // Some validation paths reject before the email claim is read.
        Mockito.lenient().when(claims.get("email", String.class)).thenReturn(email);
        return claims;
    }

    private Employee employee(UUID id, String email, String status, String roleName) {
        Employee employee = new Employee();
        employee.setId(id);
        employee.setEmail(email);
        employee.setFirstName("Test");
        employee.setLastName("User");
        employee.setStatus(status);
        TenantRole role = new TenantRole();
        role.setId(UUID.randomUUID());
        role.setName(roleName);
        role.setNormalizedName(roleName.toLowerCase(Locale.ROOT));
        employee.setRole(role);
        return employee;
    }
}
