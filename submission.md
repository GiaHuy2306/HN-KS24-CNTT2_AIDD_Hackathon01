# PHIẾU NỘP BÀI – HACKATHON 01

- **Mã đề:** 03
- **Họ và tên:** (Điền họ tên của bạn)
- **Lớp:** (Điền tên lớp của bạn)
- **Link repository GitHub:** (Điền link repository GitHub sau khi push)
- **Hệ điều hành:** Windows
- **Phiên bản Java, Node.js:** Java 17.0.12, Node.js v22.20.0

---

## 1. Tài liệu chuẩn bị trước khi giao việc cho agent (mục 4.5)

Ghi đường dẫn các tệp quy ước dự án, đặc tả và kế hoạch trong repository (giảng viên chấm trực tiếp trên các tệp này). Ghi rõ tệp và mục chứa quyết định của bạn về trường hợp học viên vắng mặt (mục 4.3):

```text
- Quy ước dự án: docs/CONVENTIONS.md
- Đặc tả nghiệp vụ (gồm trường hợp biên và phạm vi không làm): docs/SPEC.md
- Kế hoạch thực hiện theo từng bước (kèm cách kiểm): docs/PLAN.md
- Quyết định tự quyết về trường hợp học viên vắng mặt (mục 4.3):
  Tệp docs/SPEC.md, mục "4.2. Quy tắc tự quyết: Học viên vắng mặt (No-show)"
  (Thao tác POST /api/bookings/{id}/no-show và nút "Vắng mặt"; chuyển sang CANCELLED với cancelledBy=MEMBER, cancelledDate=TODAY, phạt 100% giá buổi, refundAmount=0).
```

---

## 2. Bằng chứng chạy thật – mục 4.1 (Thứ tự danh sách, lọc theo loại lớp, check-in)

Ghi đầu vào và kết quả chạy thật: ca thành công và ca lỗi (VD: thứ tự danh sách sau khi sửa, lọc loại lớp, loại sai, check-in đúng ngày, check-in khác ngày, check-in buổi không tồn tại).

```shell
# 1. Kiểm tra thứ tự danh sách sau khi sửa (ngày tăng dần, giờ bắt đầu tăng dần, id tăng dần)
GET http://localhost:8080/api/bookings

# 2. Lọc kết hợp status=BOOKED và category=YOGA
GET http://localhost:8080/api/bookings?status=BOOKED&category=YOGA

# 3. Lọc loại lớp không hợp lệ
curl.exe -s -i "http://localhost:8080/api/bookings?category=PILATES"

# 4. Check-in buổi #1 (ngày 2026-12-22 == TODAY, trạng thái BOOKED)
curl.exe -s -i -X POST http://localhost:8080/api/bookings/1/check-in

# 5. Check-in lại buổi #1 (đã CHECKED_IN -> 409)
curl.exe -s -i -X POST http://localhost:8080/api/bookings/1/check-in

# 6. Check-in buổi #2 (ngày 2026-12-24 != TODAY -> 409)
curl.exe -s -i -X POST http://localhost:8080/api/bookings/2/check-in

# 7. Check-in buổi không tồn tại #999 (-> 404)
curl.exe -s -i -X POST http://localhost:8080/api/bookings/999/check-in
```

```text
1. FIRST_3: 18:2026-11-12:08:00, 17:2026-11-20:18:00, 16:2026-11-28:09:00
2. BOOKED_YOGA: 1:2026-12-22:YOGA:BOOKED, 8:2026-12-25:YOGA:BOOKED, 9:2026-12-27:YOGA:BOOKED, 21:2026-12-30:YOGA:BOOKED
3. HTTP/1.1 400 -> {"error":"Invalid category filter"}
4. HTTP/1.1 200 -> {"booking":{"id":1,...,"sessionDate":"2026-12-22","startTime":"07:00","price":185000,"status":"CHECKED_IN",...}}
5. HTTP/1.1 409 -> {"error":"Only BOOKED sessions can be checked in"}
6. HTTP/1.1 409 -> {"error":"Check-in is only allowed on the session date"}
7. HTTP/1.1 404 -> {"error":"Booking not found"}
```

---

