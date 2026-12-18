# Kế hoạch thực hiện (Implementation Plan) – FitSlot Booking

## Bước 0: Chuẩn bị môi trường & Tài liệu
- Khởi tạo Git với commit đầu tiên là `starter-kit` nguyên bản.
- Viết `docs/CONVENTIONS.md`, `docs/SPEC.md`, `docs/PLAN.md`.
- Cấu hình `.env` (`DB_PASSWORD`), nạp `database/init.sql`, chạy thử Backend & Frontend gốc.
- **Cách kiểm**: `GET /api/health` trả về `{"status":"ok","today":"2026-12-22"}` và giao diện React hiển thị danh sách 22 buổi mẫu.

## Bước 1: Mục 4.1 – Thứ tự danh sách, lọc loại lớp và Check-in
- **Backend**:
  - Sửa `BookingRepository` dùng `findAllByOrderBySessionDateAscStartTimeAscIdAsc()`.
  - Cập nhật `BookingService.listBookings(status, category)` và `BookingController.listBookings` hỗ trợ lọc `category` (`YOGA`, `BOXING`, `FITNESS`, sai → `400`).
  - Thêm `POST /api/bookings/{id}/check-in` (`404` nếu không tồn tại, `409` nếu khác `BOOKED` hoặc khác `TODAY`).
- **Frontend**:
  - Thêm ô chọn loại lớp vào bộ lọc, cập nhật `bookingsApi.js`.
  - Thêm nút `Check-in` trên từng dòng buổi `BOOKED`.
- **Cách kiểm**:
  - Chạy `curl` kiểm tra thứ tự danh sách (buổi #18 `2026-11-12` đầu tiên), lọc kết hợp `status` + `category`, `category=INVALID` → `400`, check-in buổi #1 (`2026-12-22`) → `200`, check-in buổi #2 (`2026-12-24`) → `409`, check-in ID `999` → `404`.
  - Kiểm tra trên giao diện React, tải lại trang. Commit tiến độ 1.

## Bước 2: Mục 4.2 – Đổi lịch có tính phí & Lưu lịch sử MySQL
- **Backend**:
  - Tạo entity `RescheduleLog`, `RescheduleLogRepository`, `RescheduleBookingRequest`.
  - Thêm `GET /api/bookings/{id}` và `POST /api/bookings/{id}/reschedule` với đầy đủ kiểm tra biên, tính phí làm tròn đến nghìn đồng, kiểm tra trùng giờ chỉ trên `ACTIVE_STATUSES`, lưu `reschedule_logs`.
- **Frontend**:
  - Thêm nút `Đổi lịch` (form/modal chọn `newDate`, `newStartTime`) và nút `Lịch sử` xem chi tiết các lần đổi lịch của từng buổi.
- **Cách kiểm**:
  - Chạy `curl` kiểm tra các khung giờ (<12:00 có làm tròn như #8 sang `07:00` → `19.000`, `12:00`, `16:30`, `>=17:00`), trùng giờ HLV, nối tiếp đúng giờ kết thúc, đổi lần 3 (`409`), buổi hôm nay (`409`), ngày/giờ sai (`400`), buổi `CANCELLED` không chặn đổi lịch, `GET /api/bookings/{id}` trả về lịch sử.
  - Kiểm tra trên giao diện React và tải lại trang thấy lịch sử vẫn còn. Commit tiến độ 2.

## Bước 3: Mục 4.3 – Huỷ buổi, Quy tắc vắng mặt & Báo cáo theo tháng
- **Backend**:
  - Tạo `CancelBookingRequest`, `MonthlyReportCategoryItem` (hoặc DTO báo cáo).
  - Thêm `POST /api/bookings/{id}/cancel` (`MEMBER` / `GYM`, tính phạt & hoàn tiền, chặn `check-in`/`reschedule` sau khi `CANCELLED`).
  - Thêm `POST /api/bookings/{id}/no-show` theo quy tắc tự quyết (buổi `BOOKED` có `sessionDate < TODAY` → `CANCELLED`, `cancelledBy=MEMBER`, `cancelFee=price`, `refundAmount=0`).
  - Thêm `GET /api/reports/monthly?month=YYYY-MM` (sai/thiếu → `400`, trả về đủ 3 loại `YOGA`, `BOXING`, `FITNESS`).
- **Frontend**:
  - Thêm nút `Huỷ` (chọn `MEMBER` hoặc `GYM`), nút `Vắng mặt` (cho buổi quá ngày còn `BOOKED`), và khu vực Báo cáo theo tháng.
- **Cách kiểm**:
  - Chạy `curl` kiểm tra huỷ `MEMBER` báo trước >=3 ngày, 1–2 ngày, đúng ngày tập; huỷ `GYM` hoàn cả `rescheduleFee`; `cancelledBy` sai → `400`; huỷ buổi `CHECKED_IN` → `409`; no-show buổi #14 → `200` và buổi #1 → `409`; báo cáo `2026-11`, `2026-12`, tham số sai → `400`.
  - Kiểm tra toàn bộ thao tác trên giao diện React. Commit tiến độ 3.

## Bước 4: Phản biện, Kiểm chứng cuối & Bàn giao
- Nạp lại `init.sql` gốc, chạy lại toàn bộ các ca kiểm trên dữ liệu sạch để ghi bằng chứng thật vào `submission.md`.
- Điền mục 5 của `submission.md` phân tích 3 lỗi trong `sample-agent.diff`.
- Chạy `npm run build` ở `frontend/`, kiểm tra `git log --oneline`, `git diff --stat`, `git status`. Commit hoàn thiện `submission.md`.
