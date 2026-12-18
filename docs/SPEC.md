# Đặc tả nghiệp vụ (Specification) – FitSlot Booking

## 1. Tổng quan & Quy ước nền
- `TODAY` = `2026-12-22` (từ `FITSLOT_TODAY`).
- Giờ mở cửa: `06:00` – `22:00`. Phút bắt đầu là `00` hoặc `30`. Thời lượng theo HLV (`60` hoặc `90` phút), `endTime = startTime + sessionMinutes <= 22:00`.
- Trạng thái buổi tập: `BOOKED`, `CHECKED_IN`, `CANCELLED`.

## 2. Nhóm chức năng 4.1 – Thứ tự danh sách, lọc theo loại lớp và Check-in
### 2.1. Sửa thứ tự danh sách buổi tập
- **Endpoint**: `GET /api/bookings?status={status}&category={category}`
- **Thứ tự bắt buộc**: `sessionDate ASC`, sau đó `startTime ASC`, sau đó `id ASC` (áp dụng cả khi có lọc `status` và/hoặc `category`).

### 2.2. Lọc theo loại lớp
- Tham số query tùy chọn `category`: `YOGA`, `BOXING`, hoặc `FITNESS`.
- Nếu `category` không rỗng và không thuộc 3 giá trị trên → `400 Bad Request` (`{ "error": "..." }`).
- Kết hợp được đồng thời với `status`.
- **Frontend**: Thêm ô chọn loại lớp (`Tất cả loại lớp`, `Yoga`, `Boxing`, `Thể hình`) cạnh ô chọn trạng thái.

### 2.3. Check-in buổi tập
- **Endpoint**: `POST /api/bookings/{id}/check-in`
- **Điều kiện**:
  - Buổi không tồn tại → `404 Not Found`.
  - Trạng thái khác `BOOKED` (`CHECKED_IN` hoặc `CANCELLED`) → `409 Conflict`.
  - `sessionDate != TODAY` (không phải đúng ngày tập) → `409 Conflict`.
- **Kết quả**: Chuyển `status` thành `CHECKED_IN`, trả về `200 OK` với `{ "booking": ... }`.
- **Frontend**: Nút `Check-in` trên từng dòng buổi `BOOKED` (hoặc hiển thị thông báo lỗi rõ ràng nếu bấm khi khác ngày).

## 3. Nhóm chức năng 4.2 – Đổi lịch buổi tập & Lịch sử đổi lịch
### 3.1. Cơ sở dữ liệu
- Tạo bảng `reschedule_logs` (Hibernate `ddl-auto=update` tự tạo từ entity `RescheduleLog`):
  - `id` (BIGINT PK AUTO_INCREMENT)
  - `booking_id` (BIGINT NOT NULL)
  - `old_date` (DATE NOT NULL)
  - `old_start_time` (TIME NOT NULL)
  - `new_date` (DATE NOT NULL)
  - `new_start_time` (TIME NOT NULL)
  - `fee` (INT NOT NULL)
  - `created_at` (DATE NOT NULL)

### 3.2. API Đổi lịch & Xem lịch sử
- **Endpoint đổi lịch**: `POST /api/bookings/{id}/reschedule`
  - Body: `{ "newDate": "YYYY-MM-DD", "newStartTime": "HH:mm" }`
- **Endpoint xem chi tiết / lịch sử**: `GET /api/bookings/{id}` → trả về `{ "booking": ..., "history": [...] }` (xếp theo `id ASC`).
- **Quy tắc kiểm tra (theo thứ tự hợp lý)**:
  1. Buổi không tồn tại → `404 Not Found`.
  2. Trạng thái khác `BOOKED` (`CHECKED_IN` hoặc `CANCELLED`) → `409 Conflict`.
  3. Buổi diễn ra hôm nay hoặc đã qua (`sessionDate <= TODAY`) → `409 Conflict`.
  4. `rescheduleCount >= 2` → `409 Conflict`.
  5. `newDate` sai định dạng `YYYY-MM-DD`, không phải ngày có thật, `<= TODAY`, hoặc `> sessionDate + 7 ngày` → `400 Bad Request`.
  6. `newStartTime` sai định dạng `HH:mm`, phút khác `00`/`30`, `< 06:00`, hoặc `newStartTime + sessionMinutes > 22:00` → `400 Bad Request`.
  7. `newDate == sessionDate` và `newStartTime == startTime` → `400 Bad Request`.
  8. Trùng giờ với buổi khác (khác `id` hiện tại) đang giữ giờ (`BOOKED` hoặc `CHECKED_IN`) của cùng HLV trong ngày `newDate` → `409 Conflict`. (Buổi `CANCELLED` không gây trùng; buổi nối tiếp đúng giờ kết thúc như `10:30` sau `09:00–10:30` được phép).
