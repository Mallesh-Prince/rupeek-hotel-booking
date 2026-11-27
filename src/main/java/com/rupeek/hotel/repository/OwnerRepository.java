package com.rupeek.hotel.repository;
import com.rupeek.hotel.domain.OwnerAccount;
import java.util.*;
public interface OwnerRepository { OwnerAccount save(OwnerAccount owner); Optional<OwnerAccount> findById(String id); }
