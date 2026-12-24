package shop.order;

import com.zaxxer.hikari.HikariDataSource;
import java.nio.charset.StandardCharsets;
import org.springframework.core.io.ClassPathResource;

/** Applique schema.sql. À lancer avant de déployer une version qui en a besoin. */
final class Migrate {

    private Migrate() {}

    static void run(String databaseUrl) throws Exception {
        if (databaseUrl == null) {
            throw new IllegalStateException("DATABASE_URL est vide");
        }
        String sql = new ClassPathResource("schema.sql").getContentAsString(StandardCharsets.UTF_8);
        try (HikariDataSource ds = Database.create(databaseUrl);
             var connection = ds.getConnection();
             var statement = connection.createStatement()) {
            statement.execute(sql);
        }
        System.out.println("Schéma à jour");
    }
}
