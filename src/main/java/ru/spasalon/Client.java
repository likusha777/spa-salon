package ru.spasalon;

import jakarta.persistence.*;

/**
 * Карточка клиента салона. Содержит контакты для связи и не даёт права входить в систему.
 */
@Entity @Table(name="clients")
class Client {
 /**
  * Номер карточки клиента.
  */
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) Long id;
 /**
  * Имя клиента в справочнике.
  */
 @Column(nullable=false,length=100) String name;
 /**
  * Телефон для связи. Сервис проверяет наличие минимум семи цифр.
  */
 @Column(nullable=false,length=30) String phone;
}