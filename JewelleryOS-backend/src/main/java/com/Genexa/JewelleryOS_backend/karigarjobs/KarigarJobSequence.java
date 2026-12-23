package com.Genexa.JewelleryOS_backend.karigarjobs;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "karigar_job_sequences")
@Getter
@Setter
@NoArgsConstructor
public class KarigarJobSequence {

    @Id
    @Column(name = "organization_id")
    private Long organizationId;

    @Column(name = "next_seq", nullable = false)
    private Long nextSeq = 1L;
}
