package vn.rikkei.cinemabox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class SqlQueriesVerificationTest {

    @Autowired
    private JdbcTemplate jdbc;

    private String readSql(String relativePath) throws Exception {
        String raw = Files.readString(Path.of(relativePath), StandardCharsets.UTF_8);
        return raw.replaceAll("(?m)^--.*$", "").trim();
    }

    @Test
    void i1_phimThang11_returnsCorrectMoviesAndBoundaries() throws Exception {
        jdbc.update("""
                INSERT INTO movies (title, genre, duration_min, age_rating, release_date)
                VALUES ('Phim Đầu Tháng', 'DRAMA', 100, 'P', '2026-11-01'),
                       ('Phim Cuối Tháng', 'DRAMA', 100, 'P', '2026-11-30'),
                       ('Phim Ngoài Tháng', 'DRAMA', 100, 'P', '2026-10-31')
                """);

        String sql = readSql("sql/intern/i1_phim_thang_11.sql");
        List<Map<String, Object>> rows = jdbc.queryForList(sql);

        assertThat(rows).hasSize(5);
        assertThat(rows.get(0).keySet()).containsExactlyInAnyOrder("TITLE", "GENRE", "RELEASE_DATE");
        assertThat(rows).extracting(r -> r.get("TITLE"))
                .containsExactly(
                        "Phim Đầu Tháng",
                        "Chú Mèo Phi Hành Gia",
                        "Biệt Đội Sấm Sét",
                        "Ngôi Nhà Trong Sương",
                        "Phim Cuối Tháng"
                );
    }

    @Test
    void i2_suatBuoiToi_filtersAllDatesEveningAndAvailableSeats() throws Exception {
        String sql = readSql("sql/intern/i2_suat_buoi_toi.sql");
        List<Map<String, Object>> rows = jdbc.queryForList(sql);

        assertThat(rows).isNotEmpty();
        assertThat(rows.get(0).keySet())
                .containsExactlyInAnyOrder("TITLE", "ROOM_NAME", "START_TIME", "AVAILABLE_SEATS");
        assertThat(rows).allSatisfy(r -> {
            assertThat(((Number) r.get("AVAILABLE_SEATS")).intValue()).isGreaterThanOrEqualTo(1);
            String ts = r.get("START_TIME").toString();
            String timePart = ts.substring(11, 19);
            assertThat(timePart).isBetween("18:00:00", "23:59:59");
        });
        assertThat(rows).hasSize(6);
    }

    @Test
    void i3_veKhachGold_returnsConfirmedGoldBookingsSorted() throws Exception {
        String sql = readSql("sql/intern/i3_ve_khach_gold.sql");
        List<Map<String, Object>> rows = jdbc.queryForList(sql);

        assertThat(rows).hasSize(6);
        assertThat(rows.get(0).keySet())
                .containsExactlyInAnyOrder("BOOKING_ID", "FULL_NAME", "TITLE", "TOTAL_AMOUNT");
        assertThat(rows).extracting(r -> ((Number) r.get("BOOKING_ID")).longValue())
                .containsExactly(11L, 6L, 7L, 1L, 2L, 13L);
    }

    @Test
    void f1_employees_enforcesAllDatabaseConstraints() throws Exception {
        String ddl = readSql("sql/fresher/f1_employees.sql");
        try {
            jdbc.execute(ddl);

            jdbc.update("""
                    INSERT INTO employees (full_name, email, role, room_id, salary)
                    VALUES ('Nhân Viên A', 'nv.a@cinema.vn', 'CASHIER', NULL, 4000000)
                    """);
            Map<String, Object> saved = jdbc.queryForMap(
                    "SELECT * FROM employees WHERE email = 'nv.a@cinema.vn'");
            assertThat(saved.get("HIRED_AT")).isNotNull();

            assertThatThrownBy(() -> jdbc.update("""
                    INSERT INTO employees (full_name, email, role, salary)
                    VALUES ('Nhân Viên B', 'nv.b@cinema.vn', 'CASHIER', 3999999)
                    """)).isInstanceOf(DataAccessException.class);

            assertThatThrownBy(() -> jdbc.update("""
                    INSERT INTO employees (full_name, email, role, salary)
                    VALUES ('Nhân Viên C', 'nv.c@cinema.vn', 'SECURITY', 5000000)
                    """)).isInstanceOf(DataAccessException.class);

            assertThatThrownBy(() -> jdbc.update("""
                    INSERT INTO employees (full_name, email, role, salary)
                    VALUES ('Nhân Viên Trùng', 'nv.a@cinema.vn', 'MANAGER', 6000000)
                    """)).isInstanceOf(DataAccessException.class);

            assertThatThrownBy(() -> jdbc.update("""
                    INSERT INTO employees (full_name, email, role, room_id, salary)
                    VALUES ('Nhân Viên D', 'nv.d@cinema.vn', 'TECHNICIAN', 9999, 5000000)
                    """)).isInstanceOf(DataAccessException.class);
        } finally {
            jdbc.execute("DROP TABLE IF EXISTS employees");
        }
    }

    @Test
    void f2_veTheoTheLoai_countsDistinctMoviesAndIncludesZeroTicketGenres() throws Exception {
        jdbc.update("""
                INSERT INTO movies (title, genre, duration_min, age_rating, release_date)
                VALUES ('Phim Khoa Học', 'SCIFI', 110, 'T13', '2026-12-20')
                """);

        String sql = readSql("sql/fresher/f2_ve_theo_the_loai.sql");
        List<Map<String, Object>> rows = jdbc.queryForList(sql);

        assertThat(rows).hasSize(6);
        assertThat(rows.get(0).keySet()).containsExactlyInAnyOrder("GENRE", "SO_PHIM", "SO_VE");

        Map<String, Map<String, Object>> byGenre = rows.stream()
                .collect(java.util.stream.Collectors.toMap(r -> (String) r.get("GENRE"), r -> r));

        assertThat(((Number) byGenre.get("ACTION").get("SO_PHIM")).longValue()).isEqualTo(4L);
        assertThat(((Number) byGenre.get("ACTION").get("SO_VE")).longValue()).isEqualTo(23L);
        assertThat(((Number) byGenre.get("SCIFI").get("SO_PHIM")).longValue()).isEqualTo(1L);
        assertThat(((Number) byGenre.get("SCIFI").get("SO_VE")).longValue()).isEqualTo(0L);
    }

    @Test
    void f3_khachMuaNhieu_filtersConfirmedAndAtLeast6Tickets() throws Exception {
        String sql = readSql("sql/fresher/f3_khach_mua_nhieu.sql");
        List<Map<String, Object>> rows = jdbc.queryForList(sql);

        assertThat(rows).hasSize(3);
        assertThat(rows.get(0).keySet()).containsExactlyInAnyOrder("FULL_NAME", "EMAIL", "TONG_VE");
        assertThat(rows).extracting(r -> r.get("EMAIL"))
                .containsExactly("binh.tran@example.com", "duc.hoang@example.com", "ha.vu@example.com");
        assertThat(rows).extracting(r -> ((Number) r.get("TONG_VE")).longValue())
                .containsExactly(8L, 6L, 6L);
    }

    @Test
    void schema_rejectsNegativeAvailableSeats() {
        assertThatThrownBy(() -> jdbc.update(
                "UPDATE showtimes SET available_seats = -1 WHERE id = 1"))
                .isInstanceOf(DataAccessException.class);
    }
}
