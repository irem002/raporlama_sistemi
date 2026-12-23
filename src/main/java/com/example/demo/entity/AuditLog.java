package com.example.demo.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "audit_logs")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // İşlemi yapan kullanıcı
    @ManyToOne
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    // Yapılan işlem türü: CREATE, UPDATE, DELETE
    @Column(nullable = false)
    private String action;

    // İşlem detay açıklaması
    @Column(columnDefinition = "TEXT")
    private String details;

    // İşlem zamanı
    @Column(nullable = false)
    private LocalDateTime timestamp;
}