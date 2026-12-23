package com.homesos247.user.staff.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "staff_specialties")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class StaffSpecialty {

    @EmbeddedId
    private StaffSpecialtyId id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @MapsId("staffUserId")
    @JoinColumn(name = "staff_user_id", nullable = false)
    private StaffProfile staffProfile;
}
