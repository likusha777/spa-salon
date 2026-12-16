package ru.spasalon;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

/**
 * Операции с каталогом услуг.
 */
interface ServiceRepository extends JpaRepository<CatalogItem,Long> {}
/**
 * Чтение и сохранение карточек клиентов.
 */
interface ClientRepository extends JpaRepository<Client,Long> {}
/**
 * Операции со справочником специалистов.
 */
interface SpecialistRepository extends JpaRepository<Specialist,Long> {
 /**
  * Блокирует строку выбранного мастера до завершения транзакции. Это работает и при пустом журнале.
  * @param id номер мастера
  * @return карточка мастера или пустой результат
  */
 @Lock(LockModeType.PESSIMISTIC_WRITE)
 @Query("select s from Specialist s where s.id = :id")
 Optional<Specialist> lockForBooking(@Param("id") Long id);
}
/**
 * Доступ к учётным записям рабочего кабинета.
 */
interface AccountRepository extends JpaRepository<Account,Long> {
 /**
  * Ищет учётную запись по нормализованному логину.
  */
 Optional<Account> findByLogin(String login);
 /**
  * Блокирует записи в порядке идентификаторов перед изменением прав и повторной проверкой прав администратора.
  */
 @Lock(LockModeType.PESSIMISTIC_WRITE)
 @Query("select a from Account a order by a.id")
 List<Account> lockAllForAccountChange();
}
/**
 * Операции с журналом посещений и поиск пересечений в расписании одного специалиста.
 */
interface BookingRepository extends JpaRepository<Booking,Long> {
 /**
  * Загружает журнал вместе с данными клиентов, услуг и специалистов.
  */
 @Override @EntityGraph(attributePaths={"client","service","specialist"})
 List<Booking> findAll();

 /**
  * Загружает визит со связанными карточками для формы редактирования.
  */
 @Override @EntityGraph(attributePaths={"client","service","specialist"})
 Optional<Booking> findById(Long id);

 /**
  * Блокирует редактируемый визит на время транзакции.
  */
 @Lock(LockModeType.PESSIMISTIC_WRITE)
 @Query("select b from Booking b where b.id = :id")
 Optional<Booking> lockById(@Param("id") Long id);

 /**
  * Считает визиты, пересекающие проверяемый интервал у одного мастера. Конец первого визита может совпасть с началом второго. Отмена и редактирование собственной строки не создают конфликт.
  * @param specialist идентификатор мастера
  * @param start начало проверяемого интервала
  * @param end окончание проверяемого интервала
  * @param excluded номер редактируемой строки или ноль для новой записи
  * @param canceled статус, исключаемый из расчёта
  * @return количество пересечений
  */
 @Query("""
  select count(b) from Booking b
   where b.specialist.id = :specialist and b.starts < :endAt and b.ends > :startAt
     and b.status <> :canceled and (:excluded = 0 or b.id <> :excluded)
 """)
 long conflicts(@Param("specialist") Long specialist, @Param("startAt") LocalDateTime start,
                @Param("endAt") LocalDateTime end, @Param("excluded") long excluded,
                @Param("canceled") BookingStatus canceled);
}