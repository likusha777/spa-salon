package ru.spasalon;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * Визит клиента к специалисту. Хранит начало и окончание, чтобы изменение каталога не сокращало уже назначенный приём. Индекс по мастеру и началу используется для поиска записей.
 */
@Entity @Table(name="bookings",indexes=@Index(name="ix_booking_specialist",columnList="specialist_id,starts"))
class Booking {
 /**
  * Уникальный номер визита.
  */
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) Long id;
 /**
  * Мастер, для которого сервис проверяет занятость.
  */
 @ManyToOne(optional=false) @JoinColumn(name="specialist_id") Specialist specialist;
 /**
  * Клиент, записанный на приём.
  */
 @ManyToOne(optional=false) @JoinColumn(name="client_id") Client client;
 /**
  * Выбранная услуга из каталога.
  */
 @ManyToOne(optional=false) @JoinColumn(name="service_id") CatalogItem service;
 /**
  * Начало процедуры по расписанию.
  */
 @Column(nullable=false) LocalDateTime starts;
 /**
  * Окончание процедуры. Следующий приём может начаться в эту же минуту.
  */
 @Column(nullable=false) LocalDateTime ends;
 /**
  * Момент создания записи. При переносе остаётся прежним.
  */
 @Column(nullable=false,updatable=false) LocalDateTime created;
 /**
  * Состояние визита в журнале.
  */
 @Enumerated(EnumType.STRING) @Column(nullable=false,length=16) BookingStatus status;
}
/**
 * Запланированный, выполненный или отменённый визит. Отменённые записи не занимают время.
 */
enum BookingStatus {
 PLANNED("Запланирована"), COMPLETED("Выполнена"), CANCELED("Отменена");
 /**
  * Текст статуса в журнале.
  */
 final String label;
 BookingStatus(String label) { this.label=label; }
}