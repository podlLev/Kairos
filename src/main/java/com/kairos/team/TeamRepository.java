package com.kairos.team;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface TeamRepository extends JpaRepository<Team, UUID> {

    boolean existsByNameIgnoreCase(String name);

    // The moderator is fetched together with the teams to avoid one extra query per row.
    @Override
    @EntityGraph(attributePaths = "moderator")
    Page<Team> findAll(Pageable pageable);

    @EntityGraph(attributePaths = "moderator")
    Page<Team> findByNameContainingIgnoreCase(String name, Pageable pageable);
}
