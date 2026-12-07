package com.tripwarroom.tripplanner.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity
@Table(name = "trip_category_budgets",
       uniqueConstraints = @UniqueConstraint(
           columnNames = {"trip_id", "category"}))
public class TripCategoryBudget {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "trip_id", nullable = false)
    private Trip trip;

    @Column(nullable = false, length = 100)
    private String category;

    @Column(name = "budget_ceiling", nullable = false,
            precision = 12, scale = 2)
    private BigDecimal budgetCeiling;

    public Long getId() { return id; }
    public Trip getTrip() { return trip; }
    public void setTrip(Trip trip) { this.trip = trip; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public BigDecimal getBudgetCeiling() { return budgetCeiling; }
    public void setBudgetCeiling(BigDecimal value) {
        this.budgetCeiling = value;
    }
}