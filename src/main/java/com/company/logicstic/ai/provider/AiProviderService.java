package com.company.logicstic.ai.provider;

import com.company.logicstic.ai.config.AiProperties;
import com.company.logicstic.ai.llm.AiProvider;
import com.company.logicstic.ai.llm.LlmClient;
import com.company.logicstic.ai.llm.LlmConnection;
import com.company.logicstic.ai.llm.LlmProviderApi;
import com.company.logicstic.ai.llm.LlmProviderException;
import com.company.logicstic.ai.llm.LlmProviderException.Reason;
import com.company.logicstic.ai.llm.LlmSelector;
import com.company.logicstic.ai.provider.dto.AiProviderDtos;
import com.company.logicstic.entity.AiProviderSetting;
import com.company.logicstic.exception.ApiException;
import com.company.logicstic.repository.AiProviderSettingRepository;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The AI provider each company uses for dispatch: its own choice and key when it made one, otherwise
 * the server's {@code AI_LLM_*} configuration.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AiProviderService implements LlmSelector {

    public static final String CHOICE_SERVER = "Server";

    /** Listed by the providers next to their text models; dispatch cannot use them. */
    private static final Pattern NOT_FOR_TEXT =
            Pattern.compile("whisper|tts|audio|image|embed|guard|live", Pattern.CASE_INSENSITIVE);

    private final AiProviderSettingRepository settings;
    private final AiCredentialCipher cipher;
    private final AiProperties properties;
    private final LlmClient serverClient;
    private final List<LlmProviderApi> apis;
    private final Clock clock;

    /** Provider and model in use, for display. */
    public record InUse(String provider, String model) {}

    @Override
    public Optional<Selection> forTenant(String tenantId) {
        var chosen = settings.findByTenantIdAndActiveTrue(tenantId);
        return chosen.isPresent() ? chosen.flatMap(this::companySelection) : serverSelection();
    }

    public InUse inUse(String tenantId) {
        return settings.findByTenantIdAndActiveTrue(tenantId)
                .map(setting -> AiProvider.ofLabel(setting.getProvider())
                        .map(provider -> new InUse(provider.getLabel(), modelOf(provider, setting.getModel())))
                        .orElse(new InUse(AiProperties.PROVIDER_NONE, "")))
                .orElseGet(() -> new InUse(properties.defaultProvider(), properties.activeModel()));
    }

    @Transactional(readOnly = true)
    public AiProviderDtos.SettingsView view(String tenantId) {
        Map<String, AiProviderSetting> saved = settings.findByTenantId(tenantId).stream()
                .collect(Collectors.toMap(AiProviderSetting::getProvider, Function.identity()));
        String choice = saved.values().stream()
                .filter(AiProviderSetting::isActive)
                .map(AiProviderSetting::getProvider)
                .findFirst()
                .orElse(CHOICE_SERVER);
        var server = serverSelection()
                .map(selection ->
                        new AiProviderDtos.ServerView(selection.provider().getLabel(), selection.model()))
                .orElse(new AiProviderDtos.ServerView(AiProperties.PROVIDER_NONE, null));
        var providers = Arrays.stream(AiProvider.values())
                .map(provider -> providerView(provider, saved.get(provider.getLabel())))
                .toList();
        return new AiProviderDtos.SettingsView(choice, cipher.isConfigured(), server, providers);
    }

    @Transactional
    public AiProviderDtos.SettingsView save(AiProviderDtos.SaveRequest request, UUID actorId, String tenantId) {
        settings.deactivateAll(tenantId);
        if (!CHOICE_SERVER.equals(request.choice())) {
            AiProviderSetting setting = settings.findByTenantIdAndProvider(tenantId, request.choice())
                    .orElseGet(() -> newSetting(tenantId, request.choice()));
            AiProvider.ofLabel(request.choice()).ifPresent(provider -> {
                setting.setModel(request.model());
                storeKey(setting, provider, request.apiKey());
            });
            setting.setActive(true);
            setting.setUpdatedById(actorId);
            setting.setUpdatedAt(OffsetDateTime.now(clock));
            settings.saveAndFlush(setting);
        }
        log.info("AI provider for tenantId={} set to {} by employeeId={}", tenantId, request.choice(), actorId);
        return view(tenantId);
    }

    /** Forgets a saved key. When that provider was in use, the company goes back to the server's setting. */
    @Transactional
    public AiProviderDtos.SettingsView removeKey(AiProvider provider, UUID actorId, String tenantId) {
        settings.findByTenantIdAndProvider(tenantId, provider.getLabel()).ifPresent(setting -> {
            settings.delete(setting);
            settings.flush();
            log.info("AI key of {} for tenantId={} removed by employeeId={}", provider, tenantId, actorId);
        });
        return view(tenantId);
    }

    /** Asks the provider for its models with the given or saved key. Not transactional: it waits on the network. */
    public AiProviderDtos.TestResult test(AiProviderDtos.TestRequest request, String tenantId) {
        AiProvider provider = AiProvider.ofLabel(request.provider()).orElseThrow();
        String apiKey = request.apiKey() != null ? request.apiKey() : savedKey(provider, tenantId);
        List<String> models;
        try {
            models = apiOf(provider).models(LlmConnection.of(apiKey));
        } catch (LlmProviderException ex) {
            log.info("AI key check for {} on tenantId={} failed: {}", provider, tenantId, ex.getReason());
            Reason reason = ex.getReason() == Reason.EMPTY_RESPONSE ? Reason.UNAVAILABLE : ex.getReason();
            return new AiProviderDtos.TestResult(reason.name(), List.of());
        }
        String status = models.contains(modelOf(provider, request.model())) ? "OK" : "MODEL_NOT_FOUND";
        return new AiProviderDtos.TestResult(
                status,
                models.stream()
                        .filter(model -> !NOT_FOR_TEXT.matcher(model).find())
                        .sorted()
                        .toList());
    }

    private Optional<Selection> companySelection(AiProviderSetting setting) {
        return AiProvider.ofLabel(setting.getProvider())
                .map(provider -> new Selection(
                        provider,
                        modelOf(provider, setting.getModel()),
                        // The key is decrypted only for the call itself.
                        request -> apiOf(provider)
                                .chat(LlmConnection.of(cipher.decrypt(setting.getApiKeyEncrypted())), request)));
    }

    private Optional<Selection> serverSelection() {
        return properties.llmRerankEnabled()
                ? Optional.of(new Selection(
                        AiProvider.GROQ, modelOf(AiProvider.GROQ, properties.activeModel()), serverClient))
                : Optional.empty();
    }

    private void storeKey(AiProviderSetting setting, AiProvider provider, String apiKey) {
        if (apiKey != null) {
            setting.setApiKeyEncrypted(cipher.encrypt(apiKey));
            setting.setApiKeyLast4(apiKey.substring(apiKey.length() - 4));
        } else if (setting.getApiKeyEncrypted() == null) {
            throw keyRequired(provider);
        }
    }

    private String savedKey(AiProvider provider, String tenantId) {
        return settings.findByTenantIdAndProvider(tenantId, provider.getLabel())
                .map(setting -> cipher.decrypt(setting.getApiKeyEncrypted()))
                .orElseThrow(() -> keyRequired(provider));
    }

    private LlmProviderApi apiOf(AiProvider provider) {
        return apis.stream()
                .filter(api -> api.provider() == provider)
                .findFirst()
                .orElseThrow();
    }

    private static AiProviderSetting newSetting(String tenantId, String provider) {
        AiProviderSetting setting = new AiProviderSetting();
        setting.setTenantId(tenantId);
        setting.setProvider(provider);
        return setting;
    }

    private static AiProviderDtos.ProviderView providerView(AiProvider provider, AiProviderSetting saved) {
        return new AiProviderDtos.ProviderView(
                provider.getLabel(),
                provider.getDefaultModel(),
                saved == null ? null : saved.getModel(),
                saved == null ? null : saved.getApiKeyLast4(),
                saved == null ? null : saved.getUpdatedAt());
    }

    private static String modelOf(AiProvider provider, String model) {
        return model == null || model.isBlank() ? provider.getDefaultModel() : model;
    }

    private static ApiException keyRequired(AiProvider provider) {
        return new ApiException(
                HttpStatus.BAD_REQUEST, "AI_API_KEY_REQUIRED", "Nhập khóa API của " + provider.getLabel() + ".");
    }
}
