package ru.spasalon;

import jakarta.persistence.*;
import org.hibernate.annotations.ColumnDefault;

@Entity @Table(name="accounts")
class Account {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) Long id;
 @Column(nullable=false,unique=true,length=40) String login;
 @Column(nullable=false,length=100) String hash;
 @Enumerated(EnumType.STRING) @Column(nullable=false,length=12) Role role;
 @Enumerated(EnumType.STRING) @Column(nullable=false,length=12) @ColumnDefault("'ACTIVE'")
 AccessStatus status;
 @Column(name="access_version",nullable=false) @ColumnDefault("0")
 long accessVersion;
}
enum Role { STAFF, ADMIN }
enum AccessStatus {
 PENDING("Ожидает подтверждения"), ACTIVE("Доступ открыт"), BLOCKED("Доступ закрыт");

 private final String label;
 AccessStatus(String label) { this.label=label; }
 public String getLabel() { return label; }
}