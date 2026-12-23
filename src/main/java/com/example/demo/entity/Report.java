package com.example.demo.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDate;

@Entity
@Table(name = "reports")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Report {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private Integer reportYear;
    private Integer weekNumber;
    
    private LocalDate weekStartDate;
    private LocalDate weekEndDate;

    // 0: Taslak, 1: Onayda (Şefe Gitti), 2: İncelemede, 3: Onaylandı
    @Column(nullable = false)
    private Integer status = 0; 

    // Üretilen Word belgesinin sunucudaki adresi
    private String filePath;

    // Rapor sahibi mühendis
    @ManyToOne
    @JoinColumn(name = "engineer_id", nullable = false)
    private User engineer;

    // Şefin yazdığı red notu
    @Column(columnDefinition = "TEXT")
    private String rejectionNote;
}