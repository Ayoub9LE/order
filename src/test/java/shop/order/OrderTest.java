package shop.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

/** Ces tests tournent sans base de données : le port 1 ne répond jamais. */
@SpringBootTest(properties = "app.database-url=postgresql://u:p@127.0.0.1:1/orders")
@AutoConfigureMockMvc
class OrderTest {

    @Autowired
    MockMvc http;

    @Test
    void aliveWithoutDatabase() throws Exception {
        http.perform(get("/healthz")).andExpect(status().isOk());
    }

    @Test
    void notReadyWithoutDatabase() throws Exception {
        http.perform(get("/readyz")).andExpect(status().isServiceUnavailable());
    }

    @Test
    void rejectsAnEmptyOrder() throws Exception {
        http.perform(post("/checkout").contentType("application/json")
                .content("{\"cart_id\":\"a\",\"items\":[]}")).andExpect(status().is(422));
    }

    @Test
    void readsPasswordFromDatabaseUrl() {
        try (var ds = Database.create("postgresql://orders:p%40ss@db/orders")) {
            assertThat(ds.getJdbcUrl()).isEqualTo("jdbc:postgresql://db:5432/orders");
            assertThat(ds.getPassword()).isEqualTo("p@ss");
        }
    }
}
