# Bài làm CinemaBox – Database + Backend

Họ tên:
Mã sinh viên:
Lớp:

## Pha 1 (không dùng AI)

Tự đánh dấu phần đã xong trước mốc 1 (chỉ để GV tham khảo, không thay cho kết quả chấm):

- [ ] I1  - [ ] I2  - [ ] I3  - [ ] Endpoint GET /api/movies/{id}/showtimes
- [ ] F1  - [ ] F2  - [ ] F3  - [ ] API khách hàng (tạo, xem, danh sách, validate, lỗi)

Ghi chú (nếu có):

## Pha 2 (được dùng AI)

### Cách bạn chống bán vượt số ghế khi nhiều người đặt cùng lúc

Kết hợp 3 lớp bảo vệ: (1) khoá `ReentrantLock` công bằng theo từng `showtimeId` (`ConcurrentHashMap<Long, ReentrantLock>`) đặt ở `BookingService` **bên ngoài** `@Transactional`, (2) khoá bi quan mức dòng CSDL (`@Lock(LockModeType.PESSIMISTIC_WRITE)` / `SELECT ... FOR UPDATE`) trong `BookingTransactionService`, và (3) ràng buộc CSDL `CHECK (available_seats >= 0)` trong `schema.sql`. Chọn cách này vì đặt `ReentrantLock` theo từng suất chiếu bên ngoài transaction giúp các suất chiếu khác nhau vẫn chạy song song, các luồng chờ cùng một suất không chiếm giữ kết nối HikariCP hay dính `LOCK_TIMEOUT` của H2 khi `FakePaymentGateway` mất 80 ms, đồng thời khoá chỉ được giải phóng **sau khi** transaction đã commit/rollback nên luồng sau luôn đọc đúng số ghế mới nhất và không bị từ chối nhầm `409` khi luồng trước thanh toán lỗi. Đã kiểm chứng bằng các test đa luồng sử dụng `ExecutorService` + `CountDownLatch` trong `BookingApiTest` (16 luồng cùng 1 suất, 24 luồng trên 2 suất song song, và đồng thời lẫn request thanh toán lỗi).

### Cách bạn hoàn tác khi thanh toán lỗi

Toàn bộ bước trừ `available_seats` (`saveAndFlush`), gọi `PaymentGateway.charge(...)`, và lưu bản ghi `Booking` được thực hiện trong cùng một phương thức `@Transactional(rollbackFor = Exception.class)` của bean riêng `BookingTransactionService` (tránh lỗi self-invocation làm mất proxy `@Transactional`). Khi `FakePaymentGateway` ném `PaymentFailedException` (là `RuntimeException`), Spring tự động rollback toàn bộ transaction ở CSDL nên số ghế `available_seats` quay về giá trị ban đầu và không có bản ghi `CONFIRMED` nào được lưu; `GlobalExceptionHandler` bắt `PaymentFailedException` và trả về `402 PAYMENT_FAILED`. Đã kiểm chứng bằng test `thanhToanBiTuChoi_tra402VaHoanTacDuLieu` và `nhieuLuongDatVeDongThoi_lanThanhToanLoi_maTraVeVaDuLieuDung` trong `BookingApiTest`.

### Test bạn đã viết (tên lớp, tên test, mỗi test kiểm tra điều gì)

