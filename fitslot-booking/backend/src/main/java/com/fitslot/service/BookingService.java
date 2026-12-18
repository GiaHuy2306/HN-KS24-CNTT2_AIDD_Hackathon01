package com.fitslot.service;

import com.fitslot.dto.CreateBookingRequest;
import com.fitslot.exception.ApiException;
import com.fitslot.model.Booking;
import com.fitslot.model.BookingStatus;
import com.fitslot.model.CancelledBy;
import com.fitslot.model.ClassCategory;
import com.fitslot.model.RescheduleLog;
import com.fitslot.model.Trainer;
import com.fitslot.repository.BookingRepository;
import com.fitslot.repository.RescheduleLogRepository;
import com.fitslot.repository.TrainerRepository;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BookingService {
  public static final LocalTime OPENING_TIME = LocalTime.of(6, 0);
  public static final LocalTime CLOSING_TIME = LocalTime.of(22, 0);
  public static final int MAX_RESCHEDULE_COUNT = 2;
  public static final int MAX_RESCHEDULE_DAYS_LATER = 7;
  private static final List<BookingStatus> ACTIVE_STATUSES = List.of(BookingStatus.BOOKED, BookingStatus.CHECKED_IN);

  private final BookingRepository bookingRepository;
  private final TrainerRepository trainerRepository;
  private final RescheduleLogRepository rescheduleLogRepository;
  private final String configuredToday;

  public BookingService(
      BookingRepository bookingRepository,
      TrainerRepository trainerRepository,
      RescheduleLogRepository rescheduleLogRepository,
      @Value("${fitslot.today:2026-12-22}") String configuredToday) {
    this.bookingRepository = bookingRepository;
    this.trainerRepository = trainerRepository;
    this.rescheduleLogRepository = rescheduleLogRepository;
    this.configuredToday = configuredToday;
  }

  public LocalDate getToday() {
    return LocalDate.parse(configuredToday);
  }

  public LocalDate parseStrictDate(String rawDate, String fieldName) {
    if (rawDate == null || !rawDate.matches("^\\d{4}-\\d{2}-\\d{2}$")) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " must be a valid YYYY-MM-DD date");
    }
    try {
      return LocalDate.parse(rawDate);
    } catch (DateTimeParseException ex) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " is not a valid calendar date");
    }
  }

  /** HH:mm, minutes 00 or 30, the session starts at 06:00 or later and ends at 22:00 or earlier. */
  public LocalTime parseStartTime(String rawTime, String fieldName, int sessionMinutes) {
    if (rawTime == null || !rawTime.matches("^\\d{2}:\\d{2}$")) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " must be a valid HH:mm time");
    }
    LocalTime time;
    try {
      time = LocalTime.parse(rawTime);
    } catch (DateTimeParseException ex) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " is not a valid time");
    }
    if (time.getMinute() != 0 && time.getMinute() != 30) {
      throw new ApiException(HttpStatus.BAD_REQUEST, fieldName + " must start on the hour or half hour");
    }
    if (time.isBefore(OPENING_TIME) || time.isAfter(CLOSING_TIME.minusMinutes(sessionMinutes))) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "The session must start at 06:00 or later and end by 22:00");
    }
    return time;
  }

  /** Each session runs from its start (included) to its end (excluded): 08:00-09:00 and 09:00-10:00 do not overlap. */
  public static boolean timesOverlap(LocalTime startA, LocalTime endA, LocalTime startB, LocalTime endB) {
    return startA.isBefore(endB) && startB.isBefore(endA);
  }

  /** Round VND amount to nearest 1,000 (half-up at 500). */
  public static int roundToThousand(int amount, int percent) {
    return (int) Math.round((amount * (double) percent) / 100000.0) * 1000;
  }

  /** Reschedule fee percent by the new start time: &lt;12:00 -&gt; 10%, 12:00-16:59 -&gt; 20%, &gt;=17:00 -&gt; 30%. */
  public static int reschedulePercent(LocalTime newStartTime) {
    if (newStartTime.isBefore(LocalTime.of(12, 0))) {
      return 10;
    }
    if (newStartTime.isBefore(LocalTime.of(17, 0))) {
      return 20;
    }
    return 30;
  }

  public List<Trainer> listTrainers() {
    return trainerRepository.findAllByOrderByIdAsc();
  }

  /** Sessions are listed by session date, then start time (earliest first), then id. */
  public List<Booking> listBookings(String statusFilter, String categoryFilter) {
    BookingStatus status = null;
    if (statusFilter != null && !statusFilter.isEmpty()) {
      try {
        status = BookingStatus.valueOf(statusFilter);
      } catch (IllegalArgumentException ex) {
        throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid status filter");
      }
    }
    ClassCategory category = null;
    if (categoryFilter != null && !categoryFilter.isEmpty()) {
      try {
        category = ClassCategory.valueOf(categoryFilter);
      } catch (IllegalArgumentException ex) {
        throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid category filter");
      }
    }

    List<Booking> bookings = bookingRepository.findAllByOrderBySessionDateAscStartTimeAscIdAsc();
    if (status != null) {
      final BookingStatus targetStatus = status;
      bookings = bookings.stream().filter(b -> b.getStatus() == targetStatus).toList();
    }
    if (category != null) {
      final ClassCategory targetCategory = category;
      bookings = bookings.stream().filter(b -> b.getTrainer().getCategory() == targetCategory).toList();
    }
    return bookings;
  }

  private Booking findBooking(Long bookingId) {
    return bookingRepository.findById(bookingId)
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Booking not found"));
  }

  public Map<String, Object> getBookingDetail(Long bookingId) {
    Booking booking = findBooking(bookingId);
    List<RescheduleLog> history = rescheduleLogRepository.findByBookingIdOrderByIdAsc(bookingId);
    return Map.of("booking", booking, "history", history);
  }

  private boolean trainerIsBusy(Trainer trainer, LocalDate date, LocalTime start, Long excludeBookingId) {
    LocalTime end = start.plusMinutes(trainer.getSessionMinutes());
    return bookingRepository.findByTrainerIdAndSessionDateAndStatusIn(trainer.getId(), date, ACTIVE_STATUSES).stream()
        .filter(other -> excludeBookingId == null || !other.getId().equals(excludeBookingId))
        .anyMatch(other -> timesOverlap(start, end, other.getStartTime(), other.getEndTime()));
  }

  public Booking createBooking(CreateBookingRequest request) {
    if (request == null || request.getMemberName() == null || request.getMemberName().isBlank()) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "memberName is required");
    }
    if (request.getTrainerId() == null) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "trainerId is required");
    }
    Trainer trainer = trainerRepository.findById(request.getTrainerId())
        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Trainer not found"));
    LocalDate sessionDate = parseStrictDate(request.getSessionDate(), "sessionDate");
    if (sessionDate.isBefore(getToday())) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "sessionDate cannot be in the past");
    }
    LocalTime startTime = parseStartTime(request.getStartTime(), "startTime", trainer.getSessionMinutes());
    if (trainerIsBusy(trainer, sessionDate, startTime, null)) {
      throw new ApiException(HttpStatus.CONFLICT, "The trainer already has a session at this time");
    }

    Booking booking = new Booking();
    booking.setTrainer(trainer);
    booking.setMemberName(request.getMemberName().trim());
    booking.setSessionDate(sessionDate);
    booking.setStartTime(startTime);
    booking.setPrice(trainer.getSessionPrice());
    booking.setStatus(BookingStatus.BOOKED);
    return bookingRepository.save(booking);
  }

  public Booking checkInBooking(Long bookingId) {
    Booking booking = findBooking(bookingId);
    if (booking.getStatus() != BookingStatus.BOOKED) {
      throw new ApiException(HttpStatus.CONFLICT, "Only BOOKED sessions can be checked in");
    }
    if (!booking.getSessionDate().equals(getToday())) {
      throw new ApiException(HttpStatus.CONFLICT, "Check-in is only allowed on the session date");
    }
    booking.setStatus(BookingStatus.CHECKED_IN);
    return bookingRepository.save(booking);
  }

  @Transactional
  public Map<String, Object> rescheduleBooking(Long bookingId, String rawNewDate, String rawNewStartTime) {
    Booking booking = findBooking(bookingId);
    if (booking.getStatus() != BookingStatus.BOOKED) {
      throw new ApiException(HttpStatus.CONFLICT, "Only BOOKED sessions can be rescheduled");
    }
    LocalDate today = getToday();
    if (!booking.getSessionDate().isAfter(today)) {
      throw new ApiException(HttpStatus.CONFLICT, "Reschedule at least 1 day before the session");
    }
    if (booking.getRescheduleCount() >= MAX_RESCHEDULE_COUNT) {
      throw new ApiException(HttpStatus.CONFLICT, "Maximum reschedule limit (2) reached");
    }
    LocalDate newDate = parseStrictDate(rawNewDate, "newDate");
    if (!newDate.isAfter(today)) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "newDate must be after today");
    }
    if (newDate.isAfter(booking.getSessionDate().plusDays(MAX_RESCHEDULE_DAYS_LATER))) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "newDate is at most 7 days after the current session date");
    }
    Trainer trainer = booking.getTrainer();
    LocalTime newStartTime = parseStartTime(rawNewStartTime, "newStartTime", trainer.getSessionMinutes());
    if (newDate.equals(booking.getSessionDate()) && newStartTime.equals(booking.getStartTime())) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "The new date and time are the same as the current ones");
    }
    if (trainerIsBusy(trainer, newDate, newStartTime, booking.getId())) {
      throw new ApiException(HttpStatus.CONFLICT, "The trainer already has a session at the new time");
    }

    int percent = reschedulePercent(newStartTime);
    int fee = roundToThousand(booking.getPrice(), percent);
    LocalDate oldDate = booking.getSessionDate();
    LocalTime oldStartTime = booking.getStartTime();

    booking.setSessionDate(newDate);
    booking.setStartTime(newStartTime);
    booking.setRescheduleCount(booking.getRescheduleCount() + 1);
    booking.setRescheduleFee(booking.getRescheduleFee() + fee);
    Booking saved = bookingRepository.save(booking);

    RescheduleLog log = new RescheduleLog();
    log.setBookingId(bookingId);
    log.setOldDate(oldDate);
    log.setOldStartTime(oldStartTime);
    log.setNewDate(newDate);
    log.setNewStartTime(newStartTime);
    log.setFee(fee);
    log.setCreatedAt(today);
    rescheduleLogRepository.save(log);

    List<RescheduleLog> history = rescheduleLogRepository.findByBookingIdOrderByIdAsc(bookingId);
    return Map.of("booking", saved, "fee", fee, "history", history);
  }

  public Booking cancelBooking(Long bookingId, String rawCancelledBy) {
    Booking booking = findBooking(bookingId);
    if (booking.getStatus() != BookingStatus.BOOKED) {
      throw new ApiException(HttpStatus.CONFLICT, "Only BOOKED sessions can be cancelled");
    }
    if (rawCancelledBy == null || rawCancelledBy.isBlank()) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "cancelledBy is required (MEMBER or GYM)");
    }
    CancelledBy cancelledBy;
    try {
      cancelledBy = CancelledBy.valueOf(rawCancelledBy.trim());
    } catch (IllegalArgumentException ex) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "cancelledBy must be MEMBER or GYM");
    }

    LocalDate today = getToday();
    int cancelFee;
    int refundAmount;
    if (cancelledBy == CancelledBy.MEMBER) {
      long daysNotice = ChronoUnit.DAYS.between(today, booking.getSessionDate());
      int feePercent = daysNotice >= 3 ? 0 : (daysNotice >= 1 ? 30 : 50);
      cancelFee = roundToThousand(booking.getPrice(), feePercent);
      refundAmount = booking.getPrice() - cancelFee;
    } else {
      cancelFee = 0;
      refundAmount = booking.getPrice() + booking.getRescheduleFee();
    }

    booking.setStatus(BookingStatus.CANCELLED);
    booking.setCancelledBy(cancelledBy);
    booking.setCancelledDate(today);
    booking.setCancelFee(cancelFee);
    booking.setRefundAmount(refundAmount);
    return bookingRepository.save(booking);
  }

  public Booking markNoShow(Long bookingId) {
    Booking booking = findBooking(bookingId);
    if (booking.getStatus() != BookingStatus.BOOKED) {
      throw new ApiException(HttpStatus.CONFLICT, "Only BOOKED sessions can be marked as no-show");
    }
    LocalDate today = getToday();
    if (!booking.getSessionDate().isBefore(today)) {
      throw new ApiException(HttpStatus.CONFLICT, "No-show can only be marked after the session date");
    }
    booking.setStatus(BookingStatus.CANCELLED);
    booking.setCancelledBy(CancelledBy.MEMBER);
    booking.setCancelledDate(today);
    booking.setCancelFee(booking.getPrice());
    booking.setRefundAmount(0);
    return bookingRepository.save(booking);
  }

  public Map<String, Object> getMonthlyReport(String rawMonth) {
    if (rawMonth == null || !rawMonth.matches("^\\d{4}-\\d{2}$")) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "month must be a valid YYYY-MM value");
    }
    YearMonth targetMonth;
    try {
      targetMonth = YearMonth.parse(rawMonth);
    } catch (DateTimeParseException ex) {
      throw new ApiException(HttpStatus.BAD_REQUEST, "month is not a valid YYYY-MM value");
    }

    List<Booking> monthBookings = bookingRepository.findAllByOrderBySessionDateAscStartTimeAscIdAsc().stream()
        .filter(b -> YearMonth.from(b.getSessionDate()).equals(targetMonth))
        .toList();

    List<Map<String, Object>> categories = new ArrayList<>();
    for (ClassCategory category : ClassCategory.values()) {
      int checkedInCount = 0;
      int cancelledCount = 0;
      int revenue = 0;
      for (Booking b : monthBookings) {
        if (b.getTrainer().getCategory() != category) {
          continue;
        }
        if (b.getStatus() == BookingStatus.CHECKED_IN) {
          checkedInCount++;
          revenue += b.getPrice() + b.getRescheduleFee() - b.getRefundAmount();
        } else if (b.getStatus() == BookingStatus.CANCELLED) {
          cancelledCount++;
          revenue += b.getPrice() + b.getRescheduleFee() - b.getRefundAmount();
        }
      }
      categories.add(Map.of(
          "category", category.name(),
          "checkedInCount", checkedInCount,
          "cancelledCount", cancelledCount,
          "revenue", revenue));
    }

    return Map.of("month", targetMonth.toString(), "categories", categories);
  }
}
