package com.example.demo.repository;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import com.example.demo.entity.WeeklyActivity;

@Repository
public interface WeeklyActivityRepository extends JpaRepository<WeeklyActivity, Long>, JpaSpecificationExecutor<WeeklyActivity> {

    // Belirli bir mühendisin tüm faaliyetlerini getirir
    List<WeeklyActivity> findByPersonelId(Long personelId);

    // Belirli bir rapora ait tüm faaliyetleri getirir
    List<WeeklyActivity> findByReportId(Long reportId);

    // Belirli bir mühendisin belirli bir haftaya ait tüm faaliyetlerini getirir (raporlanmış veya taslak)
    List<WeeklyActivity> findByPersonelIdAndWeekNumberAndWeekStartDate(Long personelId, Integer weekNumber, LocalDate weekStartDate);

    // Belirli bir mühendisin henüz bir rapora atanmamış (taslak durumundaki) faaliyetlerini getirir
    List<WeeklyActivity> findByPersonelIdAndReportIsNull(Long personelId);

    // Belirli bir mühendisin belirli bir haftadaki ve henüz bir rapora bağlanmamış faaliyetlerini getirir
    List<WeeklyActivity> findByPersonelIdAndReportIsNullAndWeekNumberAndWeekStartDate(Long personelId, Integer weekNumber, LocalDate weekStartDate);

    // Yeni: Proje bazlı aktif maddeleri getiren sorgu
    @org.springframework.data.jpa.repository.Query("SELECT wa FROM WeeklyActivity wa WHERE wa.personel.id = :engineerId AND wa.project.id = :projectId AND ((wa.year = :currentYear AND wa.weekNumber = :currentWeek) OR (wa.status = 'IN_PROGRESS' AND wa.report IS NOT NULL))")
    List<WeeklyActivity> findActiveTasks(
        @org.springframework.data.repository.query.Param("engineerId") Long engineerId,
        @org.springframework.data.repository.query.Param("projectId") Long projectId,
        @org.springframework.data.repository.query.Param("currentYear") Integer currentYear,
        @org.springframework.data.repository.query.Param("currentWeek") Integer currentWeek
    );
}
