"""Проверки параметризации SQL и экранирования HTML на учебной базе."""
from html.parser import HTMLParser
from pathlib import Path
import re
from urllib.parse import urlencode


class Page(HTMLParser):
    def __init__(self, source):
        super().__init__()
        self.fields, self.texts, self.tags = {}, [], []
        self.cells = []
        self.in_cell = False
        self.feed(source)
        self.close()

    def handle_starttag(self, tag, attrs):
        self.tags.append(tag)
        if tag == 'td':
            self.in_cell = True
        if tag == 'input':
            data = dict(attrs)
            self.fields[data.get('name')] = data.get('value')

    def handle_endtag(self, tag):
        if tag == 'td':
            self.in_cell = False

    def handle_data(self, data):
        if self.in_cell and data.strip():
            self.cells.append(data)
        if data.strip():
            self.texts.append(data)

    def literal(self, value):
        return value in self.texts and 'b' not in self.tags


def run(browser, logfile, token):
    if not __debug__:
        raise RuntimeError('Для проверок требуется Python без флага -O')
    log = Path(logfile)
    catalog = '/records/services'
    create = catalog + '/edit/0'
    name = f"Rituel d'Or {token}"
    details = f'Уход <b>SPA</b> & "Relax" {token}'
    form = dict(name=name, description=details, price='950.00', minutes='40')

    def save(path, values, pattern):
        offset = log.stat().st_size
        status, url, _ = browser.post(path, values)
        assert status == 200 and url.endswith(catalog), (status, url)
        with log.open('rb') as stream:
            stream.seek(offset)
            lines = stream.read().decode('utf-8', errors='replace').lower().splitlines()
        sql = [s for s in lines if 'org.hibernate.sql' in s]
        assert sql and all(token.lower() not in s for s in sql)
        assert any(re.search(pattern, s) for s in sql), 'Проверьте журнал SQL и подстановочные знаки'

    def check(code, label, ok):
        assert ok, label
        print(f'{code} OK  {label}', flush=True)

    def search(value):
        return browser.page(catalog + '?' + urlencode({'q': value}))

    before = Page(browser.page(catalog)).cells
    save(create, form, r'insert into services\s*\([^)]*\)\s*values\s*\(\?(?:,\?){3}(?:,default)?\)')
    result = search(name)
    links = re.findall(r'href="(/records/services/edit/[1-9]\d*)"', result)
    assert len(links) == 1
    edit = links[0]
    saved = Page(browser.page(edit))
    check('S1', 'SQL, INSERT с параметрами. Апостроф в названии сохранён',
          saved.fields['name'] == name and name not in before)
    changed = f'Пилинг "Lumière" & d\'Or {token}'
    save(edit, dict(form, name=changed),
         r'update services set (?:\w+=\?,){3}\w+=\? where id=\?')
    current = Page(browser.page(catalog))
    check('S2', 'SQL, UPDATE с параметрами. Изменена только выбранная услуга',
          current.texts.count(changed) == 1 and name not in current.texts
          and sorted(current.cells) == sorted(before + [changed, details, '950.00', '40', 'Изменить', 'Удалить']))
    check('S3', 'XSS, каталог. Разметка описания осталась текстом в ячейке',
          current.literal(details) and details in current.cells)
    card = Page(browser.page(edit))
    check('S4', 'XSS, форма. Кавычки в названии и разметка в описании сохранены как текст',
          card.fields['name'] == changed and card.literal(details))
    query = Page(search(details))
    check('S5', 'XSS, поиск. Строка с разметкой сохранилась в поле поиска',
          query.fields['q'] == details and query.literal(details) and changed in query.texts)
    attempted = f'Новый <b>уход</b> & "SPA" {token}'
    code, _, body = browser.post(edit, dict(form, name=changed, description=attempted, price='-1'))
    bounced = Page(body)
    check('S6', 'XSS, ошибка цены. Текст в форме экранирован, прежнее описание сохранено',
          code == 200 and 'Цена должна' in body and bounced.literal(attempted)
          and Page(browser.page(edit)).literal(details))
    print('Дополнительных проверок безопасности пройдено: 6.')
