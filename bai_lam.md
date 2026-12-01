# Bài làm CinemaBox – Database + Backend

Họ tên:
Mã sinh viên:
Lớp:

## Pha 1 (không dùng AI)

Tự đánh dấu phần đã xong trước mốc 1 (chỉ để GV tham khảo, không thay cho kết quả chấm):

- [ ] I1  - [ ] I2  - [ ] I3  - [ ] Endpoint GET /api/rooms/{id}
- [ ] F1  - [ ] F2  - [ ] F3  - [ ] API khách hàng (tạo, xem, danh sách, validate, lỗi)

Ghi chú (nếu có):

## Pha 2 (được dùng AI)

### Cách bạn chống bán vượt số ghế khi nhiều người đặt cùng lúc

Dự án sử dụng Pessimistic Locking (`@Lock(LockModeType.PESSIMISTIC_WRITE)`) trong `ShowtimeRepository.findByIdForUpdate` kết hợp `@Transactional` trên `BookingService.create` để khóa dòng suất chiếu ở mức database (`SELECT ... FOR UPDATE`) trước khi kiểm tra và trừ `available_seats`. Cách này giúp nhiều request đặt cùng một suất chiếu phải chờ lấy khóa tuần tự, luôn đọc được số ghế mới nhất sau khi giao dịch trước commit hoặc rollback, đồng thời các suất chiếu khác nhau vẫn chạy song song độc lập. Ngoài ra, `schema.sql` bổ sung ràng buộc `CHECK (available_seats >= 0)` làm lớp bảo vệ cuối tại database. Giải pháp đã được kiểm chứng thực tế bằng `BookingConcurrencyTest` dùng `ExecutorService` và `CountDownLatch`: khi 15 luồng cùng đặt suất chiếu 10 ghế, có đúng 10 luồng thành công (HTTP 201), 5 luồng nhận HTTP 409 `NOT_ENOUGH_SEATS`, `available_seats` về 0 và không âm.

### Cách bạn hoàn tác khi thanh toán lỗi

Phương thức `BookingService.create` được đánh dấu `@Transactional`, đặt thao tác gọi `PaymentGateway.charge` cùng giao dịch với kiểm tra và cập nhật dữ liệu. Khi cổng thanh toán từ chối giao dịch, `FakePaymentGateway` ném ra `PaymentFailedException` (là một `RuntimeException`), khiến Spring tự động rollback toàn bộ transaction và giải phóng khóa dòng suất chiếu, đồng thời `GlobalExceptionHandler` bắt `PaymentFailedException` để trả về HTTP `402 PAYMENT_FAILED`. Nhờ rollback toàn bộ giao dịch (và chỉ trừ ghế, lưu `Booking` khi thanh toán thành công), khi thanh toán lỗi sẽ không bị trừ `available_seats` và không có bản ghi `Booking` trạng thái `CONFIRMED` nào được lưu xuống database.

### Test bạn đã viết (tên lớp, tên test, mỗi test kiểm tra điều gì)

Kết quả chạy thực tế lệnh `.\gradlew.bat clean test --info`: **31/31 test PASS** (0 fail, 0 error, 0 skip), bao gồm 2 test có sẵn trong `TuKiemTraTest` và 29 test bổ sung ở 4 lớp test sau:

