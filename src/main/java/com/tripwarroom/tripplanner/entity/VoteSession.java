package com.tripwarroom.tripplanner.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "vote_sessions",
    uniqueConstraints = @UniqueConstraint(
        name = "uk_vote_session_item",
        columnNames = "itinerary_item_id"
    ))
public class VoteSession {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "itinerary_item_id", nullable = false, unique = true)
    private ItineraryItem itineraryItem;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "opened_by_user_id", nullable = false)
    private User openedBy;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status = Status.OPEN;

    @Column(name = "opened_at", nullable = false)
    private LocalDateTime openedAt;

    @Column(name = "closes_at", nullable = false)
    private LocalDateTime closesAt;

    @Column(name = "resolved_at")
    private LocalDateTime resolvedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "winning_venue_id")
    private Venue winningVenue;

    public enum Status { OPEN, TIED, RESOLVED, CANCELLED }

    @PrePersist
    protected void onCreate() {
        if (openedAt == null) openedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public ItineraryItem getItineraryItem() { return itineraryItem; }
    public void setItineraryItem(ItineraryItem value) { itineraryItem = value; }
    public User getOpenedBy() { return openedBy; }
    public void setOpenedBy(User value) { openedBy = value; }
    public Status getStatus() { return status; }
    public void setStatus(Status value) { status = value; }
    public LocalDateTime getOpenedAt() { return openedAt; }
    public LocalDateTime getClosesAt() { return closesAt; }
    public void setClosesAt(LocalDateTime value) { closesAt = value; }
    public LocalDateTime getResolvedAt() { return resolvedAt; }
    public void setResolvedAt(LocalDateTime value) { resolvedAt = value; }
    public Venue getWinningVenue() { return winningVenue; }
    public void setWinningVenue(Venue value) { winningVenue = value; }
}

