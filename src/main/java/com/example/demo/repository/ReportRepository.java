package com.example.demo.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import com.example.demo.entity.Report;

@Repository
public interface ReportRepository extends JpaRepository<Report, Long>, JpaSpecificationExecutor<Report> {

    // Mühendise ait tüm raporları getirir
    List<Report> findByEngineerId(Long engineerId);

    // Belirli bir mühendisin belirli bir yıl ve haftadaki raporunu bulur
    Optional<Report> findByEngineerIdAndReportYearAndWeekNumber(Long engineerId, Integer reportYear, Integer weekNumber);

    // Şefin onay bekleyen raporlarını getirmek için (Status = 1)
    List<Report> findByEngineerManagerIdAndStatus(Long managerId, Integer status);
}