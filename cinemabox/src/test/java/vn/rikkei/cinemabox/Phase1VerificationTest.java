package vn.rikkei.cinemabox;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@Sql(scripts = {"/schema.sql", "/data.sql"}, executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
@Sql(scripts = {"/schema.sql", "/data.sql"}, executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class Phase1VerificationTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private ObjectMapper objectMapper;

    private String readSql(String relativePath) throws Exception {
        return Files.readString(Path.of(relativePath), StandardCharsets.UTF_8);
    }

    // ==================== SQL INTERN ====================

    @Test
    void sql_i1_phimTuoiLon() throws Exception {
        String sql = readSql("sql/intern/i1_phim_tuoi_lon.sql");
        try (Connection conn = dataSource.getConnection();
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            ResultSetMetaData md = rs.getMetaData();
            assertEquals(3, md.getColumnCount());
            assertEquals("TITLE", md.getColumnLabel(1).toUpperCase());
            assertEquals("AGE_RATING", md.getColumnLabel(2).toUpperCase());
            assertEquals("DURATION_MIN", md.getColumnLabel(3).toUpperCase());

            List<String> rows = new ArrayList<>();
            while (rs.next()) {
                rows.add(rs.getString("title") + "|" + rs.getString("age_rating") + "|" + rs.getInt("duration_min"));
            }
            assertEquals(List.of(
                    "Ngôi Nhà Trong Sương|T18|98",
                    "Hành Tinh Cát Đỏ|T16|140",
                    "Mật Mã Biển Đông|T16|132"
            ), rows);
        }
    }

    @Test
    void sql_i2_suatPhimHanhDong() throws Exception {
        String sql = readSql("sql/intern/i2_suat_phim_hanh_dong.sql");
        try (Connection conn = dataSource.getConnection();
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            ResultSetMetaData md = rs.getMetaData();
            assertEquals(3, md.getColumnCount());
            assertEquals("TITLE", md.getColumnLabel(1).toUpperCase());
            assertEquals("ROOM_NAME", md.getColumnLabel(2).toUpperCase());
            assertEquals("START_TIME", md.getColumnLabel(3).toUpperCase());

            List<String> rows = new ArrayList<>();
            while (rs.next()) {
                rows.add(rs.getString("title") + "|" + rs.getString("room_name") + "|" + rs.getTimestamp("start_time").toLocalDateTime());
            }
            assertEquals(List.of(
                    "Mật Mã Biển Đông|Phòng 2|2026-12-04T17:00",
                    "Biệt Đội Sấm Sét|Phòng IMAX|2026-12-04T19:00",
                    "Hành Tinh Cát Đỏ|Phòng 1|2026-12-04T20:30",
                    "Biệt Đội Sấm Sét|Phòng IMAX|2026-12-05T14:00",
                    "Cuộc Đua Cuối Cùng|Phòng 1|2026-12-05T19:30",
                    "Hành Tinh Cát Đỏ|Phòng IMAX|2026-12-05T20:00",
                    "Hành Tinh Cát Đỏ|Phòng IMAX|2026-12-06T20:00"
            ), rows);
        }
    }

    @Test
    void sql_i3_veNgay0512() throws Exception {
        String sql = readSql("sql/intern/i3_ve_ngay_05_12.sql");
        try (Connection conn = dataSource.getConnection();
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            ResultSetMetaData md = rs.getMetaData();
            assertEquals(5, md.getColumnCount());
            assertEquals("BOOKING_ID", md.getColumnLabel(1).toUpperCase());
            assertEquals("FULL_NAME", md.getColumnLabel(2).toUpperCase());
            assertEquals("TITLE", md.getColumnLabel(3).toUpperCase());
            assertEquals("START_TIME", md.getColumnLabel(4).toUpperCase());
            assertEquals("QUANTITY", md.getColumnLabel(5).toUpperCase());

            List<String> rows = new ArrayList<>();
            while (rs.next()) {
                rows.add(rs.getLong("booking_id") + "|" + rs.getString("full_name") + "|"
                        + rs.getString("title") + "|" + rs.getTimestamp("start_time").toLocalDateTime()
                        + "|" + rs.getInt("quantity"));
            }
            assertEquals(List.of(
                    "13|Nguyễn Văn An|Ba Chàng Ngốc Ở Đà Lạt|2026-12-05T00:00|1",
                    "2|Nguyễn Văn An|Nụ Cười Mùa Thu|2026-12-05T09:30|1",
                    "12|Đặng Quốc Huy|Nụ Cười Mùa Thu|2026-12-05T09:30|2",
                    "5|Trần Thị Bình|Chú Mèo Phi Hành Gia|2026-12-05T14:00|2",
                    "6|Lê Hoàng Cường|Biệt Đội Sấm Sét|2026-12-05T14:00|3",
                    "9|Hoàng Minh Đức|Cuộc Đua Cuối Cùng|2026-12-05T19:30|5",
                    "7|Lê Hoàng Cường|Hành Tinh Cát Đỏ|2026-12-05T20:00|2",
                    "14|Bùi Thanh Lan|Ngôi Nhà Trong Sương|2026-12-05T21:45|2"
            ), rows);
        }
    }

    // ==================== SQL FRESHER ====================

    @Test
    void sql_f1_refundsConstraints() throws Exception {
        String ddl = readSql("sql/fresher/f1_refunds.sql");
        try (Connection conn = dataSource.getConnection();
             Statement st = conn.createStatement()) {
            st.execute("DROP TABLE IF EXISTS refunds");
            try {
                st.execute(ddl);

                // DB-F1a: insert valid minimal row -> id auto-increment, status='PENDING', created_at auto
                st.executeUpdate("INSERT INTO refunds (booking_id, amount, reason) VALUES (1, 100000, 'Khách bận')");
                try (ResultSet rs = st.executeQuery("SELECT id, booking_id, amount, reason, status, created_at FROM refunds WHERE booking_id = 1")) {
                    assertTrue(rs.next());
                    assertEquals(1L, rs.getLong("id"));
                    assertEquals(1L, rs.getLong("booking_id"));
                    assertEquals(100000L, rs.getLong("amount"));
                    assertEquals("Khách bận", rs.getString("reason"));
                    assertEquals("PENDING", rs.getString("status"));
                    Timestamp createdAt = rs.getTimestamp("created_at");
                    assertNotNull(createdAt);
                }

                // Valid APPROVED and REJECTED and exact 200-char reason
                String reason200 = "a".repeat(200);
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO refunds (booking_id, amount, reason, status) VALUES (?, ?, ?, ?)")) {
                    ps.setLong(1, 2L);
                    ps.setLong(2, 50000L);
                    ps.setString(3, reason200);
                    ps.setString(4, "APPROVED");
                    ps.executeUpdate();

                    ps.setLong(1, 3L);
                    ps.setLong(2, 1L);
                    ps.setString(3, "Từ chối");
                    ps.setString(4, "REJECTED");
                    ps.executeUpdate();
                }

                // DB-F1b: non-existent booking_id fails FK
                assertThrows(SQLException.class, () ->
                        st.executeUpdate("INSERT INTO refunds (booking_id, amount, reason) VALUES (9999, 50000, 'Test')"));

                // DB-F1c: amount <= 0 fails CHECK
                assertThrows(SQLException.class, () ->
                        st.executeUpdate("INSERT INTO refunds (booking_id, amount, reason) VALUES (4, 0, 'Test')"));
                assertThrows(SQLException.class, () ->
                        st.executeUpdate("INSERT INTO refunds (booking_id, amount, reason) VALUES (4, -100, 'Test')"));

                // DB-F1c: invalid status fails CHECK
                assertThrows(SQLException.class, () ->
                        st.executeUpdate("INSERT INTO refunds (booking_id, amount, reason, status) VALUES (4, 100, 'Test', 'DONE')"));

                // DB-F1d: duplicate booking_id fails UNIQUE
                assertThrows(SQLException.class, () ->
                        st.executeUpdate("INSERT INTO refunds (booking_id, amount, reason) VALUES (1, 50000, 'Duplicate')"));

                // DB-F1e: NOT NULL checks & reason > 200 chars
                assertThrows(SQLException.class, () ->
                        st.executeUpdate("INSERT INTO refunds (booking_id, amount, reason) VALUES (NULL, 100, 'Test')"));
                assertThrows(SQLException.class, () ->
                        st.executeUpdate("INSERT INTO refunds (booking_id, amount, reason) VALUES (4, NULL, 'Test')"));
                assertThrows(SQLException.class, () ->
                        st.executeUpdate("INSERT INTO refunds (booking_id, amount, reason) VALUES (4, 100, NULL)"));
                assertThrows(SQLException.class, () ->
                        st.executeUpdate("INSERT INTO refunds (booking_id, amount, reason, status) VALUES (4, 100, 'Test', NULL)"));
                assertThrows(SQLException.class, () ->
                        st.executeUpdate("INSERT INTO refunds (booking_id, amount, reason, created_at) VALUES (4, 100, 'Test', NULL)"));
                String reason201 = "a".repeat(201);
                assertThrows(SQLException.class, () -> {
                    try (PreparedStatement ps = conn.prepareStatement(
                            "INSERT INTO refunds (booking_id, amount, reason) VALUES (4, 100, ?)")) {
                        ps.setString(1, reason201);
                        ps.executeUpdate();
                    }
                });
            } finally {
                st.execute("DROP TABLE IF EXISTS refunds");
            }
        }
    }

    @Test
    void sql_f2_doanhThuTheoNgay() throws Exception {
        String sql = readSql("sql/fresher/f2_doanh_thu_theo_ngay.sql");
        try (Connection conn = dataSource.getConnection();
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            ResultSetMetaData md = rs.getMetaData();
            assertEquals(3, md.getColumnCount());
            assertEquals("NGAY", md.getColumnLabel(1).toUpperCase());
            assertEquals(Types.DATE, md.getColumnType(1));
            assertEquals("SO_LUOT_DAT", md.getColumnLabel(2).toUpperCase());
            assertEquals("DOANH_THU", md.getColumnLabel(3).toUpperCase());

            List<String> rows = new ArrayList<>();
            while (rs.next()) {
                Date ngay = rs.getDate("ngay");
                rows.add(ngay.toLocalDate() + "|" + rs.getLong("so_luot_dat") + "|" + rs.getLong("doanh_thu"));
            }
            assertEquals(List.of(
                    "2026-12-04|4|1331000",
                    "2026-12-05|8|1709500",
                    "2026-12-06|1|170000"
            ), rows);
        }
    }

    @Test
    void sql_f3_phongNhieuSuat() throws Exception {
        String sql = readSql("sql/fresher/f3_phong_nhieu_suat.sql");
        try (Connection conn = dataSource.getConnection();
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            ResultSetMetaData md = rs.getMetaData();
            assertEquals(3, md.getColumnCount());
            assertEquals("ROOM_NAME", md.getColumnLabel(1).toUpperCase());
            assertEquals("SO_SUAT", md.getColumnLabel(2).toUpperCase());
            assertEquals("TONG_GHE_TRONG", md.getColumnLabel(3).toUpperCase());

            List<String> rows = new ArrayList<>();
            while (rs.next()) {
                rows.add(rs.getString("room_name") + "|" + rs.getLong("so_suat") + "|" + rs.getLong("tong_ghe_trong"));
            }
            assertEquals(List.of(
                    "Phòng 1|4|199",
                    "Phòng IMAX|4|148",
                    "Phòng 2|3|125",
                    "Phòng 3|3|80"
            ), rows);
        }
    }

    // ==================== BE INTERN: GET /api/movies/{id}/showtimes ====================

    @Test
    void be_i_movieShowtimes_okAndExactFields() throws Exception {
        MvcResult result = mvc.perform(get("/api/movies/1/showtimes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].roomName").value("Phòng IMAX"))
                .andExpect(jsonPath("$[0].startTime").value("2026-12-04T19:00:00"))
                .andExpect(jsonPath("$[0].price").value(120000))
                .andExpect(jsonPath("$[0].availableSeats").value(35))
                .andExpect(jsonPath("$[1].id").value(4))
                .andExpect(jsonPath("$[1].roomName").value("Phòng IMAX"))
                .andExpect(jsonPath("$[1].startTime").value("2026-12-05T14:00:00"))
                .andExpect(jsonPath("$[1].price").value(120000))
                .andExpect(jsonPath("$[1].availableSeats").value(48))
                .andReturn();

        JsonNode arr = objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
        assertEquals(5, arr.get(0).size());
    }

    @Test
    void be_i_movieShowtimes_emptyAndNotFound() throws Exception {
        mvc.perform(get("/api/movies/9/showtimes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        mvc.perform(get("/api/movies/9999/showtimes"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("NOT_FOUND"))
                .andExpect(jsonPath("$.path").value("/api/movies/9999/showtimes"));
    }

    // ==================== BE FRESHER: CUSTOMER API ====================

    @Test
    void be_f1_f2_createAndGetCustomer() throws Exception {
        String body = """
                {
                  "fullName": "Trần Thị Thu",
                  "email": "thu.tran@example.com",
                  "phone": "0912345678"
                }
                """;
        MvcResult created = mvc.perform(post("/api/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.fullName").value("Trần Thị Thu"))
                .andExpect(jsonPath("$.email").value("thu.tran@example.com"))
                .andExpect(jsonPath("$.phone").value("0912345678"))
                .andExpect(jsonPath("$.memberLevel").value("STANDARD"))
                .andExpect(jsonPath("$.createdAt", matchesPattern("^\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}$")))
                .andReturn();

        long id = objectMapper.readTree(created.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .get("id").asLong();

        mvc.perform(get("/api/customers/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(id))
                .andExpect(jsonPath("$.email").value("thu.tran@example.com"))
                .andExpect(jsonPath("$.memberLevel").value("STANDARD"));

        // Optional phone omitted, memberLevel GOLD
        String bodyGold = """
                {
                  "fullName": "Lê Minh",
                  "email": "minh.le@example.com",
                  "memberLevel": "GOLD"
                }
                """;
        mvc.perform(post("/api/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bodyGold))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.phone").value(nullValue()))
                .andExpect(jsonPath("$.memberLevel").value("GOLD"));

        // Not found
        mvc.perform(get("/api/customers/9999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.error").value("NOT_FOUND"))
                .andExpect(jsonPath("$.path").value("/api/customers/9999"));
    }

    @Test
    void be_f3_f4_listPaginationAndFilter() throws Exception {
        // Default page=0, size=6
        mvc.perform(get("/api/customers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(6))
                .andExpect(jsonPath("$.totalElements").value(8))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.content", hasSize(6)))
                .andExpect(jsonPath("$.content[0].id").value(1))
                .andExpect(jsonPath("$.content[5].id").value(6));

        // Last page
        mvc.perform(get("/api/customers?page=1&size=6"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.content[0].id").value(7))
                .andExpect(jsonPath("$.content[1].id").value(8))
                .andExpect(jsonPath("$.totalElements").value(8))
                .andExpect(jsonPath("$.totalPages").value(2));

        // Beyond last page
        mvc.perform(get("/api/customers?page=10&size=6"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(0)))
                .andExpect(jsonPath("$.totalElements").value(8))
                .andExpect(jsonPath("$.totalPages").value(2));

        // Filter GOLD
        mvc.perform(get("/api/customers?memberLevel=GOLD"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(1))
                .andExpect(jsonPath("$.content", hasSize(3)))
                .andExpect(jsonPath("$.content[*].memberLevel", everyItem(is("GOLD"))))
                .andExpect(jsonPath("$.content[0].id").value(1))
                .andExpect(jsonPath("$.content[1].id").value(3))
                .andExpect(jsonPath("$.content[2].id").value(6));

        // Filter STANDARD with pagination
        mvc.perform(get("/api/customers?page=0&size=2&memberLevel=STANDARD"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(5))
                .andExpect(jsonPath("$.totalPages").value(3))
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.content[*].memberLevel", everyItem(is("STANDARD"))));
    }

    @Test
    void be_f5_f6_f7_validationConflictAndBadRequest() throws Exception {
        // BE-F5: validation errors including bad phone prefix and invalid memberLevel
        String invalidBody = """
                {
                  "fullName": "   ",
                  "email": "khong-hop-le",
                  "phone": "0112345678",
                  "memberLevel": "VIP"
                }
                """;
        mvc.perform(post("/api/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details[*].field", containsInAnyOrder("fullName", "email", "phone", "memberLevel")));

        // Valid phone prefixes 03, 05, 07, 08, 09
        String[] prefixes = {"03", "05", "07", "08", "09"};
        for (int i = 0; i < prefixes.length; i++) {
            String body = String.format(
                    "{\"fullName\":\"User %d\",\"email\":\"u%d@example.com\",\"phone\":\"%s12345678\"}",
                    i, i, prefixes[i]);
            mvc.perform(post("/api/customers")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(status().isCreated());
        }

        // Bad phone prefix 02
        mvc.perform(post("/api/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"User\",\"email\":\"badphone@example.com\",\"phone\":\"0212345678\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details[*].field", hasItem("phone")));

        // BE-F6: duplicate email -> 409 CONFLICT
        mvc.perform(post("/api/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"Dup\",\"email\":\"an.nguyen@example.com\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("CONFLICT"));

        // BE-F7: malformed JSON, bad page/size/memberLevel
        mvc.perform(post("/api/customers")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{bad json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));

        mvc.perform(get("/api/customers?page=-1"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));

        mvc.perform(get("/api/customers?size=0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));

        mvc.perform(get("/api/customers?size=26"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));

        mvc.perform(get("/api/customers?page=abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));

        mvc.perform(get("/api/customers?memberLevel=VIP"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));

        mvc.perform(get("/api/customers/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));
    }
}

