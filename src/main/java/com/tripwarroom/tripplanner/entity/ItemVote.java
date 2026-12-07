package com.tripwarroom.tripplanner.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@IdClass(ItemVoteId.class)
@Table(name = "item_votes")
public class ItemVote {
    @Id
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "itinerary_item_id", nullable = false)
    private ItineraryItem itineraryItem;

    @Id
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "choice_venue_id", nullable = false)
    private Venue choiceVenue;

    @Column(name = "cast_at", nullable = false)
    private LocalDateTime castAt;

    @PrePersist
    protected void onCreate() { castAt = LocalDateTime.now(); }

    @PreUpdate
    protected void onUpdate() { castAt = LocalDateTime.now(); }

    public ItineraryItem getItineraryItem() { return itineraryItem; }
    public void setItineraryItem(ItineraryItem value) { itineraryItem = value; }
    public User getUser() { return user; }
    public void setUser(User value) { user = value; }
    public Venue getChoiceVenue() { return choiceVenue; }
    public void setChoiceVenue(Venue value) { choiceVenue = value; }
    public LocalDateTime getCastAt() { return castAt; }
}
