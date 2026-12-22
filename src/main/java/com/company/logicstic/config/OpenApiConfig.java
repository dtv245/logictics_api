package com.company.logicstic.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI logisticsApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("LogisticsX API")
                        .description("Transportation Management System API. Current routes are unversioned under /api; "
                                + "the info.version value identifies this contract release, not a URI version. "
                                + "Bearer authentication is required unless an operation is explicitly public. "
                                + "Shared response and error examples are documented in docs/api-error-contracts.md.")
                        .version("v1.0"))
                .components(new Components()
                        .addSecuritySchemes(
                                "bearerAuth",
                                new SecurityScheme()
                                        .type(SecurityScheme.Type.HTTP)
                                        .scheme("bearer")
                                        .bearerFormat("JWT")
                                        .description("JWT access token")))
                .addSecurityItem(new SecurityRequirement().addList("bearerAuth"));
    }

    /** Public endpoints are represented explicitly so they override the document-wide bearer requirement. */
    @Bean
    public OpenApiCustomizer publicEndpointSecurity() {
        return openApi -> {
            if (openApi.getPaths() == null) {
                return;
            }
            openApi.getPaths()
                    .forEach((path, pathItem) -> pathItem.readOperationsMap().forEach((method, operation) -> {
                        if (isPublic(path, method)) {
                            operation.setSecurity(new ArrayList<>());
                        }
                    }));
            ensureUniqueOperationIds(openApi);
        };
    }

    /** Supplies useful default grouping and summaries where a controller has no explicit OpenAPI annotation. */
    @Bean
    public OperationCustomizer operationMetadata() {
        return (operation, handlerMethod) -> {
            if (operation.getTags() == null || operation.getTags().isEmpty()) {
                operation.setTags(List.of(
                        humanize(handlerMethod.getBeanType().getSimpleName().replaceFirst("Controller$", ""))));
            }
            if (operation.getSummary() == null || operation.getSummary().isBlank()) {
                operation.setSummary(humanize(handlerMethod.getMethod().getName()));
            }
            return operation;
        };
    }

    private static boolean isPublic(String path, PathItem.HttpMethod method) {
        if (method == PathItem.HttpMethod.GET) {
            return List.of(
                                    "/actuator/health",
                                    "/health",
                                    "/health/live",
                                    "/health/ready",
                                    "/api/health",
                                    "/api/health/live",
                                    "/api/health/ready")
                            .contains(path)
                    || "/api/auth/lark/authorize".equals(path)
                    || "/api/auth/lark/login".equals(path);
        }
        if (method == PathItem.HttpMethod.POST) {
            return "/api/auth/lark/callback".equals(path)
                    || "/api/payroll/provider-callbacks/{provider}".equals(path)
                    || "/api/lark/events".equals(path);
        }
        return false;
    }

    private static void ensureUniqueOperationIds(OpenAPI openApi) {
        Set<String> used = new HashSet<>();
        openApi.getPaths()
                .forEach((path, pathItem) -> pathItem.readOperationsMap().forEach((method, operation) -> {
                    String existing = operation.getOperationId();
                    if (existing != null && !existing.isBlank() && used.add(existing)) {
                        return;
                    }
                    String base = method.name().toLowerCase(Locale.ROOT) + toPascalCase(path);
                    String candidate = base;
                    int suffix = 2;
                    while (!used.add(candidate)) {
                        candidate = base + suffix++;
                    }
                    operation.setOperationId(candidate);
                }));
    }

    private static String toPascalCase(String path) {
        String normalized = path.replaceAll("\\{([^}]+)}", "By $1")
                .replaceAll("[^A-Za-z0-9]+", " ")
                .trim();
        return humanize(normalized).replace(" ", "");
    }

    private static String humanize(String identifier) {
        String spaced = identifier
                .replaceFirst("Controller$", "")
                .replaceAll("([a-z0-9])([A-Z])", "$1 $2")
                .replace('_', ' ')
                .replace('-', ' ')
                .trim();
        if (spaced.isEmpty()) {
            return identifier;
        }
        StringBuilder result = new StringBuilder();
        for (String word : spaced.split("\\s+")) {
            if (!result.isEmpty()) {
                result.append(' ');
            }
            result.append(
                    word.equalsIgnoreCase("ai") ? "AI" : Character.toUpperCase(word.charAt(0)) + word.substring(1));
        }
        return result.toString();
    }
}
