package com.Genexa.JewelleryOS_backend.goldschemes;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "gold_scheme_sequences")
@Getter
@Setter
@NoArgsConstructor
public class GoldSchemeSequence {

    @Id
    @Column(name = "organization_id")
    private Long organizationId;

    @Column(name = "next_seq", nullable = false)
    private Long nextSeq = 1L;
}
