package shop.order;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class OrderApplication {

    public static void main(String[] args) throws Exception {
        // "java -jar order.jar migrate" : met la base à jour, puis s'arrête.
        if (args.length > 0 && args[0].equals("migrate")) {
            Migrate.run(System.getenv("DATABASE_URL"));
            return;
        }
        SpringApplication.run(OrderApplication.class, args);
    }
}
