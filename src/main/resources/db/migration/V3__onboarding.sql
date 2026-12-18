-- Yangi foydalanuvchilar uchun tanishuv turi, yo'riqnomalar va "Boshlash ro'yxati" holati.

alter table users add column onboarding_tour_done boolean not null default false;
-- Yopilgan yo'riqnomalar kalitlari, vergul bilan: "import-guide,generate-hints,checklist"
alter table users add column dismissed_hints varchar(500) not null default '';
alter table users add column pdf_downloaded boolean not null default false;

-- Mavjud foydalanuvchilar tizimni allaqachon biladi: ularga yo'riqnoma ko'rsatilmaydi.
update users
set onboarding_tour_done = true,
    dismissed_hints      = 'import-guide,generate-hints,checklist';
