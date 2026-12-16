package ru.spasalon;

import java.math.BigDecimal;
import java.time.*;
import java.util.Locale;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Правила регистрации сотрудников, ведения справочников и оформления визитов. Проверяет данные перед сохранением и рассчитывает статистику.
 */
@Service
class SalonService {
 /**
  * Каталог услуг.
  */
 final ServiceRepository services;
 /**
  * Справочник специалистов.
  */
 final SpecialistRepository specialists;
 /**
  * Карточки клиентов.
  */
 final ClientRepository clients;
 /**
  * Журнал визитов.
  */
 final BookingRepository bookings;
 /**
  * Учётные записи.
  */
 final AccountRepository accounts;
 /**
  * Компонент хеширования паролей.
  */
 private final PasswordEncoder passwords;

 /**
  * Получает репозитории и обработчик паролей через конструктор.
  */
 SalonService(ServiceRepository services, SpecialistRepository specialists, ClientRepository clients,
              BookingRepository bookings, AccountRepository accounts, PasswordEncoder passwords) {
  this.services=services;
  this.specialists=specialists;
  this.clients=clients;
  this.bookings=bookings;
  this.accounts=accounts;
  this.passwords=passwords;
 }

 /**
  * Возвращает репозиторий каталога услуг.
  */
 ServiceRepository services() { return services; }
 /**
  * Возвращает репозиторий мастеров.
  */
 SpecialistRepository specialists() { return specialists; }
 /**
  * Возвращает репозиторий клиентов.
  */
 ClientRepository clients() { return clients; }
 /**
  * Возвращает репозиторий журнала.
  */
 BookingRepository bookings() { return bookings; }
 /**
  * Возвращает репозиторий учётных записей.
  */
 AccountRepository accounts() { return accounts; }

 /**
  * Удаляет пробелы по краям логина и переводит буквы в нижний регистр.
  */
 static String normalizeLogin(String login) { return login.strip().toLowerCase(Locale.ROOT); }

 /**
  * Регистрирует заявку с ролью сотрудника и статусом ожидания. Администратор должен подтвердить её до первого входа.
  * @param input логин из формы
  * @param password пароль из формы
  */
 void register(String input, String password) {
  createAccount(input,password,Role.STAFF,AccessStatus.PENDING);
 }

 /**
  * Проверяет логин и длину пароля, сохраняет хеш пароля. Обрабатывает повторяющиеся логины.
  */
 private void createAccount(String input, String password, Role role, AccessStatus status) {
  String login = normalizeLogin(input);
  if (!login.matches("[a-z0-9._-]{3,40}")) throw new DomainError("Логин: от 3 до 40 латинских букв, цифр или знаков . _ -");
  if (password.length()<10 || password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>72)
   throw new DomainError("Пароль должен содержать минимум 10 символов и не более 72 байт.");
  if (accounts.findByLogin(login).isPresent()) throw new DomainError("Этот логин уже занят.");
  Account account = new Account();
  account.login=login;
  account.role=role;
  account.status=status;
  account.hash=passwords.encode(password);
  try { accounts.saveAndFlush(account); }
  catch (DataIntegrityViolationException e) { throw new DomainError("Этот логин уже занят."); }
 }

 /**
  * Меняет роль другой активной учётной записи. При изменении увеличивает версию прав.
  * @param id номер изменяемой записи
  * @param role новая роль STAFF или ADMIN
  * @param currentLogin логин действующего администратора
  * @throws DomainError если смена роли недопустима
  */
 @Transactional
 void changeRole(long id, String role, String currentLogin) {
  Account account=accountForAdministration(id,currentLogin);
  if (account.login.equals(currentLogin))
   throw new DomainError("Изменить собственную роль нельзя.");
  if (account.status!=AccessStatus.ACTIVE)
   throw new DomainError("Изменение роли доступно только для активной учётной записи.");
  Role nextRole=switch (role) {
   case "ADMIN" -> Role.ADMIN;
   case "STAFF" -> Role.STAFF;
   default -> throw new DomainError("Выберите допустимую роль.");
  };
  if (account.role!=nextRole) {
   account.role=nextRole;
   account.accessVersion++;
  }
 }

