"""Интеграционные проверки. Запускать только на отдельной базе с SPA_DEMO=true."""
import concurrent.futures
import datetime as dt
import http.cookiejar
import re
import sys
import urllib.error
import urllib.parse
import urllib.request
import uuid

base = sys.argv[1] if len(sys.argv) > 1 else 'http://127.0.0.1:8080'
token = uuid.uuid4().hex[:8]
password = 'SpaDemo-2026!'
passed = 0


class Browser:
    def __init__(self):
        self.opener = urllib.request.build_opener(
            urllib.request.HTTPCookieProcessor(http.cookiejar.CookieJar()))

    def request(self, path, form=None):
        data = urllib.parse.urlencode(form).encode() if form is not None else None
        try:
            response = self.opener.open(base + path, data=data, timeout=15)
        except urllib.error.HTTPError as error:
            response = error
        with response:
            return response.status, response.geturl(), response.read().decode('utf-8')

    def page(self, path):
        code, _, body = self.request(path)
        assert code == 200, (path, code, body[:160])
        return body

    def post(self, path, values, from_page=None):
        body = self.page(from_page or path)
        csrf = re.search(r'name="_csrf" value="([^"]+)"', body)
        assert csrf, from_page or path
        return self.request(path, {**values, '_csrf': csrf[1]})

    def login(self, name, secret=password):
        return self.post('/login', {'username': name, 'password': secret})


def check(description, condition):
    global passed
    assert condition, description
    passed += 1
    print(f'{passed:02} OK  {description}', flush=True)


def edit_url(body, section, label):
    escaped = re.escape(label)
    found = re.search(r'<tr>\s*<td>'+escaped+r'</td>.*?href="(/records/'+section+r'/edit/\d+)"',
                      body, re.DOTALL)
    assert found, label
    return found[1]


def add(browser, section, **fields):
    result = browser.post(f'/records/{section}/edit/0', fields)
    assert result[1].endswith('/records/'+section), result[:2]
    return result[2]


user = Browser()
check('Гость перенаправлен на вход', user.request('/records/services')[1].endswith('/login'))
check('Неверный пароль отклонён', user.login('staff', 'неверный пароль')[1].endswith('/login?error'))
name = 'test_' + token
f = {'username': name, 'password': password, 'role': 'ADMIN', 'status': 'ACTIVE'}
check('Регистрация отправляет заявку на доступ', 'Заявка отправлена' in user.post('/register', f)[2])
check('Повторная регистрация отклоняется', 'уже занят' in user.post('/register', f)[2])
check('Вход до подтверждения отклонён', user.login(name)[1].endswith('/login?error'))
admin = Browser()
assert admin.login('admin')[1].endswith('/')
users_html = admin.page('/users')
pending_row = re.search(r'<tr>\s*<td>'+name+r'</td>.*?</tr>', users_html, re.S)[0]
check('Администратор видит ожидающую заявку сотрудника',
      'Сотрудник' in pending_row and 'Ожидает подтверждения' in pending_row)
access_url = re.search(r'action="(/users/\d+/access)"', pending_row)[1]
role_url = access_url.replace('/access', '/role')
check('Ожидающей заявке нельзя выдать роль администратора',
      'только для активной' in admin.post(role_url, {'role': 'ADMIN'}, '/users')[2])
check('Изменение доступа без CSRF-токена отклонено',
      admin.request(access_url, {'action': 'approve'})[0] == 403)
check('Администратор подтверждает заявку',
      'Сотрудник подтверждён' in admin.post(access_url, {'action': 'approve'}, '/users')[2])
check('После подтверждения сотрудник входит в систему', 'Обзор салона' in user.login(name)[2])
check('Сотруднику запрещён доступ к разделу пользователей', user.request('/users')[0] == 403)
check('Сотрудник не может изменить доступ',
      user.post(access_url, {'action': 'block'}, '/')[0] == 403)
check('Изменение данных без CSRF-токена отклонено',
      user.request('/records/services/edit/0', {'name': 'csrf_' + token})[0] == 403)
check('Повторное подтверждение активной заявки отклонено',
      'проверьте текущий статус' in admin.post(access_url, {'action': 'approve'}, '/users')[2].lower())
stale = Browser()
assert 'Обзор салона' in stale.login(name)[2]
blocked = admin.post(access_url, {'action': 'block'}, '/users')[2]
check('Администратор закрывает доступ сотруднику',
      'Доступ сотрудника закрыт' in blocked and 'Восстановить доступ' in blocked)
check('После закрытия действующий сеанс завершён', user.request('/')[1].endswith('/login?access'))
check('После закрытия повторный вход отклонён', user.login(name)[1].endswith('/login?error'))
check('Администратор восстанавливает доступ',
      'Доступ сотрудника восстановлен' in admin.post(access_url, {'action': 'restore'}, '/users')[2])
