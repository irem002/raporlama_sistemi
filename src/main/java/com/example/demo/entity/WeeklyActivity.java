package com.example.demo.entity;

import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "weekly_activities")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class WeeklyActivity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // İşlemi yapan mühendis
    @ManyToOne
    @JoinColumn(name = "personel_id", nullable = false)
    private User personel;

    // Seçilen proje (PYS, İSG vb.)
    @ManyToOne
    @JoinColumn(name = "project_id", nullable = false)
    private Project project;

    // Girilen iş açıklaması
    @Column(columnDefinition = "TEXT", nullable = false)
    private String description;

    // İşin girildiği tarih (LocalDate.now())
    @Column(nullable = false)
    private LocalDate activityDate;

    // O anki hafta numarası ve haftalık periyot
    private Integer weekNumber;
    private LocalDate weekStartDate;
    private LocalDate weekEndDate;

    // Word raporu üretildiğinde rapora bağlama referansı
    @ManyToOne
    @JoinColumn(name = "report_id")
    private Report report;

    // Madde Durumu (IN_PROGRESS veya COMPLETED)
    @Column(nullable = false)
    private String status = "IN_PROGRESS";

    // Yıl bilgisi (hafta bazlı)
    private Integer year;
}