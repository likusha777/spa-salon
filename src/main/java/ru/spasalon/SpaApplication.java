package ru.spasalon;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Точка входа в веб-приложение Lumé SPA. Запускает Spring Boot и встроенный сервер.
 */
@SpringBootApplication
public class SpaApplication {
 /**
  * Запускает приложение с параметрами командной строки.
  * @param args параметры запуска Spring Boot
  */
 public static void main(String[] args) {
  SpringApplication.run(SpaApplication.class, args);
 }
}