## 3. Bằng chứng chạy thật – mục 4.2 (Đổi lịch và lịch sử)

Ghi các ca: đổi sang từng khung giờ (có ca làm tròn phí), trùng giờ HLV, buổi nối tiếp đúng giờ kết thúc, đổi lần 3, ngày hoặc giờ mới sai, buổi hôm nay, xem lịch sử.

```shell
# 1. Đổi #8 (185.000) sang 2026-12-26 07:00 (<12:00 -> 10% = 18.500 -> làm tròn 19.000)
curl.exe -s -i -X POST http://localhost:8080/api/bookings/8/reschedule -H "Content-Type: application/json" -d '{\"newDate\":\"2026-12-26\",\"newStartTime\":\"07:00\"}'

# 2. Đổi #8 lần 2 sang 2026-12-27 12:00 (12:00-16:59 -> 20% = 37.000)
curl.exe -s -i -X POST http://localhost:8080/api/bookings/8/reschedule -H "Content-Type: application/json" -d '{\"newDate\":\"2026-12-27\",\"newStartTime\":\"12:00\"}'

# 3. Đổi #9 (đã đổi 2 lần -> lần 3 bị chặn 409)
curl.exe -s -i -X POST http://localhost:8080/api/bookings/9/reschedule -H "Content-Type: application/json" -d '{\"newDate\":\"2026-12-28\",\"newStartTime\":\"08:00\"}'

# 4. Đổi #5 (HLV 4, 90p) sang 2026-12-23 10:00 (trùng với #4 09:00-10:30 -> 409)
curl.exe -s -i -X POST http://localhost:8080/api/bookings/5/reschedule -H "Content-Type: application/json" -d '{\"newDate\":\"2026-12-23\",\"newStartTime\":\"10:00\"}'

# 5. Đổi #5 sang 2026-12-23 10:30 (nối tiếp đúng giờ kết thúc của #4 -> 200, phí 10% * 220.000 = 22.000)
curl.exe -s -i -X POST http://localhost:8080/api/bookings/5/reschedule -H "Content-Type: application/json" -d '{\"newDate\":\"2026-12-23\",\"newStartTime\":\"10:30\"}'

# 6. Đổi #3 (buổi hôm nay 2026-12-22 -> 409)
curl.exe -s -i -X POST http://localhost:8080/api/bookings/3/reschedule -H "Content-Type: application/json" -d '{\"newDate\":\"2026-12-24\",\"newStartTime\":\"10:00\"}'

# 7. Đổi #7 sang 21:30 (kết thúc 22:30 > 22:00 -> 400) và sang 2027-01-05 (quá 7 ngày -> 400)
curl.exe -s -i -X POST http://localhost:8080/api/bookings/7/reschedule -H "Content-Type: application/json" -d '{\"newDate\":\"2026-12-28\",\"newStartTime\":\"21:30\"}'
curl.exe -s -i -X POST http://localhost:8080/api/bookings/7/reschedule -H "Content-Type: application/json" -d '{\"newDate\":\"2027-01-05\",\"newStartTime\":\"08:00\"}'

# 8. Xem lịch sử đổi lịch của #8 (lưu trong MySQL reschedule_logs)
curl.exe -s http://localhost:8080/api/bookings/8
```

```text
1. HTTP/1.1 200 -> {"fee":19000,"booking":{"id":8,"sessionDate":"2026-12-26","startTime":"07:00","rescheduleCount":1,"rescheduleFee":19000,...},"history":[{"id":1,"bookingId":8,"oldDate":"2026-12-25","oldStartTime":"19:00","newDate":"2026-12-26","newStartTime":"07:00","fee":19000,"createdAt":"2026-12-22"}]}
2. HTTP/1.1 200 -> {"fee":37000,"booking":{"id":8,"sessionDate":"2026-12-27","startTime":"12:00","rescheduleCount":2,"rescheduleFee":56000,...},"history":[...,{"id":2,"bookingId":8,"oldDate":"2026-12-26","oldStartTime":"07:00","newDate":"2026-12-27","newStartTime":"12:00","fee":37000,"createdAt":"2026-12-22"}]}
3. HTTP/1.1 409 -> {"error":"Maximum reschedule limit (2) reached"}
4. HTTP/1.1 409 -> {"error":"The trainer already has a session at the new time"}
5. HTTP/1.1 200 -> {"fee":22000,"booking":{"id":5,"sessionDate":"2026-12-23","startTime":"10:30","rescheduleCount":1,"rescheduleFee":22000,...}}
6. HTTP/1.1 409 -> {"error":"Reschedule at least 1 day before the session"}
7. HTTP/1.1 400 -> {"error":"The session must start at 06:00 or later and end by 22:00"}
   HTTP/1.1 400 -> {"error":"newDate is at most 7 days after the current session date"}
8. {"booking":{"id":8,...,"rescheduleCount":2,"rescheduleFee":56000,...},"history":[{"id":1,...,"fee":19000},{"id":2,...,"fee":37000}]}
```

