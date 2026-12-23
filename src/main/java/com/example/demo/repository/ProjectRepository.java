package com.example.demo.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import com.example.demo.entity.Project;

@Repository
public interface ProjectRepository extends JpaRepository<Project, Long> {

    // Belirli bir duruma göre (0 = Aktif, 1 = Pasif) sıralı listeler
    List<Project> findByStatusOrderByDisplayOrderAsc(Integer status);
}
