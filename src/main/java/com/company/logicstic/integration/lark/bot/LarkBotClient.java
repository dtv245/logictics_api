package com.company.logicstic.integration.lark.bot;

import com.company.logicstic.exception.ApiException;
import com.company.logicstic.integration.lark.base.LarkBaseTokenProvider;
import com.company.logicstic.integration.lark.bot.LarkBotException.Reason;
import com.company.logicstic.integration.lark.config.LarkProperties;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.Map;
import java.util.Set;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestTemplate;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/** Sends one card through the im/v1 message API as the application's bot. */
@Component
@ConditionalOnProperty(prefix = "app.lark.bot", name = "enabled", havingValue = "true")
public class LarkBotClient {

    /** How a receiver is identified; the names are the allowed values of the channel column. */
    public enum Channel {
        OPEN_ID("open_id"),
        EMAIL("email"),
        GROUP("chat_id");

        private final String receiveIdType;

        Channel(String receiveIdType) {
            this.receiveIdType = receiveIdType;
        }
    }

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final int INVALID_PARAMETER = 230001;
    /** Not in the group, no availability, resigned, unknown receiver, bot muted by user, group dissolved. */
    private static final Set<Integer> UNREACHABLE = Set.of(230002, 230013, 230029, 230034, 230053, 232009);
    /** Frequency limits and "message is being sent". */
    private static final Set<Integer> TEMPORARY = Set.of(99991400, 230020, 230049);

    private static final Set<Integer> INVALID_TOKEN = Set.of(99991661, 99991663);

    private final LarkProperties properties;
    private final LarkBaseTokenProvider tokens;
    private final RestTemplate http;

    public LarkBotClient(LarkProperties properties, LarkBaseTokenProvider tokens, RestTemplate http) {
        this.properties = properties;
        this.tokens = tokens;
        this.http = http;
    }

    /**
     * @param requestKey at most 50 characters; Lark accepts one message per key within an hour, which
     *     makes a retry after a lost response safe
     * @return the Lark message id
     */
    public String send(Channel channel, String receiver, Map<String, Object> card, String requestKey) {
        String url = properties.baseUrl().replaceAll("/+$", "") + "/open-apis/im/v1/messages?receive_id_type="
                + channel.receiveIdType;
        Map<String, String> body = Map.of(
                "receive_id",
                receiver,
                "msg_type",
                "interactive",
                "content",
                JSON.writeValueAsString(card),
                "uuid",
                requestKey);
        try {
            SendResponse response = http.exchange(
                            url, HttpMethod.POST, new HttpEntity<>(body, headers()), SendResponse.class)
                    .getBody();
            if (response == null) {
                throw new LarkBotException(Reason.RETRY, "EMPTY_RESPONSE");
            }
            if (response.code() == null || response.code() != 0) {
                throw rejected(channel, response.code());
            }
            return response.data() == null ? null : response.data().messageId();
        } catch (RestClientResponseException ex) {
            int status = ex.getStatusCode().value();
            if (status == 429 || status == 408 || status >= 500) {
                throw new LarkBotException(Reason.RETRY, "HTTP_" + status);
            }
            Integer code = providerCode(ex);
            if (status == 401 && code == null) {
                tokens.invalidateCache();
                throw new LarkBotException(Reason.RETRY, "HTTP_401");
            }
            throw rejected(channel, code);
        } catch (RestClientException ex) {
            throw new LarkBotException(Reason.RETRY, "TRANSPORT");
        }
    }

    private HttpHeaders headers() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        try {
            headers.setBearerAuth(tokens.getTenantAccessToken());
        } catch (ApiException ex) {
            // The provider has already logged the cause without credentials.
            throw new LarkBotException(Reason.RETRY, ex.getCode());
        }
        return headers;
    }

    private LarkBotException rejected(Channel channel, Integer code) {
        if (code == null) {
            return new LarkBotException(Reason.REJECTED, "INVALID_RESPONSE");
        }
        if (INVALID_TOKEN.contains(code)) {
            tokens.invalidateCache();
            return new LarkBotException(Reason.RETRY, "LARK_" + code);
        }
        // An address Lark does not know is reported as a bad parameter; the group message that
        // follows carries the same card, so a genuinely invalid card still surfaces there.
        boolean unknownPerson = channel != Channel.GROUP && code == INVALID_PARAMETER;
        Reason reason = TEMPORARY.contains(code)
                ? Reason.RETRY
                : UNREACHABLE.contains(code) || unknownPerson ? Reason.UNREACHABLE : Reason.REJECTED;
        return new LarkBotException(reason, "LARK_" + code);
    }

    private static Integer providerCode(RestClientResponseException ex) {
        try {
            var code = JSON.readTree(ex.getResponseBodyAsByteArray()).get("code");
            return code != null && code.isIntegralNumber() && code.canConvertToInt() ? code.intValue() : null;
        } catch (JacksonException unreadable) {
            return null;
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record SendResponse(Integer code, Data data) {
        @JsonIgnoreProperties(ignoreUnknown = true)
        record Data(@JsonProperty("message_id") String messageId) {}
    }
}
