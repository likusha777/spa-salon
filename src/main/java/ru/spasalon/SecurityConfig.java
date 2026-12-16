package ru.spasalon;

import org.springframework.context.annotation.*;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Настраивает вход, выход и ограничения доступа к разделам приложения.
 */
@Configuration
class SecurityConfig {
 /**
  * Создаёт обработчик BCrypt для проверки и хранения паролей в виде хешей.
  */
 @Bean PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(); }

 /**
  * Находит пользователя по логину и передаёт его данные Spring Security.
  */
 @Bean UserDetailsService accountDetails(AccountRepository accounts) {
  return login -> accounts.findByLogin(SalonService.normalizeLogin(login))
   .map(AccountUser::new)
   .orElseThrow(() -> new UsernameNotFoundException("Пользователь не найден"));
 }

 /**
  * Разрешает вход и регистрацию без авторизации. Доступ к управлению пользователями требует роли ADMIN. При следующем запросе сверяет статус и версию прав учётной записи с данными сеанса.
  * @param http настройки веб-безопасности
  * @param accounts репозиторий учётных записей
  * @return цепочка фильтров приложения
  * @throws Exception при ошибке создания цепочки
  */
 @Bean SecurityFilterChain access(HttpSecurity http, AccountRepository accounts) throws Exception {
  return http.authorizeHttpRequests(auth -> auth
    .requestMatchers("/login","/register","/style.css","/media/spa-ritual.webp","/error").permitAll()
    .requestMatchers("/users/**").hasRole("ADMIN")
    .anyRequest().authenticated())
   .formLogin(form -> form.loginPage("/login").defaultSuccessUrl("/", true).permitAll())
   .logout(logout -> logout.logoutSuccessUrl("/login?logout"))
   .exceptionHandling(errors -> errors.accessDeniedPage("/forbidden"))
   .addFilterAfter(new OncePerRequestFilter() {
    @Override protected void doFilterInternal(jakarta.servlet.http.HttpServletRequest req,
      jakarta.servlet.http.HttpServletResponse res, jakarta.servlet.FilterChain chain)
      throws java.io.IOException, jakarta.servlet.ServletException {
     var auth=SecurityContextHolder.getContext().getAuthentication();
     if (auth!=null && auth.getPrincipal() instanceof AccountUser details) {
      Account account=accounts.findByLogin(details.getUsername()).orElse(null);
      boolean active=account!=null && account.status==AccessStatus.ACTIVE;
      if (!active || account.accessVersion!=details.accessVersion) {
       new SecurityContextLogoutHandler().logout(req,res,auth);
       res.sendRedirect(req.getContextPath()+(active ? "/login?changed" : "/login?access"));
       return;
      }
     }
     chain.doFilter(req,res);
    }
   },SecurityContextHolderFilter.class)
   .build();
 }

 /**
  * Данные сотрудника при входе, включая версию прав на момент создания сеанса.
  */
 private static final class AccountUser extends User {
  /**
   * Версия прав, сохранённая в сеансе.
   */
  final long accessVersion;

  /**
   * Преобразует роль и статус в параметры аутентификации Spring Security.
   */
  AccountUser(Account account) {
   super(account.login,account.hash,account.status==AccessStatus.ACTIVE,true,true,true,
    AuthorityUtils.createAuthorityList("ROLE_"+account.role.name()));
   accessVersion=account.accessVersion;
  }
 }
}