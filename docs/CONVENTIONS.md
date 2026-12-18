# Quy ước dự án (Project Conventions) – FitSlot Booking

## 1. Kiến trúc & Công nghệ
- **Backend**: Java 17, Spring Boot 3, Spring Data JPA, MySQL 8 (cổng `8080`). Chạy bằng `.\gradlew.bat bootRun` (Windows) hoặc `./gradlew bootRun` (macOS) trong thư mục `fitslot-booking/backend/`.
- **Frontend**: React + Vite (cổng `5173`). Proxy `/api` trỏ tới `http://localhost:8080`. Kiểm tra build bằng `npm run build` trong `fitslot-booking/frontend/`.
- **Database**: MySQL 8 (`fitslot_db`). Cấu hình kết nối đọc từ `fitslot-booking/.env` (`DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `FITSLOT_TODAY`).

## 2. Quy ước đặt tên & Mã nguồn
- Mọi tên tệp, lớp, biến, hàm, bảng và cột mới phải đặt bằng tiếng Anh có nghĩa:
  - Java / JS: `PascalCase` cho class/component, `camelCase` cho biến/hàm, `UPPER_SNAKE_CASE` cho hằng số/enum.
  - SQL: `snake_case` cho tên bảng và tên cột (ví dụ: `reschedule_logs`, `booking_id`, `old_start_time`).
  - API endpoints: chữ thường, phân tách bằng dấu gạch ngang (`kebab-case`), đặt dưới `/api/...`.
- Không viết cứng (hardcode) dữ liệu mẫu (ID HLV, ID buổi tập, ngày cụ thể, giá tiền). Mọi tính toán phải lấy từ thực thể trong DB và cấu hình hệ thống.

## 3. Quy ước nghiệp vụ & Xử lý lỗi
- **Ngày hệ thống (`TODAY`)**: Luôn đọc qua `BookingService.getToday()` (từ `fitslot.today` / `FITSLOT_TODAY`, mặc định `2026-12-22`). Tuyệt đối không dùng `LocalDate.now()`.
- **Định dạng lỗi API**: Mọi lỗi nghiệp vụ ném `ApiException(HttpStatus, message)` để `GlobalExceptionHandler` trả về JSON `{ "error": "..." }`:
  - `400 Bad Request`: Dữ liệu đầu vào thiếu hoặc sai định dạng/giá trị (ngày, giờ, bộ lọc, `cancelledBy`, `month`).
  - `404 Not Found`: Không tìm thấy tài nguyên (booking hoặc trainer không tồn tại).
  - `409 Conflict`: Vi phạm trạng thái hoặc quy tắc nghiệp vụ (trùng giờ HLV, quá số lần đổi lịch, check-in sai ngày, đổi/huỷ sai trạng thái).
- **Tiền tệ & Làm tròn**:
  - Mọi số tiền là số nguyên VND (`int`).
  - Làm tròn đến nghìn đồng (từ 500 đồng trở lên làm tròn lên, dưới 500 đồng bỏ): `((amount + 500) / 1000) * 1000` (với `amount >= 0`).
- **Trùng giờ HLV**:
  - Hai buổi của cùng một HLV trong cùng ngày trùng khi `startA.isBefore(endB) && startB.isBefore(endA)`.
  - Chỉ các buổi có trạng thái `BOOKED` hoặc `CHECKED_IN` giữ giờ của HLV; buổi `CANCELLED` không giữ giờ.

## 4. Quy ước Git & Bảo mật
- Không commit `.env`, `backend/build/`, `backend/.gradle/`, `frontend/node_modules/`, `frontend/dist/`.
- Commit theo từng bước hoàn chỉnh và đã kiểm chứng chạy thật.
- Chỉ sửa các tệp trong phạm vi yêu cầu; không sửa `sample-agent.diff` hoặc thay đổi cấu trúc dữ liệu gốc trong `database/init.sql`.
