# Examaker: test generator (Spring Boot + Thymeleaf + Tailwind)

## Nima qiladi?
- Ochiq ro'yxatdan o'tish: email + parol yoki **Google orqali kirish**
- Har bir foydalanuvchi faqat o'z testlari va generatsiyalarini ko'radi
- Word (DOCX), Excel (XLSX) yoki TXT test import. Tayyor shablonlar: `/files/shablon.docx`, `/files/shablon.xlsx`
- Yangi foydalanuvchi uchun tanishuv turi (o'tkazib yuborsa bo'ladi), import yo'riqnomasi, maslahatlar va "Boshlash ro'yxati"
- "?" yordam tugmasi: turni qayta boshlash, shablonlar, video va Telegram havolalari (`APP_HELP_VIDEO_URL`, `APP_HELP_TELEGRAM_URL`)
- Savollar va variantlarni aralashtirib PDF yaratadi, har bir PDF oxirida javoblar kaliti
- **Onlayn imtihon (Pro):** o'qituvchi imtihon ochadi va 6 xonali bir martalik kod beradi. Talabalar `/join` sahifasida faqat kod va ism bilan qo'shiladi (300 tagacha, `APP_EXAM_MAX_PARTICIPANTS`). Har talabaga savollar va variantlar aralashtiriladi, vaqt chegarasi, jonli reyting, savollar tahlili va Excel eksport
- **Anti-cheating:** test to'liq ekranda; to'liq ekrandan chiqish yoki boshqa oynaga o'tish 3 marta bo'lsa (`APP_EXAM_MAX_VIOLATIONS`), test avtomatik yakunlanadi va o'qituvchiga ko'rinadi. Nusxa olish/qo'yish va o'ng tugma bloklanadi
- **Tariflar:** Free (oyiga 15 ta generatsiya, `APP_FREE_GENERATIONS_PER_MONTH`) va Pro (49 000 so'm/oy, `APP_PRO_PRICE_UZS`). Hozircha Pro'ni admin "Foydalanuvchilar" sahifasidan beradi (1/3/12 oy yoki muddatsiz), har biri to'lovlar tarixiga yoziladi
- Click/Payme ulash: `uz.testgenerator.payment.PaymentGateway` ni amalga oshiruvchi bean yozing va callback'da `PaymentService.markPaid(...)` ni chaqiring; "Tariflar" sahifasida tugma o'zi paydo bo'ladi
- **AI bilan savol yaratish** (`/ai`): mavzu, matn yoki darslik (PDF sahifalari, DOCX, rasm; Pro) bo'yicha 4 variantli savollar. O'qituvchi tekshiradi, tahrirlaydi, bittalab qayta yaratadi ("osonroq/qiyinroq/boshqa"), keyin yangi testga yoki mavjud testga saqlaydi. O'xshash savollar haqida ogohlantiradi
- Admin uchun "Foydalanuvchilar" sahifasi (bloklash / faollashtirish)
- Yorug' va qorong'i rejim

## Ishga tushirish
Java 17+ kerak. Node.js o'rnatish shart emas: Maven build vaqtida o'zi yuklab oladi va Tailwind CSS'ni yig'adi.

PostgreSQL bilan (standart):
```bash
mvn spring-boot:run
```

PostgreSQL'siz, H2 fayl bazasi bilan:
```bash
mvn spring-boot:run -Dspring-boot.run.profiles=h2
```

Brauzer: http://localhost:8080 (bosh sahifa), http://localhost:8080/register

Admin akkaunti ishga tushganda avtomatik yaratiladi: **admin / admin123**.
Prod'da `APP_ADMIN_USERNAME` va `APP_ADMIN_PASSWORD` environment variable'lari bilan almashtiring.

## Docker bilan ishga tushirish (server)
```bash
cp .env.example .env   # POSTGRES_PASSWORD va APP_ADMIN_PASSWORD ni to'ldiring
docker compose up -d --build
```
Ilova + PostgreSQL + kunlik backup (Telegram kanalga ham) ko'tariladi, ilova `127.0.0.1:8080` da. HTTPS (nginx yoki Caddy), eski bazani ko'chirish va backup sozlash: [deploy/DEPLOY.md](deploy/DEPLOY.md).

## Baza migratsiyalari (Flyway)
Sxema `src/main/resources/db/migration` dagi migratsiyalar bilan boshqariladi.
Avval `ddl-auto: update` bilan yaratilgan mavjud bazada `V1` o'tkazib yuboriladi (baseline), faqat yangi migratsiyalar qo'llanadi.
Eski testlar avtomatik ravishda admin akkauntiga biriktiriladi.

## Google orqali kirishni yoqish
1. [Google Cloud Console](https://console.cloud.google.com/apis/credentials) → **Create credentials → OAuth client ID → Web application**
2. **Authorized redirect URI**: `https://<domen>/login/oauth2/code/google` (lokal uchun `http://localhost:8080/login/oauth2/code/google`)
3. Ilovani shu environment variable'lar bilan ishga tushiring:
   ```bash
   export SPRING_SECURITY_OAUTH2_CLIENT_REGISTRATION_GOOGLE_CLIENT_ID=...
   export SPRING_SECURITY_OAUTH2_CLIENT_REGISTRATION_GOOGLE_CLIENT_SECRET=...
   ```
Bu o'zgaruvchilar berilmasa, Google tugmasi ko'rinmaydi va qolgan hamma narsa ishlayveradi.

## UI ustida ishlash
- Sahifalar: `src/main/resources/templates` (Thymeleaf), interaktivlik uchun Alpine.js
- Stillar: `src/main/frontend/app.css` (Tailwind CSS v4). Ranglar CSS o'zgaruvchilarida, qorong'i rejim `.dark` klassi bilan
- Yig'ilgan CSS `src/main/resources/static/css/app.css` repo'da saqlanadi, shuning uchun IntelliJ'dan to'g'ridan-to'g'ri ishga tushirish mumkin
- Shablonlarda yangi Tailwind klass ishlatsangiz, CSS'ni qayta yig'ing: `npm install && npm run build:css` (yoki `npm run watch:css`) va o'zgargan `app.css` ni commit qiling. `mvn package` ham uni avtomatik yangilaydi
- Frontend build'ni o'tkazib yuborish: `mvn ... -DskipFrontend`

## Test import shabloni

**Excel (XLSX):** birinchi varaq, har savol bitta qatorda: `Savol | A | B | C | D | Javob`. Birinchi qator sarlavha bo'lishi mumkin.

**Word (DOCX) va TXT:**
```
Q: Savol matni?
A) Variant A
B) Variant B
C) Variant C
D) Variant D
ANS: B
---
```
Namuna fayl: `samples/example.txt` (ilovada: `/files/namuna-shablon.txt`).

## Fayllar qayerga saqlanadi?
- PDF'lar: `./storage/gen-<id>/variant-<n>.pdf`
- H2 DB: `./data/testgen*`

## AI bilan savol yaratish (Claude)
Rasmiy Anthropic Java SDK ishlatiladi. Oddiy so'rovlar **Claude Haiku 5.5**, "Chuqur rejim" (Pro) **Claude Sonnet 5.5** orqali.

1. [Claude Console](https://platform.claude.com/) da API kalit oling va balansni to'ldiring (boshida 5–10 $ yetarli). Konsolda oylik xarajat chegarasini ham qo'yish mumkin.
2. Serverda environment variable qo'ying va ilovani qayta ishga tushiring:
   ```bash
   export ANTHROPIC_API_KEY=sk-ant-...
   ```
Kalit berilmasa, `/ai` sahifasi "AI hali ulanmagan" deb ko'rsatadi, qolgan hamma narsa ishlayveradi.

Limitlar (environment variable bilan o'zgartiriladi):

| Sozlama | Standart | Env |
|---|---|---|
| Free: oyiga AI so'rov / bir so'rovda savol | 3 / 20 | `APP_AI_FREE_REQUESTS`, `APP_AI_FREE_MAX_QUESTIONS` |
| Pro: oyiga AI so'rov / bir so'rovda savol | 100 / 50 | `APP_AI_PRO_REQUESTS`, `APP_AI_PRO_MAX_QUESTIONS` |
| Pro: chuqur rejim oyiga | 10 | `APP_AI_PRO_DEEP` |
| PDF'dan bir so'rovda bet / "Matndan" belgi | 30 / 15 000 | `APP_AI_MAX_PDF_PAGES`, `APP_AI_MAX_TEXT_CHARS` |
| Modellar | `claude-haiku-5-5`, `claude-sonnet-5-5` | `APP_AI_MODEL`, `APP_AI_DEEP_MODEL` |

"Yana 5 ta qo'shish" ham oylik limitdan 1 ta so'rov oladi. Bitta savolni qayta yaratish limitga kirmaydi (bitta qoralamada 30 martagacha). Har bir AI chaqiruvi tokenlari bilan `ai_requests` jadvaliga yoziladi.
