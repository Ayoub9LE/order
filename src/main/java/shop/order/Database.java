package shop.order;

import com.zaxxer.hikari.HikariDataSource;
import java.net.URI;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Connexion PostgreSQL. DATABASE_URL vient de l'environnement, jamais du code. */
@Configuration
class Database {

    @Bean
    HikariDataSource dataSource(@Value("${app.database-url}") String url,
                                @Value("${app.db-pool-size}") int poolSize) {
        HikariDataSource ds = create(url);
        ds.setMaximumPoolSize(poolSize);
        ds.setMinimumIdle(1);
        ds.setConnectionTimeout(3000);
        ds.setInitializationFailTimeout(-1); // démarre même si la base est absente
        return ds;
    }

    /** Convertit postgresql://user:motdepasse@hote:5432/base (comme les services Python) en JDBC. */
    static HikariDataSource create(String url) {
        URI uri = URI.create(url);
        int port = uri.getPort() == -1 ? 5432 : uri.getPort();
        String query = uri.getRawQuery() == null ? "" : "?" + uri.getRawQuery();
        HikariDataSource ds = new HikariDataSource();
        ds.setJdbcUrl("jdbc:postgresql://" + uri.getHost() + ":" + port + uri.getPath() + query);
        if (uri.getUserInfo() != null) { // déjà décodé : %40 devient @
            String[] user = uri.getUserInfo().split(":", 2);
            ds.setUsername(user[0]);
            ds.setPassword(user.length > 1 ? user[1] : "");
        }
        return ds;
    }
}
