package com.example.demo.service;

import java.time.LocalDate;
import java.time.temporal.IsoFields;
import java.time.temporal.TemporalAdjusters;
import java.time.DayOfWeek;
import java.util.List;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.demo.entity.WeeklyActivity;
import com.example.demo.entity.User;
import com.example.demo.repository.WeeklyActivityRepository;

@Service
public class WeeklyActivityService {

    private final WeeklyActivityRepository weeklyActivityRepository;
    private final AuditLogService auditLogService;

    @Autowired
    public WeeklyActivityService(WeeklyActivityRepository weeklyActivityRepository, AuditLogService auditLogService) {
        this.weeklyActivityRepository = weeklyActivityRepository;
        this.auditLogService = auditLogService;
    }

    public List<WeeklyActivity> getAllActivities() {
        return weeklyActivityRepository.findAll();
    }

    public List<WeeklyActivity> getActivities(org.springframework.data.jpa.domain.Specification<WeeklyActivity> spec) {
        return weeklyActivityRepository.findAll(spec);
    }

    public Optional<WeeklyActivity> getActivityById(Long id) {
        return weeklyActivityRepository.findById(id);
    }

    public List<WeeklyActivity> getActivitiesByEngineer(Long engineerId) {
        return weeklyActivityRepository.findByPersonelId(engineerId);
    }

    public List<WeeklyActivity> getActivitiesByReport(Long reportId) {
        return weeklyActivityRepository.findByReportId(reportId);
    }

    @Transactional
    public WeeklyActivity createActivity(WeeklyActivity activity, User currentUser) {
        // Tarih ve hafta hesaplaması
        if (activity.getActivityDate() == null) {
            activity.setActivityDate(LocalDate.now());
        }
        LocalDate date = activity.getActivityDate();
        int weekNumber = date.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR);
        int year = date.get(IsoFields.WEEK_BASED_YEAR);
        LocalDate startOfWeek = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate endOfWeek = date.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY));

        activity.setWeekNumber(weekNumber);
        activity.setYear(year);
        activity.setWeekStartDate(startOfWeek);
        activity.setWeekEndDate(endOfWeek);
        activity.setPersonel(currentUser);
        if (activity.getStatus() == null || activity.getStatus().trim().isEmpty()) {
            activity.setStatus("IN_PROGRESS");
        }

        WeeklyActivity saved = weeklyActivityRepository.save(activity);

        // Audit Log
        auditLogService.log(currentUser, "CREATE", 
            String.format("Yeni faaliyet oluşturuldu. ID: %d, Proje: %s, Tarih: %s", 
                saved.getId(), saved.getProject().getProjectName(), saved.getActivityDate()));

        return saved;
    }

    @Transactional
    public WeeklyActivity updateActivity(Long id, WeeklyActivity updatedActivity, User currentUser) {
        WeeklyActivity existing = weeklyActivityRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Faaliyet bulunamadı! ID: " + id));

        // İş kuralları: Kilitli rapora bağlıysa güncelleme yapılamaz
        if (existing.getReport() != null && existing.getReport().getStatus() > 0) {
            throw new RuntimeException("Bu faaliyet kilitli bir rapora ait olduğu için güncellenemez!");
        }

        // Güncelleme
        if (updatedActivity.getDescription() != null) {
            existing.setDescription(updatedActivity.getDescription());
        }
        if (updatedActivity.getStatus() != null && !updatedActivity.getStatus().trim().isEmpty()) {
            existing.setStatus(updatedActivity.getStatus());
        }
        if (updatedActivity.getProject() != null) {
            existing.setProject(updatedActivity.getProject());
        }
        if (updatedActivity.getActivityDate() != null) {
            existing.setActivityDate(updatedActivity.getActivityDate());
            // Tarih değiştiyse hafta detaylarını güncelle
            LocalDate date = updatedActivity.getActivityDate();
            int weekNumber = date.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR);
            LocalDate startOfWeek = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            LocalDate endOfWeek = date.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY));

            existing.setWeekNumber(weekNumber);
            existing.setWeekStartDate(startOfWeek);
            existing.setWeekEndDate(endOfWeek);
        }

        WeeklyActivity saved = weeklyActivityRepository.save(existing);

        // Audit Log
        auditLogService.log(currentUser, "UPDATE", 
            String.format("Faaliyet güncellendi. ID: %d, Proje: %s, Tarih: %s", 
                saved.getId(), saved.getProject().getProjectName(), saved.getActivityDate()));

        return saved;
    }

    @Transactional
    public void deleteActivity(Long id, User currentUser) {
        WeeklyActivity existing = weeklyActivityRepository.findById(id)
                .orElseThrow(() -> new RuntimeException("Faaliyet bulunamadı! ID: " + id));

        // İş kuralları: Kilitli rapora bağlıysa silme yapılamaz
        if (existing.getReport() != null && existing.getReport().getStatus() > 0) {
            throw new RuntimeException("Bu faaliyet kilitli bir rapora ait olduğu için silinemez!");
        }

        weeklyActivityRepository.delete(existing);

        // Audit Log
        auditLogService.log(currentUser, "DELETE", 
            String.format("Faaliyet silindi. ID: %d, Proje: %s", 
                existing.getId(), existing.getProject().getProjectName()));
    }
}
