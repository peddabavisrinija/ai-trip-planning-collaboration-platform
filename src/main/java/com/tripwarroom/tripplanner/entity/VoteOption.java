package com.tripwarroom.tripplanner.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "vote_options",
    uniqueConstraints = @UniqueConstraint(
        name = "uk_vote_option_session_venue",
        columnNames = {"vote_session_id", "venue_id"}
    ))
public class VoteOption {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "vote_session_id", nullable = false)
    private VoteSession voteSession;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "venue_id", nullable = false)
    private Venue venue;

    public Long getId() { return id; }
    public VoteSession getVoteSession() { return voteSession; }
    public void setVoteSession(VoteSession value) { voteSession = value; }
    public Venue getVenue() { return venue; }
    public void setVenue(Venue value) { venue = value; }
}
