package com.example.demo.specification;

import java.time.LocalDate;

import org.springframework.data.jpa.domain.Specification;

import com.example.demo.entity.Report;

public class ReportSpecification {

    public static Specification<Report> hasEngineerId(Long engineerId) {
        return (root, query, cb) -> engineerId == null ? cb.conjunction() : cb.equal(root.get("engineer").get("id"), engineerId);
    }

    public static Specification<Report> hasChiefId(Long chiefId) {
        return (root, query, cb) -> chiefId == null ? cb.conjunction() : cb.equal(root.get("engineer").get("manager").get("id"), chiefId);
    }

    public static Specification<Report> hasStatus(Integer status) {
        return (root, query, cb) -> status == null ? cb.conjunction() : cb.equal(root.get("status"), status);
    }

    public static Specification<Report> hasWeekNumber(Integer weekNumber) {
        return (root, query, cb) -> weekNumber == null ? cb.conjunction() : cb.equal(root.get("weekNumber"), weekNumber);
    }

    public static Specification<Report> hasDateBetween(LocalDate startDate, LocalDate endDate) {
        return (root, query, cb) -> {
            if (startDate == null && endDate == null) {
                return cb.conjunction();
            }
            if (startDate != null && endDate != null) {
                return cb.between(root.get("weekStartDate"), startDate, endDate);
            }
            if (startDate != null) {
                return cb.greaterThanOrEqualTo(root.get("weekStartDate"), startDate);
            }
            return cb.lessThanOrEqualTo(root.get("weekStartDate"), endDate);
        };
    }
}
