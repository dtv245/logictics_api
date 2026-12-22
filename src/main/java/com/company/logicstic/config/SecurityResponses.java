package com.company.logicstic.config;

import com.company.logicstic.dto.ApiProblemResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import tools.jackson.databind.json.JsonMapper;

public final class SecurityResponses {
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private SecurityResponses() {}

    public static void write(
            HttpServletRequest request, HttpServletResponse response, int status, String code, String message)
            throws IOException {
        response.setStatus(status);
        response.setContentType("application/json");
        response.setHeader(RequestIds.HEADER, RequestIds.getOrCreate(request));
        response.setHeader("Cache-Control", "no-store");
        JSON.writeValue(
                response.getOutputStream(),
                ApiProblemResponse.failure(status, code, message, List.of(), Map.of(), request));
    }
}
