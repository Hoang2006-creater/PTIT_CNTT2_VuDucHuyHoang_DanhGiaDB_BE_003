package vn.rikkei.cinemabox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import vn.rikkei.cinemabox.movie.MovieRepository;
import vn.rikkei.cinemabox.showtime.RoomRepository;
import vn.rikkei.cinemabox.showtime.Showtime;
import vn.rikkei.cinemabox.showtime.ShowtimeRepository;

@SpringBootTest
@AutoConfigureMockMvc
class BookingConcurrencyTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ShowtimeRepository showtimeRepository;

    @Autowired
    private MovieRepository movieRepository;

    @Autowired
    private RoomRepository roomRepository;

    @Autowired
    private JdbcTemplate jdbc;

    private Showtime createTestShowtime(long price, int availableSeats) {
        Showtime st = new Showtime();
        st.setMovie(movieRepository.findById(1L).orElseThrow());
        st.setRoom(roomRepository.findById(1L).orElseThrow());
        st.setStartTime(LocalDateTime.of(2026, 12, 15, 20, 0));
        st.setPrice(price);
        st.setAvailableSeats(availableSeats);
        return showtimeRepository.save(st);
    }

    private void cleanupShowtime(Long showtimeId) {
        jdbc.update("DELETE FROM bookings WHERE showtime_id = ?", showtimeId);
        jdbc.update("DELETE FROM showtimes WHERE id = ?", showtimeId);
    }

    private record HttpCallResult(int status, String error, Integer quantity, String paymentRef, Long bookingId) {
    }

    private HttpCallResult postBooking(long customerId, long showtimeId, int quantity) throws Exception {
        String body = """
                {"customerId": %d, "showtimeId": %d, "quantity": %d}
                """.formatted(customerId, showtimeId, quantity);
        MvcResult res = mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andReturn();
        int status = res.getResponse().getStatus();
        JsonNode json = objectMapper.readTree(res.getResponse().getContentAsString());
        if (status == 201) {
            return new HttpCallResult(
                    status,
                    null,
                    json.get("quantity").asInt(),
                    json.get("paymentRef").asText(),
                    json.get("id").asLong());
        }
        return new HttpCallResult(status, json.get("error").asText(), null, null, null);
    }

    @Test
    void datVeDongThoiCungSuatChieu_khongBanVuotKhongTuChoiNham() throws Exception {
        int initialSeats = 10;
        Showtime st = createTestShowtime(100000L, initialSeats);
        Long showtimeId = st.getId();

        ExecutorService pool = Executors.newFixedThreadPool(15);
        try {
            CountDownLatch ready = new CountDownLatch(15);
            CountDownLatch start = new CountDownLatch(1);
            List<Future<HttpCallResult>> futures = new ArrayList<>();

            for (int i = 0; i < 15; i++) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    start.await();
                    return postBooking(2L, showtimeId, 1);
                }));
            }
            ready.await();
            start.countDown();

            List<HttpCallResult> results = new ArrayList<>();
            for (Future<HttpCallResult> f : futures) {
                results.add(f.get());
            }

            long createdCount = results.stream().filter(r -> r.status() == 201).count();
            long notEnoughCount = results.stream()
                    .filter(r -> r.status() == 409 && "NOT_ENOUGH_SEATS".equals(r.error()))
                    .count();

            assertThat(createdCount).isEqualTo(10);
            assertThat(notEnoughCount).isEqualTo(5);
            assertThat(results.stream().filter(r -> r.status() == 201))
                    .allSatisfy(r -> assertThat(r.paymentRef()).startsWith("PAY-"));

            int finalSeats = showtimeRepository.findById(showtimeId).orElseThrow().getAvailableSeats();
            int confirmedQty = jdbc.queryForObject(
                    "SELECT COALESCE(SUM(quantity), 0) FROM bookings WHERE showtime_id = ? AND status = 'CONFIRMED'",
                    Integer.class, showtimeId);
            assertThat(finalSeats).isZero();
            assertThat(finalSeats + confirmedQty).isEqualTo(initialSeats);
        } finally {
            pool.shutdownNow();
            cleanupShowtime(showtimeId);
        }
    }

    @Test
    void datVeDongThoiKetHopThanhToanThatBai_baoToanGheVaDuLieu() throws Exception {
        int initialSeats = 20;
        Showtime st = createTestShowtime(250000L, initialSeats);
        Long showtimeId = st.getId();

        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            CountDownLatch ready = new CountDownLatch(8);
            CountDownLatch start = new CountDownLatch(1);
            List<Future<HttpCallResult>> futures = new ArrayList<>();

            for (int i = 0; i < 4; i++) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    start.await();
                    return postBooking(2L, showtimeId, 2);
                }));
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    start.await();
                    return postBooking(2L, showtimeId, 5);
                }));
            }
            ready.await();
            start.countDown();

            List<HttpCallResult> results = new ArrayList<>();
            for (Future<HttpCallResult> f : futures) {
                results.add(f.get());
            }

            long createdCount = results.stream().filter(r -> r.status() == 201).count();
            long paymentFailedCount = results.stream()
                    .filter(r -> r.status() == 402 && "PAYMENT_FAILED".equals(r.error()))
                    .count();

            assertThat(createdCount).isEqualTo(4);
            assertThat(paymentFailedCount).isEqualTo(4);

            int finalSeats = showtimeRepository.findById(showtimeId).orElseThrow().getAvailableSeats();
            int confirmedQty = jdbc.queryForObject(
                    "SELECT COALESCE(SUM(quantity), 0) FROM bookings WHERE showtime_id = ? AND status = 'CONFIRMED'",
                    Integer.class, showtimeId);
            assertThat(confirmedQty).isEqualTo(8);
            assertThat(finalSeats).isEqualTo(12);
            assertThat(finalSeats + confirmedQty).isEqualTo(initialSeats);
        } finally {
            pool.shutdownNow();
            cleanupShowtime(showtimeId);
        }
    }

    @Test
    void datVeDongThoiNhieuSuatChieuKhacNhau_hoatDongDocLap() throws Exception {
        Showtime stA = createTestShowtime(100000L, 4);
        Showtime stB = createTestShowtime(100000L, 4);
        Long idA = stA.getId();
        Long idB = stB.getId();

        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            CountDownLatch ready = new CountDownLatch(8);
            CountDownLatch start = new CountDownLatch(1);
            List<Future<HttpCallResult>> futures = new ArrayList<>();

            for (int i = 0; i < 4; i++) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    start.await();
                    return postBooking(2L, idA, 1);
                }));
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    start.await();
                    return postBooking(2L, idB, 1);
                }));
            }
            ready.await();
            start.countDown();

            for (Future<HttpCallResult> f : futures) {
                assertThat(f.get().status()).isEqualTo(201);
            }
            assertThat(showtimeRepository.findById(idA).orElseThrow().getAvailableSeats()).isZero();
            assertThat(showtimeRepository.findById(idB).orElseThrow().getAvailableSeats()).isZero();
        } finally {
            pool.shutdownNow();
            cleanupShowtime(idA);
            cleanupShowtime(idB);
        }
    }

    @Test
    void huyVeDongThoiCungMotBooking_chiHoanGheMotLan() throws Exception {
        Showtime st = createTestShowtime(100000L, 10);
        Long showtimeId = st.getId();

        ExecutorService pool = Executors.newFixedThreadPool(5);
        try {
            HttpCallResult created = postBooking(2L, showtimeId, 3);
            assertThat(created.status()).isEqualTo(201);
            assertThat(showtimeRepository.findById(showtimeId).orElseThrow().getAvailableSeats()).isEqualTo(7);

            CountDownLatch ready = new CountDownLatch(5);
            CountDownLatch start = new CountDownLatch(1);
            List<Future<HttpCallResult>> futures = new ArrayList<>();

            for (int i = 0; i < 5; i++) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    start.await();
                    MvcResult res = mvc.perform(post("/api/bookings/" + created.bookingId() + "/cancel"))
                            .andReturn();
                    int status = res.getResponse().getStatus();
                    JsonNode json = objectMapper.readTree(res.getResponse().getContentAsString());
                    if (status == 200) {
                        return new HttpCallResult(status, null, null, null, json.get("id").asLong());
                    }
                    return new HttpCallResult(status, json.get("error").asText(), null, null, null);
                }));
            }
            ready.await();
            start.countDown();

            List<HttpCallResult> results = new ArrayList<>();
            for (Future<HttpCallResult> f : futures) {
                results.add(f.get());
            }

            assertThat(results.stream().filter(r -> r.status() == 200)).hasSize(1);
            assertThat(results.stream()
                    .filter(r -> r.status() == 409 && "INVALID_STATE".equals(r.error())))
                    .hasSize(4);
            assertThat(showtimeRepository.findById(showtimeId).orElseThrow().getAvailableSeats()).isEqualTo(10);
        } finally {
            pool.shutdownNow();
            cleanupShowtime(showtimeId);
        }
    }
}
