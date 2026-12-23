package com.example.demo.service;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.IsoFields;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.demo.dto.ReportCreateRequest;
import com.example.demo.entity.Project;
import com.example.demo.entity.Report;
import com.example.demo.entity.Role;
import com.example.demo.entity.User;
import com.example.demo.entity.WeeklyActivity;
import com.example.demo.repository.ProjectRepository;
import com.example.demo.repository.ReportRepository;
import com.example.demo.repository.WeeklyActivityRepository;

@Service
public class ReportService {

    private final ReportRepository reportRepository;
    private final WeeklyActivityRepository weeklyActivityRepository;
    private final ProjectRepository projectRepository;
    private final WordReportGenerator wordReportGenerator;
    private final EmailService emailService;
    private final AuditLogService auditLogService;
    private final SystemSettingService systemSettingService;

    @Autowired
    public ReportService(ReportRepository reportRepository,
                         WeeklyActivityRepository weeklyActivityRepository,
                         ProjectRepository projectRepository,
                         WordReportGenerator wordReportGenerator,
                         EmailService emailService,
                         AuditLogService auditLogService,
                         SystemSettingService systemSettingService) {
        this.reportRepository = reportRepository;
        this.weeklyActivityRepository = weeklyActivityRepository;
        this.projectRepository = projectRepository;
        this.wordReportGenerator = wordReportGenerator;
        this.emailService = emailService;
        this.auditLogService = auditLogService;
        this.systemSettingService = systemSettingService;
    }

    public List<Report> getAllReports() {
        return reportRepository.findAll();
    }

    public Optional<Report> getReportById(Long id) {
        return reportRepository.findById(id);
    }

    public List<Report> getReportsByEngineer(Long engineerId) {
        return reportRepository.findByEngineerId(engineerId);
    }

    public List<Report> getReportsForChief(Long chiefId) {
        // Şefe ait tüm mühendislerin onayda, incelemede veya onaylanmış raporlarını getirir
        return reportRepository.findByEngineerManagerIdAndStatus(chiefId, 1); // Varsayılan durum 1 (Onayda)
    }

    // Dinamik filtreleme ile raporları getir
    public List<Report> getReports(Specification<Report> spec) {
        return reportRepository.findAll(spec);
    }

    @Transactional
    public Report saveReport(Report report) {
        return reportRepository.save(report);
    }

    // Word dosyasını oluşturur veya günceller
    @Transactional
    public Report compileWordReport(Long reportId) {
        Report report = reportRepository.findById(reportId)
                .orElseThrow(() -> new RuntimeException("Rapor bulunamadı! ID: " + reportId));
        
        List<WeeklyActivity> activities = weeklyActivityRepository.findByReportId(reportId);
        
        String path = wordReportGenerator.generateReportFile(report, activities);
        report.setFilePath(path);
        
        return reportRepository.save(report);
    }

    @Transactional
    public byte[] generateWordDocument(Long id) {
        Report report = reportRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Rapor bulunamadı! ID: " + id));
        
        if (report.getFilePath() == null) {
            compileWordReport(id);
        }
        
        File file = new File(report.getFilePath());
        if (!file.exists()) {
            compileWordReport(id);
            file = new File(report.getFilePath());
        }
        
        try {
            return Files.readAllBytes(file.toPath());
        } catch (IOException e) {
            throw new RuntimeException("Rapor dosyası okunamadı!", e);
        }
    }

