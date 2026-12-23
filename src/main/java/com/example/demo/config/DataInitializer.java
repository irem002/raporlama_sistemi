package com.example.demo.config;

import com.example.demo.entity.Project;
import com.example.demo.entity.Role;
import com.example.demo.entity.SystemSetting;
import com.example.demo.entity.User;
import com.example.demo.repository.ProjectRepository;
import com.example.demo.repository.SystemSettingRepository;
import com.example.demo.repository.UserRepository;
import com.example.demo.entity.Report;
import com.example.demo.repository.ReportRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import jakarta.persistence.EntityManager;

import java.util.List;

@Component
public class DataInitializer implements CommandLineRunner {

    private final UserRepository userRepository;
    private final ProjectRepository projectRepository;
    private final SystemSettingRepository systemSettingRepository;
    private final PasswordEncoder passwordEncoder;
    private final ReportRepository reportRepository;
    private final EntityManager entityManager;

    public DataInitializer(UserRepository userRepository,
                           ProjectRepository projectRepository,
                           SystemSettingRepository systemSettingRepository,
                           PasswordEncoder passwordEncoder,
                           ReportRepository reportRepository,
                           EntityManager entityManager) {
        this.userRepository = userRepository;
        this.projectRepository = projectRepository;
        this.systemSettingRepository = systemSettingRepository;
        this.passwordEncoder = passwordEncoder;
        this.reportRepository = reportRepository;
        this.entityManager = entityManager;
    }

    @Override
    @Transactional
    public void run(String... args) throws Exception {
        System.out.println("🌱 Veritabanı başlangıç verileri kontrol ediliyor ve güncelleniyor...");

        // Native DDL updates for PostgreSQL
        try {
            entityManager.createNativeQuery("ALTER TABLE weekly_activities ADD COLUMN IF NOT EXISTS status VARCHAR(255) DEFAULT 'IN_PROGRESS'").executeUpdate();
            entityManager.createNativeQuery("ALTER TABLE weekly_activities ADD COLUMN IF NOT EXISTS year INTEGER").executeUpdate();
            entityManager.createNativeQuery("UPDATE weekly_activities SET status = 'IN_PROGRESS' WHERE status IS NULL").executeUpdate();
            entityManager.createNativeQuery("ALTER TABLE reports ADD COLUMN IF NOT EXISTS rejection_note TEXT").executeUpdate();
            System.out.println("✅ PostgreSQL tablo sütunları başarıyla doğrulandı / oluşturuldu.");
        } catch (Exception e) {
            System.err.println("⚠️ Tablo sütunları güncellenirken hata oluştu: " + e.getMessage());
        }

        // 1. Projeleri Güncelle / Tohumla
        saveOrUpdateProject("Core Platform Modernization", 1);
        saveOrUpdateProject("Infrastructure Automation", 2);
        saveOrUpdateProject("Analytics Pipeline (Phase 2)", 3);
        saveOrUpdateProject("Energy Optimization", 4);
        saveOrUpdateProject("Internal Portal", 5);
        saveOrUpdateProject("Diğer", 99);
        System.out.println("✅ Proje listesi güncellendi.");

        // 2. Sistem Ayarlarını Güncelle / Tohumla
        saveOrUpdateSetting("deadline_day", "THURSDAY");
        saveOrUpdateSetting("deadline_time", "12:00");
        saveOrUpdateSetting("REPORT_DUE_DAY", "THURSDAY");
        saveOrUpdateSetting("REPORT_DUE_TIME", "12:00");
        System.out.println("✅ Sistem parametreleri güncellendi (Perşembe 12:00).");

        // 3. Kullanıcıları Güncelle / Tohumla
        // Şef Kullanıcısı (Sicil: 67890 veya Username: chief1 ile eşleştirilir)
        User chief = userRepository.findBySicilNo("67890")
                .orElseGet(() -> userRepository.findByUsername("chief1").orElse(new User()));
        
        chief.setUsername("chief1");
        chief.setSicilNo("67890");
        chief.setFullName("İrem Şef");
        chief.setEmail("chief1@corporation.local");
        chief.setPassword(passwordEncoder.encode(System.getenv().getOrDefault("DEMO_USER_PASSWORD", "ChangeMe!2026")));
        chief.setRole(Role.CHIEF);
        chief = userRepository.save(chief);
        System.out.println("✅ Şef kullanıcısı güncellendi (Kullanıcı Adı: chief1, Sicil: 67890).");

        // Mühendis Kullanıcısı (Sicil: 12345 veya Username: engineer1 ile eşleştirilir)
        User engineer = userRepository.findBySicilNo("12345")
                .orElseGet(() -> userRepository.findByUsername("engineer1").orElse(new User()));
        
        engineer.setUsername("engineer1");
        engineer.setSicilNo("12345");
        engineer.setFullName("İrem Mühendis");
        engineer.setEmail("engineer1@corporation.local");
        engineer.setPassword(passwordEncoder.encode(System.getenv().getOrDefault("DEMO_USER_PASSWORD", "ChangeMe!2026")));
        engineer.setRole(Role.ENGINEER);
        engineer.setManager(chief);
        userRepository.save(engineer);
        System.out.println("✅ Mühendis kullanıcısı güncellendi (Kullanıcı Adı: engineer1, Sicil: 12345).");

        // Reset week 32 reports status to 0 (Draft) for local testing reset requested by user
        reportRepository.findAll().stream()
                .filter(r -> r.getWeekNumber() == 32)
                .forEach(r -> {
                    r.setStatus(0);
                    reportRepository.save(r);
                });
        System.out.println("🔄 32. Hafta raporları test amaçlı Taslak (Status 0) durumuna geri çekildi.");

        System.out.println("🚀 Veritabanı başlatma ve eşleme işlemi tamamlandı!");
    }

    private void saveOrUpdateProject(String name, Integer order) {
        Project project = projectRepository.findAll().stream()
                .filter(p -> p.getProjectName().equalsIgnoreCase(name))
                .findFirst()
                .orElse(new Project());
        project.setProjectName(name);
        project.setStatus(0); // Aktif
        project.setDisplayOrder(order);
        projectRepository.save(project);
    }

    private void saveOrUpdateSetting(String key, String value) {
        SystemSetting setting = systemSettingRepository.findById(key)
                .orElse(new SystemSetting(key, value));
        setting.setValue(value);
        systemSettingRepository.save(setting);
    }
}