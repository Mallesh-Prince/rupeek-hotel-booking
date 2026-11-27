package com.rupeek.hotel.memory;
import com.rupeek.hotel.domain.Property;
import com.rupeek.hotel.repository.PropertyRepository;
import org.springframework.stereotype.Repository;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
@Repository public class InMemoryPropertyRepository implements PropertyRepository {
 private final Map<String, Property> data = new ConcurrentHashMap<>();
 public Property save(Property p) { data.put(p.id(), p); return p; }
 public Optional<Property> findById(String id) { return Optional.ofNullable(data.get(id)); }
 public List<Property> findAll() { return List.copyOf(data.values()); }
}
