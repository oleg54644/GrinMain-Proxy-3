# ⚡ GrinMain Proxy

Android приложение, которое конвертирует HTTP прокси в SOCKS5 и управляет ими через сервер.

---

## 📱 Функции приложения

- Загружает HTTP прокси с сервера (`45.128.204.171:6573`)
- Конвертирует HTTP → SOCKS5 (локальный порт 1080)
- Пинг каждого прокси, выбор оптимального
- Кнопка ВКЛЮЧИТЬ/ОТКЛЮЧИТЬ
- Сохраняет прокси на устройстве
- Работает в фоне (foreground service)
- Автозапуск при включении телефона

---

## 🚀 Инструкция: компиляция APK через GitHub Actions

### Шаг 1 — Создайте GitHub репозиторий
1. Зайдите на https://github.com
2. Нажмите **New repository**
3. Назовите `GrinMainProxy` (приватный или публичный)
4. Нажмите **Create repository**

### Шаг 2 — Загрузите код
Вариант A (через браузер):
1. В репозитории нажмите **uploading an existing file**
2. Перетащите папку проекта **целиком**

Вариант B (через git):
```bash
git init
git add .
git commit -m "Initial commit"
git remote add origin https://github.com/ВАШ_НИК/GrinMainProxy.git
git push -u origin main
```

### Шаг 3 — Запустите сборку
1. Перейдите во вкладку **Actions** в репозитории
2. Слева выберите **Build APK**
3. Нажмите **Run workflow** → **Run workflow** (зелёная кнопка)
4. Подождите 5–10 минут

### Шаг 4 — Скачайте APK
1. После завершения кликните на завершённый запуск (зелёная галочка)
2. Внизу страницы найдите секцию **Artifacts**
3. Скачайте **GrinMain-Proxy-APK** (debug версия для тестирования)

### Шаг 5 — Установите на телефон
1. На Android включите: **Настройки → Безопасность → Неизвестные источники**
2. Скопируйте APK на телефон и установите

---

## 🖥️ Запуск Python сервера

### На вашем сервере (45.128.204.171):

```bash
# Скопируйте server.py на сервер
scp server/server.py user@45.128.204.171:~/

# Зайдите на сервер
ssh user@45.128.204.171

# Запустите сервер
python3 server.py
```

### Запуск как systemd сервис (автозапуск):
```bash
sudo tee /etc/systemd/system/grinmain.service << EOF
[Unit]
Description=GrinMain Proxy Server
After=network.target

[Service]
User=root
WorkingDirectory=/root
ExecStart=/usr/bin/python3 /root/server.py
Restart=always

[Install]
WantedBy=multi-user.target
EOF

sudo systemctl enable grinmain
sudo systemctl start grinmain
```

### Панель управления (веб-сайт):
Откройте в браузере: **http://45.128.204.171:6573/admin**

Здесь вы можете:
- Добавить HTTP прокси (формат `host:port` или `host:port:user:pass`)
- Удалять отдельные прокси
- Очистить весь список

Как только вы добавите прокси — приложение загрузит их при следующем нажатии кнопки **ОБНОВИТЬ**.

---

## 🔧 Как работает конвертация HTTP → SOCKS5

```
Телефон  ──SOCKS5──→  Приложение (порт 1080)  ──HTTP CONNECT──→  Ваш HTTP прокси  ──→  Интернет
```

Приложение создаёт локальный SOCKS5 сервер на порту 1080.
Когда приходит запрос, оно отправляет `HTTP CONNECT` к выбранному HTTP прокси.

---

## 📁 Структура проекта

```
GrinMainProxy/
├── app/src/main/
│   ├── java/com/grinmain/proxy/
│   │   ├── activities/     — SplashActivity, MainActivity
│   │   ├── services/       — Socks5Service, ProxyService, BootReceiver
│   │   ├── adapters/       — ProxyAdapter
│   │   ├── models/         — ProxyModel
│   │   └── utils/          — PingChecker, ProxyStorage, ServerFetcher
│   └── res/                — UI ресурсы, иконки, цвета
├── server/
│   └── server.py           — Python сервер (API + веб-панель)
└── .github/workflows/
    └── build.yml           — GitHub Actions CI/CD
```