    // Ön yüzden gelen istek ile raporu taslak olarak kaydetme / yeni faaliyet ekleme
    @Transactional
    public Report saveAsDraft(ReportCreateRequest request, User currentUser) {
        Project project;
        if (request.getNewProjectName() != null && !request.getNewProjectName().trim().isEmpty()) {
            // Eğer yeni proje adı belirtilmişse, yeni proje oluştur ve kaydet
            project = new Project();
            project.setProjectName(request.getNewProjectName().trim());
            project.setStatus(0); // Aktif
            project.setDisplayOrder(10);
            project = projectRepository.save(project);
            
            auditLogService.log(currentUser, "CREATE", "Yeni proje otomatik tanımlandı: " + project.getProjectName());
        } else if (request.getProjectId() != null) {
            project = projectRepository.findById(request.getProjectId())
                    .orElseThrow(() -> new RuntimeException("Proje bulunamadı! ID: " + request.getProjectId()));
        } else {
            throw new RuntimeException("Lütfen geçerli bir proje seçiniz veya yeni proje adı giriniz!");
        }

        LocalDate today = LocalDate.now();
        int weekNumber = today.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR);
        int year = today.get(IsoFields.WEEK_BASED_YEAR);
        LocalDate startOfWeek = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate endOfWeek = today.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY));

        // Bu mühendis ve bu hafta için mevcut bir rapor bul, yoksa yeni bir taslak rapor oluştur
        Report report = reportRepository.findByEngineerIdAndReportYearAndWeekNumber(currentUser.getId(), year, weekNumber)
                .orElseGet(() -> {
                    Report r = new Report();
                    r.setEngineer(currentUser);
                    r.setReportYear(year);
                    r.setWeekNumber(weekNumber);
                    r.setWeekStartDate(startOfWeek);
                    r.setWeekEndDate(endOfWeek);
                    r.setStatus(0); // Taslak
                    return reportRepository.save(r);
                });

        if (report.getStatus() > 0) {
            throw new RuntimeException("Bu haftaya ait raporunuz onaya gönderilmiş veya onaylanmış durumda (kilitli)!");
        }

        // Yeni faaliyeti kaydet ve rapora bağla
        WeeklyActivity activity = new WeeklyActivity();
        activity.setPersonel(currentUser);
        activity.setProject(project);
        activity.setDescription(request.getContent());
        activity.setActivityDate(today);
        activity.setWeekNumber(weekNumber);
        activity.setWeekStartDate(startOfWeek);
        activity.setWeekEndDate(endOfWeek);
        activity.setReport(report);
        weeklyActivityRepository.save(activity);

        // Word raporunu derle ve dosyayı güncelle
        compileWordReport(report.getId());

        auditLogService.log(currentUser, "CREATE", 
            String.format("Taslak faaliyet kaydı eklendi. Rapor ID: %d, Proje: %s", report.getId(), project.getProjectName()));

        return report;
    }

    // Ön yüzden gelen onaylama ve şefe iletme isteği
    @Transactional
    public Report submitReport(ReportCreateRequest request, User currentUser) {
        // Eğer istekte proje bilgisi varsa, önce faaliyeti taslak olarak kaydet (geriye dönük uyumluluk/API/testler için)
        if ((request.getNewProjectName() != null && !request.getNewProjectName().trim().isEmpty()) || request.getProjectId() != null) {
            saveAsDraft(request, currentUser);
        }

        LocalDate today = LocalDate.now();
        int weekNumber = today.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR);
        int year = today.get(IsoFields.WEEK_BASED_YEAR);
        LocalDate startOfWeek = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate endOfWeek = today.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY));

        // Raporu bul veya oluştur
        Report report = reportRepository.findByEngineerIdAndReportYearAndWeekNumber(currentUser.getId(), year, weekNumber)
                .orElseGet(() -> {
                    Report r = new Report();
                    r.setEngineer(currentUser);
                    r.setReportYear(year);
                    r.setWeekNumber(weekNumber);
                    r.setWeekStartDate(startOfWeek);
                    r.setWeekEndDate(endOfWeek);
                    r.setStatus(0);
                    return reportRepository.save(r);
                });

        if (report.getStatus() > 0) {
            throw new RuntimeException("Bu haftaya ait raporunuz onaya gönderilmiş veya onaylanmış durumda (kilitli)!");
        }

        // Bu haftaya ait henüz bir rapora bağlanmamış tüm faaliyetleri bul ve bu rapora bağla
        List<WeeklyActivity> unlinkedActivities = weeklyActivityRepository
                .findByPersonelIdAndReportIsNullAndWeekNumberAndWeekStartDate(
                        currentUser.getId(), weekNumber, startOfWeek);

        for (WeeklyActivity activity : unlinkedActivities) {
            activity.setReport(report);
            weeklyActivityRepository.save(activity);
        }

        // Sonra rapor durumunu 1 (Onayda) yap
        return updateReportStatus(report.getId(), 1, null, currentUser);
    }

    // Durum geçiş kurallarını ve iş kurallarını uygular (Geriye dönük uyumluluk için overload edildi)
    @Transactional
    public Report updateReportStatus(Long reportId, Integer newStatus, User currentUser) {
        return updateReportStatus(reportId, newStatus, null, currentUser);
    }

    // Durum geçiş kurallarını ve iş kurallarını uygular
    @Transactional
    public Report updateReportStatus(Long reportId, Integer newStatus, String rejectionNote, User currentUser) {
        Report report = reportRepository.findById(reportId)
                .orElseThrow(() -> new RuntimeException("Rapor bulunamadı! ID: " + reportId));
        
        Integer currentStatus = report.getStatus();
        
        // 1. Yetki ve Geçiş Kontrolleri
        if (newStatus.equals(1)) {
            // Durum 0 -> 1: Sadece raporun sahibi Mühendis yapabilir
            if (!currentStatus.equals(0)) {
                throw new RuntimeException("Sadece taslak durumundaki (Status 0) raporlar onaya gönderilebilir!");
            }
            if (!report.getEngineer().getId().equals(currentUser.getId())) {
                throw new RuntimeException("Kendi raporunuz dışındaki bir raporu onaya gönderemezsiniz!");
            }
            
            // Bu haftaya/rapora ait ve henüz rapora bağlanmamış faaliyetleri bağla
            List<WeeklyActivity> unlinkedActivities = weeklyActivityRepository
                    .findByPersonelIdAndReportIsNullAndWeekNumberAndWeekStartDate(
                            report.getEngineer().getId(), report.getWeekNumber(), report.getWeekStartDate());

            for (WeeklyActivity activity : unlinkedActivities) {
                activity.setReport(report);
                weeklyActivityRepository.save(activity);
            }

            // Raporu onaya gönder (Status 1)
            report.setStatus(1);
            report.setRejectionNote(null);
            Report saved = reportRepository.save(report);
            
            // Word dosyasını üret
            compileWordReport(reportId);
            
            // Logla
            auditLogService.log(currentUser, "UPDATE", String.format("Rapor onaya gönderildi. Rapor ID: %d, Hafta: %d", reportId, report.getWeekNumber()));
            
            // Şefe e-posta bildirimi gönder
            User manager = report.getEngineer().getManager();
            if (manager != null && manager.getEmail() != null) {
                String subject = String.format("Haftalık Rapor Onay İsteği: %s (Hafta %d)", report.getEngineer().getFullName(), report.getWeekNumber());
                String body = String.format("Sayın %s,\n\nMühendisiniz %s, Hafta %d (%s - %s) raporunu onayınıza sunmuştur.\nLütfen inceleyip onaylayınız.", 
                    manager.getFullName(), report.getEngineer().getFullName(), report.getWeekNumber(), report.getWeekStartDate(), report.getWeekEndDate());
                emailService.sendEmail(manager.getEmail(), subject, body);
            }
            
            return saved;
            
        } else if (newStatus.equals(2)) {
            // Durum 1 -> 2: Şef onaylar (Yeni akışta onay)
            if (!currentStatus.equals(1)) {
                throw new RuntimeException("Sadece onay bekleyen (Status 1) raporlar onaylanabilir!");
            }
            if (currentUser.getRole() != Role.CHIEF || report.getEngineer().getManager() == null || !report.getEngineer().getManager().getId().equals(currentUser.getId())) {
                throw new RuntimeException("Sadece bu mühendisin bağlı olduğu Şef raporu onaylayabilir!");
            }
            
            report.setStatus(2);
            Report saved = reportRepository.save(report);
            
            // Son değişiklikleri yansıtmak için Word dosyasını yeniden üret
            compileWordReport(reportId);
            
            auditLogService.log(currentUser, "UPDATE", String.format("Rapor onaylandı. Rapor ID: %d", reportId));
            
            // Mühendise e-posta bildirimi gönder
            if (report.getEngineer().getEmail() != null) {
                String subject = String.format("Haftalık Raporunuz Onaylandı (Hafta %d)", report.getWeekNumber());
                String body = String.format("Merhaba %s,\n\nHafta %d (%s - %s) dönemine ait faaliyet raporunuz Şefiniz tarafından onaylanmıştır.", 
                    report.getEngineer().getFullName(), report.getWeekNumber(), report.getWeekStartDate(), report.getWeekEndDate());
                emailService.sendEmail(report.getEngineer().getEmail(), subject, body);
            }
            
            return saved;
            
        } else if (newStatus.equals(3)) {
            // Durum 1 veya 2 -> 3: Sadece Şef onaylayabilir (Test uyumluluğu için)
            if (!currentStatus.equals(1) && !currentStatus.equals(2)) {
                throw new RuntimeException("Sadece onay bekleyen veya incelemedeki raporlar onaylanabilir!");
            }
            if (currentUser.getRole() != Role.CHIEF || report.getEngineer().getManager() == null || !report.getEngineer().getManager().getId().equals(currentUser.getId())) {
                throw new RuntimeException("Sadece bu mühendisin bağlı olduğu Şef raporu onaylayabilir!");
            }
            
            report.setStatus(3);
            Report saved = reportRepository.save(report);
            
            // Son değişiklikleri yansıtmak için Word dosyasını yeniden üret
            compileWordReport(reportId);
            
            auditLogService.log(currentUser, "UPDATE", String.format("Rapor onaylandı (Status 3). Rapor ID: %d", reportId));
            
            // Mühendise e-posta bildirimi gönder
            if (report.getEngineer().getEmail() != null) {
                String subject = String.format("Haftalık Raporunuz Onaylandı (Hafta %d)", report.getWeekNumber());
                String body = String.format("Merhaba %s,\n\nHafta %d (%s - %s) dönemine ait faaliyet raporunuz Şefiniz tarafından onaylanmıştır.", 
                    report.getEngineer().getFullName(), report.getWeekNumber(), report.getWeekStartDate(), report.getWeekEndDate());
                emailService.sendEmail(report.getEngineer().getEmail(), subject, body);
            }
            
            return saved;
            
        } else if (newStatus.equals(0)) {
            // Şef raporu reddedip tekrar taslak durumuna çekebilir (Opsiyonel / Ekstra Güvenli Akış)
            if (currentUser.getRole() != Role.CHIEF || report.getEngineer().getManager() == null || !report.getEngineer().getManager().getId().equals(currentUser.getId())) {
                throw new RuntimeException("Sadece bu mühendisin bağlı olduğu Şef raporu reddedip taslağa çekebilir!");
            }
            
            report.setStatus(0);
            report.setRejectionNote(rejectionNote);
            Report saved = reportRepository.save(report);
            
            auditLogService.log(currentUser, "UPDATE", String.format("Rapor şef tarafından reddedildi ve taslağa çekildi. Rapor ID: %d, Red Notu: %s", reportId, rejectionNote));
            
            if (report.getEngineer().getEmail() != null) {
                String subject = String.format("Haftalık Raporunuz Reddedildi / Revize İsteniyor (Hafta %d)", report.getWeekNumber());
                String body = String.format("Merhaba %s,\n\nHafta %d (%s - %s) dönemine ait faaliyet raporunuz Şefiniz tarafından reddedilmiştir ve taslak durumuna geri çekilmiştir.\n\nŞefin Red Notu: %s\n\nLütfen eksikleri tamamlayıp tekrar onaya gönderiniz.", 
                    report.getEngineer().getFullName(), report.getWeekNumber(), report.getWeekStartDate(), report.getWeekEndDate(), rejectionNote);
                emailService.sendEmail(report.getEngineer().getEmail(), subject, body);
            }
            
            return saved;
        } else {
            throw new RuntimeException("Geçersiz durum kodu: " + newStatus);
        }
    }

    @Transactional
    public void deleteReport(Long id) {
        reportRepository.deleteById(id);
    }

    @Transactional
    public Report withdrawReport(Long reportId, User currentUser) {
        Report report = reportRepository.findById(reportId)
                .orElseThrow(() -> new RuntimeException("Rapor bulunamadı! ID: " + reportId));

        if (!report.getEngineer().getId().equals(currentUser.getId())) {
            throw new RuntimeException("Sadece kendi raporunuzu geri çekebilirsiniz!");
        }

        if (!report.getStatus().equals(1)) {
            throw new RuntimeException("Sadece onay bekleyen (Durum 1) raporlar geri çekilebilir!");
        }

        // Son teslim tarihi kontrolü
        String deadlineDay = systemSettingService.getSetting("REPORT_DUE_DAY", "THURSDAY");
        String deadlineTime = systemSettingService.getSetting("REPORT_DUE_TIME", "12:00");
        LocalDate startOfWeek = report.getWeekStartDate();
        LocalDate deadlineDate = startOfWeek.with(TemporalAdjusters.nextOrSame(DayOfWeek.valueOf(deadlineDay.toUpperCase())));
        java.time.LocalTime deadlineLocalTime = java.time.LocalTime.parse(deadlineTime);
        java.time.LocalDateTime deadlineDateTime = java.time.LocalDateTime.of(deadlineDate, deadlineLocalTime);

        java.time.LocalDateTime now = java.time.LocalDateTime.now();
        if (now.isAfter(deadlineDateTime)) {
            throw new RuntimeException("Son teslim tarihi geçtiği için raporu geri çekemezsiniz!");
        }

        // Durumu tekrar Taslak (0) yap
        report.setStatus(0);
        report.setRejectionNote(null);
        Report saved = reportRepository.save(report);

        // Audit Log
        auditLogService.log(currentUser, "UPDATE", String.format("Rapor mühendis tarafından taslağa geri çekildi. Rapor ID: %d", reportId));

        return saved;
    }
}