 /**
  * Подтверждает заявку сотрудника, блокирует его или восстанавливает доступ. Прежняя сессия становится недействительной.
  * @param id номер учётной записи сотрудника
  * @param action операция approve, block или restore
  * @param currentLogin логин администратора
  * @return сообщение для страницы пользователей
  * @throws DomainError при недопустимом переходе между статусами
  */
 @Transactional
 String changeAccess(long id, String action, String currentLogin) {
  Account account=accountForAdministration(id,currentLogin);
  if (account.role!=Role.STAFF)
   throw new DomainError("Управление доступом доступно только для сотрудников.");
  AccessStatus current=account.status;
  String notice=switch (action) {
   case "approve" -> {
    requireStatus(current,AccessStatus.PENDING);
    account.status=AccessStatus.ACTIVE;
    yield "Сотрудник подтверждён.";
   }
   case "block" -> {
    requireStatus(current,AccessStatus.ACTIVE);
    account.status=AccessStatus.BLOCKED;
    yield "Доступ сотрудника закрыт.";
   }
   case "restore" -> {
    requireStatus(current,AccessStatus.BLOCKED);
    account.status=AccessStatus.ACTIVE;
    yield "Доступ сотрудника восстановлен.";
   }
   default -> throw new DomainError("Неизвестное действие.");
  };
  account.accessVersion++;
  return notice;
 }

 /**
  * Проверяет полномочия инициатора после блокировки строк учётных записей и находит изменяемую запись.
  */
 private Account accountForAdministration(long id, String currentLogin) {
  List<Account> locked=accounts.lockAllForAccountChange();
  Account actor=locked.stream().filter(a -> a.login.equals(currentLogin)).findFirst().orElseThrow(Missing::new);
  if (actor.role!=Role.ADMIN || actor.status!=AccessStatus.ACTIVE)
   throw new DomainError("Управление учётными записями доступно администратору.");
  return locked.stream().filter(a -> a.id==id).findFirst().orElseThrow(Missing::new);
 }

 /**
  * Проверяет, что статус не изменился с момента выбора операции.
  */
 private static void requireStatus(AccessStatus actual, AccessStatus expected) {
  if (actual!=expected)
   throw new DomainError("Состояние доступа уже изменилось. Проверьте текущий статус.");
 }

 /**
  * Возвращает обязательное поле без пробелов по краям. Отклоняет пустое или слишком длинное значение.
  */
 static String required(Map<String,String> form, String key, int max, String label) {
  String value=form.getOrDefault(key,"").strip();
  if (value.isEmpty() || value.length()>max) throw new DomainError(label + ": заполните поле, до " + max + " символов.");
  return value;
 }

