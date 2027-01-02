package com.company.logicstic.ai.llm;

import com.company.logicstic.ai.config.AiProperties;
import com.company.logicstic.ai.llm.LlmProviderException.Reason;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.function.Function;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.JsonNode;

/**
 * JSON calls to the LLM services, bounded by {@code app.ai.timeout-seconds}. The key travels in a header,
 * redirects are not followed, and neither the key nor the service's answer ends up in an error.
 */
@Component
public class LlmHttp {

    private final RestClient restClient;

    public LlmHttp(AiProperties properties) {
        Duration timeout = Duration.ofSeconds(properties.timeoutSeconds());
        var factory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(timeout).build());
        factory.setReadTimeout(timeout);
        this.restClient = RestClient.builder().requestFactory(factory).build();
    }

    JsonNode get(AiProvider provider, URI uri, String keyHeader, String keyValue) {
        return call(provider, client -> client.get().uri(uri).header(keyHeader, keyValue));
    }

    JsonNode post(AiProvider provider, URI uri, String keyHeader, String keyValue, Object body) {
        return call(
                provider,
                client -> client.post().uri(uri).header(keyHeader, keyValue).body(body));
    }

    private JsonNode call(AiProvider provider, Function<RestClient, RestClient.RequestHeadersSpec<?>> request) {
        JsonNode response;
        try {
            response = request.apply(restClient).retrieve().body(JsonNode.class);
        } catch (RestClientResponseException ex) {
            throw new LlmProviderException(provider, reasonOf(ex.getStatusCode(), ex.getResponseBodyAsString()));
        } catch (RestClientException ex) {
            throw new LlmProviderException(provider, Reason.UNAVAILABLE);
        }
        if (response == null) {
            throw new LlmProviderException(provider, Reason.EMPTY_RESPONSE);
        }
        return response;
    }

    private static Reason reasonOf(HttpStatusCode status, String body) {
        // Gemini answers a wrong key with 400 and this reason, Groq with 401.
        if (status.value() == 401 || status.value() == 403 || body.contains("API_KEY_INVALID")) {
            return Reason.KEY_REJECTED;
        }
        if (status.value() == 429) {
            return Reason.QUOTA_EXCEEDED;
        }
        return status.is5xxServerError() ? Reason.UNAVAILABLE : Reason.REQUEST_REJECTED;
    }
}
