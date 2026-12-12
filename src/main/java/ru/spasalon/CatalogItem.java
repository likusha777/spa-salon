package ru.spasalon;

import jakarta.persistence.*;
import java.math.BigDecimal;

@Entity @Table(name="services")
class CatalogItem {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) Long id;
 @Column(nullable=false,length=100) String name;
 @Column(nullable=false,length=400) String description;
 @Column(nullable=false,precision=9,scale=2) BigDecimal price;
 @Column(nullable=false) int minutes;
}