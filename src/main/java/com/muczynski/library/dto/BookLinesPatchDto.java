/*
 * (c) Copyright 2026 by Muczynski
 */
package com.muczynski.library.dto;

import com.muczynski.library.domain.EcclesiasticalApproval;
import lombok.Data;

import java.util.List;

/**
 * Partial update of the first line, last line, and ecclesiastical approvals.
 * A flag that is false leaves that side of the title unchanged.
 * A flag that is true writes the value, and null clears the stored field.
 */
@Data
public class BookLinesPatchDto {
    private boolean openingKnown;
    private boolean endingKnown;
    private String incipit;
    private String firstLineLocation;
    private String explicit;
    private List<EcclesiasticalApproval> ecclesiasticalApprovals;
}
