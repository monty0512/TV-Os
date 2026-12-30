// Se ejecuta en cada página y en cada marco, antes que su propio código.
// Oculta huecos de anuncios, avisa de los videos y busca enlaces para el puntero.
(function () {
  'use strict';
  if (window.__nav) return;
  var puente = window.navPuente;
  if (!puente) return;
  var enviar = function (o) { try { puente.postMessage(JSON.stringify(o)); } catch (e) {} };

  // --- Ocultar elementos ---
  var hoja = null;
  function ocultar(sels) {
    if (!sels.length) return;
    try {
      if (!hoja) {
        hoja = new CSSStyleSheet();
        document.adoptedStyleSheets = Array.prototype.slice.call(document.adoptedStyleSheets).concat(hoja);
      }
      // Una regla por selector: si el motor no entiende uno, los demás valen.
      sels.forEach(function (s) { try { hoja.insertRule(s + '{display:none!important}', hoja.cssRules.length); } catch (e) {} });
    } catch (e) {
      hoja = null;
      var st = document.createElement('style');
      st.textContent = sels.map(function (s) { return s + '{display:none!important}'; }).join('\n');
      (document.head || document.documentElement).appendChild(st);
    }
  }
  var vistos = new Set(), nuevos = [], espera = 0, mirar = false;
  function nombre(n) { if (!vistos.has(n)) { vistos.add(n); nuevos.push(n); } }
  function anotar(el) {
    if (el.id && typeof el.id === 'string') nombre('#' + el.id);
    var c = el.classList;
    if (c) for (var i = 0; i < c.length; i++) nombre('.' + c[i]);
  }
  function recorrer(raiz) {
    if (raiz.nodeType !== 1) return;
    anotar(raiz);
    var l = raiz.querySelectorAll('[class],[id]');
    for (var i = 0; i < l.length; i++) anotar(l[i]);
  }
  function pedir() {
    espera = 0;
    if (nuevos.length) enviar({ t: 'nombres', n: nuevos.splice(0, 800) });
    if (nuevos.length) espera = setTimeout(pedir, 50);
  }
  function programar() { if (!espera && nuevos.length) espera = setTimeout(pedir, 150); }
  function vigilar() {
    if (mirar) return;
    mirar = true;
    if (document.documentElement) recorrer(document.documentElement);
    programar();
    new MutationObserver(function (ms) {
      for (var i = 0; i < ms.length; i++) for (var a = ms[i].addedNodes, j = 0; j < a.length; j++) recorrer(a[j]);
      programar();
    }).observe(document, { childList: true, subtree: true });
  }

  // --- Videos ---
  var video = null, ultimo = 0, armado = 0;
  function estado(forzar) {
    if (!video) return;
    var ahora = Date.now();
    if (!forzar && ahora - ultimo < 900) return;
    ultimo = ahora;
    var d = video.duration;
    enviar({ t: 'video', hay: video.isConnected && !video.ended, pausa: video.paused, pos: video.currentTime || 0, dur: isFinite(d) ? d : 0 });
  }
  ['play', 'playing', 'pause', 'ended', 'timeupdate', 'seeked', 'loadedmetadata'].forEach(function (n) {
    document.addEventListener(n, function (e) {
      var v = e.target;
      if (!v || v.tagName !== 'VIDEO') return;
      if (n === 'play' || n === 'playing') {
        var r = v.getBoundingClientRect();
        if (r.width < 160 || (v !== video && video && !video.paused && r.width * r.height < video.clientWidth * video.clientHeight)) return;
        video = v;
      }
      if (v === video) estado(n !== 'timeupdate');
    }, true);
  });

  // Los controles propios del video se quedan con la pulsación y la página no la recibe: se quitan mientras tanto.
  var prestado = null;
  function devolver() { if (prestado) { prestado.controls = true; prestado = null; } }
  document.addEventListener('fullscreenchange', function () { if (!document.fullscreenElement) devolver(); });

  // Pantalla completa exige una pulsación real: la app pulsa y aquí se aprovecha, sin que la página la vea.
  ['pointerdown', 'mousedown', 'touchstart', 'pointerup', 'mouseup', 'touchend', 'click'].forEach(function (n) {
    window.addEventListener(n, function (e) {
      if (Date.now() < armado) {
        e.stopImmediatePropagation();
        if (n !== 'click') return;
        e.preventDefault();
        armado = 0;
        if (video && video.requestFullscreen) video.requestFullscreen().catch(devolver);
      } else if (n === 'click') {
        var a = e.target && e.target.closest && e.target.closest('a[href]');
        enviar({ t: 'clic', href: a ? a.href : '' });
      }
    }, { capture: true, passive: false });
  });

  // --- Enlaces para el puntero (solo en la página principal). Coordenadas de 0 a 1. ---
  var SEL = 'a[href],button,input:not([type=hidden]),select,textarea,summary,video,label[for],[role=button],[role=link],[role=tab],[role=menuitem],[role=option],[role=checkbox],[onclick],[contenteditable=true]';
  function vista() {
    var v = window.visualViewport;
    return v ? { x: v.offsetLeft, y: v.offsetTop, w: v.width, h: v.height } : { x: 0, y: 0, w: innerWidth, h: innerHeight };
  }
  function salida(r, x, y, v) {
    return { x: (x - v.x) / v.w, y: (y - v.y) / v.h, r: [(r.left - v.x) / v.w, (r.top - v.y) / v.h, r.width / v.w, r.height / v.h] };
  }
  function bajo(fx, fy) {
    var v = vista(), x = v.x + fx * v.w, y = v.y + fy * v.h;
    var e = document.elementFromPoint(x, y);
    e = e && e.closest(SEL);
    if (!e) return null;
    var r = e.getBoundingClientRect();
    return r.width * r.height > v.w * v.h * 0.6 ? null : salida(r, x, y, v);
  }
  function ir(fx, fy, dx, dy) {
    var v = vista(), x = v.x + fx * v.w, y = v.y + fy * v.h, c = [];
    var debajo = document.elementFromPoint(x, y);
    if (debajo && debajo.tagName === 'IFRAME') return null;
    var actual = debajo && debajo.closest(SEL);
    var l = document.querySelectorAll(SEL);
    for (var i = 0; i < l.length; i++) {
      var e = l[i];
      if (e === actual || e.disabled || (actual && (actual.contains(e) || e.contains(actual)))) continue;
      var r = e.getBoundingClientRect();
      if (r.width < 5 || r.height < 5) continue;
      if (r.right <= v.x || r.bottom <= v.y || r.left >= v.x + v.w || r.top >= v.y + v.h) continue;
      if (r.width * r.height > v.w * v.h * 0.6) continue;
      // Punto visible del elemento más cercano al puntero en el eje contrario.
      var a = Math.max(r.left, v.x), b = Math.min(r.right, v.x + v.w), t = Math.max(r.top, v.y), z = Math.min(r.bottom, v.y + v.h);
      var px = dx ? (a + b) / 2 : Math.max(a + Math.min(12, (b - a) / 2), Math.min(x, b - Math.min(12, (b - a) / 2)));
      var py = dy ? (t + z) / 2 : Math.max(t + Math.min(12, (z - t) / 2), Math.min(y, z - Math.min(12, (z - t) / 2)));
      var av = dx ? (px - x) * dx : (py - y) * dy, lado = dx ? Math.abs(py - y) : Math.abs(px - x);
      if (av < 6 || lado > av * 2.5 || av > (dx ? v.w * 0.7 : v.h * 0.5)) continue;
      c.push([av + lado * 2, e, px, py, r]);
    }
    c.sort(function (p, q) { return p[0] - q[0]; });
    for (var k = 0; k < c.length && k < 25; k++) {
      var h = document.elementFromPoint(c[k][2], c[k][3]);
      if (h && (c[k][1].contains(h) || h.contains(c[k][1]))) return salida(c[k][4], c[k][2], c[k][3], v);
    }
    return null;
  }
  /** ¿Queda algo por encima, en la página o en un panel con su propio desplazamiento? */
  function hayArriba(fx, fy) {
    var v = vista(), e = document.elementFromPoint(v.x + fx * v.w, v.y + fy * v.h);
    if (window.scrollY > 1) return true;
    for (; e; e = e.parentElement) if (e.scrollTop > 1 && /auto|scroll/.test(getComputedStyle(e).overflowY)) return true;
    return false;
  }

  function recibir(texto) {
    var m;
    try { m = JSON.parse(texto); } catch (e) { return; }
    if (m.t === 'css') { ocultar(m.s); if (m.vigilar) vigilar(); }
    else if (m.t === 'alternar') { if (video) { if (video.paused) video.play().catch(function () {}); else video.pause(); } }
    else if (m.t === 'pausar') { if (video) video.pause(); }
    else if (m.t === 'saltar') {
      if (video) { video.currentTime = Math.max(0, Math.min((video.duration || 1e9) - 0.5, video.currentTime + m.s)); estado(true); }
    } else if (m.t === 'armar') {
      if (!video || !video.requestFullscreen) return;
      armado = Date.now() + 3000;
      if (video.controls) { prestado = video; video.controls = false; }
      setTimeout(function () { if (!document.fullscreenElement) devolver(); }, 3200);
      // Si el usuario acaba de pulsar en la página puede bastar con pedirlo.
      video.requestFullscreen().then(function () { armado = 0; }).catch(function () {});
    }
  }
  // En un WebView antiguo el puente es un objeto de Java y no admite propiedades.
  try { puente.onmessage = function (e) { recibir(e.data); }; } catch (e) {}
  Object.defineProperty(window, '__nav', { value: { ir: ir, bajo: bajo, hayArriba: hayArriba, recibir: recibir } });
  enviar({ t: 'inicio', url: location.href, principal: window === window.top });
})();
