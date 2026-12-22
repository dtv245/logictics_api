package com.company.logicstic.integration.lark.bot;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;

import com.company.logicstic.common.enums.NotificationEventType;
import com.company.logicstic.common.enums.NotificationSeverity;
import com.company.logicstic.service.alert.OperationalAlertScanner;
import com.company.logicstic.service.system.NotificationWriter;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Alerts, delivery queue and HTTP calls against PostgreSQL 16 and a local stand-in for Lark. */
@SpringBootTest(
        properties = {
            "spring.config.import=",
            "spring.flyway.enabled=true",
            "spring.flyway.locations=classpath:db/migration/tenant",
            "app.tenancy.enabled=false",
            "app.lark.enabled=true",
            "app.lark.app-id=cli_test",
            "app.lark.app-secret=test-secret",
            "app.lark.base.enabled=false",
            "app.lark.bot.enabled=true",
            "app.lark.bot.group-chat-id=oc_dispatch",
            "app.lark.bot.app-url=https://app.example.test/",
            // The tests call dispatch() themselves.
            "app.lark.bot.poll-interval=PT24H"
        })
class LarkBotPostgresTest {

    private static final PostgreSQLContainer DATABASE =
            new PostgreSQLContainer("postgres:16-alpine").withDatabaseName("lark_bot_test");
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final HttpServer LARK;
    private static final List<Sent> REQUESTS = new CopyOnWriteArrayList<>();
    /** Receiver to provider error code; anything absent is accepted. */
    private static final Map<String, Integer> ERRORS = new ConcurrentHashMap<>();

    private static volatile int outageStatus;

