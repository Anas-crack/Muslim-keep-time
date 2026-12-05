(function () {
  const card = document.getElementById('hero3d');

  // Smooth interactive 3D touch tilt effect
  if (card) {
    card.addEventListener('touchmove', function (e) {
      if (!e.touches || !e.touches.length) return;
      const t = e.touches[0];
      const rect = card.getBoundingClientRect();
      const nx = ((t.clientX - rect.left) / rect.width - 0.5) * 2;
      const ny = ((t.clientY - rect.top) / rect.height - 0.5) * 2;
      card.style.transform = `rotateY(${(nx * 7).toFixed(1)}deg) rotateX(${(-ny * 6).toFixed(1)}deg)`;
    }, { passive: true });

    card.addEventListener('touchend', function () {
      card.style.transform = 'rotateY(0deg) rotateX(0deg)';
    }, { passive: true });
  }

  window.updateHero3D = function (data) {
    if (!data) return;
    document.body.className = '';
    if (data.season === 'RAMADAN') document.body.classList.add('season-ramadan');
    else if (data.season === 'EID') document.body.classList.add('season-eid');
    if (!data.isDark) document.body.classList.add('mode-light');
    document.documentElement.dir = data.isRtl ? 'rtl' : 'ltr';

    const set = (id, val) => { const el = document.getElementById(id); if (el) el.textContent = val || ''; };
    set('seasonBadge', data.badge);
    set('userName', data.name);
    set('hijriLine', data.hijri);
    set('nextPrayerVal', data.nextPrayer);
    set('nextPrayerLbl', data.nextPrayerLbl);
    set('countdownVal', data.countdown);
    set('countdownLbl', data.countdownLbl);
    set('tasbeehVal', data.tasbeeh);
    set('tasbeehLbl', data.tasbeehLbl);
  };
})();