 /**
  * Проверяет данные формы и сохраняет карточку либо визит в одной транзакции. Для журнала вызывает {@link #saveBooking}.
  * @param section раздел services, specialists, clients или bookings
  * @param id идентификатор объекта, ноль для создания
  * @param form значения полей формы
  * @throws DomainError если значения не соответствуют правилам салона
  * @throws Missing для неизвестного раздела или отсутствующей записи
  */
 @Transactional
 void save(String section, long id, Map<String,String> form) {
  switch (section) {
   case "services" -> {
    CatalogItem item=id==0 ? new CatalogItem() : get(services,id);
    item.name=required(form,"name",100,"Услуга");
    item.description=required(form,"description",400,"Описание");
    try {
     item.price=new BigDecimal(form.getOrDefault("price","").replace(',','.'));
     item.minutes=Integer.parseInt(form.getOrDefault("minutes",""));
    } catch (NumberFormatException e) { throw new DomainError("Укажите цену и длительность числами."); }
    if (item.price.signum()<=0 || item.price.scale()>2 || item.price.compareTo(new BigDecimal("9999999.99"))>0
        || item.minutes<5 || item.minutes>480)
     throw new DomainError("Цена должна быть от 0,01 до 9 999 999,99 ₽, длительность — от 5 до 480 минут.");
    services.save(item);
   }
   case "specialists" -> {
    Specialist item=id==0 ? new Specialist() : get(specialists,id);
    item.name=required(form,"name",100,"Имя специалиста");
    item.specialization=required(form,"specialization",100,"Специализация");
    specialists.save(item);
   }
   case "clients" -> {
    Client item=id==0 ? new Client() : get(clients,id);
    item.name=required(form,"name",100,"Имя клиента");
    item.phone=required(form,"phone",30,"Телефон");
    if (!item.phone.matches("[+0-9() .-]{7,30}") || item.phone.replaceAll("[^0-9]","").length()<7)
     throw new DomainError("Укажите телефон с минимум семью цифрами.");
    clients.save(item);
   }
   case "bookings" -> saveBooking(id,form);
   default -> throw new Missing();
  }
 }

 /**
  * Оформляет или изменяет визит. Проверяет дату и статус, блокирует строку мастера, рассчитывает окончание и ищет пересечения. При переносе с той же услугой сохраняет прежнюю длительность. Отменённая запись не занимает время.
  * @param id номер визита или ноль при добавлении
  * @param form данные клиента, мастера, услуги, времени начала и статуса
  * @throws DomainError если время занято либо данные ошибочны
  * @see BookingRepository#conflicts
  * @see SpecialistRepository#lockForBooking
  */
 private void saveBooking(long id, Map<String,String> form) {
  long clientId, specialistId, serviceId;
  LocalDateTime start;
  BookingStatus status;
  try {
   clientId=Long.parseLong(form.getOrDefault("client",""));
   specialistId=Long.parseLong(form.getOrDefault("specialist",""));
   serviceId=Long.parseLong(form.getOrDefault("service",""));
   start=LocalDateTime.parse(form.getOrDefault("starts",""));
   status=BookingStatus.valueOf(form.getOrDefault("status",""));
  } catch (IllegalArgumentException | DateTimeException e) {
   throw new DomainError("Выберите клиента, специалиста, услугу, дату, время и статус.");
  }
  LocalDateTime now=LocalDateTime.now().withSecond(0).withNano(0);
  Booking booking=id==0 ? new Booking() : bookings.lockById(id).orElseThrow(Missing::new);
  if (start.getYear()<2000 || start.getYear()>2100)
   throw new DomainError("Укажите дату в интервале 2000–2100.");
  if ((id==0 || !start.equals(booking.starts)) && status==BookingStatus.PLANNED && start.isBefore(now))
   throw new DomainError("Запланированная запись должна начинаться в будущем.");
  if (status==BookingStatus.COMPLETED && start.isAfter(now))
   throw new DomainError("Будущую запись нельзя отметить выполненной.");
  Specialist specialist=specialists.lockForBooking(specialistId)
       .orElseThrow(() -> new DomainError("Специалист больше не доступен."));
  CatalogItem service=services.findById(serviceId)
       .orElseThrow(() -> new DomainError("Услуга больше не доступна."));
  Client client=clients.findById(clientId)
       .orElseThrow(() -> new DomainError("Клиент больше не доступен."));
  int duration=id!=0 && booking.service.id.equals(service.id)
       ? (int)Duration.between(booking.starts,booking.ends).toMinutes() : service.minutes;
  LocalDateTime end=start.plusMinutes(duration);
  if (status!=BookingStatus.CANCELED
      && bookings.conflicts(specialistId,start,end,id,BookingStatus.CANCELED)>0)
   throw new DomainError("Это время занято у выбранного специалиста.");
  if (booking.id==null) booking.created=LocalDateTime.now();
  booking.client=client;
  booking.specialist=specialist;
  booking.service=service;
  booking.starts=start;
  booking.ends=end;
  booking.status=status;
  bookings.save(booking);
 }