- **Tính phí đổi lịch** (theo `newStartTime`, trên `booking.price`, làm tròn đến nghìn đồng):
  - `newStartTime < 12:00`: `10%`
  - `12:00 <= newStartTime < 17:00`: `20%`
  - `newStartTime >= 17:00`: `30%`
  - Làm tròn: `((price * percent / 100) + 500) / 1000 * 1000` (hoặc `Math.round(price * percent / 100.0 / 1000.0) * 1000`).
- **Cập nhật & Phản hồi**:
  - Cập nhật `sessionDate`, `startTime`, `rescheduleCount + 1`, `rescheduleFee + fee`.
  - Lưu bản ghi mới vào `reschedule_logs` với `createdAt = TODAY`.
  - Trả về `200 OK`: `{ "booking": ..., "fee": fee, "history": [...] }`.
- **Frontend**: Nút `Đổi lịch` (mở form/modal nhập ngày mới, giờ mới) và nút/khu vực xem lịch sử đổi lịch của từng buổi (tải lại trang vẫn còn dữ liệu từ MySQL).

## 4. Nhóm chức năng 4.3 – Huỷ buổi, Quy tắc vắng mặt & Báo cáo tháng
### 4.1. Huỷ buổi tập
- **Endpoint**: `POST /api/bookings/{id}/cancel`
  - Body: `{ "cancelledBy": "MEMBER" | "GYM" }`
- **Kiểm tra**:
  - Buổi không tồn tại → `404 Not Found`.
  - Trạng thái khác `BOOKED` → `409 Conflict`.
  - `cancelledBy` thiếu hoặc khác `MEMBER`, `GYM` → `400 Bad Request`.
- **Tính phí phạt & hoàn tiền**:
  - Số ngày báo trước: `daysNotice = ChronoUnit.DAYS.between(TODAY, sessionDate)`.
  - Nếu `cancelledBy == MEMBER`:
    - `daysNotice >= 3`: phạt `0%`.
    - `daysNotice == 1` hoặc `2`: phạt `30%` trên `price` (làm tròn đến nghìn đồng).
    - `daysNotice <= 0` (huỷ đúng ngày tập): phạt `50%` trên `price` (làm tròn đến nghìn đồng).
    - `refundAmount = price - cancelFee` (phí đổi lịch `rescheduleFee` đã trả không được hoàn).
  - Nếu `cancelledBy == GYM`:
    - `cancelFee = 0`.
    - `refundAmount = price + rescheduleFee`.
- **Cập nhật**: `status = CANCELLED`, `cancelledBy`, `cancelledDate = TODAY`, `cancelFee`, `refundAmount`. Trả về `{ "booking": ... }`.
- Sau khi `CANCELLED`, mọi thao tác `check-in` hoặc `reschedule` lên buổi đó đều trả về `409 Conflict`.

