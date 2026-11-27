package com.rupeek.hotel.search;
import com.rupeek.hotel.api.ApiModels.SearchRequest;
import com.rupeek.hotel.domain.Property;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
@Component @Order(0) public class CityFilter implements PropertySearchFilter {
 public boolean matches(Property p, SearchRequest q, AvailabilityLookup availability) { return q.city() == null || q.city().isBlank() || q.city().equalsIgnoreCase(p.city()); }
}