- Lớp `BookingApiTest` (`src/test/java/vn/rikkei/cinemabox/BookingApiTest.java`):
  - `datVeHopLe_standardVaGoldGiam5PhanTramVaDatDungSoGheConLai`: kiểm tra đặt vé STANDARD, giảm 5% làm tròn xuống tới đồng cho GOLD (kể cả giá lẻ `75001 -> 71250`), đặt vừa khít số ghế còn lại về `0`, đủ 8 trường DTO và có `paymentRef`.
  - `datVeSaiDuLieu_khongTonTai_hoacKhongDuGhe_khongDoiDuLieu`: kiểm tra `400 VALIDATION_FAILED` (`quantity` ngoài `1..5`, thiếu trường), `400 BAD_REQUEST` (JSON hỏng), `404 NOT_FOUND` (khách/suất không tồn tại), `409 NOT_ENOUGH_SEATS` (hết ghế) và đảm bảo dữ liệu CSDL không thay đổi.
  - `thanhToanBiTuChoi_tra402VaHoanTacDuLieu`: kiểm tra khi tổng tiền vượt 1.000.000 đồng (`FakePaymentGateway` từ chối) thì API trả `402 PAYMENT_FAILED`, `available_seats` giữ nguyên và không phát sinh bản ghi vé mới.
  - `nhieuLuongDatVeCungMotSuat_khongBanVuotKhongTuChoiNham`: 16 luồng đồng thời đặt 1 vé vào suất còn 8 ghế; kiểm chứng đúng 8 request `201`, 8 request `409`, ghế còn `0`, tổng vé `CONFIRMED` mới bằng 8 và đều có `payment_ref`.
  - `nhieuLuongDatVeDongThoi_haiSuatKhacNhau`: 24 luồng đồng thời đặt vào 2 suất chiếu khác nhau; kiểm chứng không suất nào bán vượt và bất biến số ghế khớp số vé trên cả 2 suất.
  - `nhieuLuongDatVeDongThoi_lanThanhToanLoi_maTraVeVaDuLieuDung`: chạy đồng thời lẫn các request hợp lệ và request lỗi thanh toán (`> 1.000.000`); kiểm chứng request hợp lệ không bị `409` nhầm, mã trả về `201`/`402`/`409` đúng và số ghế khớp tổng vé `CONFIRMED`.
  - `huyVeConfirmed_traLaiGheVaChanHuyLai`: kiểm tra `POST /api/bookings/{id}/cancel` chuyển trạng thái sang `CANCELLED` và trả ghế, huỷ lại trả `409 INVALID_STATE`, id không tồn tại trả `404 NOT_FOUND`, và 6 luồng cùng huỷ 1 vé thì chỉ đúng 1 luồng `200` (tránh cộng trùng ghế).
  - `csdlTuChanSoGheAm`: thực thi SQL trực tiếp cập nhật `available_seats = -1` để kiểm chứng ràng buộc `CHECK (available_seats >= 0)` của CSDL chặn số ghế âm, trong khi `0` vẫn hợp lệ.

### Nhật ký dùng AI

| # | Bạn hỏi AI điều gì | AI gợi ý gì | Bạn giữ / sửa / bỏ, vì sao |
|---|---|---|---|
| 1 | Thiết kế cơ chế chống bán vượt số ghế khi nhiều luồng gọi `POST /api/bookings` cùng lúc, có gọi `FakePaymentGateway` mất 80 ms và có thể ném `PaymentFailedException`. | Gợi ý so sánh 3 hướng: (a) tách 2 transaction (giữ ghế trước rồi thanh toán và bù trừ), (b) chỉ dùng `SELECT ... FOR UPDATE` trong `@Transactional`, (c) dùng `ReentrantLock` theo từng `showtimeId` bên ngoài `@Transactional` kết hợp `PESSIMISTIC_WRITE` bên trong bean giao dịch riêng. | **Bỏ** hướng (a) vì khi request thanh toán lỗi đang giữ ghế tạm thời sẽ làm request hợp lệ đến song song bị từ chối nhầm `409 NOT_ENOUGH_SEATS`; **sửa** hướng (b) sang **giữ** hướng (c) tách `BookingTransactionService` riêng để khoá chỉ nhả sau khi transaction commit/rollback và không làm cạn pool kết nối HikariCP hay dính `LOCK_TIMEOUT` của H2. Đã kiểm chứng bằng test `nhieuLuongDatVeCungMotSuat_khongBanVuotKhongTuChoiNham` và `nhieuLuongDatVeDongThoi_lanThanhToanLoi_maTraVeVaDuLieuDung` đều xanh. |
| 2 | Cách tính giảm giá 5% cho khách hàng GOLD làm tròn xuống tới đồng và tránh sai số dấu phẩy động. | Gợi ý dùng phép nhân/chia số nguyên `(subtotal * 95L) / 100L` với `Math.multiplyExact` thay vì `(long)(subtotal * 0.95)` hoặc `subtotal - subtotal * 5 / 100`. | **Giữ** `(subtotal * 95L) / 100L` vì `subtotal - subtotal * 5 / 100` sẽ làm tròn lên thay vì tròn xuống với giá lẻ (ví dụ `75001` cho `71251` thay vì `71250`). Đã kiểm chứng bằng case `price = 75001` trong `datVeHopLe_standardVaGoldGiam5PhanTramVaDatDungSoGheConLai`. |
| 3 | Thiết kế endpoint nâng cao `POST /api/bookings/{id}/cancel` và tránh cộng trùng ghế khi có 2 request huỷ cùng lúc. | Gợi ý khoá cùng `ReentrantLock` theo `showtimeId` của vé trước khi vào `@Transactional`, khoá dòng `booking` và `showtime` bằng `PESSIMISTIC_WRITE`, kiểm tra trạng thái `CONFIRMED` trước khi đổi sang `CANCELLED` và cộng trả ghế. | **Giữ** và bổ sung thêm kiểm tra tồn tại vé trước khi khoá cùng test đa luồng 6 luồng cùng huỷ 1 vé (`huyVeConfirmed_traLaiGheVaChanHuyLai`), xác nhận chỉ 1 luồng trả `200`, 5 luồng trả `409 INVALID_STATE` và ghế chỉ hoàn đúng 1 lần. |
