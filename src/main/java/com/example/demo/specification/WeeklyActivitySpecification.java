package com.example.demo.specification;

import java.time.LocalDate;

import org.springframework.data.jpa.domain.Specification;

import com.example.demo.entity.WeeklyActivity;

public class WeeklyActivitySpecification {

    public static Specification<WeeklyActivity> hasPersonelId(Long personelId) {
        return (root, query, cb) -> personelId == null ? cb.conjunction() : cb.equal(root.get("personel").get("id"), personelId);
    }

    public static Specification<WeeklyActivity> hasProjectId(Long projectId) {
        return (root, query, cb) -> projectId == null ? cb.conjunction() : cb.equal(root.get("project").get("id"), projectId);
    }

    public static Specification<WeeklyActivity> hasDateBetween(LocalDate startDate, LocalDate endDate) {
        return (root, query, cb) -> {
            if (startDate == null && endDate == null) {
                return cb.conjunction();
            }
            if (startDate != null && endDate != null) {
                return cb.between(root.get("activityDate"), startDate, endDate);
            }
            if (startDate != null) {
                return cb.greaterThanOrEqualTo(root.get("activityDate"), startDate);
            }
            return cb.lessThanOrEqualTo(root.get("activityDate"), endDate);
        };
    }
}
