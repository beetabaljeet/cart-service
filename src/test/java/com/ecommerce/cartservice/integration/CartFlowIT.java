package com.ecommerce.cartservice.integration;

import com.ecommerce.cartservice.identity.CartOwner;
import com.ecommerce.cartservice.product.CatalogClient;
import com.ecommerce.cartservice.product.ProductCopy;
import com.ecommerce.cartservice.service.CartService;
import jakarta.servlet.http.Cookie;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Whole flow against real Redis and Kafka: catalog's item.updated fills the local price copy, guests and customers
 * fill carts, login merges them, and order service's order.confirmed takes the bought items out.
 * Catalog's HTTP API is mocked; it is only used when the local copy has no entry.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class CartFlowIT {

    @Container
    @ServiceConnection
    static KafkaContainer kafka = new KafkaContainer("apache/kafka:3.8.1");

    @Container
    @ServiceConnection(name = "redis")
    static GenericContainer<?> redis = new GenericContainer<>("redis:7-alpine").withExposedPorts(6379);

    private static final AtomicLong VERSION = new AtomicLong(1);

    @Autowired
    private MockMvc mvc;
    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;
    @Autowired
    private StringRedisTemplate redisTemplate;
    @Autowired
    private CartService cartService;
    @MockitoBean
    private CatalogClient catalogClient;

    @BeforeEach
    void setUp() {
        when(catalogClient.getProduct(anyString())).thenReturn(Optional.empty());
    }

    @Test
    void guestCartIsPricedFromItemUpdatedAndFollowsPriceChanges() throws Exception {
        String cornflakes = newItem("Corn Flakes", "2.52", 100);
        String weetabix = newItem("Weetabix", "9.98", 100);

        MvcResult first = addItem(null, null, cornflakes, 2);
        String guestId = guestIdFrom(first);
        addItem(null, guestId, weetabix, 1);

        mvc.perform(get("/cart").cookie(new Cookie("guestId", guestId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].product").value(cornflakes))
                .andExpect(jsonPath("$.items[0].quantity").value(2))
                .andExpect(jsonPath("$.items[1].product").value(weetabix))
                .andExpect(jsonPath("$.subtotal").value(15.02))
                .andExpect(jsonPath("$.tax").value(1.88))
                .andExpect(jsonPath("$.total").value(16.90));

        Long ttl = redisTemplate.getExpire("cart:guest:" + guestId, TimeUnit.SECONDS);
        assertThat(ttl).isBetween(Duration.ofDays(7).toSeconds() - 60, Duration.ofDays(7).toSeconds());

        long newer = VERSION.incrementAndGet();
        sendItemUpdated(weetabix, "Weetabix", "8.00", 100, true, newer);
        await().atMost(Duration.ofSeconds(15)).untilAsserted(() ->
                mvc.perform(get("/cart").cookie(new Cookie("guestId", guestId)))
                        .andExpect(jsonPath("$.items[1].unitPrice").value(8.00)));

        // A late, older event is ignored.
        sendItemUpdated(weetabix, "Weetabix", "1.00", 100, true, newer - 1);
        Thread.sleep(1000);
        mvc.perform(get("/cart").cookie(new Cookie("guestId", guestId)))
                .andExpect(jsonPath("$.items[1].unitPrice").value(8.00));
    }

    @Test
    void loginMergesTheGuestCartIntoTheCustomersCart() throws Exception {
        String cornflakes = newItem("Corn Flakes", "2.52", 100);
        String frosties = newItem("Frosties", "4.99", 100);
        String customer = "cust-" + UUID.randomUUID();

        addItem(customer, null, cornflakes, 1);
        String guestId = guestIdFrom(addItem(null, null, cornflakes, 2));
        addItem(null, guestId, frosties, 1);

        mvc.perform(post("/cart/merge").with(jwt().jwt(j -> j.subject(customer))).cookie(new Cookie("guestId", guestId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].product").value(cornflakes))
                .andExpect(jsonPath("$.items[0].quantity").value(3))
                .andExpect(jsonPath("$.items[1].product").value(frosties))
                .andExpect(jsonPath("$.items[1].quantity").value(1));

        assertThat(redisTemplate.hasKey("cart:guest:" + guestId)).isFalse();
        Long ttl = redisTemplate.getExpire("cart:user:" + customer, TimeUnit.SECONDS);
        assertThat(ttl).isGreaterThan(Duration.ofDays(29).toSeconds());

        // A second merge (app retried) changes nothing.
        mvc.perform(post("/cart/merge").with(jwt().jwt(j -> j.subject(customer))).cookie(new Cookie("guestId", guestId)))
                .andExpect(jsonPath("$.items[0].quantity").value(3));
    }

    @Test
    void orderConfirmedTakesTheBoughtItemsOutOnce() throws Exception {
        String cornflakes = newItem("Corn Flakes", "2.52", 100);
        String weetabix = newItem("Weetabix", "9.98", 100);
        String customer = "cust-" + UUID.randomUUID();
        addItem(customer, null, cornflakes, 3);
        addItem(customer, null, weetabix, 1);

        String eventId = UUID.randomUUID().toString();
        String orderId = UUID.randomUUID().toString();
        String event = """
                {"eventId":"%s","eventType":"OrderConfirmed","occurredAt":"2026-12-21T10:00:00Z",
                 "orderId":"%s","customerId":"%s",
                 "items":[{"catalogItemId":"%s","quantity":2,"unitPrice":2.52},
                          {"catalogItemId":"%s","quantity":1,"unitPrice":9.98}]}"""
                .formatted(eventId, orderId, customer, cornflakes, weetabix);
        kafkaTemplate.send("order.confirmed", orderId, event).get();
        // The same event again, as at-least-once delivery can do.
        kafkaTemplate.send("order.confirmed", orderId, event).get();

        await().atMost(Duration.ofSeconds(15)).untilAsserted(() ->
                mvc.perform(get("/cart").with(jwt().jwt(j -> j.subject(customer))))
                        .andExpect(jsonPath("$.items.length()").value(1))
                        .andExpect(jsonPath("$.items[0].product").value(cornflakes))
                        .andExpect(jsonPath("$.items[0].quantity").value(1)));
        Thread.sleep(1000);
        mvc.perform(get("/cart").with(jwt().jwt(j -> j.subject(customer))))
                .andExpect(jsonPath("$.items[0].quantity").value(1));
        assertThat(redisTemplate.hasKey("cart:processed:" + eventId)).isTrue();
    }

    @Test
    void addsFromManyPodsAtOnceAreNotLost() throws Exception {
        String cornflakes = newItem("Corn Flakes", "2.52", 1000);
        CartOwner owner = CartOwner.user("cust-" + UUID.randomUUID());
        ExecutorService pool = Executors.newFixedThreadPool(10);
        List<Callable<Object>> adds = new ArrayList<>();
        for (int i = 0; i < 40; i++) {
            adds.add(() -> cartService.addItem(owner, cornflakes, 1));
        }
        pool.invokeAll(adds);
        pool.shutdown();

        assertThat(cartService.getCart(owner).items().get(0).quantity()).isEqualTo(40);
    }

    @Test
    void itemWithoutALocalCopyIsReadFromCatalogUntilItemUpdatedArrives() throws Exception {
        String id = "late-" + UUID.randomUUID();
        when(catalogClient.getProduct(id)).thenReturn(Optional.of(
                new ProductCopy(id, "Late Item", new BigDecimal("3.00"), 10, true, ProductCopy.FROM_CATALOG_READ)));
        String customer = "cust-" + UUID.randomUUID();

        addItem(customer, null, id, 1);
        assertThat(redisTemplate.getExpire("cart:product:" + id, TimeUnit.SECONDS)).isPositive();

        sendItemUpdated(id, "Late Item", "3.50", 10, true, 0);
        await().atMost(Duration.ofSeconds(15)).untilAsserted(() ->
                mvc.perform(get("/cart").with(jwt().jwt(j -> j.subject(customer))))
                        .andExpect(jsonPath("$.items[0].unitPrice").value(3.50)));
        assertThat(redisTemplate.getExpire("cart:product:" + id, TimeUnit.SECONDS)).isEqualTo(-1);
    }

    @Test
    void itemsCatalogStopsSellingLeaveTheTotals() throws Exception {
        String frosties = newItem("Frosties", "4.99", 100);
        String customer = "cust-" + UUID.randomUUID();
        addItem(customer, null, frosties, 1);

        sendItemUpdated(frosties, "Frosties", "4.99", 100, false, VERSION.incrementAndGet());

        await().atMost(Duration.ofSeconds(15)).untilAsserted(() ->
                mvc.perform(get("/cart").with(jwt().jwt(j -> j.subject(customer))))
                        .andExpect(jsonPath("$.items").isEmpty())
                        .andExpect(jsonPath("$.unavailableItems[0].product").value(frosties))
                        .andExpect(jsonPath("$.total").value(0)));
    }

    @Test
    void malformedEventsGoToTheDeadLetterTopic() throws Exception {
        String key = "bad-" + UUID.randomUUID();
        kafkaTemplate.send("item.updated", key, "not json").get();

        try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(Map.of(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers(),
                ConsumerConfig.GROUP_ID_CONFIG, "test-" + UUID.randomUUID(),
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest",
                ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class,
                ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class))) {
            consumer.subscribe(List.of("item.updated.DLT"));
            List<ConsumerRecord<String, String>> seen = new ArrayList<>();
            await().atMost(Duration.ofSeconds(30)).until(() -> {
                consumer.poll(Duration.ofMillis(500)).forEach(seen::add);
                return seen.stream().anyMatch(r -> key.equals(r.key()));
            });
        }
    }

    private String newItem(String title, String price, int available) throws Exception {
        String id = title.toLowerCase().replace(' ', '-') + "-" + UUID.randomUUID().toString().substring(0, 8);
        sendItemUpdated(id, title, price, available, true, VERSION.incrementAndGet());
        await().atMost(Duration.ofSeconds(30)).until(() -> redisTemplate.hasKey("cart:product:" + id));
        return id;
    }

    private void sendItemUpdated(String id, String title, String price, int available, boolean active, long version)
            throws Exception {
        String event = """
                {"eventId":"%s","eventType":"ItemUpdated","occurredAt":"2026-12-21T10:00:00Z",
                 "catalogItemId":"%s","title":"%s","category":"cereal","price":%s,
                 "availableQuantity":%d,"active":%s,"version":%d}"""
                .formatted(UUID.randomUUID(), id, title, price, available, active, version);
        kafkaTemplate.send("item.updated", id, event).get();
    }

    private MvcResult addItem(String customer, String guestId, String product, int quantity) throws Exception {
        var request = post("/cart/items").contentType(MediaType.APPLICATION_JSON)
                .content("{\"product\":\"%s\",\"quantity\":%d}".formatted(product, quantity));
        if (customer != null) {
            request.with(jwt().jwt(j -> j.subject(customer)));
        }
        if (guestId != null) {
            request.cookie(new Cookie("guestId", guestId));
        }
        return mvc.perform(request).andExpect(status().isCreated()).andReturn();
    }

    private static String guestIdFrom(MvcResult result) {
        String setCookie = result.getResponse().getHeader(HttpHeaders.SET_COOKIE);
        assertThat(setCookie).startsWith("guestId=");
        return setCookie.substring("guestId=".length(), setCookie.indexOf(';'));
    }
}
