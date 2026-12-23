package com.example.demo.controller;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.IsoFields;
import java.time.temporal.TemporalAdjusters;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.demo.entity.User;
import com.example.demo.repository.UserRepository;
import com.example.demo.service.SystemSettingService;

@RestController
@RequestMapping("/api/settings")
public class SystemSettingController {

    private final SystemSettingService systemSettingService;
    private final UserRepository userRepository;

    @Autowired
    public SystemSettingController(SystemSettingService systemSettingService, UserRepository userRepository) {
        this.systemSettingService = systemSettingService;
        this.userRepository = userRepository;
    }

    private User getCurrentUser() {
        String username = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new RuntimeException("Giriş yapmış kullanıcı bulunamadı!"));
    }

    // Şef teslim gününü/saatini değiştirdiğinde tetiklenir (Legacy /api/settings/deadline)
    @PutMapping("/deadline")
    @PreAuthorize("hasRole('CHIEF')")
    public ResponseEntity<String> updateDeadline(@RequestBody DeadlineUpdateRequest request) {
        try {
            User chief = getCurrentUser();
            systemSettingService.updateDeadline(request.getDayOfWeek(), request.getTime(), chief);
            return ResponseEntity.ok("Rapor teslim deadline ayarı başarıyla güncellendi ve mühendislere bildirim gönderildi.");
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    // Yeni spesifikasyon endpoint'i: Şef teslim gününü/saatini değiştirdiğinde tetiklenir
    @PutMapping("/due-day")
    @PreAuthorize("hasRole('CHIEF')")
    public ResponseEntity<String> updateDueDay(@RequestBody DeadlineUpdateRequest request) {
        try {
            User chief = getCurrentUser();
            systemSettingService.updateDeadline(request.getDayOfWeek(), request.getTime(), chief);
            return ResponseEntity.ok("Rapor teslim deadline ayarı başarıyla güncellendi ve mühendislere bildirim gönderildi.");
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    // Ekranlar için mevcut dönem ve kalan teslim süresi/son teslim tarihi bilgilerini dinamik döner
    @GetMapping("/current-period")
    public ResponseEntity<CurrentPeriodResponse> getCurrentPeriod() {
        try {
            LocalDate today = LocalDate.now();
            int weekNumber = today.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR);
            int year = today.get(IsoFields.WEEK_BASED_YEAR);
            LocalDate startOfWeek = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            LocalDate endOfWeek = today.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY));
            
            String deadlineDay = systemSettingService.getSetting("REPORT_DUE_DAY", "THURSDAY");
            String deadlineTime = systemSettingService.getSetting("REPORT_DUE_TIME", "12:00");
            
            LocalDate deadlineDate = startOfWeek.with(TemporalAdjusters.nextOrSame(DayOfWeek.valueOf(deadlineDay.toUpperCase())));
            LocalTime deadlineLocalTime = LocalTime.parse(deadlineTime);
            LocalDateTime deadlineDateTime = LocalDateTime.of(deadlineDate, deadlineLocalTime);
            
            LocalDateTime now = LocalDateTime.now();
            long remainingSeconds = java.time.Duration.between(now, deadlineDateTime).getSeconds();
            
            String formattedRemainingTime = formatRemainingTime(remainingSeconds);
            
            CurrentPeriodResponse response = new CurrentPeriodResponse();
            response.setWeekNumber(weekNumber);
            response.setYear(year);
            response.setStartDate(startOfWeek.toString());
            response.setEndDate(endOfWeek.toString());
            response.setDeadlineDay(deadlineDay);
            response.setDeadlineTime(deadlineTime);
            response.setDeadlineDateTime(deadlineDateTime.toString().replace("T", " "));
            response.setRemainingSeconds(remainingSeconds);
            response.setFormattedRemainingTime(formattedRemainingTime);
            
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseEntity.badRequest().build();
        }
    }

    private String formatRemainingTime(long seconds) {
        if (seconds <= 0) {
            return "Süre doldu!";
        }
        long days = seconds / (24 * 3600);
        long hours = (seconds % (24 * 3600)) / 3600;
        long minutes = (seconds % 3600) / 60;
        
        StringBuilder sb = new StringBuilder();
        if (days > 0) {
            sb.append(days).append(" gün ");
        }
        if (hours > 0 || days > 0) {
            sb.append(hours).append(" saat ");
        }
        sb.append(minutes).append(" dakika");
        return sb.toString().trim();
    }

    // DTO Sınıfları
    public static class DeadlineUpdateRequest {
        private String dayOfWeek; // Örn: THURSDAY
        private String time;      // Örn: 12:00

        public String getDayOfWeek() { return dayOfWeek; }
        public void setDayOfWeek(String dayOfWeek) { this.dayOfWeek = dayOfWeek; }
        public String getTime() { return time; }
        public void setTime(String time) { this.time = time; }
    }

    public static class CurrentPeriodResponse {
        private int weekNumber;
        private int year;
        private String startDate;
        private String endDate;
        private String deadlineDay;
        private String deadlineTime;
        private String deadlineDateTime;
        private long remainingSeconds;
        private String formattedRemainingTime;

        public int getWeekNumber() { return weekNumber; }
        public void setWeekNumber(int weekNumber) { this.weekNumber = weekNumber; }
        public int getYear() { return year; }
        public void setYear(int year) { this.year = year; }
        public String getStartDate() { return startDate; }
        public void setStartDate(String startDate) { this.startDate = startDate; }
        public String getEndDate() { return endDate; }
        public void setEndDate(String endDate) { this.endDate = endDate; }
        public String getDeadlineDay() { return deadlineDay; }
        public void setDeadlineDay(String deadlineDay) { this.deadlineDay = deadlineDay; }
        public String getDeadlineTime() { return deadlineTime; }
        public void setDeadlineTime(String deadlineTime) { this.deadlineTime = deadlineTime; }
        public String getDeadlineDateTime() { return deadlineDateTime; }
        public void setDeadlineDateTime(String deadlineDateTime) { this.deadlineDateTime = deadlineDateTime; }
        public long getRemainingSeconds() { return remainingSeconds; }
        public void setRemainingSeconds(long remainingSeconds) { this.remainingSeconds = remainingSeconds; }
        public String getFormattedRemainingTime() { return formattedRemainingTime; }
        public void setFormattedRemainingTime(String formattedRemainingTime) { this.formattedRemainingTime = formattedRemainingTime; }
    }
}
