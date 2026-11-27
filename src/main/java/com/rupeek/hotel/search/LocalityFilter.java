package com.rupeek.hotel.search;
import com.rupeek.hotel.api.ApiModels.SearchRequest;
import com.rupeek.hotel.domain.Property;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
@Component @Order(0) public class LocalityFilter implements PropertySearchFilter {
 public boolean matches(Property p, SearchRequest q, AvailabilityLookup availability) { return q.locality() == null || q.locality().isBlank() || q.locality().equalsIgnoreCase(p.locality()); }
}
