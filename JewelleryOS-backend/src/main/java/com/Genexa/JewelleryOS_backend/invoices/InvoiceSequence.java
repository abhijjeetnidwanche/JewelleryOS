package com.Genexa.JewelleryOS_backend.invoices;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "invoice_sequences")
@Getter
@Setter
@NoArgsConstructor
public class InvoiceSequence {
    @Id
    @Column(name = "organization_id")
    private Long organizationId;

    @Column(name = "next_seq", nullable = false)
    private Long nextSeq = 1L;
}
