package ru.spasalon;

import jakarta.persistence.*;
import org.hibernate.annotations.ColumnDefault;

/**
 * Учётная запись для входа в рабочий кабинет. Роль определяет полномочия, статус – возможность входа. Карточка клиента хранится отдельно в {@link Client}.
 */
@Entity @Table(name="accounts")
class Account {
 /**
  * Идентификатор учётной записи.
  */
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) Long id;
 /**
  * Уникальный логин в нижнем регистре.
  */
 @Column(nullable=false,unique=true,length=40) String login;
 /**
  * Хеш пароля BCrypt.
  */
 @Column(nullable=false,length=100) String hash;
 /**
  * Набор полномочий в приложении.
  */
 @Enumerated(EnumType.STRING) @Column(nullable=false,length=12) Role role;
 /**
  * Текущее состояние доступа.
  */
 @Enumerated(EnumType.STRING) @Column(nullable=false,length=12) @ColumnDefault("'ACTIVE'")
 AccessStatus status;
 /**
  * Версия прав. После её изменения сервер завершает прежний сеанс при следующем запросе.
  */
 @Column(name="access_version",nullable=false) @ColumnDefault("0")
 long accessVersion;
}
/**
 * Роли сотрудника и администратора. У посетителя до входа роли нет.
 */
enum Role { STAFF, ADMIN }
/**
 * Состояния доступа сотрудника. Заявка ожидает подтверждения, затем администратор открывает или закрывает доступ.
 */
enum AccessStatus {
 PENDING("Ожидает подтверждения"), ACTIVE("Доступ открыт"), BLOCKED("Доступ закрыт");

 /**
  * Подпись статуса в разделе пользователей.
  */
 private final String label;
 AccessStatus(String label) { this.label=label; }
 /**
  * Возвращает русское название статуса.
  */
 public String getLabel() { return label; }
}