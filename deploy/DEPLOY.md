# Examaker'ni serverda Docker bilan ishga tushirish

Quyidagi buyruqlar Ubuntu 22.04/24.04 uchun. Hammasi `root` yoki `sudo` bilan.

## 1. Docker o'rnatish (bir marta)
```bash
curl -fsSL https://get.docker.com | sh
docker compose version   # "Docker Compose version v2..." chiqishi kerak
```

## 2. Kodni yuklab olish
```bash
cd /opt
git clone https://github.com/JasurbekRuzimov/test-generator.git examaker
cd /opt/examaker
```

## 3. `.env` faylini tayyorlash
```bash
cp .env.example .env
openssl rand -base64 24   # chiqqan qatorni POSTGRES_PASSWORD ga qo'ying
nano .env
```
To'ldiring: `POSTGRES_PASSWORD`, `APP_ADMIN_PASSWORD`. Google login, AI, aloqa emaili kerak bo'lsa,
tegishli qator boshidagi `# ` ni o'chirib qiymat yozing (bo'sh qiymat bilan yoqmang).
```bash
chmod 600 .env
```
`.env` git'ga tushmaydi. Uni hech kimga, chatga ham yubormang.

## 4. Eski bazani ko'chirish (agar ilova avval Docker'siz ishlagan bo'lsa)
Yangi o'rnatish bo'lsa, bu qadamni o'tkazib yuboring.

Eski ilovani to'xtating (aks holda 8080 port band bo'ladi), masalan:
```bash
systemctl stop examaker   # yoki ilova qanday ishga tushgan bo'lsa
```
Eski bazadan nusxa oling (baza nomi `application.yml` dagi: `test_generator`):
```bash
sudo -u postgres pg_dump -Fc --no-owner --no-acl test_generator > /opt/examaker-old.dump
```
Faqat bazani ishga tushirib, nusxani unga yuklang. Bu ilova birinchi marta ishga tushishidan OLDIN bo'lishi kerak:
```bash
cd /opt/examaker
docker compose up -d db
sleep 10
docker compose exec -T db sh -c 'pg_restore -U "$POSTGRES_USER" -d "$POSTGRES_DB" --no-owner --no-acl' < /opt/examaker-old.dump
```
Flyway yetishmagan migratsiyalarni ilova ishga tushganda o'zi qo'llaydi.

## 5. Ishga tushirish
```bash
docker compose up -d --build
docker compose logs -f app   # "Started TestGeneratorApplication" chiqsa tayyor, Ctrl+C
curl -I http://127.0.0.1:8080/login   # 200 qaytishi kerak
```
Birinchi build 3–5 daqiqa oladi.

Eski PDF'lar ham kerak bo'lsa (eski ilova papkasidagi `storage`):
```bash
docker compose cp /eski/ilova/papkasi/storage/. app:/app/storage/
docker compose exec -u root app chown -R app:app /app/storage
```

## 6. Domen va HTTPS (examaker.uz)
DNS: `examaker.uz` va `www.examaker.uz` A yozuvlari server IP'siga qarashi kerak.

**A variant: serverda nginx allaqachon bor** (80/443 band):
```bash
cp deploy/nginx-examaker.conf /etc/nginx/sites-available/examaker.uz
ln -s /etc/nginx/sites-available/examaker.uz /etc/nginx/sites-enabled/
nginx -t && systemctl reload nginx
apt install -y certbot python3-certbot-nginx
certbot --nginx -d examaker.uz -d www.examaker.uz
```

**B variant: serverda nginx yo'q.** Caddy HTTPS'ni o'zi oladi:
```bash
docker compose --profile https up -d --build
```
Keyingi barcha `docker compose` buyruqlarida ham `--profile https` ni qo'shing.

Google login uchun Google Cloud Console'da redirect URI: `https://examaker.uz/login/oauth2/code/google`

## Kundalik ishlar
Yangilash (yangi kod):
```bash
cd /opt/examaker && git pull && docker compose up -d --build
```
Zaxira nusxa (backup): pastdagi "Kunlik backup" bo'limiga qarang.

Loglar: `docker compose logs -f app`. To'xtatish: `docker compose down` (ma'lumotlar volume'larda qoladi).
`docker compose down -v` ni ishlatmang: u bazani ham o'chiradi.

`.env` ni o'zgartirgandan keyin: `docker compose up -d` (qayta build shart emas).

## Kunlik backup va Telegram kanal
`backup` servisi har kuni `BACKUP_TIME` da (standart 03:00, Toshkent) bazaning nusxasini oladi:
`pg_dump` → gzip → (parol bo'lsa) AES-256 shifrlash → `./backups/` papkasiga va Telegram kanalga.
50 MB dan katta fayl 45 MB'lik bo'laklarga (`.part00`, `.part01`, ...) bo'linib yuboriladi.
Lokal nusxalar `BACKUP_KEEP_DAYS` kun (standart 14) saqlanadi. Telegram'ga yuborilmasa, kanalga ogohlantirish xabari keladi.

**Telegram'ni sozlash (bir marta):**
1. Telegram'da @BotFather → `/newbot` → nom bering. U bergan tokenni `.env` dagi `BACKUP_TELEGRAM_BOT_TOKEN` ga yozing.
2. Yopiq (private) kanal oching, botni kanalga **admin** qilib qo'shing ("Post messages" ruxsati bilan).
3. Kanalga istalgan xabar yozing, keyin serverda kanal ID'sini oling:
   ```bash
   source .env && curl -s "https://api.telegram.org/bot$BACKUP_TELEGRAM_BOT_TOKEN/getUpdates" | grep -o '"chat":{"id":-100[0-9]*' | head -1
   ```
   Chiqqan `-100...` raqamni `BACKUP_TELEGRAM_CHAT_ID` ga yozing.
4. `BACKUP_PASSPHRASE` ga uzun parol yozing va uni alohida joyda saqlang (parolsiz backup'ni ochib bo'lmaydi).
5. Qo'llash va darhol sinab ko'rish:
   ```bash
   docker compose up -d --build backup
   docker compose run --rm backup now
   ```
   Kanalga `examaker_YYYY-MM-DD_HH-MM.dump.gz.enc` fayli kelishi kerak.

**Backup'dan tiklash:**
Telegram'dan yuklab olingan faylni (bo'laklar bo'lsa, hammasini) serverdagi `/opt/examaker/backups/` ga qo'ying, keyin:
```bash
docker compose stop app
docker compose run --rm backup restore /backups/examaker_2026-12-18_03-00.dump.gz.enc
#   bo'laklar bo'lsa birinchisini bering: /backups/....dump.gz.enc.part00
docker compose start app
```