1. `BookingTest` (9 test – kiểm tra đặt vé và hủy vé bằng `MockMvc`, `@Transactional`):
   - `datVeThanhCongVoiKhachStandard`: đặt vé khách `STANDARD` trả về HTTP 201, `totalAmount = price * quantity`, `status = CONFIRMED`, `paymentRef` bắt đầu bằng `PAY-`, trừ đúng `availableSeats`.
   - `datVeThanhCongVoiKhachGoldVaLamTronXuong`: đặt vé khách `GOLD` được giảm 20% và làm tròn xuống tới đồng (`100001 * 80 / 100 = 80000`), có `paymentRef`.
   - `datDungBangSoGheConLaiThanhCong`: đặt đúng bằng toàn bộ `availableSeats` còn lại trả về HTTP 201, `availableSeats` về 0.
   - `datVuotQuaSoGheTra409NotEnoughSeats`: đặt vượt quá ghế còn lại trả về HTTP 409 `NOT_ENOUGH_SEATS`, giữ nguyên ghế và không tạo booking.
   - `quantityKhongHopLeTra400ValidationFailed`: `quantity` bằng `0`, `-2`, `7` đều trả về HTTP 400 `VALIDATION_FAILED` với `details` chứa `quantity`.
   - `thieuTruongBatBuocTra400ValidationFailed`: thiếu `customerId`, `showtimeId`, `quantity` trả về HTTP 400 `VALIDATION_FAILED` với `details` chứa đủ tên 3 trường.
   - `khachHangHoacSuatChieuKhongTonTaiTra404NotFound`: ID khách hàng hoặc suất chiếu không tồn tại trả về HTTP 404 `NOT_FOUND`.
   - `thanhToanThatBaiTra402KhongMatGheKhongTaoBooking`: giao dịch vượt hạn mức 1.000.000 đồng bị từ chối trả về HTTP 402 `PAYMENT_FAILED`, không mất ghế và không tạo bản ghi `CONFIRMED`.
   - `huyVeThanhCongHuyLaiTra409HuyKhongTonTaiTra404`: hủy vé `CONFIRMED` trả về HTTP 200 `CANCELLED` và hoàn lại `quantity` ghế; hủy lại vé đã `CANCELLED` trả về HTTP 409 `INVALID_STATE`; hủy vé không tồn tại trả về HTTP 404 `NOT_FOUND`.

2. `BookingConcurrencyTest` (4 test – kiểm tra đồng thời với `ExecutorService` và `CountDownLatch`, mỗi request một transaction độc lập):
   - `datVeDongThoiCungSuatChieu_khongBanVuotKhongTuChoiNham`: 15 luồng đặt đồng thời vào 1 suất chiếu có 10 ghế; kiểm tra đúng 10 HTTP 201, 5 HTTP 409 `NOT_ENOUGH_SEATS`, mỗi vé có `paymentRef` hợp lệ, `available_seats = 0` và `initialSeats == finalSeats + sumConfirmedQuantity`.
   - `datVeDongThoiKetHopThanhToanThatBai_baoToanGheVaDuLieu`: 8 luồng đặt đồng thời (4 request hợp lệ `quantity = 2` và 4 request vượt hạn mức `quantity = 5`); kiểm tra đúng 4 HTTP 201 và 4 HTTP 402 `PAYMENT_FAILED`, không mất ghế khi thanh toán lỗi và bảo toàn tổng số ghế.
   - `datVeDongThoiNhieuSuatChieuKhacNhau_hoatDongDocLap`: đặt vé đồng thời vào 2 suất chiếu khác nhau (mỗi suất 4 ghế, 4 luồng/suất); kiểm tra cả 8 luồng đều HTTP 201 và cả 2 suất chiếu về 0 ghế.
   - `huyVeDongThoiCungMotBooking_chiHoanGheMotLan`: 5 luồng cùng hủy 1 booking `CONFIRMED` có `quantity = 3`; kiểm tra chỉ đúng 1 luồng trả về HTTP 200, 4 luồng còn lại nhận HTTP 409 `INVALID_STATE` và số ghế chỉ được hoàn đúng 1 lần.

3. `Phase1ApiTest` (9 test – kiểm tra API Phòng chiếu và Khách hàng sau khi chỉnh sửa):
   - `getRoomById_returnsRoomAndShowtimeCount`, `getRoomById_roomWithoutShowtimes_returnsZeroCount`, `getRoomById_notFound_returns404`.
   - `createCustomer_validAndDefaultMemberLevel_returns201`, `createCustomer_duplicateEmail_returns409Conflict`, `createCustomer_validationFailure_returns400WithFieldDetails`.
   - `getCustomerById_foundAndNotFound`, `listCustomers_defaultPaginationSortedByEmailAndOutOfRangePage`, `listCustomers_invalidParamsAndMalformedJson_return400BadRequest`.

