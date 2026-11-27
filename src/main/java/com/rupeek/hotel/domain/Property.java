package com.rupeek.hotel.domain;

import java.util.*;

public record Property(String id, String ownerId, String name, String city, String locality,
                       int starRating, Set<String> amenities, List<RoomType> roomTypes) {
    public Property { amenities = Set.copyOf(amenities); roomTypes = List.copyOf(roomTypes); }
}
