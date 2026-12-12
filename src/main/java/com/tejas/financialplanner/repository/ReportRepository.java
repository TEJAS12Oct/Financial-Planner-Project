package com.tejas.financialplanner.repository;

import com.tejas.financialplanner.entity.FinancialPlannerReport;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Report rows. Personal-data columns are decrypted on load by the entity converter. */
public interface ReportRepository extends JpaRepository<FinancialPlannerReport, Long> {

    List<FinancialPlannerReport> findByUserIdOrderByCreatedAtDesc(Long userId);
}
