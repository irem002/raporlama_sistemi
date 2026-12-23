package com.example.demo.controller;

import java.time.LocalDate;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import com.example.demo.entity.User;
import com.example.demo.entity.WeeklyActivity;
import com.example.demo.repository.UserRepository;
import com.example.demo.service.WeeklyActivityService;
import com.example.demo.specification.WeeklyActivitySpecification;

@RestController
@RequestMapping("/api/activities")
public class WeeklyActivityController {

    private final WeeklyActivityService weeklyActivityService;
    private final UserRepository userRepository;

    @Autowired
    public WeeklyActivityController(WeeklyActivityService weeklyActivityService, UserRepository userRepository) {
        this.weeklyActivityService = weeklyActivityService;
        this.userRepository = userRepository;
    }

    private User getCurrentUser() {
        String username = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new RuntimeException("Giriş yapmış kullanıcı bulunamadı!"));
    }

    // Dinamik filtreleme ile faaliyetleri getirir
    @GetMapping
    public ResponseEntity<List<WeeklyActivity>> getActivities(
            @RequestParam(required = false) Long personelId,
            @RequestParam(required = false) Long projectId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        
        Specification<WeeklyActivity> spec = Specification.where((root, query, cb) -> cb.conjunction());
        
        if (personelId != null) {
            spec = spec.and(WeeklyActivitySpecification.hasPersonelId(personelId));
        }
        if (projectId != null) {
            spec = spec.and(WeeklyActivitySpecification.hasProjectId(projectId));
        }
        if (startDate != null || endDate != null) {
            spec = spec.and(WeeklyActivitySpecification.hasDateBetween(startDate, endDate));
        }
        
        return ResponseEntity.ok(weeklyActivityService.getActivities(spec));
    }

    // Belirli bir faaliyet getir
    @GetMapping("/{id}")
    public ResponseEntity<WeeklyActivity> getActivityById(@PathVariable Long id) {
        return weeklyActivityService.getActivityById(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    // Yeni faaliyet ekle (Giriş yapmış mühendis için)
    @PostMapping
    public ResponseEntity<WeeklyActivity> createActivity(@RequestBody WeeklyActivity activity) {
        User currentUser = getCurrentUser();
        return ResponseEntity.ok(weeklyActivityService.createActivity(activity, currentUser));
    }

    // Faaliyet güncelle
    @PutMapping("/{id}")
    public ResponseEntity<WeeklyActivity> updateActivity(@PathVariable Long id, @RequestBody WeeklyActivity activity) {
        User currentUser = getCurrentUser();
        try {
            WeeklyActivity updated = weeklyActivityService.updateActivity(id, activity, currentUser);
            return ResponseEntity.ok(updated);
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(null);
        }
    }

    // Faaliyet sil
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteActivity(@PathVariable Long id) {
        User currentUser = getCurrentUser();
        try {
            weeklyActivityService.deleteActivity(id, currentUser);
            return ResponseEntity.noContent().build();
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().build();
        }
    }
}
