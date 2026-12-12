package ru.spasalon;

import java.security.Principal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
class SalonController {
 private final SalonService salon;
 private final List<String> author;
 private static final DateTimeFormatter DISPLAY=DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");
 private static final DateTimeFormatter INPUT=DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm");

 SalonController(SalonService salon,@Value("${spa.author.name}") String name,
  @Value("${spa.author.group}") String group,@Value("${spa.author.contact}") String contact,
  @Value("${spa.author.period}") String period) {
  this.salon=salon;
  this.author=List.of(name,group,contact,period);
 }

 @ModelAttribute("isAdmin")
 boolean admin(org.springframework.security.core.Authentication principal) {
  return principal!=null && principal.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
 }

 @ModelAttribute("currentPath")
 String currentPath(jakarta.servlet.http.HttpServletRequest request) {
  return request.getServletPath();
 }

 @GetMapping("/login") String login() { return "login"; }
 @GetMapping("/register") String register() { return "register"; }

 @PostMapping("/register")
 String register(@RequestParam(defaultValue="") String username,@RequestParam(defaultValue="") String password,
                 Model model) {
  try {
   if ("admin".equals(SalonService.normalizeLogin(username))) throw new DomainError("Этот логин зарезервирован.");
   salon.register(username,password);
   return "redirect:/login?registered";
  } catch (DomainError e) {
   model.addAttribute("error",e.getMessage());
   model.addAttribute("attemptLogin",username);
   return "register";
  }
 }

 @GetMapping("/")
 String dashboard(Model model) {
  model.addAttribute("stats",salon.statistics());
  return "home";
 }

 @GetMapping("/about")
 String about(Model model) {
  model.addAttribute("author",author);
  return "about";
 }

 @RequestMapping("/forbidden")
 @ResponseStatus(org.springframework.http.HttpStatus.FORBIDDEN)
 String forbidden(Model model,jakarta.servlet.http.HttpServletRequest request) {
  var denial=request.getAttribute("SPRING_SECURITY_403_EXCEPTION");
  model.addAttribute("message",denial instanceof org.springframework.security.web.csrf.CsrfException
   ? "Форма устарела. Обновите страницу и повторите действие."
   : "Действие доступно администратору системы.");
  return "problem";
 }

 @GetMapping("/users")
 String users(Model model,Principal current) {
  model.addAttribute("users",salon.accounts().findAll(org.springframework.data.domain.Sort.by("login")).stream().map(a -> new UserRow(a.id,a.login,a.role,a.status)).toList());
  model.addAttribute("current",current.getName());
  return "users";
 }

 @PostMapping("/users/{id}/role")
 String role(@PathVariable long id,@RequestParam String role,Principal user,RedirectAttributes flash) {
  try {
   salon.changeRole(id,role,user.getName());
   flash.addFlashAttribute("notice","Роль обновлена. Пользователь войдёт повторно при следующем запросе.");
  } catch (DomainError e) { flash.addFlashAttribute("error",e.getMessage()); }
  return "redirect:/users";
 }

 @PostMapping("/users/{id}/access")
 String access(@PathVariable long id,@RequestParam String action,Principal user,RedirectAttributes flash) {
  try {
   flash.addFlashAttribute("notice",salon.changeAccess(id,action,user.getName()));
  } catch (DomainError e) { flash.addFlashAttribute("error",e.getMessage()); }
  return "redirect:/users";
 }

