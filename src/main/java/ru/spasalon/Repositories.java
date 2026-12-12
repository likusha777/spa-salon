package ru.spasalon;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

interface ServiceRepository extends JpaRepository<CatalogItem,Long> {}
interface ClientRepository extends JpaRepository<Client,Long> {}
interface SpecialistRepository extends JpaRepository<Specialist,Long> {
 @Lock(LockModeType.PESSIMISTIC_WRITE)
 @Query("select s from Specialist s where s.id = :id")
 Optional<Specialist> lockForBooking(@Param("id") Long id);
}
interface AccountRepository extends JpaRepository<Account,Long> {
 Optional<Account> findByLogin(String login);
 @Lock(LockModeType.PESSIMISTIC_WRITE)
 @Query("select a from Account a order by a.id")
 List<Account> lockAllForAccountChange();
}
interface BookingRepository extends JpaRepository<Booking,Long> {
 @Override @EntityGraph(attributePaths={"client","service","specialist"})
 List<Booking> findAll();

 @Override @EntityGraph(attributePaths={"client","service","specialist"})
 Optional<Booking> findById(Long id);

 @Lock(LockModeType.PESSIMISTIC_WRITE)
 @Query("select b from Booking b where b.id = :id")
 Optional<Booking> lockById(@Param("id") Long id);

 @Query("""
  select count(b) from Booking b
   where b.specialist.id = :specialist and b.starts < :endAt and b.ends > :startAt
     and b.status <> :canceled and (:excluded = 0 or b.id <> :excluded)
 """)
 long conflicts(@Param("specialist") Long specialist, @Param("startAt") LocalDateTime start,
                @Param("endAt") LocalDateTime end, @Param("excluded") long excluded,
                @Param("canceled") BookingStatus canceled);
}