package ru.spasalon;

import jakarta.persistence.*;

/**
 * Мастер, к которому можно оформить визит. Специализация описывается текстом. График смен в этой модели не хранится.
 */
@Entity @Table(name="specialists")
class Specialist {
 /**
  * Номер карточки мастера.
  */
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) Long id;
 /**
  * Имя мастера в списке выбора.
  */
 @Column(nullable=false,length=100) String name;
 /**
  * Направление работы мастера.
  */
 @Column(nullable=false,length=100) String specialization;
}