 @GetMapping("/records/{section}")
 String list(@PathVariable String section,@RequestParam(defaultValue="") String q,
   @RequestParam(defaultValue="0") int sort,@RequestParam(defaultValue="asc") String direction,Model model) {
  Section spec=section(section);
  int column=Math.max(0,Math.min(sort,spec.headers.size()-1));
  String search=q.strip().toLowerCase(Locale.ROOT);
  var filtered=rows(section).stream()
   .filter(row -> row.values.stream().anyMatch(cell -> cell.toLowerCase(Locale.ROOT).contains(search)));
  Comparator<Row> comparator=Comparator.comparing(row -> row.keys.get(column));
  if ("desc".equals(direction)) comparator=comparator.reversed();
  model.addAttribute("rows",filtered.sorted(comparator.thenComparingLong(Row::id)).toList());
  model.addAttribute("spec",spec);
  model.addAttribute("section",section);
  model.addAttribute("q",q);
  model.addAttribute("sort",column);
  model.addAttribute("direction","desc".equals(direction) ? "desc" : "asc");
  return "records";
 }

 @GetMapping("/records/{section}/edit/{id}")
 String edit(@PathVariable String section,@PathVariable long id,Model model) {
  return showForm(section,id,values(section,id),model);
 }

 @PostMapping("/records/{section}/edit/{id}")
 String save(@PathVariable String section,@PathVariable long id,@RequestParam Map<String,String> form,
             Model model,RedirectAttributes flash) {
  try {
   salon.save(section,id,form);
   flash.addFlashAttribute("notice","Данные сохранены.");
   return "redirect:/records/"+section;
  } catch (DomainError e) {
   model.addAttribute("error",e.getMessage());
   return showForm(section,id,form,model);
  } catch (org.springframework.dao.DataIntegrityViolationException e) {
   model.addAttribute("error","Связанные данные изменились. Проверьте выбранные значения.");
   return showForm(section,id,form,model);
  }
 }

 @GetMapping("/records/{section}/delete/{id}")
 String confirmDelete(@PathVariable String section,@PathVariable long id,Model model) {
  model.addAttribute("spec",section(section));
  values(section,id);
  if (id<=0) throw new Missing();
  model.addAttribute("id",id);
  return "delete";
 }

 @PostMapping("/records/{section}/delete/{id}")
 String delete(@PathVariable String section,@PathVariable long id,RedirectAttributes flash) {
  try {
   salon.delete(section,id);
   flash.addFlashAttribute("notice","Запись удалена.");
  } catch (org.springframework.dao.DataIntegrityViolationException e) {
   flash.addFlashAttribute("error","Объект используется в записях. Сначала измените связанные записи.");
  }
  return "redirect:/records/"+section;
 }

 private String showForm(String section,long id,Map<String,String> data,Model model) {
  model.addAttribute("spec",section(section));
  model.addAttribute("section",section);
  model.addAttribute("id",id);
  model.addAttribute("fields",fields(section));
  model.addAttribute("data",data);
  return "edit";
 }

 private List<Row> rows(String section) {
  return switch (section) {
   case "services" -> salon.services().findAll().stream().map(s -> row(s.id,
    List.of(s.name,s.description,s.price.toPlainString(),Integer.toString(s.minutes)),2,
    String.format(Locale.ROOT,"%010d",s.price.movePointRight(2).longValue()),3,
    String.format(Locale.ROOT,"%03d",s.minutes))).toList();
   case "specialists" -> salon.specialists().findAll().stream().map(s -> row(s.id,List.of(s.name,s.specialization))).toList();
   case "clients" -> salon.clients().findAll().stream().map(c -> row(c.id,List.of(c.name,c.phone))).toList();
   case "bookings" -> salon.bookings().findAll().stream().map(b -> row(b.id,List.of(b.client.name,b.specialist.name,
    b.service.name,b.starts.format(DISPLAY),b.ends.format(DISPLAY),b.status.label),3,b.starts.toString(),4,b.ends.toString())).toList();
   default -> throw new Missing();
  };
 }

 private static Row row(long id,List<String> values,Object... specialKeys) {
  var keys=new ArrayList<>(values.stream().map(v -> v.toLowerCase(Locale.ROOT)).toList());
  for (int i=0;i<specialKeys.length;i+=2) keys.set((int)specialKeys[i],(String)specialKeys[i+1]);
  return new Row(id,values,keys);
 }

