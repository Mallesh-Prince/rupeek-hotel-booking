package com.rupeek.hotel.domain;
import java.util.Set;
public record OwnerAccount(String id, String name, Set<String> propertyIds) {
    public OwnerAccount { propertyIds = Set.copyOf(propertyIds); }
}
