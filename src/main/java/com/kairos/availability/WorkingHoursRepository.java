package com.kairos.availability;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface WorkingHoursRepository extends JpaRepository<WorkingHours, UUID> {

    List<WorkingHours> findByUserIdIn(Collection<UUID> userIds);

    List<WorkingHours> findByUserId(UUID userId);

    /**
     * A bulk delete is executed immediately. A derived delete would run after the inserts of the same
     * transaction and violate the unique (user, day) constraint when a schedule is replaced.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("delete from WorkingHours w where w.user.id = :userId")
    void deleteByUserId(@Param("userId") UUID userId);
}
