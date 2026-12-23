package com.homesos247.user.staff.entity;

import com.homesos247.user.address.entity.ServiceZone;
import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "staff_service_zones")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class StaffServiceZone {

    @EmbeddedId
    private StaffServiceZoneId id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @MapsId("staffUserId")
    @JoinColumn(name = "staff_user_id", nullable = false)
    private StaffProfile staffProfile;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @MapsId("zoneId")
    @JoinColumn(name = "zone_id", nullable = false)
    private ServiceZone zone;
}
