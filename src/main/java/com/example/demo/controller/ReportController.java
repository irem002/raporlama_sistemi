package com.example.demo.controller;

import java.io.File;
import java.time.LocalDate;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import com.example.demo.dto.ReportCreateRequest;
import com.example.demo.entity.Report;
import com.example.demo.entity.User;
import com.example.demo.repository.UserRepository;
import com.example.demo.service.ReportService;
import com.example.demo.specification.ReportSpecification;

@RestController
@RequestMapping("/api/reports")
@CrossOrigin(origins = "*")
public class ReportController {

    private final ReportService reportService;
    private final UserRepository userRepository;

    @Autowired
    public ReportController(ReportService reportService, UserRepository userRepository) {
        this.reportService = reportService;
        this.userRepository = userRepository;
    }

    private User getCurrentUser() {
        String username = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new RuntimeException("Giriş yapmış kullanıcı bulunamadı!"));
    }

    // Dinamik filtreleme ile raporları listele
    @GetMapping
    public ResponseEntity<List<Report>> getReports(
            @RequestParam(required = false) Long engineerId,
            @RequestParam(required = false) Long chiefId,
            @RequestParam(required = false) Integer status,
            @RequestParam(required = false) Integer weekNumber,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        
        Specification<Report> spec = Specification.where((root, query, cb) -> cb.conjunction());
        
        if (engineerId != null) {
            spec = spec.and(ReportSpecification.hasEngineerId(engineerId));
        }
        if (chiefId != null) {
            spec = spec.and(ReportSpecification.hasChiefId(chiefId));
        }
        if (status != null) {
            spec = spec.and(ReportSpecification.hasStatus(status));
        }
        if (weekNumber != null) {
            spec = spec.and(ReportSpecification.hasWeekNumber(weekNumber));
        }
        if (startDate != null || endDate != null) {
            spec = spec.and(ReportSpecification.hasDateBetween(startDate, endDate));
        }
        
        return ResponseEntity.ok(reportService.getReports(spec));
    }

    // ID'ye göre tek bir rapor getir
    @GetMapping("/{id}")
    public ResponseEntity<Report> getReportById(@PathVariable Long id) {
        return reportService.getReportById(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    // Rapor durumunu güncelle (0: Taslak, 1: Onayda, 2: İncelemede, 3: Onaylandı)
    @PatchMapping("/{id}/status")
    public ResponseEntity<Report> updateReportStatus(
            @PathVariable Long id, 
            @RequestParam Integer status,
            @RequestParam(required = false) String rejectionNote) {
        try {
            User currentUser = getCurrentUser();
            Report updatedReport = reportService.updateReportStatus(id, status, rejectionNote, currentUser);
            return ResponseEntity.ok(updatedReport);
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(null);
        }
    }

    // Word Rapor Belgesini İndir
    @GetMapping("/{id}/download")
    public ResponseEntity<byte[]> downloadReportFile(@PathVariable Long id) {
        try {
            byte[] documentBytes = reportService.generateWordDocument(id);
            
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.wordprocessingml.document"));
            headers.setContentDispositionFormData("attachment", "Haftalik_Rapor_" + id + ".docx");
            headers.setCacheControl("must-revalidate, post-check=0, pre-check=0");
            
            return ResponseEntity.ok()
                    .headers(headers)
                    .body(documentBytes);
        } catch (Exception e) {
            return ResponseEntity.internalServerError().build();
        }
    }

    // Rapor sil
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteReport(@PathVariable Long id) {
        reportService.deleteReport(id);
        return ResponseEntity.noContent().build();
    }

    // Yeni endpoint 1: Taslak olarak kaydet (Faaliyet ekleme ve taslak rapor güncelleme)
    @PostMapping("/draft")
    @PreAuthorize("hasRole('ENGINEER')")
    public ResponseEntity<?> saveAsDraft(@RequestBody ReportCreateRequest request) {
        try {
            User currentUser = getCurrentUser();
            Report report = reportService.saveAsDraft(request, currentUser);
            return ResponseEntity.ok(report);
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    // Yeni endpoint 2: Onaylayıp şefe gönder (Faaliyet ekleme ve statüyü 1 yapma)
    @PostMapping("/submit")
    @PreAuthorize("hasRole('ENGINEER')")
    public ResponseEntity<?> submitReport(@RequestBody ReportCreateRequest request) {
        try {
            User currentUser = getCurrentUser();
            Report report = reportService.submitReport(request, currentUser);
            return ResponseEntity.ok(report);
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    // Yeni endpoint 3: Raporu geri çekme (Taslağa alma)
    @PostMapping("/{id}/withdraw")
    @PreAuthorize("hasRole('ENGINEER')")
    public ResponseEntity<?> withdrawReport(@PathVariable Long id) {
        try {
            User currentUser = getCurrentUser();
            Report report = reportService.withdrawReport(id, currentUser);
            return ResponseEntity.ok(report);
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }
}