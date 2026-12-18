/*
 * Generate sahifasi: varaq shabloni tanlash, sozlamalar va jonli ko'rinish.
 * Forma o'zgarganda (400 ms kutib) serverdan 1-variantning tanlangan sahifasi PNG qilib olinadi:
 * ko'rinish aynan chop etiladigan PDF bilan bir xil.
 */
document.addEventListener('alpine:init', () => {
  Alpine.data('sheetForm', () => ({
    pro: false,
    template: 'CLASSIC',
    fontSize: '12',
    columns: '1',
    optionLayout: 'INLINE',
    accentColor: '',
    hasLogo: false,
    logoName: '',
    logoError: '',
    logoBusy: false,
    upsell: false,
    image: '',
    labels: [],
    page: 0,
    pageCount: 0,
    loading: false,
    error: '',
    seq: 0,

    init() {
      const d = this.$root.dataset;
      this.pro = d.pro === 'true';
      this.template = d.template;
      this.fontSize = d.fontSize;
      this.columns = d.columns;
      this.optionLayout = d.optionLayout;
      this.accentColor = d.accentColor;
      this.hasLogo = d.hasLogo === 'true';
      this.$nextTick(() => this.refresh());
    },

    /** Shablon kartasi bosilganda: Free foydalanuvchiga Pro shablon o'rniga taklif oynasi. */
    pick(el) {
      if (el.dataset.pro === 'true' && !this.pro) {
        this.upsell = true;
        return;
      }
      if (this.template === el.dataset.template) return;
      this.template = el.dataset.template;
      // Har shablonning o'ziga mos standart o'lchamlari
      this.fontSize = el.dataset.fontSize;
      this.columns = el.dataset.columns;
      this.optionLayout = el.dataset.optionLayout;
      this.page = 0;
      this.$nextTick(() => this.refresh());
    },

    proOnly(event) {
      if (!this.pro) {
        event.preventDefault();
        this.upsell = true;
      }
    },

    goTo(i) {
      this.page = i;
      this.refresh();
    },

    async refresh() {
      const form = this.$root;
      if (!form.querySelector('[name=testId]')?.value) return;
      const body = new FormData(form);
      body.set('page', this.page);
      const mySeq = ++this.seq;
      this.loading = true;
      try {
        const res = await fetch(form.dataset.previewUrl, { method: 'POST', body, headers: { Accept: 'application/json' } });
        const json = await res.json();
        if (mySeq !== this.seq) return;
        if (!res.ok) {
          this.error = json.error || 'Ko\'rinishni chizib bo\'lmadi.';
          return;
        }
        this.error = '';
        this.image = json.image;
        this.labels = json.labels || [];
        this.page = json.page;
        this.pageCount = json.pageCount;
      } catch (e) {
        if (mySeq === this.seq) this.error = 'Ko\'rinishni yuklab bo\'lmadi. Internetni tekshiring.';
      } finally {
        if (mySeq === this.seq) this.loading = false;
      }
    },

    async uploadLogo(event) {
      const file = event.target.files[0];
      event.target.value = '';
      if (!file) return;
      this.logoError = '';
      if (file.size > 2 * 1024 * 1024) {
        this.logoError = 'Logo 2 MB dan katta bo\'lmasin.';
        return;
      }
      const body = new FormData();
      body.append('logo', file);
      body.append('_csrf', this.$root.querySelector('[name=_csrf]')?.value || '');
      this.logoBusy = true;
      try {
        const res = await fetch(this.$root.dataset.logoUrl, { method: 'POST', body });
        const json = await res.json();
        if (!res.ok || !json.ok) {
          this.logoError = json.error || 'Logoni yuklab bo\'lmadi.';
          return;
        }
        this.hasLogo = true;
        this.logoName = json.name;
        this.refresh();
      } catch (e) {
        this.logoError = 'Logoni yuklab bo\'lmadi.';
      } finally {
        this.logoBusy = false;
      }
    },

    async removeLogo() {
      const body = new FormData();
      body.append('_csrf', this.$root.querySelector('[name=_csrf]')?.value || '');
      await fetch(this.$root.dataset.logoDeleteUrl, { method: 'POST', body });
      this.hasLogo = false;
      this.logoName = '';
      this.refresh();
    }
  }));
});