    static {
        DATABASE.start();
        try {
            LARK = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
        LARK.createContext(
                "/open-apis/auth/v3/tenant_access_token/internal",
                exchange -> reply(exchange, 200, "{\"code\":0,\"tenant_access_token\":\"t-test\",\"expire\":7200}"));
        LARK.createContext("/open-apis/im/v1/messages", exchange -> {
            JsonNode body = JSON.readTree(exchange.getRequestBody().readAllBytes());
            String receiver = body.get("receive_id").asString();
            REQUESTS.add(new Sent(
                    exchange.getRequestURI().getQuery().replace("receive_id_type=", ""),
                    receiver,
                    body.get("uuid").asString(),
                    body.get("content").asString(),
                    exchange.getRequestHeaders().getFirst("Authorization")));
            if (outageStatus != 0) {
                reply(exchange, outageStatus, "unavailable");
            } else if (ERRORS.containsKey(receiver)) {
                reply(exchange, 400, "{\"code\":" + ERRORS.get(receiver) + ",\"msg\":\"refused\"}");
            } else {
                reply(exchange, 200, "{\"code\":0,\"data\":{\"message_id\":\"om_" + REQUESTS.size() + "\"}}");
            }
        });
        LARK.start();
    }

    private record Sent(String type, String receiver, String key, String card, String authorization) {}

    private static void reply(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry properties) {
        properties.add("spring.datasource.url", DATABASE::getJdbcUrl);
        properties.add("spring.datasource.username", DATABASE::getUsername);
        properties.add("spring.datasource.password", DATABASE::getPassword);
        properties.add(
                "app.lark.base-url",
                () -> "http://127.0.0.1:" + LARK.getAddress().getPort());
    }

    @AfterAll
    static void stop() {
        LARK.stop(0);
        DATABASE.stop();
    }

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private NamedParameterJdbcTemplate named;

    @Autowired
    private NotificationWriter writer;

    @Autowired
    private OperationalAlertScanner scanner;

    @Autowired
    private LarkNotificationDispatcher dispatcher;

    @Autowired
    private LarkNotificationDeliveryStore store;

    @BeforeEach
    void reset() {
        REQUESTS.clear();
        ERRORS.clear();
        outageStatus = 0;
        jdbc.execute("TRUNCATE public.notifications, public.load_exceptions, public.loads, public.invoices,"
                + " public.customers, public.lark_user_mappings, public.employees, public.tenant_roles CASCADE");
    }

    private UUID employee(String email, String role, String status) {
        UUID id = UUID.randomUUID();
        UUID roleId = UUID.randomUUID();
        jdbc.update("INSERT INTO tenant_roles(id,name,normalized_name) VALUES (?,?,?)", roleId, role, role);
        jdbc.update("""
                INSERT INTO employees(id,email,first_name,last_name,salary_type,status,joined_date,
                    salary_amount,salary_currency,employee_type,role_id)
                VALUES (?,?,'Văn A','Nguyễn','HOURLY',?,now(),0,'VND',?,?)
                """, id, email, status, "DRIVER".equals(role) ? "DRIVER" : "OFFICE_STAFF", roleId);
        return id;
    }

    private void linkToLark(UUID employee, String openId, String email) {
        jdbc.update(
                "INSERT INTO lark_user_mappings(id,employee_id,open_id,email) VALUES (?,?,?,?)",
                UUID.randomUUID(),
                employee,
                openId,
                email);
    }

    private UUID load(String status, UUID dispatcher, Instant pickup, Instant delivery) {
        UUID customer = UUID.randomUUID();
        UUID id = UUID.randomUUID();
        jdbc.update(
                "INSERT INTO customers(id,name,status,is_vat_exempt) VALUES (?,'Khách ABC','ACTIVE',false)", customer);
        jdbc.update("""
                INSERT INTO loads(id,name,type,status,distance,is_in_proximity,customer_id,source,is_hazmat,
                    delivery_cost_amount,delivery_cost_currency,assigned_dispatcher_id,
                    requested_pickup_date,requested_delivery_date,
                    origin_address_city,origin_address_country,origin_address_line1,origin_address_state,
                    origin_address_zip_code,origin_location_latitude,origin_location_longitude,
                    destination_address_city,destination_address_country,destination_address_line1,
                    destination_address_state,destination_address_zip_code,
                    destination_location_latitude,destination_location_longitude)
                VALUES (?,'Gạo ST25','FTL',?,10,false,?,'MANUAL',false,100,'VND',?,?,?,
                    'HCM','VN','1','HCM','70000',10.7,106.6,'Hà Nội','VN','2','HN','10000',21.0,105.8)
                """, id, status, customer, dispatcher, at(pickup), at(delivery));
        return id;
    }

    private static OffsetDateTime at(Instant instant) {
        return instant == null ? null : instant.atOffset(ZoneOffset.UTC);
    }

    private void notification(UUID recipient, NotificationEventType type, String key) {
        assertThat(writer.create(named, recipient, "Tiêu đề", "Nội dung", key, NotificationSeverity.HIGH, type))
                .isTrue();
    }

    private List<Map<String, Object>> deliveries() {
        return jdbc.queryForList("""
                SELECT status, channel, attempts, last_error, lark_message_id
                FROM lark_notification_deliveries ORDER BY status, channel, last_error
                """);
    }

    @Test
    void linkedPersonIsMessagedDirectlyAndOnlyOnce() {
        UUID person = employee("a@company.test", "DISPATCHER", "ACTIVE");
        linkToLark(person, " ou_a ", "a@company.test");
        notification(person, NotificationEventType.LOAD_OVERDUE, "load-overdue:" + UUID.randomUUID() + ":1");

        dispatcher.dispatch();
        dispatcher.dispatch();

        assertThat(REQUESTS).singleElement().satisfies(sent -> {
            assertThat(sent.type()).isEqualTo("open_id");
            assertThat(sent.receiver()).isEqualTo("ou_a");
            assertThat(sent.key().length()).isLessThanOrEqualTo(50);
            assertThat(sent.authorization()).isEqualTo("Bearer t-test");
            assertThat(sent.card()).contains("https://app.example.test/loads/show/");
        });
        assertThat(deliveries())
                .singleElement()
                .satisfies(row -> assertThat(row)
                        .containsEntry("status", "SENT")
                        .containsEntry("channel", "OPEN_ID")
                        .containsEntry("lark_message_id", "om_1"));
    }

    @Test
    void unlinkedDriverIsReachedByEmailBeforeTheGroup() {
        UUID driver = employee("driver@company.test", "DRIVER", "ACTIVE");
        notification(driver, NotificationEventType.DRIVER_DOCUMENT_EXPIRY, "driver-expiry:LICENSE:1");

        dispatcher.dispatch();

        assertThat(REQUESTS)
                .extracting(Sent::type, Sent::receiver)
                .containsExactly(tuple("email", "driver@company.test"));
    }

    @Test
    void unreachablePeopleShareOneGroupMessagePerAlert() {
        for (String email : List.of("a@company.test", "b@company.test", "c@company.test")) {
            ERRORS.put(email, 230001);
            notification(employee(email, "ADMIN", "ACTIVE"), NotificationEventType.LOAD_OVERDUE, "load-overdue:same");
        }

        dispatcher.dispatch();

        assertThat(REQUESTS)
                .filteredOn(sent -> sent.type().equals("chat_id"))
                .singleElement()
                .satisfies(sent -> assertThat(sent.receiver()).isEqualTo("oc_dispatch"));
        assertThat(deliveries()).extracting(row -> row.get("status")).containsExactly("SENT", "SKIPPED", "SKIPPED");
        assertThat(deliveries())
                .extracting(row -> row.get("last_error"))
                .containsExactly(null, "GROUP_ALREADY_NOTIFIED", "GROUP_ALREADY_NOTIFIED");
    }

    @Test
    void privateNotificationNeverReachesTheGroup() {
        ERRORS.put("a@company.test", 230013);
        notification(
                employee("a@company.test", "PAYROLL", "ACTIVE"), NotificationEventType.PAYROLL_REMINDER, "payroll:1");

        dispatcher.dispatch();

        assertThat(REQUESTS).extracting(Sent::type).containsExactly("email");
        assertThat(deliveries())
                .singleElement()
                .satisfies(row -> assertThat(row)
                        .containsEntry("status", "SKIPPED")
                        .containsEntry("last_error", "RECIPIENT_NOT_ON_LARK"));
    }

    @Test
    void formerEmployeeIsNotMessagedPersonally() {
        UUID person = employee("gone@company.test", "DISPATCHER", "TERMINATED");
        linkToLark(person, "ou_gone", "gone@company.test");
        notification(person, NotificationEventType.LOAD_OVERDUE, "load-overdue:gone");

        dispatcher.dispatch();

        assertThat(REQUESTS).extracting(Sent::type).containsExactly("chat_id");
    }

    @Test
    void outageIsRetriedWithTheSameKeyAndStopsTheBatch() {
        for (int i = 0; i < 3; i++) {
            UUID person = employee(i + "@company.test", "DISPATCHER", "ACTIVE");
            linkToLark(person, "ou_" + i, i + "@company.test");
            notification(person, NotificationEventType.LOAD_OVERDUE, "load-overdue:" + i);
        }
        outageStatus = 503;
        dispatcher.dispatch();

        assertThat(REQUESTS).hasSize(1);
        Sent first = REQUESTS.getFirst();
        assertThat(deliveries()).extracting(row -> row.get("status")).containsOnly("PENDING");

        outageStatus = 0;
        jdbc.update("UPDATE lark_notification_deliveries SET next_attempt_at = now()");
        dispatcher.dispatch();

        assertThat(deliveries()).extracting(row -> row.get("status")).containsOnly("SENT");
        assertThat(REQUESTS.subList(1, 4))
                .filteredOn(sent -> sent.receiver().equals(first.receiver()))
                .singleElement()
                .satisfies(sent -> assertThat(sent.key()).isEqualTo(first.key()));
    }

    @Test
    void repeatedOutageEndsAsFailedAndRefusedCardIsNotRetried() {
        UUID person = employee("a@company.test", "DISPATCHER", "ACTIVE");
        linkToLark(person, "ou_a", "a@company.test");
        notification(person, NotificationEventType.LOAD_OVERDUE, "load-overdue:a");
        ERRORS.put("ou_a", 230020);
        for (int i = 0; i < 7; i++) {
            dispatcher.dispatch();
            jdbc.update("UPDATE lark_notification_deliveries SET next_attempt_at = now()");
        }
        assertThat(REQUESTS).hasSize(5);
        assertThat(deliveries())
                .singleElement()
                .satisfies(row ->
                        assertThat(row).containsEntry("status", "FAILED").containsEntry("last_error", "LARK_230020"));

        REQUESTS.clear();
        ERRORS.put("ou_a", 230099);
        notification(person, NotificationEventType.LOAD_OVERDUE, "load-overdue:b");
        dispatcher.dispatch();
        assertThat(REQUESTS).hasSize(1);
        assertThat(deliveries()).extracting(row -> row.get("last_error")).contains("LARK_230099");
    }

    @Test
    void historyIsNotReplayedWhenTheBotIsSwitchedOn() {
        UUID person = employee("a@company.test", "DISPATCHER", "ACTIVE");
        notification(person, NotificationEventType.LOAD_OVERDUE, "load-overdue:old");
        jdbc.update("UPDATE notifications SET created_date = now() - interval '25 hours'");

        dispatcher.dispatch();

        assertThat(REQUESTS).isEmpty();
        assertThat(deliveries()).isEmpty();
    }

    @Test
    void parallelInstancesNeverClaimTheSameDelivery() throws Exception {
        UUID person = employee("a@company.test", "DISPATCHER", "ACTIVE");
        for (int i = 0; i < 40; i++) {
            notification(person, NotificationEventType.LOAD_OVERDUE, "load-overdue:" + i);
        }
        store.enqueueRecent(Duration.ofHours(24));

        var claimed = new CopyOnWriteArrayList<UUID>();
        try (var pool = Executors.newFixedThreadPool(8)) {
            var workers = IntStream.range(0, 8)
                    .mapToObj(i -> pool.submit(() -> {
                        for (var next = store.claimNext(Duration.ofMinutes(2));
                                next.isPresent();
                                next = store.claimNext(Duration.ofMinutes(2))) {
                            claimed.add(next.get().notificationId());
                        }
                    }))
                    .toList();
            for (var worker : workers) {
                worker.get();
            }
        }
        assertThat(claimed).hasSize(40).doesNotHaveDuplicates();
    }

    @Test
    void scanAlertsTheAssignedDispatcherOncePerDeadline() {
        Instant now = Instant.now();
        UUID owner = employee("owner@company.test", "DISPATCHER", "ACTIVE");
        employee("other@company.test", "ADMIN", "ACTIVE");
        UUID late = load("IN_TRANSIT", owner, now.minusSeconds(90000), now.minusSeconds(3600));
        load("DELIVERED", owner, null, now.minusSeconds(3600));
        load("DRAFT", owner, null, now.minusSeconds(3600));
        load("IN_TRANSIT", owner, null, now.minus(Duration.ofDays(10)));
        load("DISPATCHED", owner, now.minusSeconds(600), now.plusSeconds(86400));

        assertThat(scanner.scan(named, now)).isEqualTo(2);
        assertThat(scanner.scan(named, now.plusSeconds(300))).isZero();
        assertThat(jdbc.queryForList("SELECT event_type FROM notifications ORDER BY event_type", String.class))
                .containsExactly("LOAD_DELIVERY_RISK", "LOAD_OVERDUE");
        assertThat(jdbc.queryForList("SELECT DISTINCT recipient_employee_id FROM notifications", UUID.class))
                .containsExactly(owner);
        assertThat(jdbc.queryForObject(
                        "SELECT message FROM notifications WHERE event_type='LOAD_OVERDUE'", String.class))
                .contains("Gạo ST25")
                .contains("Khách ABC")
                .contains("chưa ghi nhận đã giao");

        jdbc.update("UPDATE loads SET requested_delivery_date = ? WHERE id = ?", at(now.minusSeconds(1800)), late);
        assertThat(scanner.scan(named, now.plusSeconds(600))).isEqualTo(1);
    }

    @Test
    void unassignedLoadGoesToActiveAdminsAndDispatchers() {
        Instant now = Instant.now();
        UUID admin = employee("admin@company.test", "ADMIN", "ACTIVE");
        UUID dispatcherId = employee("dispatcher@company.test", "DISPATCHER", "ACTIVE");
        employee("left@company.test", "ADMIN", "TERMINATED");
        employee("driver@company.test", "DRIVER", "ACTIVE");
        load("OPEN", null, null, now.minusSeconds(60));

        assertThat(scanner.scan(named, now)).isEqualTo(2);
        assertThat(jdbc.queryForList("SELECT recipient_employee_id FROM notifications", UUID.class))
                .containsExactlyInAnyOrder(admin, dispatcherId);
    }

    @Test
    void incidentAlertsPeopleOtherThanTheReporter() {
        Instant now = Instant.now();
        UUID reporter = employee("reporter@company.test", "DISPATCHER", "ACTIVE");
        UUID admin = employee("admin@company.test", "ADMIN", "ACTIVE");
        UUID load = load("IN_TRANSIT", reporter, null, now.plusSeconds(86400));
        jdbc.update("""
                INSERT INTO load_exceptions(id,load_id,type,reason,occurred_at,reported_by_id,reported_by_name)
                VALUES (?,?,'ACCIDENT','Va chạm nhẹ',now(),?,'Người báo')
                """, UUID.randomUUID(), load, reporter);

        assertThat(scanner.scan(named, now)).isEqualTo(1);
        assertThat(jdbc.queryForMap("SELECT recipient_employee_id, severity, title FROM notifications"))
                .containsEntry("recipient_employee_id", admin)
                .containsEntry("severity", "CRITICAL")
                .containsEntry("title", "Sự cố lô hàng: Tai nạn");
    }

    @Test
    void draftInvoicesAreReportedOncePerLocalDayFromTheConfiguredHour() {
        employee("ketoan@company.test", "ACCOUNTANT", "ACTIVE");
        employee("dispatcher@company.test", "DISPATCHER", "ACTIVE");
        UUID customer = UUID.randomUUID();
        jdbc.update("INSERT INTO customers(id,name,status,is_vat_exempt) VALUES (?,'Khách','ACTIVE',false)", customer);
        jdbc.update("""
                INSERT INTO invoices(id,type,status,subtotal_amount,subtotal_currency,tax_total_amount,
                    tax_total_currency,total_amount,total_currency,customer_id,created_at)
                VALUES (?,'CUSTOMER','DRAFT',1,'VND',0,'VND',1,'VND',?,'2026-12-01T00:00:00Z')
                """, UUID.randomUUID(), customer);

        // 07:59, 08:00 and 20:00 in Viet Nam (UTC+7), then the next morning.
        assertThat(scanner.scan(named, Instant.parse("2026-12-20T00:59:00Z"))).isZero();
        assertThat(scanner.scan(named, Instant.parse("2026-12-20T01:00:00Z"))).isEqualTo(1);
        assertThat(scanner.scan(named, Instant.parse("2026-12-20T13:00:00Z"))).isZero();
        assertThat(scanner.scan(named, Instant.parse("2026-12-21T01:00:00Z"))).isEqualTo(1);
    }
}
