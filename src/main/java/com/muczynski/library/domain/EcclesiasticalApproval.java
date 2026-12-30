/*
 * (c) Copyright 2025 by Muczynski
 */
package com.muczynski.library.domain;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * One imprimi potest, nihil obstat, imprimatur, concordat, or permissu superiorum
 * printed in a title. A title keeps these as a list because one printing can carry several.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class EcclesiasticalApproval {
    private EcclesiasticalApprovalType type;
    /** Person granting it, for example Francis Cardinal Spellman. */
    private String authorityName;
    /** Office held, when a vicar general signs instead of the bishop. */
    private String authorityTitle;
    /** Diocese, archdiocese, or religious province. */
    private String jurisdiction;
    /**
     * Full date when the page gives one, otherwise the year.
     * {@code YYYY} or {@code YYYY-MM-DD}.
     */
    private String date;
    /** Set when the approval is for an earlier edition than the printing in hand. */
    private String editionNote;
}