 private Map<String,String> values(String section,long id) {
  if (id==0) return section.equals("bookings") ? Map.of("status","PLANNED") : Map.of();
  return switch (section) {
   case "services" -> {
    var s=SalonService.get(salon.services(),id);
    yield Map.of("name",s.name,"description",s.description,"price",s.price.toPlainString(),"minutes",""+s.minutes);
   }
   case "specialists" -> {
    var s=SalonService.get(salon.specialists(),id);
    yield Map.of("name",s.name,"specialization",s.specialization);
   }
   case "clients" -> {
    var c=SalonService.get(salon.clients(),id);
    yield Map.of("name",c.name,"phone",c.phone);
   }
   case "bookings" -> {
    var b=SalonService.get(salon.bookings(),id);
    yield Map.of("client",""+b.client.id,"specialist",""+b.specialist.id,"service",""+b.service.id,
                 "starts",b.starts.format(INPUT),"status",b.status.name());
   }
   default -> throw new Missing();
  };
 }

 private List<Field> fields(String section) {
  return switch (section) {
   case "services" -> List.of(field("name","Название","text",100),field("description","Описание","textarea",400),
    field("price","Цена, ₽","decimal",16),field("minutes","Длительность, мин","number",3));
   case "specialists" -> List.of(field("name","Имя специалиста","text",100),
    field("specialization","Специализация","text",100));
   case "clients" -> List.of(field("name","Имя клиента","text",100),field("phone","Телефон","tel",30));
   case "bookings" -> List.of(
    select("client","Клиент",salon.clients().findAll().stream().map(c -> new Option(""+c.id,c.name)).toList()),
    select("specialist","Специалист",salon.specialists().findAll().stream().map(s -> new Option(""+s.id,s.name)).toList()),
    select("service","Услуга",salon.services().findAll().stream().map(s -> new Option(""+s.id,s.name+" · "+s.minutes+" мин")).toList()),
    field("starts","Начало процедуры","datetime-local",0),
    select("status","Статус",Arrays.stream(BookingStatus.values()).map(s -> new Option(s.name(),s.label)).toList()));
   default -> throw new Missing();
  };
 }

 private static Section section(String section) {
  return switch (section) {
   case "services" -> new Section("Услуги","Каталог процедур, цены и длительность",List.of("Услуга","Описание","Цена, ₽","Минуты"));
   case "specialists" -> new Section("Специалисты","Сотрудники салона и их специализации",List.of("Имя","Специализация"));
   case "clients" -> new Section("Клиенты","Карточки клиентов и контакты",List.of("Имя","Телефон"));
   case "bookings" -> new Section("Записи","Журнал посещений SPA-салона",List.of("Клиент","Специалист","Услуга","Начало","Окончание","Статус"));
   default -> throw new Missing();
  };
 }

 private static Field field(String key,String label,String type,int maxLength) {
  return new Field(key,label,type,maxLength,List.of());
 }
 private static Field select(String key,String label,List<Option> options) {
  return new Field(key,label,"select",0,options);
 }

 record UserRow(long id,String login,Role role,AccessStatus status) {}
 record Row(long id,List<String> values,List<String> keys) {}
 record Section(String title,String subtitle,List<String> headers) {}
 record Field(String key,String label,String type,int maxLength,List<Option> options) {}
 record Option(String value,String label) {}
}

@ControllerAdvice
class ApplicationErrors {
 @ExceptionHandler(Missing.class)
 @ResponseStatus(org.springframework.http.HttpStatus.NOT_FOUND)
 String missing(Model model) {
  model.addAttribute("message","Такой страницы или записи нет.");
  return "problem";
 }
 @ExceptionHandler(org.springframework.dao.PessimisticLockingFailureException.class)
 @ResponseStatus(org.springframework.http.HttpStatus.CONFLICT)
 String locked(Model model) {
  model.addAttribute("message","Данные одновременно меняет другой сотрудник. Повторите действие.");
  return "problem";
 }
}