---

## 4. Bằng chứng chạy thật – mục 4.3 (Huỷ buổi và báo cáo)

Ghi các ca: MEMBER huỷ báo trước 1–2 ngày, huỷ đúng ngày tập, báo trước từ 3 ngày, GYM huỷ buổi đã đổi lịch, bên huỷ sai, huỷ buổi đã check-in, học viên vắng mặt (theo quyết định của bạn), báo cáo một tháng, báo cáo sai tham số.

```shell
# 1. Báo cáo tháng 2026-11 (trên dữ liệu gốc) và báo cáo sai tham số
curl.exe -s "http://localhost:8080/api/reports/monthly?month=2026-11"
curl.exe -s -i "http://localhost:8080/api/reports/monthly?month=2026-13"

# 2. MEMBER huỷ #4 (2026-12-23, báo trước 1 ngày, giá 220.000 -> phạt 30% = 66.000, hoàn 154.000)
curl.exe -s -i -X POST http://localhost:8080/api/bookings/4/cancel -H "Content-Type: application/json" -d '{\"cancelledBy\":\"MEMBER\"}'

# 3. MEMBER huỷ #3 (2026-12-22, đúng ngày tập, giá 300.000 -> phạt 50% = 150.000, hoàn 150.000)
curl.exe -s -i -X POST http://localhost:8080/api/bookings/3/cancel -H "Content-Type: application/json" -d '{\"cancelledBy\":\"MEMBER\"}'

# 4. MEMBER huỷ #8 (2026-12-25, báo trước 3 ngày, giá 185.000 -> phạt 0, hoàn 185.000)
curl.exe -s -i -X POST http://localhost:8080/api/bookings/8/cancel -H "Content-Type: application/json" -d '{\"cancelledBy\":\"MEMBER\"}'

# 5. GYM huỷ #9 (đã đổi lịch, giá 150.000 + phí đổi 45.000 -> phạt 0, hoàn 195.000)
curl.exe -s -i -X POST http://localhost:8080/api/bookings/9/cancel -H "Content-Type: application/json" -d '{\"cancelledBy\":\"GYM\"}'

# 6. Bên huỷ sai (ADMIN -> 400), huỷ buổi đã CHECKED_IN (#11 -> 409), check-in/đổi lịch sau khi CANCELLED (#4 -> 409)
curl.exe -s -i -X POST http://localhost:8080/api/bookings/2/cancel -H "Content-Type: application/json" -d '{\"cancelledBy\":\"ADMIN\"}'
curl.exe -s -i -X POST http://localhost:8080/api/bookings/11/cancel -H "Content-Type: application/json" -d '{\"cancelledBy\":\"MEMBER\"}'
curl.exe -s -i -X POST http://localhost:8080/api/bookings/4/check-in
curl.exe -s -i -X POST http://localhost:8080/api/bookings/4/reschedule -H "Content-Type: application/json" -d '{\"newDate\":\"2026-12-26\",\"newStartTime\":\"09:00\"}'

# 7. Học viên vắng mặt (no-show): #14 (2026-12-19 < TODAY) -> 200; #1 (2026-12-22 == TODAY) -> 409
curl.exe -s -i -X POST http://localhost:8080/api/bookings/14/no-show
curl.exe -s -i -X POST http://localhost:8080/api/bookings/1/no-show

# 8. Báo cáo tháng 2026-12 sau các thao tác trên
curl.exe -s "http://localhost:8080/api/reports/monthly?month=2026-12"
```

