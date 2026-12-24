package shop.order;

import io.micrometer.core.instrument.Timer;
import io.micrometer.core.instrument.binder.jvm.JvmGcMetrics;
import io.micrometer.core.instrument.binder.jvm.JvmMemoryMetrics;
import io.micrometer.prometheusmetrics.PrometheusConfig;
import io.micrometer.prometheusmetrics.PrometheusMeterRegistry;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Stream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Santé, métriques et version : les mêmes adresses et les mêmes métriques que les services Python. */
@RestController
class Observability implements WebMvcConfigurer, HandlerInterceptor {

    private static final String SERVICE = "order";
    private static final String START = "start";
    private static final Set<String> TECHNICAL = Set.of("/healthz", "/readyz", "/metrics", "/version");
    private static final Duration[] BUCKETS = Stream.of(10, 25, 50, 100, 250, 500, 1000, 2500, 5000)
            .map(Duration::ofMillis).toArray(Duration[]::new);

    private final PrometheusMeterRegistry registry = new PrometheusMeterRegistry(PrometheusConfig.DEFAULT);
    private final JvmGcMetrics gc = new JvmGcMetrics();
    private final JdbcClient db;
    private final String version;
    private final String platform;
    private final double faultRate;

    Observability(JdbcClient db, @Value("${app.version}") String version,
                  @Value("${app.platform}") String platform, @Value("${app.fault-rate}") double faultRate) {
        this.db = db;
        this.version = version;
        this.platform = platform;
        this.faultRate = faultRate;
        new JvmMemoryMetrics().bindTo(registry); // utile pour comprendre un OOMKilled
        gc.bindTo(registry);
    }

    /** Liveness : le processus répond. Ne teste pas les dépendances. */
    @GetMapping("/healthz")
    Map<String, String> healthz() {
        return Map.of("status", "ok");
    }

    /** Readiness : le service peut traiter du trafic. */
    @GetMapping("/readyz")
    ResponseEntity<Map<String, String>> readyz() {
        try {
            db.sql("SELECT 1").query(Integer.class).single();
            return ResponseEntity.ok(Map.of("status", "ready"));
        } catch (Exception e) {
            return ResponseEntity.status(503)
                    .body(Map.of("status", "not ready", "error", e.getClass().getSimpleName()));
        }
    }

    @GetMapping("/version")
    Map<String, String> version() {
        return Map.of("service", SERVICE, "version", version, "platform", platform);
    }

    @GetMapping(value = "/metrics", produces = "text/plain; version=0.0.4; charset=utf-8")
    String metrics() {
        return registry.scrape();
    }

    @Override
    public void addInterceptors(InterceptorRegistry interceptors) {
        interceptors.addInterceptor(this);
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws IOException {
        if (TECHNICAL.contains(request.getRequestURI()) || request.getAttribute(START) != null) {
            return true;
        }
        request.setAttribute(START, System.nanoTime());
        if (faultRate > 0 && ThreadLocalRandom.current().nextDouble() < faultRate) {
            response.setStatus(500);
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write("{\"detail\":\"panne simulée\"}");
            record(request, 500);
            return false;
        }
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler,
                                Exception error) {
        record(request, error == null ? response.getStatus() : 500);
    }

    private void record(HttpServletRequest request, int code) {
        if (!(request.getAttribute(START) instanceof Long start) || request.getAttribute("recorded") != null) {
            return;
        }
        request.setAttribute("recorded", true);
        // Modèle de route (/orders/{order_id}), pas l'URL réelle : sinon Prometheus
        // créerait une série par commande.
        Object pattern = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        String route = pattern == null || pattern.toString().equals("/**") ? "unmatched" : pattern.toString();
        registry.counter("http.requests", "service", SERVICE, "route", route,
                "method", request.getMethod(), "code", String.valueOf(code)).increment();
        Timer.builder("http.request.duration").tags("service", SERVICE, "route", route)
                .serviceLevelObjectives(BUCKETS).register(registry)
                .record(Duration.ofNanos(System.nanoTime() - start));
    }
}
