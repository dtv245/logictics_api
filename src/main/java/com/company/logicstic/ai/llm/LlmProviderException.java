package com.company.logicstic.ai.llm;

import com.company.logicstic.exception.ApiException;
import lombok.Getter;
import org.springframework.http.HttpStatus;

/** A call to an external LLM service failed. */
@Getter
public class LlmProviderException extends ApiException {

    public enum Reason {
        KEY_REJECTED("PROVIDER_ERROR", "từ chối khóa API"),
        QUOTA_EXCEEDED("PROVIDER_ERROR", "báo đã hết hạn mức"),
        REQUEST_REJECTED("PROVIDER_ERROR", "từ chối yêu cầu"),
        UNAVAILABLE("PROVIDER_UNAVAILABLE", "hiện không kết nối được"),
        EMPTY_RESPONSE("EMPTY_RESPONSE", "trả về kết quả rỗng");

        private final String code;
        private final String message;

        Reason(String code, String message) {
            this.code = code;
            this.message = message;
        }
    }

    private final Reason reason;

    public LlmProviderException(AiProvider provider, Reason reason) {
        super(
                HttpStatus.BAD_GATEWAY,
                provider.name() + "_" + reason.code,
                provider.getLabel() + " " + reason.message + ".");
        this.reason = reason;
    }
}
