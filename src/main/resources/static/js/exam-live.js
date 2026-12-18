/* O'qituvchining jonli imtihon sahifasi: natijalarni har 3 soniyada yangilaydi. */
document.addEventListener('alpine:init', () => {
  Alpine.data('examLive', (url, initial, max) => ({
    v: initial,
    max: max,
    tab: 'ranking',
    toasts: [],
    seen: new Set(),
    timer: null,

    init() {
      (initial.ranking || []).filter(r => r.finishReason === 'VIOLATIONS').forEach(r => this.seen.add(r.id));
      this.poll();
      setInterval(() => { if (this.v.remainingSeconds > 0) this.v.remainingSeconds--; }, 1000);
    },

    async poll() {
      try {
        const res = await fetch(url, { headers: { Accept: 'application/json' }, credentials: 'same-origin' });
        if (res.ok) {
          const before = this.v.status;
          this.v = await res.json();
          this.notify();
          if (before !== this.v.status && before) location.reload();
        }
      } catch (e) { /* tarmoq uzilishi: keyingi urinishda */ }
      if (this.v.status !== 'FINISHED') this.timer = setTimeout(() => this.poll(), 3000);
    },

    // Anti-cheating: talabaning testi avtomatik yakunlansa, o'qituvchiga xabar
    notify() {
      for (const r of this.v.ranking) {
        if (r.finishReason === 'VIOLATIONS' && !this.seen.has(r.id)) {
          this.seen.add(r.id);
          const t = { id: Date.now() + r.id, name: r.name };
          this.toasts.push(t);
          setTimeout(() => { this.toasts = this.toasts.filter(x => x.id !== t.id); }, 9000);
        }
      }
    },

    get clock() {
      const s = this.v.remainingSeconds ?? 0;
      return String(Math.floor(s / 60)).padStart(2, '0') + ':' + String(s % 60).padStart(2, '0');
    },
    reason(r) {
      if (!r.finished) return 'Yechmoqda';
      return ({ SUBMITTED: 'Yakunladi', TIME_UP: 'Vaqt tugadi', VIOLATIONS: 'Avtomatik yakunlandi', CLOSED: "O'qituvchi yakunladi" })[r.finishReason] || 'Yakunladi';
    },
    eventText(a) {
      return a.type === 'FULLSCREEN_EXIT' ? "to'liq ekrandan chiqdi" : "boshqa oynaga o'tdi";
    },
    medal(rank) {
      return rank === 1 ? 'bg-amber-400 text-white' : rank === 2 ? 'bg-slate-400 text-white' : rank === 3 ? 'bg-orange-400 text-white' : 'bg-surface-2 text-muted';
    }
  }));
});
