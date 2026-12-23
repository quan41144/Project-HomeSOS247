package com.homesos247.user.address.repository;

import com.homesos247.user.address.entity.Ward;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface WardRepository extends JpaRepository<Ward, Integer> {

    @Query("select w from Ward w join fetch w.zone z order by z.id asc, w.name asc")
    List<Ward> findAllWithZone();

    @Query("select w from Ward w join fetch w.zone z where z.id = :zoneId order by z.id asc, w.name asc")
    List<Ward> findAllByZoneIdWithZone(@Param("zoneId") Integer zoneId);

    @Query("""
            select w from Ward w join fetch w.zone z
            where lower(w.name) like :pattern
               or lower(coalesce(w.oldDistrictLabel, '')) like :pattern
            order by z.id asc, w.name asc
            """)
    List<Ward> searchByKeyword(@Param("pattern") String pattern);

    @Query("""
            select w from Ward w join fetch w.zone z
            where z.id = :zoneId
              and (lower(w.name) like :pattern
                   or lower(coalesce(w.oldDistrictLabel, '')) like :pattern)
            order by z.id asc, w.name asc
            """)
    List<Ward> searchByZoneIdAndKeyword(@Param("zoneId") Integer zoneId, @Param("pattern") String pattern);

    @Query("select w from Ward w join fetch w.zone where w.id = :id")
    Optional<Ward> findByIdWithZone(@Param("id") Integer id);
}
