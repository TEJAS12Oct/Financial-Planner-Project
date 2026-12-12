package com.tejas.financialplanner.repository;

import com.tejas.financialplanner.entity.FinancialPlannerSelectedGoal;
import org.springframework.data.jpa.repository.JpaRepository;

/** Per-goal rows of a report. */
public interface SelectedGoalRepository extends JpaRepository<FinancialPlannerSelectedGoal, Long> {

}
