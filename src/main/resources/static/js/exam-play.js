/*
 * Talabaning imtihon sahifasi. Anti-cheating:
 *  - test faqat to'liq ekranda; chiqsa yoki boshqa oynaga o'tsa, serverga qayd qilinadi
 *    va chegaraga yetganda server testni yakunlaydi (o'qituvchiga ko'rinadi);
 *  - nusxa olish, qo'yish, o'ng tugma va matnni belgilash bloklanadi.
 * To'g'ri javoblar brauzerga hech qachon yuborilmaydi.
 */
document.addEventListener('alpine:init', () => {
  Alpine.data('examPlay', (base, initial) => ({
    s: initial,
    questions: [],
    current: 0,
    started: false,
    warning: false,
    confirmFinish: false,
    saving: false,
    lastViolation: 0,
    lastCopy: 0,
    fullscreenSupported: !!(document.fullscreenEnabled || document.webkitFullscreenEnabled),

    init() {
      this.guard();
      setInterval(() => this.tick(), 1000);
      this.poll();
    },

    // --- server ---
    headers() {
      const token = document.querySelector('meta[name="_csrf"]')?.content;
      const header = document.querySelector('meta[name="_csrf_header"]')?.content;
      return token && header ? { [header]: token } : {};
    },
    async post(path, data) {
      const res = await fetch(base + path, {
        method: 'POST', credentials: 'same-origin',
        headers: { ...this.headers(), 'Content-Type': 'application/x-www-form-urlencoded', Accept: 'application/json' },
        body: new URLSearchParams(data || {})
      });
      if (res.ok) this.apply(await res.json());
    },
    async refresh() {
      const res = await fetch(base + '/state', { credentials: 'same-origin', headers: { Accept: 'application/json' } });
      if (res.ok) this.apply(await res.json());
    },
    apply(state) {
      this.s = state;
      if (state.finished && document.fullscreenElement) document.exitFullscreen().catch(() => {});
    },
    async poll() {
      try { await this.refresh(); } catch (e) { /* keyingi urinish */ }
      const waitingRank = this.s.finished && this.s.examStatus !== 'FINISHED';
      const delay = this.s.examStatus === 'LOBBY' ? 2500 : waitingRank ? 5000 : 10000;
      if (!(this.s.finished && this.s.examStatus === 'FINISHED')) setTimeout(() => this.poll(), delay);
    },
    tick() {
      if (this.s.examStatus === 'LIVE' && this.s.remainingSeconds > 0) {
        this.s.remainingSeconds--;
        if (this.s.remainingSeconds === 0) this.refresh();
      }
    },

    // --- test ---
    async begin() {
      await this.enterFullscreen();
      const res = await fetch(base + '/questions', { credentials: 'same-origin', headers: { Accept: 'application/json' } });
      this.questions = res.ok ? await res.json() : [];
      const firstOpen = this.questions.findIndex(q => q.selected === null);
      this.current = firstOpen >= 0 ? firstOpen : 0;
      this.started = true;
    },
    async enterFullscreen() {
      if (!this.fullscreenSupported) return;
      const el = document.documentElement;
      try {
        await (el.requestFullscreen ? el.requestFullscreen() : el.webkitRequestFullscreen());
      } catch (e) { /* brauzer rad etdi */ }
      this.warning = false;
    },
    get q() { return this.questions[this.current]; },
    async choose(i) {
      if (this.s.finished) return;
      this.q.selected = i;
      this.saving = true;
      try { await this.post('/answer', { questionId: this.q.id, option: i }); } finally { this.saving = false; }
    },
    go(i) { if (i >= 0 && i < this.questions.length) this.current = i; },
    async submit() {
      this.confirmFinish = false;
      await this.post('/submit');
    },
    get unanswered() { return this.questions.filter(q => q.selected === null).length; },
    get clock() {
      const s = this.s.remainingSeconds ?? 0;
      return String(Math.floor(s / 60)).padStart(2, '0') + ':' + String(s % 60).padStart(2, '0');
    },
    get reasonText() {
      return ({
        SUBMITTED: 'Testni yakunladingiz.',
        TIME_UP: 'Vaqt tugadi, test yakunlandi.',
        VIOLATIONS: "Test avtomatik yakunlandi: siz " + this.s.maxViolations + " marta to'liq ekrandan chiqdingiz yoki boshqa oynaga o'tdingiz. O'qituvchingiz bundan xabardor.",
        CLOSED: "O'qituvchi imtihonni yakunladi."
      })[this.s.finishReason] || 'Test yakunlandi.';
    },

    // --- anti-cheating ---
    active() { return this.started && !this.s.finished && this.s.examStatus === 'LIVE'; },
    async violation(type) {
      if (!this.active()) return;
      const now = Date.now();
      if (now - this.lastViolation < 2000) return; // Alt+Tab bir vaqtda ikkala hodisani beradi
      this.lastViolation = now;
      this.warning = true;
      await this.post('/event', { type });
    },
    guard() {
      const onFs = () => {
        if (!document.fullscreenElement && !document.webkitFullscreenElement) this.violation('FULLSCREEN_EXIT');
      };
      document.addEventListener('fullscreenchange', onFs);
      document.addEventListener('webkitfullscreenchange', onFs);
      document.addEventListener('visibilitychange', () => { if (document.hidden) this.violation('TAB_HIDDEN'); });

      const block = (e) => {
        if (!this.active()) return;
        e.preventDefault();
        if (Date.now() - this.lastCopy > 5000) {
          this.lastCopy = Date.now();
          this.post('/event', { type: 'COPY_ATTEMPT' });
        }
      };
      ['copy', 'cut', 'paste', 'contextmenu', 'dragstart'].forEach(ev => document.addEventListener(ev, block));
      document.addEventListener('selectstart', (e) => { if (this.active()) e.preventDefault(); });
      document.addEventListener('keydown', (e) => {
        if (!this.active()) return;
        const k = e.key.toLowerCase();
        if ((e.ctrlKey || e.metaKey) && ['c', 'v', 'x', 'a', 'p', 's', 'u'].includes(k)) block(e);
        if (k === 'f12' || ((e.ctrlKey || e.metaKey) && e.shiftKey && ['i', 'j', 'c'].includes(k))) block(e);
        // Klaviatura bilan javob berish: 1-4 yoki A-D, strelkalar bilan savollar orasida
        const idx = ['1', '2', '3', '4'].indexOf(k) >= 0 ? ['1', '2', '3', '4'].indexOf(k) : ['a', 'b', 'c', 'd'].indexOf(k);
        if (!e.ctrlKey && !e.metaKey && idx >= 0 && this.q && idx < this.q.options.length) this.choose(idx);
        if (k === 'arrowright') this.go(this.current + 1);
        if (k === 'arrowleft') this.go(this.current - 1);
      });
    }
  }));
});
