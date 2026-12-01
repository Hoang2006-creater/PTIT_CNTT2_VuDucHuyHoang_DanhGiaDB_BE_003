package vn.rikkei.cinemabox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;
import vn.rikkei.cinemabox.booking.BookingRepository;
import vn.rikkei.cinemabox.movie.MovieRepository;
import vn.rikkei.cinemabox.showtime.RoomRepository;
import vn.rikkei.cinemabox.showtime.Showtime;
import vn.rikkei.cinemabox.showtime.ShowtimeRepository;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class BookingTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private ShowtimeRepository showtimeRepository;

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private MovieRepository movieRepository;

    @Autowired
    private RoomRepository roomRepository;

    @Test
    void datVeThanhCongVoiKhachStandard() throws Exception {
        long initialSeats = showtimeRepository.findById(9L).orElseThrow().getAvailableSeats();
        String body = """
                {"customerId": 2, "showtimeId": 9, "quantity": 2}
                """;

        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.customerId").value(2))
                .andExpect(jsonPath("$.showtimeId").value(9))
                .andExpect(jsonPath("$.quantity").value(2))
                .andExpect(jsonPath("$.totalAmount").value(160000))
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.paymentRef", startsWith("PAY-")))
                .andExpect(jsonPath("$.createdAt").isNotEmpty());

        assertThat(showtimeRepository.findById(9L).orElseThrow().getAvailableSeats())
                .isEqualTo(initialSeats - 2);
    }

    @Test
    void datVeThanhCongVoiKhachGoldVaLamTronXuong() throws Exception {
        Showtime oddPriceShowtime = new Showtime();
        oddPriceShowtime.setMovie(movieRepository.findById(1L).orElseThrow());
        oddPriceShowtime.setRoom(roomRepository.findById(1L).orElseThrow());
        oddPriceShowtime.setStartTime(LocalDateTime.of(2026, 12, 10, 19, 0));
        oddPriceShowtime.setPrice(100001L);
        oddPriceShowtime.setAvailableSeats(10);
        Showtime saved = showtimeRepository.saveAndFlush(oddPriceShowtime);

        String body = """
                {"customerId": 1, "showtimeId": %d, "quantity": 1}
                """.formatted(saved.getId());

        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalAmount").value(80000))
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.paymentRef", startsWith("PAY-")));
    }

    @Test
    void datDungBangSoGheConLaiThanhCong() throws Exception {
        Showtime exactShowtime = new Showtime();
        exactShowtime.setMovie(movieRepository.findById(1L).orElseThrow());
        exactShowtime.setRoom(roomRepository.findById(1L).orElseThrow());
        exactShowtime.setStartTime(LocalDateTime.of(2026, 12, 10, 20, 0));
        exactShowtime.setPrice(90000L);
        exactShowtime.setAvailableSeats(4);
        Showtime saved = showtimeRepository.saveAndFlush(exactShowtime);

        String body = """
                {"customerId": 2, "showtimeId": %d, "quantity": 4}
                """.formatted(saved.getId());

        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CONFIRMED"));

        assertThat(showtimeRepository.findById(saved.getId()).orElseThrow().getAvailableSeats())
                .isZero();
    }

    @Test
    void datVuotQuaSoGheTra409NotEnoughSeats() throws Exception {
        long beforeCount = bookingRepository.count();
        String body = """
                {"customerId": 2, "showtimeId": 10, "quantity": 1}
                """;

        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("NOT_ENOUGH_SEATS"));

        assertThat(showtimeRepository.findById(10L).orElseThrow().getAvailableSeats()).isZero();
        assertThat(bookingRepository.count()).isEqualTo(beforeCount);
    }

    @Test
    void quantityKhongHopLeTra400ValidationFailed() throws Exception {
        for (int invalidQty : new int[]{0, -2, 7}) {
            String body = """
                    {"customerId": 2, "showtimeId": 9, "quantity": %d}
                    """.formatted(invalidQty);

            mvc.perform(post("/api/bookings")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.status").value(400))
                    .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                    .andExpect(jsonPath("$.details[*].field", hasItem("quantity")));
        }
    }

    @Test
    void thieuTruongBatBuocTra400ValidationFailed() throws Exception {
        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details[*].field",
                        containsInAnyOrder("customerId", "showtimeId", "quantity")));
    }

    @Test
    void khachHangHoacSuatChieuKhongTonTaiTra404NotFound() throws Exception {
        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\": 9999, \"showtimeId\": 9, \"quantity\": 1}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));

        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\": 2, \"showtimeId\": 9999, \"quantity\": 1}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
    }

    @Test
    void thanhToanThatBaiTra402KhongMatGheKhongTaoBooking() throws Exception {
        long initialSeats = showtimeRepository.findById(14L).orElseThrow().getAvailableSeats();
        long initialCount = bookingRepository.count();

        String body = """
                {"customerId": 2, "showtimeId": 14, "quantity": 5}
                """;

        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.status").value(402))
                .andExpect(jsonPath("$.error").value("PAYMENT_FAILED"));

        assertThat(showtimeRepository.findById(14L).orElseThrow().getAvailableSeats())
                .isEqualTo(initialSeats);
        assertThat(bookingRepository.count()).isEqualTo(initialCount);
    }

    @Test
    void huyVeThanhCongHuyLaiTra409HuyKhongTonTaiTra404() throws Exception {
        long initialSeats = showtimeRepository.findById(9L).orElseThrow().getAvailableSeats();
        MvcResult result = mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\": 2, \"showtimeId\": 9, \"quantity\": 3}"))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode created = objectMapper.readTree(result.getResponse().getContentAsString());
        long bookingId = created.get("id").asLong();
        assertThat(showtimeRepository.findById(9L).orElseThrow().getAvailableSeats())
                .isEqualTo(initialSeats - 3);

        mvc.perform(post("/api/bookings/" + bookingId + "/cancel"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(bookingId))
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        assertThat(showtimeRepository.findById(9L).orElseThrow().getAvailableSeats())
                .isEqualTo(initialSeats);

        mvc.perform(post("/api/bookings/" + bookingId + "/cancel"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("INVALID_STATE"));

        assertThat(showtimeRepository.findById(9L).orElseThrow().getAvailableSeats())
                .isEqualTo(initialSeats);

        mvc.perform(post("/api/bookings/9999/cancel"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
    }
}
