package com.tripwarroom.tripplanner.entity;

import java.io.Serializable;
import java.util.Objects;

public class ItemVoteId implements Serializable {
    private Long itineraryItem;
    private Long user;

    public ItemVoteId() {}

    public ItemVoteId(Long itineraryItem, Long user) {
        this.itineraryItem = itineraryItem;
        this.user = user;
    }

    public Long getItineraryItem() { return itineraryItem; }
    public void setItineraryItem(Long value) { itineraryItem = value; }
    public Long getUser() { return user; }
    public void setUser(Long value) { user = value; }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) return true;
        if (!(obj instanceof ItemVoteId that)) return false;
        return Objects.equals(itineraryItem, that.itineraryItem)
            && Objects.equals(user, that.user);
    }

    @Override
    public int hashCode() {
        return Objects.hash(itineraryItem, user);
    }
}