4. `SqlQueriesVerificationTest` (7 test – chạy trực tiếp các file SQL Pha 1 và kiểm tra `CHECK` constraint trên H2 `MODE=MySQL`):
   - `i1_phimThang11_returnsCorrectMoviesAndBoundaries`, `i2_suatBuoiToi_filtersAllDatesEveningAndAvailableSeats`, `i3_veKhachGold_returnsConfirmedGoldBookingsSorted`.
   - `f1_employees_enforcesAllDatabaseConstraints`, `f2_veTheoTheLoai_countsDistinctMoviesAndIncludesZeroTicketGenres`, `f3_khachMuaNhieu_filtersConfirmedAndAtLeast6Tickets`.
   - `schema_rejectsNegativeAvailableSeats`.

### Nhật ký dùng AI

| # | Bạn hỏi AI điều gì | AI gợi ý gì | Bạn giữ / sửa / bỏ, vì sao |
|---|---|---|---|
| 1 | Rà soát và sửa các câu SQL Mục 4.1 (I1, I2, I3) còn thiếu/lỗi trong Pha 1 | - **I1 (`sql/intern/i1_phim_thang_11.sql`)**: trước đó dùng `release_date > '2026-11-01 '` nên bị sót ngày 01/11; sửa thành `>= '2026-11-01' AND <= '2026-11-30'`.<br>- **I2 (`sql/intern/i2_suat_buoi_toi.sql`)**: trước đó hardcode ngày `'2026-12-06'`, thiếu `23:59:59` và thiếu điều kiện còn ghế; sửa thành `CAST(s.start_time AS TIME) BETWEEN '18:00:00' AND '23:59:59' AND s.available_seats >= 1`.<br>- **I3 (`sql/intern/i3_ve_khach_gold.sql`)**: trước đó thiếu alias `AS booking_id` và dấu `;`; đã bổ sung `b.id AS booking_id` và `;`. | Giữ toàn bộ phần sửa vì khắc phục đúng lỗi điều kiện ngày/giờ, thiếu lọc ghế trống và thiếu tên cột theo đề. Đã kiểm chứng trên H2 qua `SqlQueriesVerificationTest` (`i1`, `i2`, `i3` đều pass). *[Cần sinh viên xác nhận]* |
| 2 | Rà soát và sửa API `GET /api/rooms/{id}` (Mục 4.1.4) | Trong Pha 1, `RoomService.java` thiếu `@Service`, dùng dấu nháy đơn `'Khong tim thay'` gây lỗi compile và ném `showtime.NotFoundException` chưa được `GlobalExceptionHandler` xử lý (nên sẽ trả 500). AI bổ sung `@Service`, `@Transactional(readOnly = true)`, đổi sang ném `ResourceNotFoundException` và xóa class dư `NotFoundException.java`. | Giữ toàn bộ để project compile được và trả đúng 404 `NOT_FOUND` theo `ApiError` chung. Đã kiểm chứng qua `Phase1ApiTest` (3 test `/api/rooms/{id}` pass). *[Cần sinh viên xác nhận]* |
| 3 | Rà soát và sửa các câu SQL Mục 4.2 (F1, F2, F3) còn thiếu/lỗi trong Pha 1 | - **F1 (`sql/fresher/f1_employees.sql`)**: trước đó `salary > 4000000` (loại mất mức 4.000.000); sửa thành `CHECK (salary >= 4000000)`, đặt tên ràng buộc rõ ràng `chk_employees_salary`, `chk_employees_role`, `fk_employees_room` và `DEFAULT CURRENT_DATE`.<br>- **F2 (`sql/fresher/f2_ve_theo_the_loai.sql`)**: trước đó viết sai `sum(m.genre)`, `GROUP BY m.id, m.title` và thiếu `;`; sửa thành `COUNT(DISTINCT m.id) AS so_phim`, `COALESCE(SUM(b.quantity), 0) AS so_ve`, `GROUP BY m.genre`.<br>- **F3 (`sql/fresher/f3_khach_mua_nhieu.sql`)**: trước đó còn trống; AI viết câu truy vấn lọc `b.status = 'CONFIRMED'`, `GROUP BY c.id, c.full_name, c.email`, `HAVING SUM(b.quantity) >= 6`, `ORDER BY tong_ve DESC, c.email ASC;`. | Giữ toàn bộ vì đáp ứng đúng ràng buộc database, đếm phim không trùng và đúng điều kiện tổng vé >= 6. Đã kiểm chứng trên H2 qua `SqlQueriesVerificationTest` (`f1`, `f2`, `f3` đều pass). *[Cần sinh viên xác nhận]* |
| 4 | Rà soát và hoàn thiện API Khách hàng Mục 4.2.4 và xử lý lỗi chung | - `CreateCustomerRequest.java`: sửa `fullName` thành trim trong compact constructor và `@Size(min = 2, max = 80)`.<br>- `CustomerController.java`: sửa `size` mặc định từ `"10"` thành `"8"`.<br>- `CustomerService.java`: sửa sắp xếp từ `Sort.by("id")` sang `Sort.by("email").ascending()`.<br>- `GlobalExceptionHandler.java`: bổ sung handler cho `MethodArgumentNotValidException` (`400 VALIDATION_FAILED` kèm `details`), `BadRequestException`/`MethodArgumentTypeMismatchException`/`HttpMessageNotReadableException`/`MissingServletRequestParameterException` (`400 BAD_REQUEST`) và `ConflictException` (`409 CONFLICT`). | Giữ toàn bộ vì trước đó thiếu handler nên lỗi validation/trùng email/sai tham số đều rơi vào 500, và mặc định phân trang/sắp xếp chưa khớp đề. Đã kiểm chứng qua 6 test khách hàng trong `Phase1ApiTest` (pass). *[Cần sinh viên xác nhận]* |
| 5 | Thiết kế và cài đặt API đặt vé `POST /api/bookings` (Mục 4.3.1) | Tạo `CreateBookingRequest`, `BookingResponse`, `BookingService`, `BookingController`, `NotEnoughSeatsException` và thêm handler `NOT_ENOUGH_SEATS` (409), `PAYMENT_FAILED` (402) trong `GlobalExceptionHandler`. Giá vé lấy từ DB, giảm 20% làm tròn xuống bằng `(baseTotal * 80L) / 100L` cho khách `GOLD`, gọi `PaymentGateway.charge`, trừ ghế và lưu `CONFIRMED` kèm `paymentRef`. | Giữ giải pháp dùng số nguyên `long` tính giảm giá để tránh sai số dấu phẩy động và giữ cấu trúc `Controller -> Service -> Repository -> DTO`. Đã kiểm chứng bằng `BookingTest`. *[Cần sinh viên xác nhận]* |
| 6 | Xử lý đặt vé đồng thời và rollback khi thanh toán lỗi (Mục 4.3.2) | Dùng `@Lock(LockModeType.PESSIMISTIC_WRITE)` trong `ShowtimeRepository.findByIdForUpdate` kết hợp `@Transactional` trên `BookingService.create`. Khi `FakePaymentGateway` ném `PaymentFailedException`, transaction rollback toàn bộ và giải phóng khóa. | Giữ giải pháp Pessimistic Locking thay cho `synchronized` vì khóa ở mức database an toàn với nhiều transaction và không khóa chéo giữa các suất chiếu khác nhau. Đã kiểm chứng qua `BookingConcurrencyTest` và `BookingTest`. *[Cần sinh viên xác nhận]* |
| 7 | Viết test tự động (Mục 4.3.3) và hoàn thiện nâng cao Junior+ (Mục 4.3.4) | - Bổ sung `POST /api/bookings/{id}/cancel` với `BookingRepository.findByIdForUpdate` (`PESSIMISTIC_WRITE`) + `InvalidStateException` (`409 INVALID_STATE`) và khóa `Showtime` để hoàn ghế đúng 1 lần.<br>- Bổ sung `CONSTRAINT chk_showtimes_available_seats CHECK (available_seats >= 0)` trong `schema.sql`.<br>- Viết `BookingTest`, `BookingConcurrencyTest`, `Phase1ApiTest`, `SqlQueriesVerificationTest`. | Giữ toàn bộ và chạy `.\gradlew.bat clean test --info` xác nhận 31/31 test pass (0 fail, 0 skip). Lưu ý: mỗi test đồng thời dùng suất chiếu tạo riêng và dọn dẹp ở `finally` để không ảnh hưởng dữ liệu mẫu của các test khác. *[Cần sinh viên xác nhận]* |
