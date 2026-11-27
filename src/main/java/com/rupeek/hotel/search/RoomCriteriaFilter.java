package com.rupeek.hotel.search;
import com.rupeek.hotel.api.ApiModels.SearchRequest;
import com.rupeek.hotel.domain.Property;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
@Component @Order(0) public class RoomCriteriaFilter implements PropertySearchFilter {
 public boolean matches(Property p, SearchRequest q, AvailabilityLookup availability) { boolean dates = q.checkIn() != null; return p.roomTypes().stream().anyMatch(r -> (q.minPrice() == null || r.pricePerNight().compareTo(q.minPrice()) >= 0) && (q.maxPrice() == null || r.pricePerNight().compareTo(q.maxPrice()) <= 0) && (q.guests() == null || r.capacity() >= q.guests()) && (!dates || availability.available(p.id(), r.code(), q.checkIn(), q.checkOut()) > 0)); }
}
