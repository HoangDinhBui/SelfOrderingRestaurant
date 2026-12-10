package com.example.SelfOrderingRestaurant.Performance;

import com.example.SelfOrderingRestaurant.Entity.DinningTable;
import com.example.SelfOrderingRestaurant.Enum.TableStatus;
import com.example.SelfOrderingRestaurant.Repository.DinningTableRepository;
import com.example.SelfOrderingRestaurant.Repository.OrderRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ConcurrencyAndLoadTest {

    @LocalServerPort
    private int port;

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private DinningTableRepository tableRepository;

    @Autowired
    private OrderRepository orderRepository;

    private final List<Integer> createdOrderIds = Collections.synchronizedList(new ArrayList<>());

    @BeforeEach
    void ensureSampleTable() {
        if (tableRepository.findById(951).isEmpty()) {
            DinningTable table = new DinningTable();
            table.setTableNumber(951);
            table.setCapacity(4);
            table.setTableStatus(TableStatus.AVAILABLE);
            tableRepository.save(table);
        }
    }

    @AfterEach
    void cleanupCreatedOrders() {
        for (Integer orderId : createdOrderIds) {
            orderRepository.findById(orderId).ifPresent(orderRepository::delete);
        }
        createdOrderIds.clear();
        tableRepository.findById(951).ifPresent(tableRepository::delete);
    }

    @Test
    void concurrentPublicBrowseAndGraphql_meetsThroughputAndLatencySla() throws Exception {
        int threads = 30;
        int loopsPerThread = 5;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Long> latenciesNs = Collections.synchronizedList(new ArrayList<>());
        AtomicInteger failures = new AtomicInteger(0);
        String baseUrl = "http://localhost:" + port;

        List<Callable<Void>> tasks = new ArrayList<>();
        for (int t = 0; t < threads; t++) {
            final int worker = t;
            tasks.add(() -> {
                ready.countDown();
                start.await(5, TimeUnit.SECONDS);
                for (int i = 0; i < loopsPerThread; i++) {
                    long t0 = System.nanoTime();
                    try {
                        int step = (worker + i) % 5;
                        ResponseEntity<String> res = switch (step) {
                            case 0 -> restTemplate.getForEntity(baseUrl + "/api/dishes", String.class);
                            case 1 -> restTemplate.getForEntity(baseUrl + "/api/categories", String.class);
                            case 2 -> restTemplate.getForEntity(baseUrl + "/api/inventory/available", String.class);
                            case 3 -> restTemplate.getForEntity(baseUrl + "/api/reservations/tables", String.class);
                            default -> {
                                HttpHeaders headers = new HttpHeaders();
                                headers.setContentType(MediaType.APPLICATION_JSON);
                                yield restTemplate.postForEntity(
                                        baseUrl + "/graphql",
                                        new HttpEntity<>("{\"query\":\"{ __typename }\"}", headers),
                                        String.class);
                            }
                        };
                        if (!res.getStatusCode().is2xxSuccessful()) {
                            failures.incrementAndGet();
                        }
                    } catch (Exception ex) {
                        failures.incrementAndGet();
                    } finally {
                        latenciesNs.add(System.nanoTime() - t0);
                    }
                }
                return null;
            });
        }

        List<Future<Void>> futures = tasks.stream().map(pool::submit).toList();
        assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
        long wallStart = System.nanoTime();
        start.countDown();
        for (Future<Void> f : futures) {
            f.get(30, TimeUnit.SECONDS);
        }
        long wallMs = Math.max(1, TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - wallStart));
        pool.shutdownNow();

        Collections.sort(latenciesNs);
        int total = latenciesNs.size();
        long p50Ms = TimeUnit.NANOSECONDS.toMillis(latenciesNs.get((int) (total * 0.50)));
        long p95Ms = TimeUnit.NANOSECONDS.toMillis(latenciesNs.get((int) (total * 0.95) - 1));
        double throughputRps = (total * 1000.0) / wallMs;
        double errorPct = (failures.get() * 100.0) / total;

        System.out.printf("PERF_BROWSE samples=%d wallMs=%d rps=%.2f p50=%dms p95=%dms err=%.2f%%%n",
                total, wallMs, throughputRps, p50Ms, p95Ms, errorPct);

        assertThat(total).isEqualTo(threads * loopsPerThread);
        assertThat(failures.get()).isZero();
        assertThat(p95Ms).isLessThan(2000L);
        assertThat(throughputRps).isGreaterThan(15.0);
    }

    @Test
    void concurrentReservationSameSlot_preventsServer5xxAndDeadlocks() throws Exception {
        int threads = 12;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger okCount = new AtomicInteger(0);
        AtomicInteger clientRejectCount = new AtomicInteger(0);
        AtomicInteger serverErrorCount = new AtomicInteger(0);
        String baseUrl = "http://localhost:" + port;
        String slot = LocalDateTime.now().plusDays(3).withHour(19).withMinute(0).withSecond(0).withNano(0).toString();

        List<Callable<Void>> tasks = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            final int idx = i;
            tasks.add(() -> {
                ready.countDown();
                start.await(5, TimeUnit.SECONDS);
                HttpHeaders headers = new HttpHeaders();
                headers.setContentType(MediaType.APPLICATION_JSON);
                String body = String.format(
                        "{\"customerName\":\"Khach %d\",\"contactPhone\":\"0901000%03d\",\"guestCount\":2,\"tableId\":951,\"reservationTime\":\"%s\",\"notes\":\"Perf test\",\"items\":[]}",
                        idx, idx, slot);
                ResponseEntity<Map> res = restTemplate.postForEntity(
                        baseUrl + "/api/reservations", new HttpEntity<>(body, headers), Map.class);
                int status = res.getStatusCode().value();
                if (status >= 200 && status < 300) {
                    okCount.incrementAndGet();
                    Object orderIdObj = res.getBody() != null ? res.getBody().get("orderId") : null;
                    if (orderIdObj instanceof Number n) {
                        createdOrderIds.add(n.intValue());
                    }
                } else if (status >= 400 && status < 500) {
                    clientRejectCount.incrementAndGet();
                } else {
                    serverErrorCount.incrementAndGet();
                }
                return null;
            });
        }

        List<Future<Void>> futures = tasks.stream().map(pool::submit).toList();
        assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
        start.countDown();
        for (Future<Void> f : futures) {
            f.get(30, TimeUnit.SECONDS);
        }
        pool.shutdownNow();

        System.out.printf("PERF_RESERVATION_CONTENTION threads=%d ok=%d rejected4xx=%d err5xx=%d%n",
                threads, okCount.get(), clientRejectCount.get(), serverErrorCount.get());

        assertThat(serverErrorCount.get()).isZero();
        assertThat(okCount.get() + clientRejectCount.get()).isEqualTo(threads);
        assertThat(okCount.get()).isGreaterThanOrEqualTo(1);
    }
}
