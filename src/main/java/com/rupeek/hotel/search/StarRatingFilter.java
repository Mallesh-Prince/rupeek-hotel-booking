package com.rupeek.hotel.search;
import com.rupeek.hotel.api.ApiModels.SearchRequest;
import com.rupeek.hotel.domain.Property;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
@Component @Order(0) public class StarRatingFilter implements PropertySearchFilter {
 public boolean matches(Property p, SearchRequest q, AvailabilityLookup availability) { return q.minStarRating() == null || p.starRating() >= q.minStarRating(); }
}
