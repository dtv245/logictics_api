package com.company.logicstic.integration.lark.base;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.company.logicstic.integration.lark.LarkFailurePolicy;
import com.company.logicstic.integration.lark.config.LarkProperties;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.RestTemplate;

class LarkBaseClientTest {

    private final LarkProperties properties = new LarkProperties(
            false,
            null,
            null,
            null,
            "https://open.larksuite.com/",
            null,
            "https://open.larksuite.com",
            Duration.ofHours(1),
            Duration.ofMinutes(15),
            "tenant");

    @Test
    void encodesOpaquePageTokenAndPageSizeAsQueryParameters() {
        var http = mock(RestTemplate.class);
        var tokens = mock(LarkBaseTokenProvider.class);
        when(tokens.getTenantAccessToken()).thenReturn("token");
        when(http.exchange(
                        any(URI.class),
                        eq(HttpMethod.GET),
                        any(HttpEntity.class),
                        eq(LarkBaseClient.LarkRecordListResponse.class)))
                .thenReturn(new ResponseEntity<>(
                        new LarkBaseClient.LarkRecordListResponse(
                                0, "ok", new LarkBaseClient.LarkRecordListWrapper(false, null, 0, List.of())),
                        HttpStatus.OK));
        var client = new LarkBaseClient(properties, tokens, http, new LarkFailurePolicy(30));
        var token = "a+b/c=d&e?f#g h";

        client.listRecords("app token", "table/id", 50, token);

        var uri = ArgumentCaptor.forClass(URI.class);
        verify(http)
                .exchange(
                        uri.capture(),
                        eq(HttpMethod.GET),
                        any(HttpEntity.class),
                        eq(LarkBaseClient.LarkRecordListResponse.class));
        String rawQuery = uri.getValue().getRawQuery();
        assertEquals("page_size=50&page_token=a%2Bb%2Fc%3Dd%26e%3Ff%23g%20h", rawQuery);
        assertTrue(uri.getValue().getRawPath().endsWith("/apps/app%20token/tables/table%2Fid/records"));
    }
}
