package demo.orders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.persistence.EntityManagerFactory;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.IntFunction;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/** Tests go through HTTP only, so the same tests run against the buggy and the fixed code. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OrderApiTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate jdbc;
    @Autowired EntityManagerFactory emf;

    @BeforeEach
    void cleanDatabase() {
        jdbc.update("delete from order_items");
        jdbc.update("delete from purchase_orders");
        jdbc.update("delete from products");
    }

    @Test
    void placesAnOrderAndReducesStock() throws Exception {
        long product = product("Keyboard", 10);
        mvc.perform(post("/orders").contentType(MediaType.APPLICATION_JSON).content(body("A-1", product, 2)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.total").value(200.0));
        assertThat(stock(product)).isEqualTo(8);
    }

    // Bug 1: bad input is accepted or ends in a 500

    @Test
    void negativeQuantityIsRejected() {
        long product = product("Keyboard", 10);
        assertThat(place(body("A-1", product, -5))).isEqualTo(400);
        assertThat(stock(product)).isEqualTo(10);
    }

    @Test
    void unknownProductReturns404() {
        assertThat(place(body("A-1", 999_999, 1))).isEqualTo(404);
    }

    @Test
    void outOfStockReturns409() {
        long product = product("Keyboard", 1);
        assertThat(place(body("A-1", product, 2))).isEqualTo(409);
    }

    // Bug 2: simultaneous orders sell stock that does not exist

    @Test
    void simultaneousOrdersNeverOversell() throws Exception {
        long product = product("Keyboard", 5);
        List<Integer> statuses = inParallel(20, i -> body("A-" + i, product, 1));
        assertThat(statuses).filteredOn(s -> s == 201).hasSize(5);
        assertThat(statuses).filteredOn(s -> s == 409).hasSize(15);
        assertThat(stock(product)).isZero();
    }

    // Bug 3: a client retry creates a second order

    @Test
    void retryDoesNotCreateASecondOrder() {
        long product = product("Keyboard", 10);
        assertThat(place(body("A-1", product, 1))).isEqualTo(201);
        assertThat(place(body("A-1", product, 1))).isEqualTo(201);
        assertThat(orderCount()).isEqualTo(1);
        assertThat(stock(product)).isEqualTo(9);
    }

    @Test
    void simultaneousRetriesCreateOneOrderEvenForTheLastItem() throws Exception {
        long product = product("Keyboard", 1);
        List<Integer> statuses = inParallel(8, i -> body("A-1", product, 1));
        assertThat(statuses).containsOnly(201);
        assertThat(orderCount()).isEqualTo(1);
        assertThat(stock(product)).isZero();
    }

    // Bug 4: listing orders runs extra queries for every order

    @Test
    void listingOrdersUsesOneQuery() throws Exception {
        for (int i = 0; i < 10; i++) {
            assertThat(place(body("A-" + i, product("Product " + i, 5), 1))).isEqualTo(201);
        }
        Statistics statistics = emf.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();
        mvc.perform(get("/orders")).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(10));
        assertThat(statistics.getPrepareStatementCount()).isEqualTo(1);
    }

    private long product(String name, int stock) {
        jdbc.update("insert into products (name, price, stock) values (?, 100.00, ?)", name, stock);
        return jdbc.queryForObject("select max(id) from products", Long.class);
    }

    private int stock(long product) {
        return jdbc.queryForObject("select stock from products where id = ?", Integer.class, product);
    }

    private int orderCount() {
        return jdbc.queryForObject("select count(*) from purchase_orders", Integer.class);
    }

    private static String body(String reference, long product, int quantity) {
        return """
                {"clientReference": "%s", "items": [{"productId": %d, "quantity": %d}]}
                """.formatted(reference, product, quantity);
    }

    /** MockMvc rethrows unhandled exceptions; a real server would answer 500. */
    private int place(String body) {
        try {
            return mvc.perform(post("/orders").contentType(MediaType.APPLICATION_JSON).content(body))
                    .andReturn().getResponse().getStatus();
        } catch (Exception unhandled) {
            return 500;
        }
    }

    private List<Integer> inParallel(int count, IntFunction<String> bodies) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(count);
        try {
            CountDownLatch start = new CountDownLatch(1);
            List<Future<Integer>> futures = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                String body = bodies.apply(i);
                futures.add(pool.submit(() -> {
                    start.await();
                    return place(body);
                }));
            }
            start.countDown();
            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> future : futures) {
                statuses.add(future.get(60, TimeUnit.SECONDS));
            }
            return statuses;
        } finally {
            pool.shutdownNow();
        }
    }
}
