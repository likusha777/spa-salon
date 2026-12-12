package ru.spasalon;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity @Table(name="bookings",indexes=@Index(name="ix_booking_specialist",columnList="specialist_id,starts"))
class Booking {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) Long id;
 @ManyToOne(optional=false) @JoinColumn(name="specialist_id") Specialist specialist;
 @ManyToOne(optional=false) @JoinColumn(name="client_id") Client client;
 @ManyToOne(optional=false) @JoinColumn(name="service_id") CatalogItem service;
 @Column(nullable=false) LocalDateTime starts;
 @Column(nullable=false) LocalDateTime ends;
 @Column(nullable=false,updatable=false) LocalDateTime created;
 @Enumerated(EnumType.STRING) @Column(nullable=false,length=16) BookingStatus status;
}
enum BookingStatus {
 PLANNED("Запланирована"), COMPLETED("Выполнена"), CANCELED("Отменена");
 final String label;
 BookingStatus(String label) { this.label=label; }
}