package com.example.demo.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "projects")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Project {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String projectName; // Örn: PYS, İSG, RDK, Diğer...

    // 0: Aktif, 1: Pasif/İptal (Silinmez, geçmiş raporlar için DB'de kalır)
    @Column(nullable = false)
    private Integer status = 0; 

    // Sıralama numarası ("Diğer" seçeneğini her zaman en sonda tutmak için)
    private Integer displayOrder = 0;
}