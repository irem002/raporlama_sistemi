package com.example.demo.service;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.IsoFields;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.example.demo.entity.Report;
import com.example.demo.entity.Role;
import com.example.demo.entity.User;
import com.example.demo.entity.WeeklyActivity;
import com.example.demo.repository.ReportRepository;
import com.example.demo.repository.UserRepository;
import com.example.demo.repository.WeeklyActivityRepository;

@Component
public class ReportScheduler {

    private static final Logger log = LoggerFactory.getLogger(ReportScheduler.class);

    private final UserRepository userRepository;
    private final ReportRepository reportRepository;
    private final WeeklyActivityRepository weeklyActivityRepository;
    private final ReportService reportService;
    private final EmailService emailService;
    private final AuditLogService auditLogService;

    @Autowired
    public ReportScheduler(UserRepository userRepository,
                           ReportRepository reportRepository,
                           WeeklyActivityRepository weeklyActivityRepository,
                           ReportService reportService,
                           EmailService emailService,
                           AuditLogService auditLogService) {
        this.userRepository = userRepository;
        this.reportRepository = reportRepository;
        this.weeklyActivityRepository = weeklyActivityRepository;
        this.reportService = reportService;
        this.emailService = emailService;
        this.auditLogService = auditLogService;
    }

    // Bu metot DynamicSchedulerConfig üzerinden veritabanı ayarına göre dinamik tetiklenir.
    // Test amaçlı kolayca tetiklenebilmesi için aynı zamanda manuel bir metot olarak da çağrılabilir
    @Transactional
    public void compileWeeklyReportsScheduled() {
        log.info("Haftalık otomatik rapor derleme görevi başlatıldı.");
        
        LocalDate today = LocalDate.now();
        int weekNumber = today.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR);
        int year = today.get(IsoFields.WEEK_BASED_YEAR);
        LocalDate startOfWeek = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate endOfWeek = today.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY));

        // Tüm mühendisleri bul
        List<User> engineers = userRepository.findAll().stream()
                .filter(u -> u.getRole() == Role.ENGINEER)
                .toList();

        for (User engineer : engineers) {
            try {
                // Bu hafta için zaten bir rapor derlenmiş mi?
                Optional<Report> existing = reportRepository.findByEngineerIdAndReportYearAndWeekNumber(
                        engineer.getId(), year, weekNumber);

                if (existing.isPresent()) {
                    Report report = existing.get();
                    // Eğer rapor var ama onaylanmamışsa (status == 0) hatırlatma gönder
                    if (report.getStatus().equals(0)) {
                        if (engineer.getEmail() != null) {
                            String subject = String.format("⚠️ Haftalık Rapor Onay Hatırlatması (Hafta %d)", weekNumber);
                            String body = String.format("Merhaba %s,\n\nHafta %d (%s - %s) dönemine ait faaliyet raporunuz henüz onaylanmamıştır.\nLütfen en kısa sürede sisteme giriş yaparak raporunuzu inceleyin ve onaylayıp şefinize gönderin.", 
                                engineer.getFullName(), weekNumber, startOfWeek, endOfWeek);
                            emailService.sendEmail(engineer.getEmail(), subject, body);
                        }
                    }
                    log.info("Mühendis {} için Hafta {} raporu zaten mevcut, atlanıyor.", engineer.getFullName(), weekNumber);
                    continue;
                }

                // Bu haftaya ait henüz raporlanmamış faaliyetleri bul
                List<WeeklyActivity> activities = weeklyActivityRepository
                        .findByPersonelIdAndReportIsNullAndWeekNumberAndWeekStartDate(
                                engineer.getId(), weekNumber, startOfWeek);

                if (activities.isEmpty()) {
                    // Hiç faaliyeti de yok, raporu da yok! Hatırlatma gönder
                    if (engineer.getEmail() != null) {
                        String subject = String.format("⚠️ Haftalık Rapor Doldurma ve Onay Hatırlatması (Hafta %d)", weekNumber);
                        String body = String.format("Merhaba %s,\n\nHafta %d (%s - %s) dönemine ait henüz hiçbir faaliyet girişi yapmadınız ve raporunuz bulunmamaktadır.\nLütfen en kısa sürede sisteme giriş yaparak faaliyetlerinizi girin ve onaylayıp şefinize gönderin.", 
                            engineer.getFullName(), weekNumber, startOfWeek, endOfWeek);
                        emailService.sendEmail(engineer.getEmail(), subject, body);
                    }
                    log.info("Mühendis {} için bu haftaya ait faaliyet bulunamadı, hatırlatma gönderildi.", engineer.getFullName());
                    continue;
                }

                // Rapor oluştur (Durum 0: Taslak)
                Report report = new Report();
                report.setEngineer(engineer);
                report.setReportYear(year);
                report.setWeekNumber(weekNumber);
                report.setWeekStartDate(startOfWeek);
                report.setWeekEndDate(endOfWeek);
                report.setStatus(0); // Taslak

                Report savedReport = reportRepository.save(report);

                // Faaliyetleri rapora bağla
                for (WeeklyActivity activity : activities) {
                    activity.setReport(savedReport);
                    weeklyActivityRepository.save(activity);
                }

                // Word belgesini üret
                reportService.compileWordReport(savedReport.getId());

                // Audit Log oluştur
                auditLogService.log(engineer, "CREATE", 
                    String.format("Haftalık otomatik taslak rapor derlendi. Rapor ID: %d, Hafta: %d", savedReport.getId(), weekNumber));

                // E-posta gönder (Mühendise onay hatırlatması)
                if (engineer.getEmail() != null) {
                    String subject = String.format("Haftalık Raporunuz Hazırlandı (Hafta %d)", weekNumber);
                    String body = String.format("Merhaba %s,\n\nHafta %d (%s - %s) dönemine ait faaliyet raporunuz sistem tarafından taslak (Status 0) olarak otomatik hazırlanmıştır.\nLütfen sisteme giriş yaparak raporunuzu inceleyin ve onaylayın.", 
                        engineer.getFullName(), weekNumber, startOfWeek, endOfWeek);
                    emailService.sendEmail(engineer.getEmail(), subject, body);
                }

                log.info("Mühendis {} için Hafta {} raporu başarıyla derlendi.", engineer.getFullName(), weekNumber);

            } catch (Exception e) {
                log.error("Mühendis {} için otomatik rapor derlenirken hata oluştu!", engineer.getFullName(), e);
            }
        }
        
        log.info("Haftalık otomatik rapor derleme görevi tamamlandı.");
    }
}
