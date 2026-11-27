package com.rupeek.hotel.search;
import com.rupeek.hotel.api.ApiModels.SearchRequest;
import com.rupeek.hotel.domain.Property;
/** Add a Spring bean implementing this interface to extend property discovery without editing HotelService. */
public interface PropertySearchFilter { boolean matches(Property property, SearchRequest query, AvailabilityLookup availability); }
