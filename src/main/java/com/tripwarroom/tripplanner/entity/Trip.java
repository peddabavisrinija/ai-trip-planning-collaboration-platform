
package com.tripwarroom.tripplanner.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Entity
@Table(name = "trips")
public class Trip {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // User who leads and creates this trip.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "leader_user_id", nullable = false)
    private User leader;

    @Column(nullable = false)
    private String destination;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    @Column(name = "total_budget", nullable = false,
            precision = 12, scale = 2)
    private BigDecimal totalBudget;

    @Column(name = "max_participants", nullable = false)
    private Integer maxParticipants;

    @Column(name = "invite_code", nullable = false, unique = true)
    private String inviteCode;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status = Status.DRAFTING;

    @Column(name = "room_locked", nullable = false, columnDefinition = "boolean default false")

    private boolean roomLocked = false;

    // Optimistic version for concurrent itinerary board changes.
    @Version
    @Column(name = "board_version", nullable = false, columnDefinition = "integer not null default 0")
    private Integer boardVersion;


    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    // Initial trip status.
    public enum Status {
        DRAFTING,
        LIVE,
        FINALIZED
    }

    // Automatically set the creation timestamp.
    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();

        if (status == null) {
            status = Status.DRAFTING;
        }
    }

    // Getters and setters

    public Long getId() {
        return id;
    }

    public User getLeader() {
        return leader;
    }

    public void setLeader(User leader) {
        this.leader = leader;
    }

    public String getDestination() {
        return destination;
    }

    public void setDestination(String destination) {
        this.destination = destination;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public void setStartDate(LocalDate startDate) {
        this.startDate = startDate;
    }

    public LocalDate getEndDate() {
        return endDate;
    }

    public void setEndDate(LocalDate endDate) {
        this.endDate = endDate;
    }

    public BigDecimal getTotalBudget() {
        return totalBudget;
    }

    public void setTotalBudget(BigDecimal totalBudget) {
        this.totalBudget = totalBudget;
    }

    public Integer getMaxParticipants() {
        return maxParticipants;
    }

    public void setMaxParticipants(Integer maxParticipants) {
        this.maxParticipants = maxParticipants;
    }

    public String getInviteCode() {
        return inviteCode;
    }

    public void setInviteCode(String inviteCode) {
        this.inviteCode = inviteCode;
    }

    public Status getStatus() {
        return status;
    }

    public void setStatus(Status status) {
        this.status = status;
    }

    public boolean isRoomLocked() {

        return roomLocked;

    }


    public void setRoomLocked(boolean roomLocked) {

        this.roomLocked = roomLocked;

    }


    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}

