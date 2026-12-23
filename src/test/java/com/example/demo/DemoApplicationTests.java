package com.example.demo;

import static org.junit.jupiter.api.Assertions.*;

import java.io.File;
import java.time.LocalDate;
import java.time.temporal.IsoFields;
import java.time.temporal.TemporalAdjusters;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.transaction.annotation.Transactional;

import com.example.demo.dto.ReportCreateRequest;
import com.example.demo.entity.Project;
import com.example.demo.entity.Report;
import com.example.demo.entity.User;
import com.example.demo.entity.WeeklyActivity;
import com.example.demo.repository.ProjectRepository;
import com.example.demo.repository.ReportRepository;
import com.example.demo.repository.SystemSettingRepository;
import com.example.demo.repository.UserRepository;
import com.example.demo.repository.WeeklyActivityRepository;
import com.example.demo.service.ReportScheduler;
import com.example.demo.service.ReportService;
import com.example.demo.service.SystemSettingService;
import com.example.demo.service.WeeklyActivityService;

@SpringBootTest
class DemoApplicationTests {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private WeeklyActivityRepository weeklyActivityRepository;

    @Autowired
    private ReportRepository reportRepository;

    @Autowired
    private SystemSettingRepository systemSettingRepository;

    @Autowired
    private WeeklyActivityService weeklyActivityService;

    @Autowired
    private ReportService reportService;

    @Autowired
    private SystemSettingService systemSettingService;

    @Autowired
    private ReportScheduler reportScheduler;

    @Autowired
    private UserDetailsService userDetailsService;

    private User engineer;
    private User chief;
    private Project projectPys;

    @BeforeEach
    void setUp() {
        // Tohumlanan kullanıcıları ve projeleri çek
        engineer = userRepository.findByUsername("engineer1")
                .orElseThrow(() -> new IllegalStateException("Test kullanıcısı (engineer1) tohumlanmamış!"));
        chief = userRepository.findByUsername("chief1")
                .orElseThrow(() -> new IllegalStateException("Test kullanıcısı (chief1) tohumlanmamış!"));
        projectPys = projectRepository.findAll().stream()
                .filter(p -> p.getProjectName().equals("PYS"))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Test projesi (PYS) tohumlanmamış!"));

        // Temizle (Rapor ve faaliyetleri)
        weeklyActivityRepository.deleteAll();
        reportRepository.deleteAll();
    }

    private void authenticate(String username) {
        UserDetails userDetails = userDetailsService.loadUserByUsername(username);
        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                userDetails, null, userDetails.getAuthorities());
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    @Test
    @Transactional
    void testWeeklyReportingWorkflow() {
        // 1. Mühendis olarak oturum aç ve günlük faaliyet gir
        authenticate("engineer1");

        WeeklyActivity act1 = new WeeklyActivity();
        act1.setProject(projectPys);
        act1.setDescription("PYS projesi entegrasyon testleri yazıldı.");
        act1.setActivityDate(LocalDate.now());
        
        WeeklyActivity savedAct = weeklyActivityService.createActivity(act1, engineer);
        assertNotNull(savedAct.getId());
        assertEquals(engineer.getId(), savedAct.getPersonel().getId());
        assertNull(savedAct.getReport()); // Henüz rapora bağlanmadı

        // 2. Rapor derleme scheduler'ını tetikle
        reportScheduler.compileWeeklyReportsScheduled();

        // 3. Raporun oluşup oluşmadığını doğrula
        LocalDate today = LocalDate.now();
        int weekNumber = today.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR);
        int year = today.get(IsoFields.WEEK_BASED_YEAR);

        Report report = reportRepository.findByEngineerIdAndReportYearAndWeekNumber(
                engineer.getId(), year, weekNumber)
                .orElse(null);

        assertNotNull(report, "Haftalık taslak rapor derlenmemiş!");
        assertEquals(0, report.getStatus()); // Durum: Taslak (0)
        assertNotNull(report.getFilePath()); // Dosya yolu üretilmiş olmalı

        // Faaliyetin rapora bağlandığını doğrula
        savedAct = weeklyActivityRepository.findById(savedAct.getId()).orElseThrow();
        assertNotNull(savedAct.getReport());
        assertEquals(report.getId(), savedAct.getReport().getId());

