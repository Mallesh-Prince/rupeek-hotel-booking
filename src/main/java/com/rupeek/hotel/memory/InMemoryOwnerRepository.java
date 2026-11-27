package com.rupeek.hotel.memory;
import com.rupeek.hotel.domain.OwnerAccount;
import com.rupeek.hotel.repository.OwnerRepository;
import org.springframework.stereotype.Repository;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
@Repository public class InMemoryOwnerRepository implements OwnerRepository {
 private final Map<String, OwnerAccount> data = new ConcurrentHashMap<>();
 public OwnerAccount save(OwnerAccount o) { data.put(o.id(), o); return o; }
 public Optional<OwnerAccount> findById(String id) { return Optional.ofNullable(data.get(id)); }
}
