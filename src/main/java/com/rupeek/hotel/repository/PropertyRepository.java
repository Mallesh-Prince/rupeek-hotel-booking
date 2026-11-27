package com.rupeek.hotel.repository;
import com.rupeek.hotel.domain.Property;
import java.util.*;
public interface PropertyRepository { Property save(Property property); Optional<Property> findById(String id); List<Property> findAll(); }
