(function () {
  const VALID_TABS = ['inicio', 'manual', 'desenvolvedores', 'objetivo', 'privacidade', 'download'];

  function activateTab(tabId, updateHash) {
    const target = VALID_TABS.includes(tabId) ? tabId : 'inicio';

    document.querySelectorAll('.nav-tab[data-tab]').forEach((btn) => {
      const isMatch = btn.getAttribute('data-tab') === target;
      btn.classList.toggle('active', isMatch);
      btn.setAttribute('aria-selected', isMatch ? 'true' : 'false');
    });

    document.querySelectorAll('.tab-panel[data-panel]').forEach((panel) => {
      const isMatch = panel.getAttribute('data-panel') === target;
      panel.classList.toggle('active', isMatch);
    });

    if (updateHash && window.location.hash !== '#' + target) {
      history.replaceState(null, '', '#' + target);
    }
  }

  function resolveTabFromHash() {
    const raw = (window.location.hash || '').replace('#', '').trim().toLowerCase();
    if (!raw || raw.startsWith('ini') || raw.startsWith('apres') || raw.startsWith('home')) return 'inicio';
    if (VALID_TABS.includes(raw)) return raw;
    if (raw.startsWith('man') || raw.startsWith('guia')) return 'manual';
    if (raw.startsWith('dev')) return 'desenvolvedores';
    if (raw.startsWith('obj')) return 'objetivo';
    if (raw.startsWith('priv') || raw.startsWith('lgpd') || raw.startsWith('segur')) return 'privacidade';
    if (raw.startsWith('fdroid') || raw.startsWith('down') || raw.startsWith('vers') || raw.startsWith('change')) return 'download';
    return 'inicio';
  }

  function setupNavigation() {
    document.querySelectorAll('[data-tab]').forEach((el) => {
      el.addEventListener('click', (e) => {
        const tabId = el.getAttribute('data-tab');
        if (!tabId) return;
        e.preventDefault();
        activateTab(tabId, true);
        const mainEl = document.getElementById('conteudo-principal');
        if (mainEl) {
          mainEl.scrollIntoView({ behavior: 'smooth', block: 'start' });
        }
      });
    });

    window.addEventListener('hashchange', () => {
      activateTab(resolveTabFromHash(), false);
    });

    activateTab(resolveTabFromHash(), false);
  }

  function setupManualSearchAndFilter() {
    const searchInput = document.getElementById('manual-search');
    const chips = document.querySelectorAll('.chip[data-category]');
    const cards = document.querySelectorAll('.manual-card[data-category]');
    const emptyState = document.getElementById('manual-empty');

    let activeCategory = 'all';

    function applyFilter() {
      const query = (searchInput ? searchInput.value : '').trim().toLowerCase();
      let visibleCount = 0;

      cards.forEach((card) => {
        const cat = card.getAttribute('data-category') || '';
        const text = card.textContent.toLowerCase();
        const catMatch = activeCategory === 'all' || cat === activeCategory;
        const textMatch = !query || text.includes(query);
        const show = catMatch && textMatch;
        card.style.display = show ? '' : 'none';
        if (show) visibleCount++;
      });

      if (emptyState) {
        emptyState.style.display = visibleCount === 0 ? 'block' : 'none';
      }
    }

    if (searchInput) {
      searchInput.addEventListener('input', applyFilter);
    }

    chips.forEach((chip) => {
      chip.addEventListener('click', () => {
        activeCategory = chip.getAttribute('data-category') || 'all';
        chips.forEach((c) => c.classList.toggle('active', c === chip));
        applyFilter();
      });
    });
  }

  function setupCopyButtons() {
    document.querySelectorAll('.copy-btn[data-copy-target]').forEach((btn) => {
      btn.addEventListener('click', async () => {
        const targetId = btn.getAttribute('data-copy-target');
        const el = targetId ? document.getElementById(targetId) : null;
        if (!el) return;
        const text = el.innerText.trim();
        try {
          await navigator.clipboard.writeText(text);
          const original = btn.textContent;
          btn.textContent = 'Copiado!';
          setTimeout(() => { btn.textContent = original; }, 1600);
        } catch {
          btn.textContent = 'Selecione manualmente';
        }
      });
    });
  }

  async function hydrateFdroidMetadata() {
    const versionBadge = document.getElementById('live-version-badge');
    const fdroidStatus = document.getElementById('fdroid-live-status');
    const rawUrlEl = document.getElementById('fdroid-raw-url');
    const pagesUrlEl = document.getElementById('fdroid-pages-url');
    const fingerprintEl = document.getElementById('fdroid-fingerprint');
    const rawBtn = document.getElementById('fdroid-open-raw');
    const pagesBtn = document.getElementById('fdroid-open-pages');

    try {
      const resp = await fetch('./fdroid-meta.json', { cache: 'no-store' });
      if (!resp.ok) return;
      const meta = await resp.json();
      if (meta.versionName && versionBadge) {
        versionBadge.textContent = `v${meta.versionName} (build ${meta.versionCode || ''})`;
      }
      if (meta.rawRepoUrl && rawUrlEl) rawUrlEl.textContent = meta.rawRepoUrl;
      if (meta.pagesRepoUrl && pagesUrlEl) pagesUrlEl.textContent = meta.pagesRepoUrl;
      if (meta.fingerprint && fingerprintEl) fingerprintEl.textContent = meta.fingerprint;
      if (meta.fdroidRawLink && rawBtn) rawBtn.setAttribute('href', meta.fdroidRawLink);
      if (meta.fdroidPagesLink && pagesBtn) pagesBtn.setAttribute('href', meta.fdroidPagesLink);
      const whatsNewEl = document.getElementById('live-whats-new');
      if (meta.whatsNewPtBr && whatsNewEl) {
        whatsNewEl.textContent = meta.whatsNewPtBr;
      }
      if (fdroidStatus && meta.versionName) {
        fdroidStatus.textContent = `Última release publicada automaticamente no F-Droid: v${meta.versionName} (build ${meta.versionCode}).`;
      }
    } catch {
      // Static fallback already rendered in HTML
    }
  }

  document.addEventListener('DOMContentLoaded', () => {
    setupNavigation();
    setupManualSearchAndFilter();
    setupCopyButtons();
    hydrateFdroidMetadata();
  });
})();