### 4.2. Quy tắc tự quyết: Học viên vắng mặt (No-show)
- **Câu hỏi**: Đối với buổi tập đã qua ngày (`sessionDate < TODAY`) nhưng trạng thái vẫn là `BOOKED`, chưa check-in (ví dụ buổi `#14` ngày `2026-12-19`), hệ thống xử lý như thế nào: có tính phí không, tính bao nhiêu, buổi chuyển sang trạng thái nào, xử lý bằng thao tác nào?
- **Quyết định**:
  - **Thao tác**: Cung cấp endpoint `POST /api/bookings/{id}/no-show` và nút `Vắng mặt` trên giao diện cho các buổi `BOOKED` có `sessionDate < TODAY`.
  - **Trạng thái & Phí**: Chuyển trạng thái buổi sang `CANCELLED`, gán `cancelledBy = MEMBER`, `cancelledDate = TODAY`, **phạt 100% giá buổi** (`cancelFee = price`), **tiền hoàn = 0** (`refundAmount = 0`). Phí đổi lịch đã trả (nếu có) không được hoàn.
  - **Kiểm tra lỗi**: Buổi không tồn tại → `404`; trạng thái khác `BOOKED` → `409`; buổi chưa qua ngày tập (`sessionDate >= TODAY`) → `409`.
  - **Tác động báo cáo**: Buổi vắng mặt được tính là 1 buổi `CANCELLED` trong tháng của `sessionDate`, đóng góp doanh thu `price + rescheduleFee - 0` (giữ toàn bộ học phí).
- **Lý do**: Học viên vắng mặt không báo trước làm mất lịch của HLV và cơ hội của học viên khác nên không được hoàn tiền (phạt 100%). Tái sử dụng trạng thái `CANCELLED` với `cancelledBy = MEMBER` và `cancelFee = price` giúp giữ nguyên cấu trúc bảng `bookings` và công thức báo cáo tháng nhất quán.
- **Ca kiểm**: Gọi `POST /api/bookings/14/no-show` (buổi #14 ngày `2026-12-19 < 2026-12-22`, giá `250.000`, `BOOKED`) → `200 OK`, `status = CANCELLED`, `cancelledBy = MEMBER`, `cancelledDate = 2026-12-22`, `cancelFee = 250000`, `refundAmount = 0`. Gọi với buổi #1 (`2026-12-22`) → `409 Conflict`.

### 4.3. Báo cáo theo tháng
- **Endpoint**: `GET /api/reports/monthly?month=YYYY-MM`
- **Kiểm tra**: `month` thiếu hoặc không đúng định dạng `YYYY-MM` (tháng hợp lệ `01`–`12`) → `400 Bad Request`.
- **Logic**:
  - Lọc các buổi có `sessionDate` thuộc tháng `month`.
  - Nhóm theo cả 3 loại lớp `YOGA`, `BOXING`, `FITNESS` (loại không có buổi nào thì các số liệu bằng `0`).
  - Mỗi loại tính:
    - `checkedInCount`: số buổi `CHECKED_IN`.
    - `cancelledCount`: số buổi `CANCELLED`.
    - `revenue`: tổng `(price + rescheduleFee - refundAmount)` của các buổi `CHECKED_IN` và `CANCELLED` (không tính `BOOKED`).
- **Frontend**: Khu vực Báo cáo tháng có ô chọn tháng (`YYYY-MM`), nút xem báo cáo và bảng hiển thị đủ 3 loại lớp.

## 5. Trường hợp biên (Edge Cases)
- Buổi nối tiếp đúng giờ kết thúc: `09:00–10:30` và `10:30–12:00` → hợp lệ (không trùng).
- Giờ đổi lịch tại ranh giới: `06:00` (hợp lệ), `11:30` (10%), `12:00` (20%), `16:30` (20%), `17:00` (30%), kết thúc đúng `22:00` (`21:00` cho 60p, `20:30` cho 90p → hợp lệ; `21:30` cho 60p, `21:00` cho 90p → `400`).
- Làm tròn phí: `18.500 → 19.000`, `52.500 → 53.000`, `37.000 → 37.000`.
- Đổi lịch sang ngày đúng `+7 ngày` (hợp lệ) vs `+8 ngày` (`400`).
- Đổi lịch lần 1, lần 2 (hợp lệ), lần 3 (`409`).
- Buổi `CANCELLED` của cùng HLV không chặn đặt mới hoặc đổi lịch.

## 6. Phạm vi không làm (Out of Scope)
- Không xây dựng đăng nhập, phân quyền tài khoản.
- Không hỗ trợ đặt nhóm nhiều học viên trong một buổi.
- Không tích hợp cổng thanh toán trực tuyến hay gửi thông báo email/SMS.
- Không thêm/sửa/xoá HLV qua API hoặc giao diện.
- Không sửa `sample-agent.diff` hoặc thay đổi dữ liệu mẫu gốc trong `database/init.sql`.
