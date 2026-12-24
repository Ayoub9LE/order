package shop.order;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
class OrderController {

    record Line(@Positive int productId, @Positive @Max(1000) int quantity, @Positive int priceCents) {}

    record NewOrder(@NotNull @Size(min = 1, max = 64) String cartId,
                    @NotNull @Size(min = 1, max = 50) List<@NotNull @Valid Line> items) {}

    record Created(long id, long totalCents) {}

    record Order(long id, long totalCents, String platform, OffsetDateTime createdAt) {}

    static class NotFound extends RuntimeException {}

    private final JdbcClient db;
    private final TransactionTemplate transaction;
    private final String platform;
    private final long paymentDelayMs;

    OrderController(JdbcClient db, TransactionTemplate transaction,
                    @Value("${app.platform}") String platform,
                    @Value("${app.payment-delay-ms}") long paymentDelayMs) {
        this.db = db;
        this.transaction = transaction;
        this.platform = platform;
        this.paymentDelayMs = paymentDelayMs;
    }

    @PostMapping("/checkout")
    @ResponseStatus(HttpStatus.CREATED)
    Created checkout(@Valid @RequestBody NewOrder order) throws InterruptedException {
        long total = order.items().stream().mapToLong(i -> (long) i.quantity() * i.priceCents()).sum();
        pay();
        // Une seule transaction : la commande et ses lignes, ou rien.
        long id = transaction.execute(status -> {
            long orderId = db.sql("INSERT INTO orders (cart_id, total_cents, platform) VALUES (?, ?, ?) RETURNING id")
                    .params(order.cartId(), total, platform)
                    .query(Long.class).single();
            for (Line line : order.items()) {
                db.sql("INSERT INTO order_items (order_id, product_id, quantity, price_cents) VALUES (?, ?, ?, ?)")
                        .params(orderId, line.productId(), line.quantity(), line.priceCents())
                        .update();
            }
            return orderId;
        });
        return new Created(id, total);
    }

    @GetMapping("/orders/{order_id}")
    Order get(@PathVariable("order_id") long orderId) {
        return db.sql("SELECT id, total_cents, platform, created_at FROM orders WHERE id = ?")
                .param(orderId)
                .query((rs, n) -> new Order(rs.getLong("id"), rs.getLong("total_cents"),
                        rs.getString("platform"), rs.getObject("created_at", OffsetDateTime.class)))
                .optional()
                .orElseThrow(NotFound::new);
    }

    /** Prestataire de paiement simulé : il répond toujours oui, après un délai. */
    private void pay() throws InterruptedException {
        Thread.sleep(paymentDelayMs);
    }
}
