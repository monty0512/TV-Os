// Se ejecuta en cada página y en cada marco, antes que su propio código.
// Oculta huecos de anuncios, avisa de los videos y busca enlaces para el puntero.
(function () {
  'use strict';
  if (window.__nav) return;
  var puente = window.navPuente;
  if (!puente) return;
  var enviar = function (o) { try { puente.postMessage(JSON.stringify(o)); } catch (e) {} };

  // --- Formatos que este TV decodifica con fallos: se dice que no se pueden ver y el sitio manda otro ---
  (function (malos) {
    if (!malos) return;
    function malo(t) { return malos.test(String(t)); }
    function cambiar(o, n, f) {
      var antes = o && o[n];
      if (typeof antes === 'function') try { Object.defineProperty(o, n, { value: f(antes), configurable: true, writable: true }); } catch (e) {}
    }
    [window.MediaSource, window.ManagedMediaSource].forEach(function (m) {
      cambiar(m, 'isTypeSupported', function (f) { return function (t) { return !malo(t) && f.apply(this, arguments); }; });
    });
    cambiar(window.HTMLMediaElement && HTMLMediaElement.prototype, 'canPlayType', function (f) { return function (t) { return malo(t) ? '' : f.apply(this, arguments); }; });
    cambiar(window.MediaCapabilities && MediaCapabilities.prototype, 'decodingInfo', function (f) {
      return function (c) {
        var r = f.apply(this, arguments);
        return c && c.video && malo(c.video.contentType) ? r.then(function (i) {
          return { supported: false, smooth: false, powerEfficient: false, configuration: i.configuration, keySystemAccess: null };
        }) : r;
      };
    });
  })(/*FORMATOS*/null);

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

  // --- Opciones del video. YouTube tiene las suyas; en los demás sitios, las que da el propio video. ---
  var CALIDADES = { hd1080: '1080p', hd720: '720p', large: '480p', medium: '360p', small: '240p', tiny: '144p' };
  var elegida = 'auto', avisado = '';
  function reproductor() { return video && video.closest('.html5-video-player'); }
  /** Lo que ocupa la pantalla: en YouTube el reproductor entero, porque ahí van los subtítulos y "Omitir". */
  function lienzo() { return reproductor() || video; }
  function llamar(o, n) {
    try { return o && typeof o[n] === 'function' ? o[n].apply(o, Array.prototype.slice.call(arguments, 2)) : undefined; } catch (e) { return undefined; }
  }
  function boton(sel) {
    var r = reproductor(), b = r && r.querySelector(sel);
    return b && b.style.display !== 'none' && !b.disabled && b.getAttribute('aria-disabled') !== 'true' ? b : null;
  }
  function pistas() {
    return Array.prototype.filter.call(video.textTracks || [], function (p) { return p.kind === 'subtitles' || p.kind === 'captions'; });
  }
  function opciones() {
    if (!video) return;
    var r = reproductor(), o = { t: 'opciones', vel: video.playbackRate, cal: [], sig: !!boton('.ytp-next-button') };
    var niveles = llamar(r, 'getAvailableQualityLevels');
    if (Array.isArray(niveles) && typeof r.setPlaybackQualityRange === 'function') {
      niveles = niveles.filter(function (n) { return CALIDADES[n]; });
      if (niveles.length > 1) o.cal = [{ v: 'auto', t: 'Automática' }].concat(niveles.map(function (n) { return { v: n, t: CALIDADES[n] }; }));
      o.ahora = CALIDADES[llamar(r, 'getPlaybackQuality')] || '';
      o.elegida = elegida;
    }
    var cc = boton('.ytp-subtitles-button'), l = pistas();
    if (cc) o.sub = cc.getAttribute('aria-pressed') === 'true';
    else if (!r && l.length) o.sub = l.some(function (p) { return p.mode === 'showing'; });
    enviar(o);
  }
  function poner(k, v) {
    if (!video) return;
    var r = reproductor(), b;
    if (k === 'cal') { elegida = v; llamar(r, 'setPlaybackQualityRange', v, v); }
    else if (k === 'vel') { llamar(r, 'setPlaybackRate', v); video.playbackRate = v; }
    else if (k === 'sig') { if ((b = boton('.ytp-next-button'))) b.click(); }
    else if (k === 'omitir') { if ((b = saltable())) b.click(); }
    else if (k === 'sub') {
      if ((b = boton('.ytp-subtitles-button'))) b.click();
      else pistas().forEach(function (p, i) { p.mode = v && !i ? 'showing' : 'disabled'; });
    }
    setTimeout(opciones, 300);
  }

  // Los anuncios de YouTube se ven enteros, salvo que YouTube ofrezca omitirlos: entonces se avisa al mando.
  function enAnuncio() { var r = reproductor(); return !!r && r.classList.contains('ad-showing'); }
  function saltable() {
    var r = enAnuncio() && reproductor();
    var l = r ? r.querySelectorAll('.ytp-skip-ad-button,.ytp-ad-skip-button-modern,.ytp-ad-skip-button') : [];
    for (var i = 0; i < l.length; i++) {
      var c = l[i].getBoundingClientRect();
      if (c.width > 8 && c.height > 8 && getComputedStyle(l[i]).visibility !== 'hidden') return l[i];
    }
    return null;
  }
  var guardia = 0;
  function vigilarAnuncio() {
    clearInterval(guardia);
    avisado = '';
    if (!document.fullscreenElement || !reproductor()) return;
    var f = function () {
      var hay = enAnuncio(), b = saltable(), c = b && b.getBoundingClientRect(), o = { t: 'anuncio', hay: hay };
      if (c) { o.x = (c.left + c.right) / 2 / innerWidth; o.y = (c.top + c.bottom) / 2 / innerHeight; }
      var t = JSON.stringify(o);
      if (t !== avisado) { avisado = t; enviar(o); }
    };
    f();
    guardia = setInterval(f, 500);
  }

  // Con un video a pantalla completa no se dibuja el resto de la página: en un TV con poca memoria
  // las dos cosas no caben y la imagen se congela mientras el sonido sigue.
  var APAGADO = 'data-nav-apagado', apagados = [], regla = null;
  function apagar(v) {
    encender();
    if (!regla) {
      var css = '[' + APAGADO + '],[' + APAGADO + '] *{visibility:hidden!important;animation-play-state:paused!important}' +
        // YouTube a pantalla completa: el video la llena y sus controles dejan el sitio a los del mando.
        '.html5-video-player:fullscreen .html5-video-container,.html5-video-player:fullscreen video{width:100%!important;height:100%!important;left:0!important;top:0!important}' +
        ['chrome-top', 'chrome-bottom', 'gradient-top', 'gradient-bottom', 'pause-overlay-container'].map(function (n) {
          return '.html5-video-player:fullscreen .ytp-' + n;
        }).join() + '{opacity:0!important}';
      try {
        regla = new CSSStyleSheet();
        regla.replaceSync(css);
        document.adoptedStyleSheets = Array.prototype.slice.call(document.adoptedStyleSheets).concat(regla);
      } catch (e) { // WebView antiguo
        regla = document.createElement('style');
        regla.textContent = css;
        (document.head || document.documentElement).appendChild(regla);
      }
    }
    for (var e = v; e && e !== document.body && e !== document.documentElement; e = padre(e)) {
      var p = e.parentNode;
      for (var h = p && p.firstElementChild; h; h = h.nextElementSibling) {
        if (h !== e && h !== regla && !/^(STYLE|SCRIPT|LINK)$/.test(h.tagName)) { h.setAttribute(APAGADO, ''); apagados.push(h); }
      }
    }
  }
  function encender() { while (apagados.length) apagados.pop().removeAttribute(APAGADO); }

  // ¿El sonido avanza y la imagen no? Se pregunta una vez por segundo: contar cada cuadro ocuparía
  // el mismo hilo que mueve el video. Cada medio minuto se anota cómo de fluido va.
  var vigia = 0;
  function calidad() {
    var q = video.getVideoPlaybackQuality && video.getVideoPlaybackQuality();
    return q ? { t: q.totalVideoFrames, p: q.droppedVideoFrames } : null;
  }
  function vigilarImagen() {
    clearInterval(vigia);
    vigia = 0;
    if (!document.fullscreenElement || !video || !calidad()) return;
    var t = video.currentTime, q = calidad(), mal = 0, q0 = q, vueltas = 0, deUno = video;
    vigia = setInterval(function () {
      var n = calidad();
      if (video !== deUno || n.t < q.t) { vigilarImagen(); return; } // Otro video, o empezó de nuevo.
      var avanza = !video.paused && !video.seeking && video.currentTime - t > 0.8;
      mal = avanza && n.t - n.p <= q.t - q.p ? mal + 1 : 0;
      if (mal === 2 || mal === 5) enviar({ t: 'congelado', n: mal });
      if (mal === 5) video.currentTime = video.currentTime;
      t = video.currentTime;
      q = n;
      if (!video.paused && ++vueltas === 30) {
        enviar({ t: 'fluidez', w: video.videoWidth, h: video.videoHeight, n: n.t - q0.t, p: n.p - q0.p, s: 30 });
        vueltas = 0; q0 = n;
      }
    }, 1000);
  }
  document.addEventListener('fullscreenchange', function () {
    var f = document.fullscreenElement;
    if (f) apagar(f); else { devolver(); encender(); }
    vigilarImagen();
    vigilarAnuncio();
  });
  document.addEventListener('error', function (e) {
    var f = e.target && e.target.tagName === 'VIDEO' && e.target.error;
    if (f) enviar({ t: 'fallo', c: f.code, m: String(f.message).replace(/https?:\S+/g, '').slice(0, 200) });
  }, true);

  // El sitio dejó de enviar el video: ni error ni imagen quieta con sonido, solo se acaban los datos.
  var sinDatos = 0;
  document.addEventListener('waiting', function (e) {
    var v = e.target, pos = v.currentTime;
    if (v.tagName !== 'VIDEO') return;
    clearTimeout(sinDatos);
    sinDatos = setTimeout(function () {
      if (v.paused || v.seeking || v.currentTime !== pos) return;
      var b = v.buffered, queda = 0;
      for (var i = 0; i < b.length; i++) if (b.start(i) <= pos && b.end(i) > pos) queda = b.end(i) - pos;
      enviar({ t: 'espera', l: v.readyState, r: v.networkState, b: Math.round(queda * 10) / 10 });
    }, 8000);
  }, true);

  // Pantalla completa exige una pulsación real: la app pulsa y aquí se aprovecha, sin que la página la vea.
  ['pointerdown', 'mousedown', 'touchstart', 'pointerup', 'mouseup', 'touchend', 'click'].forEach(function (n) {
    window.addEventListener(n, function (e) {
      if (Date.now() < armado) {
        e.stopImmediatePropagation();
        if (n !== 'click') return;
        e.preventDefault();
        armado = 0;
        if (video && lienzo().requestFullscreen) lienzo().requestFullscreen().catch(devolver);
      } else if (n === 'click') {
        var a = e.target && e.target.closest && e.target.closest('a[href]');
        enviar({ t: 'clic', href: a ? a.href : '' });
      }
    }, { capture: true, passive: false });
  });

  // --- Enlaces para el puntero (solo en la página principal). Coordenadas de 0 a 1. ---
  var SEL = 'a[href],button,input:not([type=hidden]),select,textarea,summary,video,iframe,label[for],[role=button],[role=link],[role=tab],[role=menuitem],[role=option],[role=checkbox],[role=radio],[role=switch],[role=slider],[role=combobox],[onclick],[tabindex="0"],[contenteditable=true]';
  function vista() {
    var v = window.visualViewport;
    return v ? { x: v.offsetLeft, y: v.offsetTop, w: v.width, h: v.height } : { x: 0, y: 0, w: innerWidth, h: innerHeight };
  }
  function padre(e) { return e.parentElement || (e.getRootNode && e.getRootNode().host) || null; }
  function dentro(p, e) { for (; e; e = padre(e)) if (e === p) return true; return false; }
  /** Lo que se ve en un punto, también dentro de los componentes de la página. */
  function enPunto(x, y) {
    var e = document.elementFromPoint(x, y), s;
    while (e && e.shadowRoot && (s = e.shadowRoot.elementFromPoint(x, y)) && s !== e) e = s;
    return e;
  }
  function accionable(e) {
    for (; e; e = padre(e)) if (e.matches && e.matches(SEL) && !e.disabled) return e;
    return null;
  }
  function todos(raiz, l) {
    var a = raiz.querySelectorAll('*');
    for (var i = 0; i < a.length; i++) {
      if (a[i].matches(SEL)) l.push(a[i]);
      if (a[i].shadowRoot) todos(a[i].shadowRoot, l);
    }
    return l;
  }
  function caja(l, t, r, b) { return { l: l, t: t, r: r, b: b }; }
  /**
   * El recuadro que de verdad ocupa. Un enlace en línea que envuelve una imagen o un título mide solo
   * un renglón, y uno partido en dos renglones mide de más.
   */
  function medir(e) {
    var r = e.getBoundingClientRect(), c = caja(r.left, r.top, r.right, r.bottom);
    if (!e.firstChild || !/^(inline|contents)$/.test(getComputedStyle(e).display)) return c;
    var g = document.createRange();
    g.selectNodeContents(e);
    var q = g.getClientRects(), mayor = null, u = null;
    for (var i = 0; i < q.length; i++) {
      var k = q[i];
      if (k.width < 2 || k.height < 2) continue;
      if (!mayor || k.width * k.height > mayor.width * mayor.height) mayor = k;
      u = u ? caja(Math.min(u.l, k.left), Math.min(u.t, k.top), Math.max(u.r, k.right), Math.max(u.b, k.bottom)) : caja(k.left, k.top, k.right, k.bottom);
    }
    if (!u) return c;
    return e.firstElementChild && e.querySelector('img,picture,video,svg,canvas,div,h1,h2,h3,h4,h5,p,section,article') ? u : caja(mayor.left, mayor.top, mayor.right, mayor.bottom);
  }
  function visible(e) {
    if (e.checkVisibility) return e.checkVisibility({ checkOpacity: true, checkVisibilityCSS: true });
    return getComputedStyle(e).visibility !== 'hidden';
  }
  function limitar(n, a, b) { return b < a ? (a + b) / 2 : Math.max(a, Math.min(n, b)); }
  /** 0: no se puede usar. 1: a la vista. 2: tapado por una cabecera fija, aparece al desplazar. */
  function alcance(e, x, y, v) {
    var h = enPunto(x, y);
    if (!h) return 0;
    if (dentro(e, h) || dentro(h, e)) return 1;
    for (; h; h = padre(h)) {
      if (dentro(h, e)) return 0;
      var p = getComputedStyle(h).position;
      if (p === 'fixed' || p === 'sticky') return h.getBoundingClientRect().height < v.h * 0.4 ? 2 : 0;
    }
    return 0;
  }

  // El elemento marcado. Mientras lo esté, el puntero y el recuadro lo siguen aunque la página se mueva.
  var ancla = null, ax = 0.5, ay = 0.5, antes = '', bucle = 0, quieta = 0, revisar = 0, rodo = 0, finRodar = 0, carril = null;
  function donde() {
    if (!ancla || !ancla.isConnected) return null;
    var v = vista(), c = medir(ancla);
    if (c.r - c.l < 2 || c.b - c.t < 2) return null;
    var x = c.l + (c.r - c.l) * ax, y = c.t + (c.b - c.t) * ay;
    return { x: (x - v.x) / v.w, y: (y - v.y) / v.h, r: [(c.l - v.x) / v.w, (c.t - v.y) / v.h, (c.r - c.l) / v.w, (c.b - c.t) / v.h] };
  }
  function anclar(e, c, x, y) {
    ancla = e;
    ax = (x - c.l) / Math.max(1, c.r - c.l);
    ay = (y - c.t) / Math.max(1, c.b - c.t);
    var d = donde();
    antes = JSON.stringify(d);
    seguir();
    if (!revisar) revisar = setInterval(function () { if (!bucle) comparar(); }, 500);
    return d;
  }
  function soltar() {
    ancla = null;
    clearInterval(revisar);
    revisar = 0;
  }
  function comparar() {
    if (!ancla) return false;
    var d = donde(), t = JSON.stringify(d);
    if (t === antes) return false;
    antes = t;
    enviar({ t: 'ancla', d: d });
    if (!d) soltar();
    return true;
  }
  function paso() {
    bucle = 0;
    if (!ancla) return;
    quieta = comparar() ? 0 : quieta + 1;
    if (quieta < 20) bucle = requestAnimationFrame(paso);
  }
  function seguir() { quieta = 0; if (ancla && !bucle) bucle = requestAnimationFrame(paso); }
  window.addEventListener('scroll', function () {
    rodo = Date.now();
    seguir();
    clearTimeout(finRodar);
    finRodar = setTimeout(function () { rodo = 0; if (!ancla) enviar({ t: 'quieto' }); }, 160);
  }, { capture: true, passive: true });
  window.addEventListener('resize', seguir);

  function bajo(fx, fy) {
    var v = vista(), x = v.x + fx * v.w, y = v.y + fy * v.h;
    soltar();
    if (rodo) return null; // Al detenerse, la página avisa y se vuelve a preguntar.
    var e = accionable(enPunto(x, y));
    if (!e || e.tagName === 'IFRAME') return null;
    var c = medir(e);
    return (c.r - c.l) * (c.b - c.t) > v.w * v.h * 0.6 ? null : anclar(e, c, limitar(x, c.l, c.r), limitar(y, c.t, c.b));
  }

  /**
   * El siguiente en esa dirección, como el foco de Android TV: gana lo que está en línea y más cerca,
   * midiendo desde los bordes. Si queda fuera de la pantalla, la página se desplaza hasta él.
   */
  function ir(fx, fy, dx, dy) {
    var v = vista(), x = v.x + fx * v.w, y = v.y + fy * v.h;
    var debajo = enPunto(x, y);
    var actual = ancla && ancla.isConnected ? ancla : accionable(debajo);
    if (!ancla && debajo && debajo.tagName === 'IFRAME') return null;
    var o = actual ? medir(actual) : caja(x, y, x, y);
    if ((o.r - o.l) * (o.b - o.t) > v.w * v.h * 0.6) { actual = null; o = caja(x, y, x, y); }
    // En columnas, bajar conserva la posición horizontal con la que se empezó.
    if (dx) carril = null;
    else if (carril === null || carril < o.l - 4 || carril > o.r + 4) carril = x;
    var eje = dx ? limitar(y, o.t, o.b) : carril, signo = dx || dy;
    // A partir de aquí: m es el eje del movimiento y n el otro, siempre avanzando hacia +.
    function girar(c) {
      var m1 = dx ? c.l : c.t, m2 = dx ? c.r : c.b;
      return { m1: signo > 0 ? m1 : -m2, m2: signo > 0 ? m2 : -m1, n1: dx ? c.t : c.l, n2: dx ? c.b : c.r };
    }
    var a = girar(o), lim = girar(caja(v.x, v.y, v.x + v.w, v.y + v.h));
    var alto = lim.m2 - lim.m1, ancho = lim.n2 - lim.n1, l = todos(document, []), c = [];
    for (var i = 0; i < l.length; i++) {
      var e = l[i];
      if (e === actual || e.disabled || (actual && (dentro(actual, e) || dentro(e, actual)))) continue;
      var r = e.getBoundingClientRect();
      if (!r.width && !r.height && getComputedStyle(e).display !== 'contents') continue;
      if (r.width && (r.bottom < v.y - v.h || r.top > v.y + 2 * v.h || r.right < v.x - v.w || r.left > v.x + 2 * v.w)) continue;
      var q = medir(e), k = girar(q);
      if (q.r - q.l < 5 || q.b - q.t < 5 || (q.r - q.l) * (q.b - q.t) > v.w * v.h * 0.6) continue;
      if (e.tagName === 'IFRAME' && (q.r - q.l < 160 || q.b - q.t < 90)) continue;
      // Tiene que quedar por delante; se admite que se monten un poco.
      var monta = Math.min(a.m2 - a.m1, k.m2 - k.m1) * 0.4;
      if (k.m1 < a.m2 - monta || (k.m1 + k.m2) / 2 <= (a.m1 + a.m2) / 2) continue;
      if (k.m1 > lim.m2 + alto * 0.9 || k.n2 <= lim.n1 || k.n1 >= lim.n2) continue;
      var lejos = Math.max(0, k.m1 - a.m2), lado = eje < k.n1 ? k.n1 - eje : eje > k.n2 ? eje - k.n2 : 0;
      var linea = k.n1 < a.n2 - 1 && k.n2 > a.n1 + 1 || lado === 0;
      if (dx && !linea && lado > 90) continue;
      if (dy && !linea && lado > ancho * 0.6 && lejos < 8) continue;
      c.push({ e: e, q: q, linea: linea, lejos: lejos, fin: k.m2 - a.m2, p: 13 * lejos * lejos + lado * lado * (linea && dy ? 0.09 : 1) });
    }
    c.sort(function (p, q) {
      if (p.linea !== q.linea) {
        var d = p.linea ? p : q, f = p.linea ? q : p;
        if (dx || d.lejos < f.fin) return p.linea ? -1 : 1;
      }
      return p.p - q.p;
    });
    for (var j = 0; j < c.length && j < 40; j++) {
      var g = c[j].q, s = c[j].e;
      if (!visible(s)) continue;
      var px = dx ? limitar((g.l + g.r) / 2, g.l + 4, g.r - 4) : limitar(carril, g.l + Math.min(12, (g.r - g.l) / 2), g.r - Math.min(12, (g.r - g.l) / 2));
      var py = (g.t + g.b) / 2;
      var fuera = px < v.x + 2 || px > v.x + v.w - 2 || g.t < v.y - 2 && g.b - g.t < v.h || g.b > v.y + v.h + 2 && g.b - g.t < v.h;
      if (py < v.y || py > v.y + v.h) fuera = true;
      var b = fuera ? 2 : alcance(s, px, py, v);
      if (!b) continue;
      if (b === 2) s.scrollIntoView({ block: g.b - g.t < v.h * 0.8 ? 'center' : 'nearest', inline: 'nearest', behavior: 'smooth' });
      return anclar(s, g, px, py);
    }
    return null;
  }
  /** ¿Queda algo por encima, en la página o en un panel con su propio desplazamiento? */
  function hayArriba(fx, fy) {
    var v = vista(), e = enPunto(v.x + fx * v.w, v.y + fy * v.h);
    if (window.scrollY > 1) return true;
    for (; e; e = padre(e)) if (e.scrollTop > 1 && /auto|scroll/.test(getComputedStyle(e).overflowY)) return true;
    return false;
  }

  /** Los enlaces principales, en orden: los que son o llevan un título; si hay pocos, los de texto largo. */
  function enlaces() {
    var a = document.querySelectorAll('a[href]'), con = [], sin = [], ya = {};
    for (var i = 0; i < a.length && con.length < 30; i++) {
      var e = a[i], h = e.href;
      if (!/^https?:/.test(h) || ya[h] || h.split('#')[0] === location.href.split('#')[0]) continue;
      var c = e.querySelector('h1,h2,h3,h4,[role=heading]') || (e.closest('h1,h2,h3,h4,[role=heading]') ? e : null);
      if (!c && sin.length >= 30) continue;
      var t = ((c || e).innerText || '').trim().replace(/\s+/g, ' ');
      if (t.length < (c ? 3 : 18) || !e.getClientRects().length) continue;
      ya[h] = 1;
      (c ? con : sin).push({ t: t.slice(0, 140), h: h, s: e.hostname.replace(/^www\./, '') });
    }
    return con.length > 2 ? con : con.concat(sin).slice(0, 30);
  }

  function recibir(texto) {
    var m;
    try { m = JSON.parse(texto); } catch (e) { return; }
    if (m.t === 'css') { ocultar(m.s); if (m.vigilar) vigilar(); }
    else if (m.t === 'alternar') { if (video) { if (video.paused) video.play().catch(function () {}); else video.pause(); } }
    else if (m.t === 'pausar') { if (video) video.pause(); }
    else if (m.t === 'saltar') {
      if (video && !enAnuncio()) { video.currentTime = Math.max(0, Math.min((video.duration || 1e9) - 0.5, video.currentTime + m.s)); estado(true); }
    } else if (m.t === 'opciones') opciones();
    else if (m.t === 'poner') poner(m.k, m.v);
    else if (m.t === 'armar') {
      if (!video || !video.requestFullscreen) return;
      armado = Date.now() + 3000;
      if (video.controls) { prestado = video; video.controls = false; }
      setTimeout(function () { if (!document.fullscreenElement) devolver(); }, 3200);
      // Si el usuario acaba de pulsar en la página puede bastar con pedirlo.
      lienzo().requestFullscreen().then(function () { armado = 0; }).catch(function () {});
    }
  }
  // En un WebView antiguo el puente es un objeto de Java y no admite propiedades.
  try { puente.onmessage = function (e) { recibir(e.data); }; } catch (e) {}
  Object.defineProperty(window, '__nav', { value: { ir: ir, bajo: bajo, soltar: soltar, enlaces: enlaces, hayArriba: hayArriba, recibir: recibir } });
  enviar({ t: 'inicio', url: location.href, principal: window === window.top });
})();
