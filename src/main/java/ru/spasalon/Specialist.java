package ru.spasalon;

import jakarta.persistence.*;

@Entity @Table(name="specialists")
class Specialist {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) Long id;
 @Column(nullable=false,length=100) String name;
 @Column(nullable=false,length=100) String specialization;
}