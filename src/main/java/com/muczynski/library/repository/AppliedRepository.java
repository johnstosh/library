/*
 * (c) Copyright 2025 by Muczynski
 */
package com.muczynski.library.repository;

import com.muczynski.library.domain.Applied;
import com.muczynski.library.domain.Applied.ApplicationStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface AppliedRepository extends JpaRepository<Applied, Long> {
    List<Applied> findAllByNameOrderByIdAsc(String name);

    @Query("select a from Applied a where a.status is null or a.status in :statuses order by a.id asc")
    List<Applied> findNeedingApproval(@Param("statuses") Collection<ApplicationStatus> statuses);
}