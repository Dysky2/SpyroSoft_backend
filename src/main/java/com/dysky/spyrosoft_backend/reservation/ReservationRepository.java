package com.dysky.spyrosoft_backend.reservation;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ReservationRepository extends JpaRepository<Reservation, UUID> {

    List<Reservation> findByClientIdOrderByStartTimeDesc(String clientId);

    Optional<Reservation> findByIdAndClientId(UUID id, String clientId);

    @Query("""
            select r from Reservation r
            where r.charger.id = :chargerId
              and r.status = :status
              and r.startTime < :to
              and r.endTime > :from
            order by r.startTime
            """)
    List<Reservation> findInRange(@Param("chargerId") Long chargerId,
                                  @Param("status") ReservationStatus status,
                                  @Param("from") Instant from,
                                  @Param("to") Instant to);

    /**
     * Two time ranges overlap when each one starts before the other one ends.
     * Ends are exclusive, so 10:00-12:00 and 12:00-14:00 do not overlap.
     */
    @Query("""
            select count(r) > 0 from Reservation r
            where r.charger.id = :chargerId
              and r.status = :status
              and r.startTime < :end
              and r.endTime > :start
            """)
    boolean existsOverlapping(@Param("chargerId") Long chargerId,
                              @Param("status") ReservationStatus status,
                              @Param("start") Instant start,
                              @Param("end") Instant end);
}