```text
1. {"categories":[{"revenue":150000,"checkedInCount":1,"cancelledCount":0,"category":"YOGA"},{"revenue":220000,"checkedInCount":1,"cancelledCount":0,"category":"BOXING"},{"revenue":150000,"checkedInCount":0,"cancelledCount":1,"category":"FITNESS"}],"month":"2026-11"}
   HTTP/1.1 400 -> {"error":"month is not a valid YYYY-MM value"}
2. HTTP/1.1 200 -> {"booking":{"id":4,...,"status":"CANCELLED","cancelFee":66000,"refundAmount":154000,"cancelledBy":"MEMBER","cancelledDate":"2026-12-22"}}
3. HTTP/1.1 200 -> {"booking":{"id":3,...,"status":"CANCELLED","cancelFee":150000,"refundAmount":150000,"cancelledBy":"MEMBER","cancelledDate":"2026-12-22"}}
4. HTTP/1.1 200 -> {"booking":{"id":8,...,"status":"CANCELLED","cancelFee":0,"refundAmount":185000,"cancelledBy":"MEMBER","cancelledDate":"2026-12-22"}}
5. HTTP/1.1 200 -> {"booking":{"id":9,...,"status":"CANCELLED","rescheduleFee":45000,"cancelFee":0,"refundAmount":195000,"cancelledBy":"GYM","cancelledDate":"2026-12-22"}}
6. HTTP/1.1 400 -> {"error":"cancelledBy must be MEMBER or GYM"}
   HTTP/1.1 409 -> {"error":"Only BOOKED sessions can be cancelled"}
   HTTP/1.1 409 -> {"error":"Only BOOKED sessions can be checked in"}
   HTTP/1.1 409 -> {"error":"Only BOOKED sessions can be rescheduled"}
7. HTTP/1.1 200 -> {"booking":{"id":14,...,"status":"CANCELLED","cancelFee":250000,"refundAmount":0,"cancelledBy":"MEMBER","cancelledDate":"2026-12-22"}}
   HTTP/1.1 409 -> {"error":"No-show can only be marked after the session date"}
8. {"categories":[{"revenue":230000,"checkedInCount":1,"cancelledCount":3,"category":"YOGA"},{"revenue":316000,"checkedInCount":0,"cancelledCount":2,"category":"BOXING"},{"revenue":960000,"checkedInCount":3,"cancelledCount":3,"category":"FITNESS"}],"month":"2026-12"}
```

---

## 5. Phản biện mã agent – mục 4.4 (`sample-agent.diff`)

| STT | Đoạn mã lỗi | Hậu quả khi chạy thật (ví dụ bằng dữ liệu mẫu) | Cách sửa đúng |
|---|---|---|---|
| 1 | Trong `BookingService.checkInBooking` (dòng 280–283):<br>`Booking booking = bookingRepository.findById(bookingId).orElse(null);`<br>`if (booking == null \|\| booking.getStatus() != BookingStatus.BOOKED) { throw new ApiException(HttpStatus.CONFLICT, ...); }` | Khi gọi check-in cho một ID buổi tập không tồn tại (ví dụ `POST /api/bookings/999/check-in`), hệ thống trả về mã `409 Conflict` thay vì `404 Not Found` như quy ước ở mục 3 và 4.1. | Tách riêng kiểm tra tồn tại bằng `Booking booking = findBooking(bookingId);` (ném `404 Not Found` nếu không có), sau đó mới kiểm tra `booking.getStatus() != BookingStatus.BOOKED` để ném `409 Conflict`. |
| 2 | Trong `BookingService.rescheduleBooking` (dòng 317–319):<br>`bookingRepository.findByTrainerIdAndSessionDate(trainer.getId(), newDate)` | Kiểm tra trùng giờ HLV trên **tất cả** các buổi trong ngày kể cả buổi đã `CANCELLED`. Theo mục 3, buổi `CANCELLED` không giữ giờ HLV. Ví dụ: HLV 2 có buổi `#12` ngày `2026-12-23` lúc `06:00–07:30` đã `CANCELLED`; khi đổi lịch buổi `#9` (HLV 2, ngày `2026-12-27`) sang `2026-12-23` lúc `06:00` hoặc `06:30`, hệ thống sẽ chặn nhầm và báo lỗi `409`. | Dùng `bookingRepository.findByTrainerIdAndSessionDateAndStatusIn(trainer.getId(), newDate, ACTIVE_STATUSES)` (chỉ gồm `BOOKED` và `CHECKED_IN`). |
| 3 | Trong `BookingService.rescheduleBooking` (dòng 325):<br>`int fee = Math.round(booking.getPrice() * percent / 100 / 1000) * 1000;` | Phép chia số nguyên `booking.getPrice() * percent / 100 / 1000` trong Java làm tròn xuống (cắt phần dư) trước khi truyền vào `Math.round(...)`, nên phần lẻ từ 500 đồng trở lên không được làm tròn lên nghìn đồng. Ví dụ: đổi buổi `#8` (giá `185.000`) sang `07:00` (10% = `18.500`), biểu thức tính `185000 * 10 / 100 / 1000 = 18`, ra phí `18.000` thay vì `19.000`. | Dùng phép chia thực hoặc cộng nửa bước trước khi chia nguyên: `int fee = (int) Math.round((booking.getPrice() * (double) percent) / 100000.0) * 1000;` (hoặc `((booking.getPrice() * percent / 100 + 500) / 1000) * 1000`). |

