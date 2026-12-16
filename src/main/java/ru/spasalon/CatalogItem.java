package ru.spasalon;

import jakarta.persistence.*;
import java.math.BigDecimal;

/**
 * Карточка процедуры в таблице услуг. Содержит цену и длительность для новых визитов.
 */
@Entity @Table(name="services")
class CatalogItem {
 /**
  * Номер услуги.
  */
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) Long id;
 /**
  * Название в каталоге.
  */
 @Column(nullable=false,length=100) String name;
 /**
  * Описание для просмотра и поиска.
  */
 @Column(nullable=false,length=400) String description;
 /**
  * Цена в рублях с точностью до копейки.
  */
 @Column(nullable=false,precision=9,scale=2) BigDecimal price;
 /**
  * Длительность процедуры в минутах. Допустимо от 5 до 480.
  */
 @Column(nullable=false) int minutes;
}