 /**
  * Удаляет выбранный объект. Связи в базе препятствуют удалению карточек, на которые ещё ссылаются визиты.
  */
 @Transactional
 void delete(String section,long id) {
  switch (section) {
   case "services" -> services.delete(get(services,id));
   case "specialists" -> specialists.delete(get(specialists,id));
   case "clients" -> clients.delete(get(clients,id));
   case "bookings" -> bookings.delete(get(bookings,id));
   default -> throw new Missing();
  }
 }

 /**
  * Считает все учётные записи и все визиты. Для среднего ожидания исключает отменённые визиты и записи, внесённые после начала приёма.
  * @return статистика с округлённым средним в минутах или с пустым значением среднего при отсутствии подходящих визитов
  */
 @Transactional(readOnly=true)
 Statistics statistics() {
  var rows=bookings.findAll();
  var eligible=rows.stream().filter(b -> b.status!=BookingStatus.CANCELED && !b.starts.isBefore(b.created))
   .mapToLong(b -> Duration.between(b.created,b.starts).toMinutes()).average();
  return new Statistics(accounts.count(),rows.size(),eligible.isPresent() ? Math.round(eligible.getAsDouble()) : null);
 }

 /**
  * Ищет объект по идентификатору и сообщает об отсутствии записи.
  */
 static <T> T get(JpaRepository<T,Long> repo,long id) { return repo.findById(id).orElseThrow(Missing::new); }

 /**
  * При запуске создаёт необходимые начальные данные с учётом демонстрационного режима.
  */
 @Bean
 ApplicationRunner seed(@Value("${spa.demo}") boolean demo, @Value("${spa.admin.password}") String adminPassword) {
  return args -> {
   if ((demo || !adminPassword.isBlank()) && accounts.findByLogin("admin").isEmpty())
    createAccount("admin",adminPassword.isBlank() ? "SpaDemo-2026!" : adminPassword,Role.ADMIN,AccessStatus.ACTIVE);
   if (!demo) return;
   if (accounts.findByLogin("staff").isEmpty()) createAccount("staff","SpaDemo-2026!",Role.STAFF,AccessStatus.ACTIVE);
   if (services.count()==0) {
    save("services",0,Map.of("name","Расслабляющий массаж","description","Мягкая техника массажа для снятия напряжения","price","3200","minutes","60"));
    save("services",0,Map.of("name","Ароматерапия","description","Процедура с ароматическими маслами","price","2500","minutes","45"));
    save("services",0,Map.of("name","Уход за лицом","description","Очищение и увлажнение кожи лица","price","2900","minutes","50"));
   }
   if (specialists.count()==0) {
    save("specialists",0,Map.of("name","Анна Смирнова","specialization","Массаж и уходовые процедуры"));
    save("specialists",0,Map.of("name","Мария Орлова","specialization","Ароматерапия и уход за лицом"));
   }
   if (clients.count()==0) {
    save("clients",0,Map.of("name","Ирина Волкова","phone","+7 900 000-00-01"));
    save("clients",0,Map.of("name","Олег Соколов","phone","+7 900 000-00-02"));
   }
  };
 }
 /**
  * Показатели главной страницы.
  * @param users число учётных записей
  * @param bookings число строк журнала
  * @param waitingMinutes среднее количество минут от оформления визита до начала или null
  */
 record Statistics(long users,long bookings,Long waitingMinutes) {}
}
/**
 * Ошибка в данных формы или нарушение правил салона. Сообщение показывается пользователю.
 */
class DomainError extends RuntimeException { DomainError(String message) { super(message); } }
/**
 * Запрошенный раздел или объект отсутствует. Обработчик возвращает HTTP 404.
 */
class Missing extends RuntimeException {}