---

## 6. Git, phạm vi sửa và build (mục 4.5)

Dán kết quả `git log --oneline`, `git diff --stat <commit đầu> HEAD`, `git status` và `npm run build` (trong `frontend/`). Ghi 1–2 câu nhận xét: có tệp nào bị sửa ngoài phạm vi không.

```text
$ git log --oneline
6fde8b4 feat: implement cancel, no-show rule, and monthly report
dba832c feat: implement reschedule with fee calculation and MySQL history
afe4076 feat: fix booking order, add category filter and check-in
0449ba8 docs: add project conventions, spec, and implementation plan
ecd2949 chore: initial starter-kit

$ git diff --stat ecd2949 HEAD
 docs/CONVENTIONS.md                                |  31 +++
 docs/PLAN.md                                       |  46 ++++
 docs/SPEC.md                                       | 120 ++++++++++
 .../com/fitslot/controller/BookingController.java  |  40 +++-
 .../com/fitslot/controller/ReportController.java   |  23 ++
 .../java/com/fitslot/dto/CancelBookingRequest.java |  13 ++
 .../com/fitslot/dto/RescheduleBookingRequest.java  |  22 ++
 .../main/java/com/fitslot/model/RescheduleLog.java | 101 +++++++++
 .../com/fitslot/repository/BookingRepository.java  |   2 +-
 .../repository/RescheduleLogRepository.java        |   9 +
 .../java/com/fitslot/service/BookingService.java   | 223 +++++++++++++++++-
 fitslot-booking/frontend/src/App.jsx               | 249 ++++++++++++++++++++-
 fitslot-booking/frontend/src/api/bookingsApi.js    |  49 +++-
 13 files changed, 917 insertions(+), 11 deletions(-)

$ git status
On branch master
nothing to commit, working tree clean

$ npm run build (trong fitslot-booking/frontend/)
vite v5.4.21 building for production...
transforming...
✓ 32 modules transformed.
rendering chunks...
computing gzip size...
dist/index.html                   0.41 kB │ gzip:  0.28 kB
dist/assets/index-D5ARogeF.css    0.97 kB │ gzip:  0.47 kB
dist/assets/index-HfgZobwk.js   152.31 kB │ gzip: 48.67 kB
✓ built in 494ms
```

Nhận xét phạm vi sửa: Không có tệp nào bị sửa ngoài phạm vi. Mọi thay đổi chỉ nằm trong `docs/` (quy ước, đặc tả, kế hoạch), các controller/dto/model/repository/service liên quan ở `backend/`, giao diện ở `frontend/src/`, và `submission.md`; `sample-agent.diff`, `database/init.sql`, `.env` và các thư mục build/dependencies không bị đưa vào Git.
