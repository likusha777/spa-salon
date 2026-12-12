package ru.spasalon;

import jakarta.persistence.*;

@Entity @Table(name="clients")
class Client {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) Long id;
 @Column(nullable=false,length=100) String name;
 @Column(nullable=false,length=30) String phone;
}