package vn.rikkei.cinemabox;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@Sql(scripts = {"/schema.sql", "/data.sql"}, executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
@Sql(scripts = {"/schema.sql", "/data.sql"}, executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class BookingApiTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private ObjectMapper objectMapper;

    private int getAvailableSeats(long showtimeId) throws SQLException {
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT available_seats FROM showtimes WHERE id = ?")) {
            ps.setLong(1, showtimeId);
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next());
                return rs.getInt(1);
            }
        }
    }

    private int getConfirmedQuantitySum(long showtimeId) throws SQLException {
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "SELECT COALESCE(SUM(quantity), 0) FROM bookings WHERE showtime_id = ? AND status = 'CONFIRMED'")) {
            ps.setLong(1, showtimeId);
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next());
                return rs.getInt(1);
            }
        }
    }

    private int countConfirmedWithoutPaymentRef() throws SQLException {
        try (Connection conn = dataSource.getConnection();
             Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(
                     "SELECT COUNT(*) FROM bookings WHERE status = 'CONFIRMED' AND (payment_ref IS NULL OR TRIM(payment_ref) = '')")) {
            assertTrue(rs.next());
            return rs.getInt(1);
        }
    }

    private long countBookings(long showtimeId) throws SQLException {
        try (Connection conn = dataSource.getConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT COUNT(*) FROM bookings WHERE showtime_id = ?")) {
            ps.setLong(1, showtimeId);
            try (ResultSet rs = ps.executeQuery()) {
                assertTrue(rs.next());
                return rs.getLong(1);
            }
        }
    }

    private void executeSql(String sql) throws SQLException {
        try (Connection conn = dataSource.getConnection();
             Statement st = conn.createStatement()) {
            st.executeUpdate(sql);
        }
    }

    // ==================== 4.3.1: ĐẶT VÉ HỢP LỆ & TÍNH TIỀN ====================

    @Test
    void datVeHopLe_standardVaGoldGiam5PhanTramVaDatDungSoGheConLai() throws Exception {
        // STANDARD: customer 2, showtime 9 (price=80000, available_seats=100), qty=2 -> 160000
        MvcResult stdRes = mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":2,\"showtimeId\":9,\"quantity\":2}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.customerId").value(2))
                .andExpect(jsonPath("$.showtimeId").value(9))
                .andExpect(jsonPath("$.quantity").value(2))
                .andExpect(jsonPath("$.totalAmount").value(160000))
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.paymentRef", startsWith("PAY-")))
                .andExpect(jsonPath("$.createdAt", matchesPattern("^\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}$")))
                .andReturn();

        JsonNode stdNode = objectMapper.readTree(stdRes.getResponse().getContentAsString(StandardCharsets.UTF_8));
        assertEquals(8, stdNode.size());
        assertEquals(98, getAvailableSeats(9));

        // GOLD: customer 1, showtime 3 (price=75000, available_seats=42), qty=1 -> 75000 * 95 / 100 = 71250
        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":1,\"showtimeId\":3,\"quantity\":1}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalAmount").value(71250))
                .andExpect(jsonPath("$.status").value("CONFIRMED"));
        assertEquals(41, getAvailableSeats(3));

        // GOLD làm tròn xuống tới đồng: 75001 * 0.95 = 71250.95 -> 71250
        executeSql("UPDATE showtimes SET price = 75001 WHERE id = 5");
        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":1,\"showtimeId\":5,\"quantity\":1}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalAmount").value(71250));

        // Đặt đúng bằng số ghế còn lại (available_seats=3, qty=3 -> còn 0)
        executeSql("UPDATE showtimes SET available_seats = 3 WHERE id = 7");
        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":2,\"showtimeId\":7,\"quantity\":3}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.quantity").value(3));
        assertEquals(0, getAvailableSeats(7));
        assertEquals(0, countConfirmedWithoutPaymentRef());
    }

    // ==================== 4.3.1: VALIDATION, 404, KHÔNG ĐỦ GHẾ ====================

    @Test
    void datVeSaiDuLieu_khongTonTai_hoacKhongDuGhe_khongDoiDuLieu() throws Exception {
        int initialSeats9 = getAvailableSeats(9);
        long initialBookings9 = countBookings(9);

        // Thiếu trường & quantity ngoài 1..5 -> 400 VALIDATION_FAILED
        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantity\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details[*].field", containsInAnyOrder("customerId", "showtimeId", "quantity")));

        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":2,\"showtimeId\":9,\"quantity\":6}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"));

        // JSON hỏng -> 400 BAD_REQUEST
        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{broken"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("BAD_REQUEST"));

        // Khách không tồn tại -> 404 NOT_FOUND
        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":9999,\"showtimeId\":9,\"quantity\":1}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));

        // Suất chiếu không tồn tại -> 404 NOT_FOUND
        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":2,\"showtimeId\":9999,\"quantity\":1}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));

        assertEquals(initialSeats9, getAvailableSeats(9));
        assertEquals(initialBookings9, countBookings(9));

        // Suất chiếu hết ghế (showtime 10 có available_seats=0) -> 409 NOT_ENOUGH_SEATS
        long initialBookings10 = countBookings(10);
        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":2,\"showtimeId\":10,\"quantity\":1}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("NOT_ENOUGH_SEATS"));
        assertEquals(0, getAvailableSeats(10));
        assertEquals(initialBookings10, countBookings(10));
    }

    // ==================== 4.3.1 & 4.3.3: THANH TOÁN LỖI -> HOÀN TÁC ====================

    @Test
    void thanhToanBiTuChoi_tra402VaHoanTacDuLieu() throws Exception {
        // showtime 14: price=250000, available_seats=40. qty=5 -> 1.250.000 > 1.000.000 -> PaymentFailedException
        int seatsBefore = getAvailableSeats(14);
        long bookingsBefore = countBookings(14);

        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":2,\"showtimeId\":14,\"quantity\":5}"))
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.status").value(402))
                .andExpect(jsonPath("$.error").value("PAYMENT_FAILED"))
                .andExpect(jsonPath("$.path").value("/api/bookings"));

        // Kiểm chứng hoàn tác: ghế giữ nguyên và không có vé nào được lưu
        assertEquals(seatsBefore, getAvailableSeats(14));
        assertEquals(bookingsBefore, countBookings(14));

        // GOLD với showtime 14, qty=5 -> 1.187.500 > 1.000.000 cũng bị từ chối và hoàn tác
        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":1,\"showtimeId\":14,\"quantity\":5}"))
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.error").value("PAYMENT_FAILED"));

        assertEquals(seatsBefore, getAvailableSeats(14));
        assertEquals(bookingsBefore, countBookings(14));
    }

    // ==================== 4.3.2 & 4.3.4c: ĐẶT VÉ ĐỒNG THỜI CÙNG 1 SUẤT ====================

    @Test
    void nhieuLuongDatVeCungMotSuat_khongBanVuotKhongTuChoiNham() throws Exception {
        // Showtime 7: available_seats = 8. 16 luồng cùng đặt qty = 1 -> đúng 8 thành công (201), 8 từ chối (409)
        long showtimeId = 7L;
        int initialSeats = getAvailableSeats(showtimeId);
        int initialConfirmedQty = getConfirmedQuantitySum(showtimeId);
        assertEquals(8, initialSeats);

        int threadCount = 16;
        ExecutorService pool = Executors.newFixedThreadPool(threadCount);
        CountDownLatch ready = new CountDownLatch(threadCount);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();

        for (int i = 0; i < threadCount; i++) {
            final long customerId = (i % 8) + 1;
            futures.add(pool.submit(() -> {
                ready.countDown();
                start.await(5, TimeUnit.SECONDS);
                MvcResult res = mvc.perform(post("/api/bookings")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"customerId\":" + customerId + ",\"showtimeId\":" + showtimeId + ",\"quantity\":1}"))
                        .andReturn();
                return res.getResponse().getStatus();
            }));
        }

        assertTrue(ready.await(5, TimeUnit.SECONDS));
        start.countDown();

        int createdCount = 0;
        int conflictCount = 0;
        for (Future<Integer> f : futures) {
            int code = f.get(30, TimeUnit.SECONDS);
            if (code == 201) {
                createdCount++;
            } else if (code == 409) {
                conflictCount++;
            } else {
                throw new AssertionError("Mã trạng thái không mong đợi: " + code);
            }
        }
        pool.shutdown();
        assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS));

        int remainingSeats = getAvailableSeats(showtimeId);
        int addedConfirmedQty = getConfirmedQuantitySum(showtimeId) - initialConfirmedQty;

        assertEquals(8, createdCount);
        assertEquals(8, conflictCount);
        assertEquals(0, remainingSeats);
        assertEquals(initialSeats, remainingSeats + addedConfirmedQty);
        assertEquals(0, countConfirmedWithoutPaymentRef());
    }

    // ==================== 4.3.2: ĐẶT VÉ ĐỒNG THỜI TRÊN 2 SUẤT ====================

    @Test
    void nhieuLuongDatVeDongThoi_haiSuatKhacNhau() throws Exception {
        long s1 = 7L;  // 8 seats, đặt qty=1 x 12 luồng -> 8 thành công, còn 0
        long s2 = 13L; // 19 seats, đặt qty=2 x 12 luồng -> 9 thành công (18 ghế), còn 1
        int init1 = getAvailableSeats(s1);
        int init2 = getAvailableSeats(s2);
        int initConfirmed1 = getConfirmedQuantitySum(s1);
        int initConfirmed2 = getConfirmedQuantitySum(s2);

        int totalThreads = 24;
        ExecutorService pool = Executors.newFixedThreadPool(totalThreads);
        CountDownLatch ready = new CountDownLatch(totalThreads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<int[]>> futures = new ArrayList<>();

        for (int i = 0; i < 12; i++) {
            final long cid = (i % 8) + 1;
            futures.add(pool.submit(() -> {
                ready.countDown();
                start.await(5, TimeUnit.SECONDS);
                int status = mvc.perform(post("/api/bookings")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"customerId\":" + cid + ",\"showtimeId\":" + s1 + ",\"quantity\":1}"))
                        .andReturn().getResponse().getStatus();
                return new int[]{1, status};
            }));
            futures.add(pool.submit(() -> {
                ready.countDown();
                start.await(5, TimeUnit.SECONDS);
                int status = mvc.perform(post("/api/bookings")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"customerId\":" + cid + ",\"showtimeId\":" + s2 + ",\"quantity\":2}"))
                        .andReturn().getResponse().getStatus();
                return new int[]{2, status};
            }));
        }

        assertTrue(ready.await(5, TimeUnit.SECONDS));
        start.countDown();

        int s1Ok = 0, s1Conflict = 0, s2Ok = 0, s2Conflict = 0;
        for (Future<int[]> f : futures) {
            int[] pair = f.get(30, TimeUnit.SECONDS);
            if (pair[0] == 1) {
                if (pair[1] == 201) s1Ok++;
                else if (pair[1] == 409) s1Conflict++;
                else throw new AssertionError("Status s1: " + pair[1]);
            } else {
                if (pair[1] == 201) s2Ok++;
                else if (pair[1] == 409) s2Conflict++;
                else throw new AssertionError("Status s2: " + pair[1]);
            }
        }
        pool.shutdown();
        assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS));

        int rem1 = getAvailableSeats(s1);
        int rem2 = getAvailableSeats(s2);
        assertEquals(8, s1Ok);
        assertEquals(4, s1Conflict);
        assertEquals(0, rem1);
        assertEquals(init1, rem1 + (getConfirmedQuantitySum(s1) - initConfirmed1));

        assertEquals(9, s2Ok);
        assertEquals(3, s2Conflict);
        assertEquals(1, rem2);
        assertEquals(init2, rem2 + (getConfirmedQuantitySum(s2) - initConfirmed2));
        assertEquals(0, countConfirmedWithoutPaymentRef());
    }

    // ==================== 4.3.4d: ĐỒNG THỜI LẪN THANH TOÁN LỖI ====================

    @Test
    void nhieuLuongDatVeDongThoi_lanThanhToanLoi_maTraVeVaDuLieuDung() throws Exception {
        // Trường hợp 1: showtime 14 (price=250000), 10 ghế trống.
        // 4 luồng qty=5 (1.250.000 -> luôn đủ ghế nhưng lỗi thanh toán 402) + 2 luồng qty=2 (500.000 -> luôn 201)
        long showtimeId = 14L;
        executeSql("UPDATE showtimes SET available_seats = 10 WHERE id = 14");
        int initConfirmed = getConfirmedQuantitySum(showtimeId);

        int threads = 6;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();

        for (int i = 0; i < 4; i++) {
            futures.add(pool.submit(() -> {
                ready.countDown();
                start.await(5, TimeUnit.SECONDS);
                return mvc.perform(post("/api/bookings")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"customerId\":2,\"showtimeId\":14,\"quantity\":5}"))
                        .andReturn().getResponse().getStatus();
            }));
        }
        for (int i = 0; i < 2; i++) {
            futures.add(pool.submit(() -> {
                ready.countDown();
                start.await(5, TimeUnit.SECONDS);
                return mvc.perform(post("/api/bookings")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"customerId\":2,\"showtimeId\":14,\"quantity\":2}"))
                        .andReturn().getResponse().getStatus();
            }));
        }

        assertTrue(ready.await(5, TimeUnit.SECONDS));
        start.countDown();

        int okCount = 0;
        int paymentFailedCount = 0;
        for (Future<Integer> f : futures) {
            int code = f.get(30, TimeUnit.SECONDS);
            if (code == 201) okCount++;
            else if (code == 402) paymentFailedCount++;
            else throw new AssertionError("Status không mong đợi: " + code);
        }
        pool.shutdown();
        assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS));

        assertEquals(2, okCount);
        assertEquals(4, paymentFailedCount);
        int rem = getAvailableSeats(showtimeId);
        int addedConfirmed = getConfirmedQuantitySum(showtimeId) - initConfirmed;
        assertEquals(6, rem);
        assertEquals(4, addedConfirmed);
        assertEquals(10, rem + addedConfirmed);
        assertEquals(0, countConfirmedWithoutPaymentRef());

        // Trường hợp 2: khít đúng 6 ghế -> 3 luồng hợp lệ qty=2 (tổng 6) lẫn 4 luồng lỗi thanh toán qty=5
        // Không luồng hợp lệ nào được bị từ chối nhầm 409!
        executeSql("UPDATE showtimes SET available_seats = 6 WHERE id = 14");
        int confirmedBeforeCase2 = getConfirmedQuantitySum(showtimeId);

        int threads2 = 7;
        ExecutorService pool2 = Executors.newFixedThreadPool(threads2);
        CountDownLatch ready2 = new CountDownLatch(threads2);
        CountDownLatch start2 = new CountDownLatch(1);
        List<Future<int[]>> futures2 = new ArrayList<>();

        for (int i = 0; i < 4; i++) {
            futures2.add(pool2.submit(() -> {
                ready2.countDown();
                start2.await(5, TimeUnit.SECONDS);
                int status = mvc.perform(post("/api/bookings")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"customerId\":2,\"showtimeId\":14,\"quantity\":5}"))
                        .andReturn().getResponse().getStatus();
                return new int[]{5, status};
            }));
        }
        for (int i = 0; i < 3; i++) {
            futures2.add(pool2.submit(() -> {
                ready2.countDown();
                start2.await(5, TimeUnit.SECONDS);
                int status = mvc.perform(post("/api/bookings")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"customerId\":2,\"showtimeId\":14,\"quantity\":2}"))
                        .andReturn().getResponse().getStatus();
                return new int[]{2, status};
            }));
        }

        assertTrue(ready2.await(5, TimeUnit.SECONDS));
        start2.countDown();

        int validSuccess = 0;
        for (Future<int[]> f : futures2) {
            int[] pair = f.get(30, TimeUnit.SECONDS);
            if (pair[0] == 2) {
                assertEquals(201, pair[1], "Request hợp lệ không được bị từ chối nhầm");
                validSuccess++;
            } else {
                assertTrue(pair[1] == 402 || pair[1] == 409, "Request lỗi thanh toán phải trả 402 hoặc 409");
            }
        }
        pool2.shutdown();
        assertTrue(pool2.awaitTermination(10, TimeUnit.SECONDS));

        assertEquals(3, validSuccess);
        assertEquals(0, getAvailableSeats(showtimeId));
        assertEquals(6, getConfirmedQuantitySum(showtimeId) - confirmedBeforeCase2);
        assertEquals(0, countConfirmedWithoutPaymentRef());
    }

    // ==================== 4.3.4a: HUỶ VÉ (VÀ CHỐNG HUỶ TRÙNG ĐỒNG THỜI) ====================

    @Test
    void huyVeConfirmed_traLaiGheVaChanHuyLai() throws Exception {
        MvcResult created = mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":2,\"showtimeId\":9,\"quantity\":3}"))
                .andExpect(status().isCreated())
                .andReturn();
        JsonNode createdJson = objectMapper.readTree(created.getResponse().getContentAsString(StandardCharsets.UTF_8));
        long bookingId = createdJson.get("id").asLong();
        String paymentRef = createdJson.get("paymentRef").asText();
        assertNotNull(paymentRef);
        assertEquals(97, getAvailableSeats(9));

        // Huỷ vé hợp lệ -> 200, status=CANCELLED, trả lại 3 ghế
        mvc.perform(post("/api/bookings/" + bookingId + "/cancel"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(bookingId))
                .andExpect(jsonPath("$.customerId").value(2))
                .andExpect(jsonPath("$.showtimeId").value(9))
                .andExpect(jsonPath("$.quantity").value(3))
                .andExpect(jsonPath("$.totalAmount").value(240000))
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.paymentRef").value(paymentRef));
        assertEquals(100, getAvailableSeats(9));

        // Huỷ lại vé đã CANCELLED -> 409 INVALID_STATE, không cộng thêm ghế
        mvc.perform(post("/api/bookings/" + bookingId + "/cancel"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("INVALID_STATE"));
        assertEquals(100, getAvailableSeats(9));

        // Vé không tồn tại -> 404 NOT_FOUND
        mvc.perform(post("/api/bookings/9999/cancel"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));

        // Chống huỷ trùng đồng thời: 6 luồng cùng huỷ 1 vé CONFIRMED -> đúng 1 luồng 200, 5 luồng 409
        MvcResult created2 = mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":2,\"showtimeId\":9,\"quantity\":2}"))
                .andExpect(status().isCreated())
                .andReturn();
        long bookingId2 = objectMapper.readTree(created2.getResponse().getContentAsString(StandardCharsets.UTF_8))
                .get("id").asLong();
        assertEquals(98, getAvailableSeats(9));

        ExecutorService pool = Executors.newFixedThreadPool(6);
        CountDownLatch ready = new CountDownLatch(6);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> cancelFutures = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            cancelFutures.add(pool.submit((Callable<Integer>) () -> {
                ready.countDown();
                start.await(5, TimeUnit.SECONDS);
                return mvc.perform(post("/api/bookings/" + bookingId2 + "/cancel"))
                        .andReturn().getResponse().getStatus();
            }));
        }
        assertTrue(ready.await(5, TimeUnit.SECONDS));
        start.countDown();

        int ok = 0, conflict = 0;
        for (Future<Integer> f : cancelFutures) {
            int code = f.get(15, TimeUnit.SECONDS);
            if (code == 200) ok++;
            else if (code == 409) conflict++;
            else throw new AssertionError("Status không mong đợi khi huỷ đồng thời: " + code);
        }
        pool.shutdown();
        assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS));

        assertEquals(1, ok);
        assertEquals(5, conflict);
        assertEquals(100, getAvailableSeats(9));
    }

    // ==================== 4.3.4b: CSDL TỰ CHẶN SỐ GHẾ ÂM ====================

    @Test
    void csdlTuChanSoGheAm() throws Exception {
        assertThrows(SQLException.class, () ->
                executeSql("UPDATE showtimes SET available_seats = -1 WHERE id = 1"));
        assertTrue(getAvailableSeats(1) >= 0);

        // Số ghế bằng 0 vẫn hợp lệ
        executeSql("UPDATE showtimes SET available_seats = 0 WHERE id = 1");
        assertEquals(0, getAvailableSeats(1));
    }
}

