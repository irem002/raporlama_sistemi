package com.example.demo.controller;

import java.time.LocalDate;
import java.time.temporal.IsoFields;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import com.example.demo.entity.User;
import com.example.demo.entity.WeeklyActivity;
import com.example.demo.repository.ProjectRepository;
import com.example.demo.repository.UserRepository;
import com.example.demo.repository.WeeklyActivityRepository;
import com.example.demo.service.WeeklyActivityService;

@RestController
@RequestMapping("/api/tasks")
@PreAuthorize("hasRole('ENGINEER')")
public class TaskController {

    private final WeeklyActivityService weeklyActivityService;
    private final WeeklyActivityRepository weeklyActivityRepository;
    private final UserRepository userRepository;
    private final ProjectRepository projectRepository;

    @Autowired
    public TaskController(WeeklyActivityService weeklyActivityService,
                          WeeklyActivityRepository weeklyActivityRepository,
                          UserRepository userRepository,
                          ProjectRepository projectRepository) {
        this.weeklyActivityService = weeklyActivityService;
        this.weeklyActivityRepository = weeklyActivityRepository;
        this.userRepository = userRepository;
        this.projectRepository = projectRepository;
    }

    private User getCurrentUser() {
        String username = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new RuntimeException("Giriş yapmış kullanıcı bulunamadı!"));
    }

    // 1. Seçilen projenin aktif maddelerini getirme (veya tüm projelerin)
    @GetMapping
    @org.springframework.transaction.annotation.Transactional
    public ResponseEntity<List<WeeklyActivity>> getActiveTasks(@RequestParam(required = false) Long projectId) {
        User currentUser = getCurrentUser();
        LocalDate today = LocalDate.now();
        int currentWeek = today.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR);
        int currentYear = today.get(IsoFields.WEEK_BASED_YEAR);
        LocalDate startOfWeek = today.with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY));
        LocalDate endOfWeek = today.with(java.time.temporal.TemporalAdjusters.nextOrSame(java.time.DayOfWeek.SUNDAY));

        // Bu hafta için bu projede kayıtlı maddeleri bul
        List<WeeklyActivity> currentWeekTasks = weeklyActivityRepository
                .findByPersonelIdAndWeekNumberAndWeekStartDate(currentUser.getId(), currentWeek, startOfWeek);
        
        if (projectId != null) {
            List<WeeklyActivity> projectCurrentTasks = currentWeekTasks.stream()
                    .filter(t -> t.getProject().getId().equals(projectId))
                    .toList();
            
            // Eğer bu hafta bu projede hiç madde yoksa, geçmiş haftalardan devredenleri bul ve kopyala
            if (projectCurrentTasks.isEmpty()) {
                List<WeeklyActivity> allPastTasks = weeklyActivityRepository.findByPersonelId(currentUser.getId()).stream()
                        .filter(t -> t.getProject().getId().equals(projectId))
                        .filter(t -> "IN_PROGRESS".equals(t.getStatus()))
                        .filter(t -> t.getReport() != null)
                        .toList();

                for (WeeklyActivity pastTask : allPastTasks) {
                    boolean alreadyCloned = weeklyActivityRepository.findByPersonelIdAndWeekNumberAndWeekStartDate(currentUser.getId(), currentWeek, startOfWeek).stream()
                            .anyMatch(t -> t.getProject().getId().equals(projectId) && t.getDescription().equals(pastTask.getDescription()));
                    
                    if (!alreadyCloned) {
                        WeeklyActivity cloned = new WeeklyActivity();
                        cloned.setPersonel(currentUser);
                        cloned.setProject(pastTask.getProject());
                        cloned.setDescription(pastTask.getDescription());
                        cloned.setStatus("IN_PROGRESS");
                        cloned.setActivityDate(today);
                        cloned.setWeekNumber(currentWeek);
                        cloned.setYear(currentYear);
                        cloned.setWeekStartDate(startOfWeek);
                        cloned.setWeekEndDate(endOfWeek);
                        cloned.setReport(null);
                        weeklyActivityRepository.save(cloned);
                    }
                }

                // Yeniden sorgula
                currentWeekTasks = weeklyActivityRepository
                        .findByPersonelIdAndWeekNumberAndWeekStartDate(currentUser.getId(), currentWeek, startOfWeek);
                projectCurrentTasks = currentWeekTasks.stream()
                        .filter(t -> t.getProject().getId().equals(projectId))
                        .toList();
            }
            return ResponseEntity.ok(projectCurrentTasks);
        } else {
            return ResponseEntity.ok(currentWeekTasks);
        }
    }

    // 1.1. Rapor ID'sine göre maddeleri getirme (Reddedilen rapor düzenlemesi için)
    @GetMapping("/report/{reportId}")
    public ResponseEntity<List<WeeklyActivity>> getTasksByReportId(@PathVariable Long reportId) {
        return ResponseEntity.ok(weeklyActivityRepository.findByReportId(reportId));
    }

    // 2. Yeni madde ekleme
    @PostMapping
    public ResponseEntity<WeeklyActivity> createTask(@RequestBody WeeklyActivity taskRequest) {
        User currentUser = getCurrentUser();
        
        WeeklyActivity task = new WeeklyActivity();
        task.setProject(taskRequest.getProject());
        task.setDescription(taskRequest.getDescription());
        task.setStatus("IN_PROGRESS");
        task.setActivityDate(LocalDate.now());

        WeeklyActivity created = weeklyActivityService.createActivity(task, currentUser);
        return ResponseEntity.ok(created);
    }

    // 3. Madde güncelleme (Açıklama ve durum değişimi)
    @PutMapping("/{id}")
    public ResponseEntity<?> updateTask(@PathVariable Long id, @RequestBody WeeklyActivity taskRequest) {
        User currentUser = getCurrentUser();
        try {
            WeeklyActivity updated = weeklyActivityService.updateActivity(id, taskRequest, currentUser);
            return ResponseEntity.ok(updated);
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }

    // 4. Madde silme
    @DeleteMapping("/{id}")
    public ResponseEntity<?> deleteTask(@PathVariable Long id) {
        User currentUser = getCurrentUser();
        try {
            weeklyActivityService.deleteActivity(id, currentUser);
            return ResponseEntity.noContent().build();
        } catch (RuntimeException e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }
}
