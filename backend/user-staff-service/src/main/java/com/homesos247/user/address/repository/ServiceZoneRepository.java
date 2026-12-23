package com.homesos247.user.address.repository;

import com.homesos247.user.address.entity.ServiceZone;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ServiceZoneRepository extends JpaRepository<ServiceZone, Integer> {
    List<ServiceZone> findByActiveTrueOrderByIdAsc();
}
