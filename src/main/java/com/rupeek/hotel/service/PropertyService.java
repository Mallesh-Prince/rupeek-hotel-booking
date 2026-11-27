package com.rupeek.hotel.service;

import com.rupeek.hotel.api.ApiModels.OwnerInput;
import com.rupeek.hotel.api.ApiModels.PropertyInput;
import com.rupeek.hotel.api.ApiModels.SearchRequest;
import com.rupeek.hotel.domain.OwnerAccount;
import com.rupeek.hotel.domain.Property;
import com.rupeek.hotel.repository.OwnerRepository;
import com.rupeek.hotel.repository.PropertyRepository;
import com.rupeek.hotel.search.PropertySearchFilter;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Owns property onboarding, owner association, and property discovery use cases. */
@Service
public class PropertyService {
    private final PropertyRepository properties;
    private final OwnerRepository owners;
    private final List<PropertySearchFilter> searchFilters;
    private final BookingService bookingService;

    public PropertyService(PropertyRepository properties,
                           OwnerRepository owners,
                           List<PropertySearchFilter> searchFilters,
                           BookingService bookingService) {
        this.properties = properties;
        this.owners = owners;
        this.searchFilters = List.copyOf(searchFilters);
        this.bookingService = bookingService;
    }

    public OwnerAccount addOwner(OwnerInput input) {
        String ownerId = UUID.randomUUID().toString();
        Set<String> propertyIds = new LinkedHashSet<>();
        for (PropertyInput propertyInput : input.properties()) {
            propertyIds.add(saveProperty(ownerId, propertyInput).id());
        }
        return owners.save(new OwnerAccount(ownerId, input.name(), propertyIds));
    }

    public Property addStandaloneProperty(PropertyInput input, String ownerName) {
        String ownerId = UUID.randomUUID().toString();
        Property property = saveProperty(ownerId, input);
        owners.save(new OwnerAccount(ownerId, ownerName, Set.of(property.id())));
        return property;
    }

    private Property saveProperty(String ownerId, PropertyInput input) {
        Set<String> amenities = input.amenities() == null ? Set.of() : Set.copyOf(input.amenities());
        return properties.save(new Property(
                UUID.randomUUID().toString(), ownerId, input.name(), input.city(),
                input.locality() == null ? "" : input.locality(), input.starRating(),
                amenities, input.roomTypes()));
    }

    public List<Property> search(SearchRequest request) {
        boolean hasDates = request.checkIn() != null || request.checkOut() != null;
        if (hasDates && (request.checkIn() == null || request.checkOut() == null
                || !request.checkOut().isAfter(request.checkIn()))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Valid check-in and check-out dates are required together");
        }

        return properties.findAll().stream()
                .filter(property -> searchFilters.stream().allMatch(filter ->
                        filter.matches(property, request, bookingService::available)))
                .toList();
    }

    public Property getProperty(String id) {
        return properties.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Property not found"));
    }
}
