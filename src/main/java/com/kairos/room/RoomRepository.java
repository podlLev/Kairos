package com.kairos.room;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface RoomRepository extends JpaRepository<Room, UUID> {

    List<Room> findByActiveTrueAndCapacityGreaterThanEqual(int capacity);

    Page<Room> findByCapacityGreaterThanEqual(int capacity, Pageable pageable);

    Page<Room> findByActiveAndCapacityGreaterThanEqual(boolean active, int capacity, Pageable pageable);

    boolean existsByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCaseAndIdNot(String name, UUID id);
}