check('После восстановления старый сеанс требует входа', stale.request('/')[1].endswith('/login?changed'))
check('После восстановления сотрудник снова входит', 'Обзор салона' in user.login(name)[2])
admin_row = re.search(r'<tr>\s*<td>admin</td>.*?</tr>', users_html, re.S)[0]
assert 'Текущий аккаунт' in admin_row
check('Администратор назначает роль', 'Роль обновлена' in admin.post(role_url, {'role': 'ADMIN'}, '/users')[2])
check('Устаревший сеанс требует повторного входа', user.request('/')[1].endswith('/login?changed'))
check('Новые права действуют после входа', user.login(name)[0] == 200 and user.request('/users')[0] == 200)
check('Доступ другого администратора защищён',
      'Управление доступом доступно только для сотрудников' in admin.post(access_url, {'action': 'block'}, '/users')[2])
admin.post(role_url, {'role': 'STAFF'}, '/users')
assert user.request('/')[1].endswith('/login?changed')
user.login(name)

services = '/records/services'
label = 'Тестовая услуга ' + token
new = dict(name=label, description='Дополнение < обычный текст', price='800.50', minutes='45')
check('Отрицательная цена отклонена', 'Цена должна' in user.post(services+'/edit/0', dict(new,price='-1'))[2])
body = add(user, 'services', **new)
service = edit_url(body, 'services', label)
check('Услуга сохранена, пользовательский текст экранирован', 'Дополнение &lt; обычный текст' in body)
check('Поиск находит запись, пустая выдача объясняется',
      label in user.page(services+'?q='+token) and 'ничего не найдено' in user.page(services+'?q=missing_'+token))
check('Сортировка услуг по цене учитывает числа', user.page(services+'?sort=2').find(label)
      < user.page(services+'?sort=2').find('Расслабляющий массаж'))
check('Услуга редактируется', '900.50' in user.post(service, dict(new,price='900.50'))[2])

client_name = 'Клиент ' + token
client = edit_url(add(user, 'clients', name=client_name, phone='+7 900 000-00-03'), 'clients', client_name)
spec_name = 'Мастер ' + token
spec = edit_url(add(user, 'specialists', name=spec_name, specialization='Массаж'), 'specialists', spec_name)
check('Карточки клиента и специалиста создаются', bool(client and spec))
start = (dt.datetime.now() + dt.timedelta(days=2)).replace(hour=11,minute=0,second=0,microsecond=0)
form = {key:path.rsplit('/',1)[1] for key,path in {'client':client,'specialist':spec,'service':service}.items()}
form.update(starts=start.isoformat(timespec='minutes'),status='PLANNED')
journal = '/records/bookings'
entry = journal + '/edit/0'
body = user.post(entry, form)[2]
check('Свободное время сохраняется в журнале', client_name in body and start.strftime('%d.%m.%Y %H:%M') in body)
check('Пересечение времени отклоняется', 'Это время занято' in user.post(entry, form)[2])
adjacent = dict(form, starts=(start+dt.timedelta(minutes=45)).isoformat(timespec='minutes'))
check('Запись сразу после предыдущей разрешена', user.post(entry, adjacent)[1].endswith(journal))
booking_url = edit_url(user.page(journal+'?sort=3'), 'bookings',client_name)
check('Редактирование учитывает собственную запись', user.post(booking_url,form)[1].endswith(journal))
check('Отмена освобождает время', 'Отменена' in user.post(booking_url,dict(form,status='CANCELED'))[2]
      and user.post(entry,form)[1].endswith(journal))
other = Browser()
other.login('staff')
later = dict(form, starts=(start+dt.timedelta(hours=3)).isoformat(timespec='minutes'))
with concurrent.futures.ThreadPoolExecutor(2) as pool:
    results = [pool.submit(b.post, entry, later) for b in (user, other)]
    responses = [r.result() for r in results]
check('Параллельные заявки занимают время один раз',
      sum(r[1].endswith(journal) for r in responses)==1 and
      sum('Это время занято' in r[2] for r in responses)==1)
check('Связанные справочники нельзя удалить',
      'Объект используется в записях' in user.post(service.replace('/edit/','/delete/'),{})[2])
check('Подтверждённое удаление снимает запись с журнала',
      'Запись удалена' in user.post(booking_url.replace('/edit/','/delete/'),{})[2])
check('На главной рассчитана статистика', 'Пользователи системы' in user.page('/') and re.search(r'<strong>\d+ мин</strong>', user.page('/')))
about = user.page('/about')
check('Страница автора доступна через меню',
      'href="/about"' in user.page('/') and all(label in about for label in (
          'ФИО', 'Группа и университет', 'Контакт', 'Период работы',
          'Опыт работы с технологиями', 'Java', 'Spring', 'PostgreSQL')))
check('Несуществующая запись даёт 404', user.request(services+'/edit/999999999')[0] == 404)
check('Выход закрывает доступ', user.post('/logout',{},'/')[1].endswith('/login?logout')
      and user.request(journal)[1].endswith('/login'))
print(f'Пройдено проверок: {passed}.')

if len(sys.argv) == 3:
    from check_security import run
    security_user = Browser()
    assert 'Обзор салона' in security_user.login('staff')[2]
    run(security_user, sys.argv[2], token)
