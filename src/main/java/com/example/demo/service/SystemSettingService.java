package com.example.demo.service;

import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.demo.entity.Role;
import com.example.demo.entity.SystemSetting;
import com.example.demo.entity.User;
import com.example.demo.repository.SystemSettingRepository;
import com.example.demo.repository.UserRepository;

@Service
public class SystemSettingService {

    private static final Logger log = LoggerFactory.getLogger(SystemSettingService.class);

    private final SystemSettingRepository systemSettingRepository;
    private final UserRepository userRepository;
    private final EmailService emailService;
    private final AuditLogService auditLogService;

    @Autowired
    public SystemSettingService(SystemSettingRepository systemSettingRepository,
                                UserRepository userRepository,
                                EmailService emailService,
                                AuditLogService auditLogService) {
        this.systemSettingRepository = systemSettingRepository;
        this.userRepository = userRepository;
        this.emailService = emailService;
        this.auditLogService = auditLogService;
    }

    public String getSetting(String key, String defaultValue) {
        return systemSettingRepository.findById(key)
                .map(SystemSetting::getValue)
                .orElse(defaultValue);
    }

    public String getDeadlineCron() {
        String day = getSetting("deadline_day", "THURSDAY");
        String time = getSetting("deadline_time", "12:00");
        return convertToCron(day, time);
    }

    @Transactional
    public void updateDeadline(String dayOfWeek, String time, User chief) {
        // Girdi Kontrolleri
        String upperDay = dayOfWeek.toUpperCase();
        if (!isValidDayOfWeek(upperDay)) {
            throw new RuntimeException("Geçersiz gün! Günler: MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY, SATURDAY, SUNDAY olmalıdır.");
        }
        if (!time.matches("^([0-9]|0[0-9]|1[0-9]|2[0-3]):[0-5][0-9]$")) {
            throw new RuntimeException("Geçersiz saat formatı! Format SS:DD (Örn: 12:00 veya 14:30) olmalıdır.");
        }

        // Veritabanı güncelleme
        systemSettingRepository.save(new SystemSetting("deadline_day", upperDay));
        systemSettingRepository.save(new SystemSetting("deadline_time", time));
        systemSettingRepository.save(new SystemSetting("REPORT_DUE_DAY", upperDay));
        systemSettingRepository.save(new SystemSetting("REPORT_DUE_TIME", time));

        // Audit Log
        auditLogService.log(chief, "UPDATE", 
            String.format("Haftalık rapor son teslim süresi güncellendi. Yeni Süre: %s %s", upperDay, time));

        // Mühendislere bilgilendirme e-postası gönder
        List<User> engineers = userRepository.findAll().stream()
                .filter(u -> u.getRole() == Role.ENGINEER)
                .toList();

        String subject = "⚠️ Haftalık Rapor Son Teslim Tarihi Güncellendi!";
        String body = String.format("Sayın Mühendisimiz, Şef tarafından haftalık rapor son teslim günü %s %s olarak güncellenmiştir. Raporlarınızı belirtilen tarihe kadar sisteme girmeniz rica olunur.", 
                getTurkishDayName(upperDay), time);

        for (User engineer : engineers) {
            if (engineer.getEmail() != null) {
                emailService.sendEmail(engineer.getEmail(), subject, body);
            }
        }
    }

    public String convertToCron(String day, String time) {
        try {
            String[] parts = time.split(":");
            int hour = Integer.parseInt(parts[0]);
            int minute = Integer.parseInt(parts[1]);
            
            String cronDay = day.substring(0, 3).toUpperCase();
            // Spring cron: "saniye dakika saat gün ay gün_kodu"
            return String.format("0 %d %d * * %s", minute, hour, cronDay);
        } catch (Exception e) {
            log.error("Cron dönüşümü sırasında hata oluştu: day={}, time={}", day, time, e);
            return "0 0 12 * * THU"; // Fallback: Perşembe 12:00
        }
    }

    private boolean isValidDayOfWeek(String day) {
        return day.equals("MONDAY") || day.equals("TUESDAY") || day.equals("WEDNESDAY") ||
               day.equals("THURSDAY") || day.equals("FRIDAY") || day.equals("SATURDAY") ||
               day.equals("SUNDAY");
    }

    private String getTurkishDayName(String englishDay) {
        switch (englishDay) {
            case "MONDAY": return "Pazartesi";
            case "TUESDAY": return "Salı";
            case "WEDNESDAY": return "Çarşamba";
            case "THURSDAY": return "Perşembe";
            case "FRIDAY": return "Cuma";
            case "SATURDAY": return "Cumartesi";
            case "SUNDAY": return "Pazar";
            default: return englishDay;
        }
    }
}
