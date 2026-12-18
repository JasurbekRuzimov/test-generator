/* AI tuzgan savollarni tekshirish sahifasi (templates/ai/review.html). */
function aiReview(cfg) {
  const csrf = () => {
    const token = document.querySelector('meta[name="_csrf"]')?.content;
    const header = document.querySelector('meta[name="_csrf_header"]')?.content;
    const h = { 'Content-Type': 'application/json', Accept: 'application/json' };
    if (token && header) h[header] = token;
    return h;
  };
  let seq = 0;
  const wrap = (q) => ({ ...q, uid: ++seq, include: true, editing: false, busy: false, draft: null, menu: false });

  return {
    items: (cfg.questions || []).map(wrap),
    error: '',
    moreBusy: false,
    remaining: cfg.remaining,
    saveOpen: false,
    mode: 'new',
    next: 'pdf',

    get selected() { return this.items.filter((q) => q.include); },
    letter(i) { return 'ABCD'[i]; },
    level(d) { return { easy: 'Oson', hard: 'Qiyin' }[d] || "O'rta"; },
    levelClass(d) { return { easy: 'bg-ok/10 text-ok', hard: 'bg-danger-soft text-danger' }[d] || 'bg-brand-soft text-brand'; },

    edit(q) {
      q.draft = { text: q.text, options: [...q.options], correct: q.correct, difficulty: q.difficulty };
      q.editing = true;
    },
    applyEdit(q) {
      const d = q.draft;
      if (!d.text.trim() || d.options.some((o) => !o.trim())) {
        this.error = "Savol matni va 4 ta javob variantini to'ldiring.";
        return;
      }
      Object.assign(q, { text: d.text.trim(), options: d.options.map((o) => o.trim()), correct: d.correct, difficulty: d.difficulty, similarTo: null });
      q.editing = false;
      this.error = '';
    },
    remove(i) { this.items.splice(i, 1); },

    async post(url, body) {
      const res = await fetch(url, { method: 'POST', headers: csrf(), credentials: 'same-origin', body: body ? JSON.stringify(body) : null });
      let data = {};
      try { data = await res.json(); } catch (e) { /* bo'sh javob */ }
      if (!res.ok) throw new Error(data.error || "Xatolik yuz berdi. Qayta urinib ko'ring.");
      return data;
    },

    async regenerate(q, hint) {
      q.menu = false;
      q.busy = true;
      this.error = '';
      try {
        const data = await this.post(cfg.base + '/regenerate', { text: q.text, hint });
        Object.assign(q, data.question, { similarTo: data.question.similarTo || null, editing: false });
      } catch (e) {
        this.error = e.message;
      } finally {
        q.busy = false;
      }
    },

    async more() {
      this.moreBusy = true;
      this.error = '';
      try {
        const data = await this.post(cfg.base + '/more');
        data.questions.forEach((q) => this.items.push(wrap(q)));
        this.remaining = data.quota.limit - data.quota.used;
      } catch (e) {
        this.error = e.message;
      } finally {
        this.moreBusy = false;
      }
    },

    payload() {
      return JSON.stringify(this.selected.map((q) => ({ text: q.text, options: q.options, correct: q.correct, difficulty: q.difficulty })));
    },
  };
}
