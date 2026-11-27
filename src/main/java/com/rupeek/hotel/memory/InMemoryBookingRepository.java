package com.rupeek.hotel.memory;
import com.rupeek.hotel.domain.Booking;
import com.rupeek.hotel.repository.BookingRepository;
import org.springframework.stereotype.Repository;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
@Repository public class InMemoryBookingRepository implements BookingRepository {
 private final Map<String, Booking> data = new ConcurrentHashMap<>();
 public Booking save(Booking b) { data.put(b.id(), b); return b; }
 public Optional<Booking> findById(String id) { return Optional.ofNullable(data.get(id)); }
 public List<Booking> findAll() { return List.copyOf(data.values()); }
}
