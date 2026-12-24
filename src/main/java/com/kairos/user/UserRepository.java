package com.kairos.user;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {

    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByRole(Role role);

    // The team is fetched together with the users to avoid one extra query per row.
    @Override
    @EntityGraph(attributePaths = "team")
    Page<User> findAll(Pageable pageable);

    @EntityGraph(attributePaths = "team")
    @Query("""
            select u from User u
            where lower(u.email) like lower(concat('%', :text, '%'))
               or lower(u.fullName) like lower(concat('%', :text, '%'))
            """)
    Page<User> search(@Param("text") String text, Pageable pageable);

    @EntityGraph(attributePaths = "team")
    Page<User> findByTeamId(UUID teamId, Pageable pageable);
}
