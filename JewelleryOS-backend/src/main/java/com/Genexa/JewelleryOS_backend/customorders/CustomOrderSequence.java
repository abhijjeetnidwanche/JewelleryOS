package com.Genexa.JewelleryOS_backend.customorders;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "custom_order_sequences")
@Getter
@Setter
@NoArgsConstructor
public class CustomOrderSequence {

    @Id
    @Column(name = "organization_id")
    private Long organizationId;

    @Column(name = "next_seq", nullable = false)
    private Long nextSeq = 1L;
}
