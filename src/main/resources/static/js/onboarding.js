/*
 * Yangi foydalanuvchi uchun tanishuv turi va yo'riqnomalar.
 * Alpine.js'dan oldin yuklanadi va "alpine:init" da komponentlarni ro'yxatdan o'tkazadi.
 * Holat serverda saqlanadi (/onboarding/...), joriy qadam esa sessionStorage'da:
 * tur bir necha sahifadan o'tadi.
 */
(function () {
  const STEP_KEY = 'examaker.tourStep';

  const STEPS = [
    {
      page: '/dashboard',
      targets: ['aside [data-tour="nav-import"]', '[data-tour="header-import"]'],
      title: 'Bu yerda testlar yuklanadi',
      text: '"Import" bo\'limida tayyor faylingizni (Word, Excel yoki TXT) tizimga yuklaysiz. Har bir yuklangan fayl alohida test bo\'lib saqlanadi.'
    },
    {
      page: '/tests/import',
      targets: ['[data-tour="templates"]'],
      title: 'Shablonni yuklab oling',
      text: 'Word yoki Excel shablonni oching, namuna savollar o\'rniga o\'zingiznikini yozing. Format shablonda tayyor, hech narsani yodlash shart emas.'
    },
    {
      page: '/tests/import',
      targets: ['[data-tour="upload"]'],
      title: 'Faylni shu yerga tashlang',
      text: 'Faylni sudrab olib keling yoki bosib tanlang. Biror savolda xato bo\'lsa, aynan qaysi savol ekanini ko\'rsatamiz.'
    },
    {
      page: '/generate',
      targets: ['[data-tour="generate"]'],
      title: 'Variantlarni yarating',
      text: 'Test va variantlar sonini tanlang, pastda varaq shablonini tanlab, tugmani bosing. Har bir PDF\'da savollar va javoblar aralashtiriladi, javoblar kaliti alohida yuklab olinadi.'
    }
  ];

  function csrfHeaders() {
    const token = document.querySelector('meta[name="_csrf"]')?.content;
    const header = document.querySelector('meta[name="_csrf_header"]')?.content;
    return token && header ? { [header]: token } : {};
  }

  function post(url) {
    return fetch(url, { method: 'POST', headers: csrfHeaders(), credentials: 'same-origin' }).catch(() => {});
  }

  function visible(el) {
    if (!el) return false;
    const r = el.getBoundingClientRect();
    // Mobil menyu yopiq bo'lsa, sidebar ekran tashqarisida turadi: uni ko'rinmas deb hisoblaymiz.
    return r.width > 0 && r.height > 0 && r.right > 0 && r.left < window.innerWidth
      && getComputedStyle(el).visibility !== 'hidden';
  }

  function currentPath() {
    return location.pathname.replace(/\/+$/, '') || '/';
  }

  document.addEventListener('alpine:init', () => {

    Alpine.data('tour', () => ({
      total: STEPS.length,
      mode: 'off',          // off | welcome | step
      index: 0,
      spot: { top: 0, left: 0, width: 0, height: 0 },
      pop: { top: 0, left: 0, arrow: 'left' },

      init() {
        window.addEventListener('resize', () => this.place());
        window.addEventListener('scroll', () => this.place(), { passive: true });
        const saved = sessionStorage.getItem(STEP_KEY);
        if (saved !== null) {
          const i = Number(saved);
          if (STEPS[i] && STEPS[i].page === currentPath()) {
            this.$nextTick(() => setTimeout(() => this.show(i), 250));
            return;
          }
          if (currentPath() !== '/dashboard') return; // tur davom etmoqda, boshqa sahifa
          sessionStorage.removeItem(STEP_KEY);
        }
        if (currentPath() === '/dashboard') {
          setTimeout(() => { this.mode = 'welcome'; }, 400);
        }
      },

      get step() { return STEPS[this.index]; },
      get progress() { return ((this.index + 1) / this.total) * 100 + '%'; },

      start() { this.go(0); },

      go(i) {
        if (i >= STEPS.length) return this.finish();
        if (i < 0) i = 0;
        sessionStorage.setItem(STEP_KEY, String(i));
        if (STEPS[i].page !== currentPath()) {
          location.href = STEPS[i].page;
          return;
        }
        this.show(i);
      },

      show(i) {
        this.index = i;
        const el = this.target();
        if (!el) return this.go(i + 1); // element yo'q (masalan, sahifa boshqacha): keyingisiga
        el.scrollIntoView({ block: 'center', behavior: 'smooth' });
        this.mode = 'step';
        setTimeout(() => this.place(), 350);
        this.place();
      },

      target() {
        for (const sel of this.step.targets) {
          const el = document.querySelector(sel);
          if (visible(el)) return el;
        }
        return null;
      },

      place() {
        if (this.mode !== 'step') return;
        const el = this.target();
        if (!el) return;
        const r = el.getBoundingClientRect();
        const pad = 6;
        this.spot = { top: r.top - pad, left: r.left - pad, width: r.width + pad * 2, height: r.height + pad * 2 };

        const vw = window.innerWidth, vh = window.innerHeight;
        const popW = Math.min(360, vw - 32), popH = this.$refs.pop?.offsetHeight || 230, gap = 22;
        let top, left, arrow;
        if (vw >= 768 && r.right + gap + popW < vw - 16) {            // o'ngda
          left = r.right + gap; top = r.top - 8; arrow = 'left';
        } else if (vw >= 768 && r.left - gap - popW > 16) {           // chapda
          left = r.left - gap - popW; top = r.top - 8; arrow = 'right';
        } else if (r.bottom + gap + popH < vh - 16) {                 // pastda
          top = r.bottom + gap; left = r.left; arrow = 'top';
        } else {                                                     // tepada
          top = r.top - gap - popH; left = r.left; arrow = 'bottom';
        }
        left = Math.max(16, Math.min(left, vw - popW - 16));
        top = Math.max(16, Math.min(top, vh - popH - 16));
        this.pop = { top, left, arrow };
      },

      skip() { this.finish(); },

      finish() {
        sessionStorage.removeItem(STEP_KEY);
        this.mode = 'off';
        post('/onboarding/tour/done');
      }
    }));

    // Sahifadagi maslahatlar ketma-ketligi: bittadan ko'rsatiladi.
    Alpine.data('hints', (key, count) => ({
      i: 0,
      open: true,
      next() {
        if (this.i + 1 >= count) return this.dismiss();
        this.i++;
      },
      dismiss() {
        this.open = false;
        post('/onboarding/hints/' + key + '/dismiss');
      }
    }));

    // Bitta yopiladigan yo'riqnoma kartasi (import yo'riqnomasi, boshlash ro'yxati).
    Alpine.data('dismissible', (key) => ({
      open: true,
      dismiss() {
        this.open = false;
        post('/onboarding/hints/' + key + '/dismiss');
      }
    }));
  });
})();
