package com.company.logicstic.integration.lark.bot;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class LarkNotificationCardTest {

    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final UUID LOAD = UUID.fromString("5a6d24e0-ba7d-4fac-af1c-2548964fcb2a");
    private static final UUID PERSON = UUID.fromString("0b6cd3a2-6a0f-4a43-9f0e-4a5b4d0a1c11");

    private static LarkNotificationDelivery delivery(String eventType, String severity, String key, String message) {
        return new LarkNotificationDelivery(
                UUID.randomUUID(), 1, "Tiêu đề", message, severity, eventType, key, PERSON, "Nguyễn Văn A", null, null);
    }

    private static String render(LarkNotificationDelivery delivery, boolean inGroup, String appUrl) {
        return JSON.writeValueAsString(LarkNotificationCard.render(delivery, inGroup, appUrl));
    }

    @Test
    void loadAlertLinksToTheLoadAndUsesTheSeverityColour() {
        String card = render(
                delivery("LOAD_OVERDUE", "HIGH", "load-overdue:" + LOAD + ":1766390400", "Quá hạn"),
                false,
                "https://app.example.test");

        var root = JSON.readTree(card);
        assertThat(root.at("/schema").asString()).isEqualTo("2.0");
        assertThat(root.at("/header/template").asString()).isEqualTo("orange");
        assertThat(root.at("/header/title/content").asString()).isEqualTo("Tiêu đề");
        assertThat(root.at("/body/elements/1/behaviors/0/default_url").asString())
                .isEqualTo("https://app.example.test/loads/show/" + LOAD);
    }

    @Test
    void driverDocumentNamesTheDriverOnlyInTheGroup() {
        var expiry = delivery("DRIVER_DOCUMENT_EXPIRY", "MEDIUM", "driver-expiry:LICENSE:x", "GPLX sắp hết hạn");

        assertThat(render(expiry, true, "https://app.example.test"))
                .contains("Tài xế: Nguyễn Văn A")
                .contains("/drivers/" + PERSON);
        assertThat(render(expiry, false, "https://app.example.test"))
                .doesNotContain("Nguyễn Văn A")
                .doesNotContain("open_url");
    }

    @Test
    void userTextStaysPlainAndBounded() {
        String card = render(
                delivery(
                        "LOAD_EXCEPTION",
                        "CRITICAL",
                        null,
                        "<at id=all></at> [link](https://evil.test) " + "x".repeat(5000)),
                true,
                "");

        var root = JSON.readTree(card);
        assertThat(root.at("/body/elements/0/text/tag").asString()).isEqualTo("plain_text");
        assertThat(root.at("/body/elements")).hasSize(1);
        assertThat(card).doesNotContain("\"markdown\"").doesNotContain("lark_md");
        assertThat(card.length()).isLessThan(3000);
    }

    @Test
    void unknownKeyFormatHasNoLink() {
        assertThat(render(
                        delivery("LOAD_OVERDUE", "HIGH", "load-overdue:../../admin", "Quá hạn"),
                        true,
                        "https://app.example.test"))
                .doesNotContain("open_url");
    }
}
