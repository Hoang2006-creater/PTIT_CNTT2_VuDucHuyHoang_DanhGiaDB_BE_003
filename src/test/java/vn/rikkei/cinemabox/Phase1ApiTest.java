package vn.rikkei.cinemabox;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import vn.rikkei.cinemabox.showtime.Room;
import vn.rikkei.cinemabox.showtime.RoomRepository;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class Phase1ApiTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private RoomRepository roomRepository;

    @Test
    void getRoomById_returnsRoomAndShowtimeCount() throws Exception {
        mvc.perform(get("/api/rooms/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.name").value("Phòng 1"))
                .andExpect(jsonPath("$.totalSeats").value(120))
                .andExpect(jsonPath("$.showtimeCount").value(4));
    }

    @Test
    void getRoomById_roomWithoutShowtimes_returnsZeroCount() throws Exception {
        Room emptyRoom = new Room();
        emptyRoom.setName("Phòng Test Trống");
        emptyRoom.setTotalSeats(50);
        Room saved = roomRepository.save(emptyRoom);

        mvc.perform(get("/api/rooms/" + saved.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(saved.getId()))
                .andExpect(jsonPath("$.showtimeCount").value(0));
    }

    @Test
    void getRoomById_notFound_returns404() throws Exception {
        mvc.perform(get("/api/rooms/9999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
    }

    @Test
    void createCustomer_validAndDefaultMemberLevel_returns201() throws Exception {
        String body = """
                {
                  "fullName": "  Nguyễn Minh Anh  ",
                  "email": "anh.nguyen@example.com",
                  "phone": "0987654321"
                }
                """;
        mvc.perform(post("/api/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.fullName").value("Nguyễn Minh Anh"))
                .andExpect(jsonPath("$.email").value("anh.nguyen@example.com"))
                .andExpect(jsonPath("$.phone").value("0987654321"))
                .andExpect(jsonPath("$.memberLevel").value("STANDARD"))
                .andExpect(jsonPath("$.createdAt").isNotEmpty());
    }

    @Test
    void createCustomer_duplicateEmail_returns409Conflict() throws Exception {
        String body = """
                {
                  "fullName": "Trùng Email",
                  "email": "an.nguyen@example.com"
                }
                """;
        mvc.perform(post("/api/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("CONFLICT"));
    }

    @Test
    void createCustomer_validationFailure_returns400WithFieldDetails() throws Exception {
        String body = """
                {
                  "fullName": " A ",
                  "email": "khong-hop-le",
                  "phone": "12345",
                  "memberLevel": "VIP"
                }
                """;
        mvc.perform(post("/api/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details[*].field",
                        containsInAnyOrder("fullName", "email", "phone", "memberLevel")));
    }

    @Test
    void getCustomerById_foundAndNotFound() throws Exception {
        mvc.perform(get("/api/customers/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.email").value("an.nguyen@example.com"));

        mvc.perform(get("/api/customers/9999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
    }

    @Test
    void listCustomers_defaultPaginationSortedByEmailAndOutOfRangePage() throws Exception {
        mvc.perform(get("/api/customers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(8))
                .andExpect(jsonPath("$.totalElements").value(8))
                .andExpect(jsonPath("$.totalPages").value(1))
                .andExpect(jsonPath("$.content", hasSize(8)))
                .andExpect(jsonPath("$.content[0].email").value("an.nguyen@example.com"))
                .andExpect(jsonPath("$.content[7].email").value("lan.bui@example.com"));

        mvc.perform(get("/api/customers?page=5&size=8"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(0)))
                .andExpect(jsonPath("$.totalElements").value(8))
                .andExpect(jsonPath("$.totalPages").value(1));
    }

    @Test
    void listCustomers_invalidParamsAndMalformedJson_return400BadRequest() throws Exception {
        mvc.perform(get("/api/customers?page=-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));

        mvc.perform(get("/api/customers?size=0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));

        mvc.perform(get("/api/customers?size=31"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));

        mvc.perform(get("/api/customers?page=abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));

        mvc.perform(post("/api/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{bad-json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));

        mvc.perform(post("/api/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\": \"   \", \"email\": \"x@y.com\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details[*].field", hasItem("fullName")));
    }
}
