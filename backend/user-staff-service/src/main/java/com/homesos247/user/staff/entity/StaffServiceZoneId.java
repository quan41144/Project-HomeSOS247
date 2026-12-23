package com.homesos247.user.staff.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.*;

import java.io.Serializable;
import java.util.UUID;

@Embeddable
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode
public class StaffServiceZoneId implements Serializable {

    @Column(name = "staff_user_id", nullable = false)
    private UUID staffUserId;

    @Column(name = "zone_id", nullable = false)
    private Integer zoneId;
}
