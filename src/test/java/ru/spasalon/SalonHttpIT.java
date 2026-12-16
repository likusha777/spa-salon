package ru.spasalon;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringApplication;

import static org.junit.jupiter.api.Assertions.*;

/** Запускает сервер и 48 HTTP-проверок под агентом JaCoCo в тестовой JVM. */
class SalonHttpIT {
    @Test
    void checkSalonOnIsolatedH2() throws Exception {
        Path log = Path.of("target", "http-hibernate.log").toAbsolutePath();
        Path results = Path.of("target", "http-results.txt").toAbsolutePath();
        try (var context = SpringApplication.from(SpaApplication::main).run(
                "--server.address=127.0.0.1", "--server.port=0",
                "--spring.profiles.active=default", "--spa.demo=true", "--spa.admin.password=",
                "--spring.datasource.url=jdbc:h2:mem:salon_test",
                "--spring.datasource.username=sa", "--spring.datasource.password=",
                "--logging.level.org.hibernate.SQL=DEBUG", "--logging.file.name=" + log).getApplicationContext()) {
            String port = context.getEnvironment().getRequiredProperty("local.server.port");
            var python = new ProcessBuilder(System.getProperty("python.executable", "python"),
                    "-B", "-X", "utf8", "tests/check_http.py",
                    "http://127.0.0.1:" + port, log.toString());
            python.environment().remove("PYTHONOPTIMIZE");
            Process run = python.redirectErrorStream(true).redirectOutput(results.toFile()).start();
            try {
                assertTrue(run.waitFor(150, TimeUnit.SECONDS), "Превышено время HTTP-проверок");
                String output = Files.readString(results);
                System.out.println(output);
                assertEquals(0, run.exitValue(), output);
                assertEquals(48, output.lines().filter(line -> line.matches("(?:[0-9]{2}|S[1-6]) OK .*")).count(),
                        "Ожидаются 42 основные проверки и 6 дополнительных");
            } finally {
                if (run.isAlive()) run.destroyForcibly();
            }
        }
    }
}