        // Word belgesinin fiziksel olarak oluşturulduğunu doğrula
        File docxFile = new File(report.getFilePath());
        assertTrue(docxFile.exists(), "Word rapor dosyası sunucuda fiziksel olarak bulunamadı!");

        // 4. Mühendis olarak raporu onaylayıp şefe gönder (Durum: 0 -> 1)
        authenticate("engineer1");
        Report submittedReport = reportService.updateReportStatus(report.getId(), 1, engineer);
        assertEquals(1, submittedReport.getStatus());

        // 5. Şef olarak raporu incelemeye al (Durum: 1 -> 2)
        authenticate("chief1");
        Report reviewedReport = reportService.updateReportStatus(report.getId(), 2, chief);
        assertEquals(2, reviewedReport.getStatus());

        // 6. Şef olarak nihai onayı ver (Durum: 2 -> 3)
        Report approvedReport = reportService.updateReportStatus(report.getId(), 3, chief);
        assertEquals(3, approvedReport.getStatus());

        // Word belgesinin güncellenip hala mevcut olduğunu doğrula
        assertTrue(new File(approvedReport.getFilePath()).exists());
    }

    @Test
    @Transactional
    void testSystemSettingDeadlineUpdate() {
        // 1. Cron dönüşümünü test et
        String cron = systemSettingService.convertToCron("THURSDAY", "12:00");
        assertEquals("0 0 12 * * THU", cron);

        String cronFriday = systemSettingService.convertToCron("FRIDAY", "15:30");
        assertEquals("0 30 15 * * FRI", cronFriday);

        // 2. Şef olarak teslim gününü güncelle
        authenticate("chief1");
        systemSettingService.updateDeadline("FRIDAY", "17:00", chief);

        // DB'ye yazıldığını doğrula
        assertEquals("FRIDAY", systemSettingRepository.findById("deadline_day").orElseThrow().getValue());
        assertEquals("17:00", systemSettingRepository.findById("deadline_time").orElseThrow().getValue());

        // Dynamic Scheduler'ın yeni cron'u alabildiğini doğrula
        String updatedCron = systemSettingService.getDeadlineCron();
        assertEquals("0 0 17 * * FRI", updatedCron);
    }

    @Test
    @Transactional
    void testReportCreateEndpoints() {
        // 1. Mühendis olarak kimlik doğrula
        authenticate("engineer1");

        // 2. saveAsDraft test et
        ReportCreateRequest draftReq = new ReportCreateRequest();
        draftReq.setProjectId(projectPys.getId());
        draftReq.setContent("Taslak olarak kaydedilen faaliyet açıklaması.");
        
        Report draftReport = reportService.saveAsDraft(draftReq, engineer);
        assertNotNull(draftReport);
        assertEquals(0, draftReport.getStatus()); // Durum taslak (0) olmalı
        
        // Faaliyetin veritabanına eklendiğini doğrula
        List<WeeklyActivity> draftActivities = weeklyActivityRepository.findByReportId(draftReport.getId());
        assertFalse(draftActivities.isEmpty());
        assertEquals("Taslak olarak kaydedilen faaliyet açıklaması.", draftActivities.get(0).getDescription());

        // 3. submitReport test et (Yeni proje tanımlayarak)
        ReportCreateRequest submitReq = new ReportCreateRequest();
        submitReq.setNewProjectName("Yeni Mobil Uygulama Projesi");
        submitReq.setContent("Mobil uygulama geliştirme çalışmalarına başlandı.");

        Report submittedReport = reportService.submitReport(submitReq, engineer);
        assertNotNull(submittedReport);
        assertEquals(1, submittedReport.getStatus()); // Durum onaya gönderildi (1) olmalı

        // Yeni projenin veritabanında oluşturulduğunu doğrula
        Project newProject = projectRepository.findAll().stream()
                .filter(p -> p.getProjectName().equals("Yeni Mobil Uygulama Projesi"))
                .findFirst()
                .orElse(null);
        assertNotNull(newProject);
        assertEquals(0, newProject.getStatus()); // Aktif (0) olmalı

        // Faaliyetin bu yeni projeye bağlandığını doğrula
        List<WeeklyActivity> submittedActivities = weeklyActivityRepository.findByReportId(submittedReport.getId());
        boolean hasNewProjAct = submittedActivities.stream()
                .anyMatch(a -> a.getProject().getId().equals(newProject.getId()) && a.getDescription().contains("Mobil"));
        assertTrue(hasNewProjAct);
    }
}
