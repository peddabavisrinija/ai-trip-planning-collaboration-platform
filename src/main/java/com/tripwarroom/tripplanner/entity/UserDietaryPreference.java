package com.tripwarroom.tripplanner.entity;

import jakarta.persistence.*;

@Entity
@Table(
    name = "user_dietary_preferences",
    uniqueConstraints = @UniqueConstraint(
        columnNames = {"user_id", "dietary_tag"}
    )
)
public class UserDietaryPreference {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "dietary_tag", nullable = false, length = 50)
    private String dietaryTag;

    public UserDietaryPreference() {}

    public UserDietaryPreference(User user, String dietaryTag) {
        this.user = user;
        this.dietaryTag = dietaryTag;
    }

    public Long getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public void setUser(User user) {
        this.user = user;
    }

    public String getDietaryTag() {
        return dietaryTag;
    }

    public void setDietaryTag(String dietaryTag) {
        this.dietaryTag = dietaryTag;
    }
}