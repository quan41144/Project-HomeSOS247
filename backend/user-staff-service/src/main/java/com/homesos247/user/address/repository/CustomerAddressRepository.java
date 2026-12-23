package com.homesos247.user.address.repository;

import com.homesos247.user.address.entity.CustomerAddress;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CustomerAddressRepository extends JpaRepository<CustomerAddress, UUID> {

    @Query("""
            select a from CustomerAddress a
            join fetch a.ward w
            join fetch w.zone
            where a.user.id = :userId
            order by a.defaultAddress desc, a.createdAt desc
            """)
    List<CustomerAddress> findAllByUserIdWithWard(@Param("userId") UUID userId);

    @Query("""
            select a from CustomerAddress a
            join fetch a.ward w
            join fetch w.zone
            where a.id = :id and a.user.id = :userId
            """)
    Optional<CustomerAddress> findByIdAndUserIdWithWard(@Param("id") UUID id, @Param("userId") UUID userId);

    long countByUserId(UUID userId);

    Optional<CustomerAddress> findFirstByUserIdOrderByCreatedAtDesc(UUID userId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update CustomerAddress a set a.defaultAddress = false where a.user.id = :userId and a.defaultAddress = true")
    int clearDefaultByUserId(@Param("userId") UUID userId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from CustomerAddress a where a.user.id = :userId")
    int deleteAllByUserId(@Param("userId") UUID userId);
}
