/* Effects: before/after divider, scroll-scrubbed exploded view, theme accordion, gold dust.
   Plain JS. Each effect is optional: the page reads the same without this file. */
(function () {
  "use strict";
  var doc = document, root = doc.documentElement;
  var mq = window.matchMedia("(prefers-reduced-motion: reduce)");
  var reduce = mq.matches;
  var hasIO = "IntersectionObserver" in window;
  var narrow = window.matchMedia("(max-width: 51.99rem)");
  function clamp(v, a, b) { return v < a ? a : v > b ? b : v; }
  function $(s, c) { return (c || doc).querySelector(s); }

  /* Run fn each frame while el is on screen; fn returns true to stay awake. */
  function whileVisible(el, fn) {
    var vis = !hasIO, raf = 0, wake;
    function loop() { raf = 0; if (vis && fn() !== false) raf = requestAnimationFrame(loop); }
    wake = function () { if (vis && !raf) raf = requestAnimationFrame(loop); };
    if (hasIO) {
      new IntersectionObserver(function (e) {
        vis = e[0].isIntersecting;
        if (vis) wake(); else if (raf) { cancelAnimationFrame(raf); raf = 0; }
      }, { rootMargin: "120px 0px" }).observe(el);
    }
    wake();
    return wake;
  }

  /* ---- 1. Before / after ---- */
  function initBA(pair) {
    var imgs = pair.querySelectorAll("img");
    if (imgs.length !== 2) return;
    var a = imgs[0].cloneNode(true), b = imgs[1].cloneNode(true);
    a.removeAttribute("loading"); b.removeAttribute("loading");
    var alt = "Twi typed with plain letters, “Me pa wo kyew”, on the left; the fixed spelling, “Me pa wo kyɛw”, on the right.";
    a.alt = ""; b.alt = "";
    var wrap = doc.createElement("div");
    wrap.className = "ba";
    wrap.innerHTML =
      '<div class="phone"><div class="ba-view" role="img" aria-label="' + alt + '">' +
      '<span class="ba-tag l" aria-hidden="true">Typed</span><span class="ba-tag r" aria-hidden="true">One tap</span>' +
      '<div class="ba-handle" role="slider" tabindex="0" aria-orientation="horizontal" aria-label="Compare plain typing with the fixed spelling" aria-valuemin="0" aria-valuemax="100" aria-valuenow="50" aria-valuetext="Showing half of each"><span class="ba-knob" aria-hidden="true">◂▸</span></div>' +
      '</div></div><p class="ba-hint">Drag the line, or press the left and right arrow keys.</p>';
    var view = $(".ba-view", wrap), handle = $(".ba-handle", wrap);
    b.className = "ba-bottom"; a.className = "ba-top";
    view.insertBefore(b, view.firstChild);
    view.insertBefore(a, b.nextSibling);
    pair.parentNode.replaceChild(wrap, pair);

    var pos = 50, target = 50, w = 0, dragging = false, wake;
    function measure() { w = view.clientWidth; }
    function paint() {
      view.style.setProperty("--pos", pos.toFixed(2));
      handle.style.transform = "translateX(" + (pos / 100 * w).toFixed(1) + "px)";
    }
    function step() {
      var d = target - pos;
      if (reduce || Math.abs(d) < 0.05) { pos = target; paint(); return false; }
      pos += d * 0.18; paint(); return true;
    }
    function setT(v, now) {
      target = clamp(v, 0, 100);
      var n = Math.round(target);
      handle.setAttribute("aria-valuenow", n);
      handle.setAttribute("aria-valuetext", n > 85 ? "Showing mostly the plain typing" : n < 15 ? "Showing mostly the fixed spelling" : "Showing the plain typing on the left and the fixed spelling on the right");
      if (now) { pos = target; paint(); } else wake();
    }
    function fromEvent(e) { var r = view.getBoundingClientRect(); return (e.clientX - r.left) / r.width * 100; }
    wake = whileVisible(view, step);
    measure(); paint();
    window.addEventListener("resize", function () { measure(); paint(); });
    view.addEventListener("pointerdown", function (e) {
      if (e.pointerType === "mouse" && e.button !== 0) return;
      dragging = true; setT(fromEvent(e));
      try { view.setPointerCapture(e.pointerId); } catch (x) {}
      if (e.pointerType === "mouse") e.preventDefault();
    });
    view.addEventListener("pointermove", function (e) { if (dragging) setT(fromEvent(e)); });
    function end() { dragging = false; }
    view.addEventListener("pointerup", end);
    view.addEventListener("pointercancel", end);
    handle.addEventListener("keydown", function (e) {
      var k = e.key, v = null;
      if (k === "ArrowLeft" || k === "ArrowDown") v = target - 5;
      else if (k === "ArrowRight" || k === "ArrowUp") v = target + 5;
      else if (k === "Home") v = 0; else if (k === "End") v = 100;
      if (v !== null) { e.preventDefault(); setT(v); }
    });
    if (!reduce && hasIO) { /* one gentle sweep the first time it is seen */
      var seen = new IntersectionObserver(function (en) {
        if (!en[0].isIntersecting) return;
        seen.disconnect();
        var seq = [22, 78, 50], i = 0;
        (function next() { if (dragging || i >= seq.length) return; setT(seq[i++]); setTimeout(next, 700); })();
      }, { threshold: 0.6 });
      seen.observe(view);
    }
  }

  /* ---- 2. Exploded view ---- */
  function initExplode(scene) {
    if (reduce) return;
    var grid = scene.parentNode, phone = $(".ex-phone", scene), cur = 0, tgt = 0, vh = window.innerHeight;
    function bell(p) {
      var s = function (t) { t = clamp(t, 0, 1); return t * t * (3 - 2 * t); };
      return s(p / 0.38) * (1 - s((p - 0.62) / 0.38));
    }
    function read() {
      var r = grid.getBoundingClientRect(), tot = r.height - vh * 0.45;
      tgt = bell(clamp((vh * 0.55 - r.top) / Math.max(tot, 1), 0, 1));
    }
    var wake = whileVisible(grid, function () {
      read();
      var d = tgt - cur;
      if (Math.abs(d) < 0.002) { if (cur !== tgt) { cur = tgt; phone.style.setProperty("--e", cur.toFixed(3)); } return true; }
      cur += d * 0.14;
      phone.style.setProperty("--e", cur.toFixed(3));
      return true;
    });
    window.addEventListener("resize", function () { vh = window.innerHeight; });
    root.classList.add("fx-ex");
  }

  /* ---- 3. Accordion ---- */
  function initAcc(list) {
    var items = list.querySelectorAll(".acc-i");
    function open(it) {
      for (var i = 0; i < items.length; i++) {
        var on = items[i] === it;
        items[i].classList.toggle("open", on);
        $(".acc-b", items[i]).setAttribute("aria-expanded", on ? "true" : "false");
      }
    }
    for (var i = 0; i < items.length; i++) (function (it) {
      var b = $(".acc-b", it);
      b.addEventListener("click", function () { open(it); });
      it.addEventListener("pointerenter", function (e) { if (e.pointerType === "mouse") open(it); });
      b.addEventListener("focus", function () { open(it); });
    })(items[i]);
  }

  /* ---- 4. Gold dust ---- */
  function initDust(box) {
    if (reduce) return;
    var svg = $("svg", box), paths = svg.querySelectorAll("path"), ds = [];
    for (var i = 0; i < paths.length; i++) ds.push(paths[i].getAttribute("d"));
    var cv = doc.createElement("canvas"), ctx = cv.getContext("2d");
    if (!ctx || !window.Path2D) return;
    var dots = [], size = 0, dpr = 1, px = -999, py = -999, cap = 0;
    function build() {
      var rect = box.getBoundingClientRect();
      size = Math.round(rect.width);
      if (!size) return;
      var small = narrow.matches || size < 300;
      dpr = Math.min(window.devicePixelRatio || 1, small ? 1.5 : 2);
      cv.width = cv.height = Math.round(size * dpr);
      cap = small ? 480 : 1100;
      var S = 120, off = doc.createElement("canvas"); off.width = off.height = S * 2;
      var o = off.getContext("2d"); o.scale(2, 2);
      o.lineWidth = 5.5; o.lineCap = o.lineJoin = "round"; o.strokeStyle = "#000";
      for (var k = 0; k < ds.length; k++) o.stroke(new Path2D(ds[k]));
      var data = o.getImageData(0, 0, S * 2, S * 2).data, pts = [], step = small ? 6 : 4;
      for (var y = 0; y < S * 2; y += step) for (var x = 0; x < S * 2; x += step) {
        if (data[(y * S * 2 + x) * 4 + 3] > 140) pts.push([(x + (Math.random() - .5) * step) / (S * 2), (y + (Math.random() - .5) * step) / (S * 2)]);
      }
      while (pts.length > cap) pts.splice(Math.floor(Math.random() * pts.length), 1);
      dots = [];
      for (var n = 0; n < pts.length; n++) {
        var hx = pts[n][0] * size, hy = pts[n][1] * size;
        dots.push({ x: hx + (Math.random() - .5) * size * .5, y: hy + (Math.random() - .5) * size * .5, vx: 0, vy: 0, hx: hx, hy: hy, r: .9 + Math.random() * 1.2, c: Math.random() < .3 ? "#f1d27a" : "#c9992b" });
      }
    }
    var wake = whileVisible(box, function () {
      if (!size) return true;
      ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
      ctx.clearRect(0, 0, size, size);
      var R = size * (narrow.matches ? .2 : .16), R2 = R * R, busy = false;
      for (var i = 0; i < dots.length; i++) {
        var d = dots[i], dx = d.x - px, dy = d.y - py, q = dx * dx + dy * dy;
        if (q < R2) {
          var m = Math.sqrt(q) || 1, f = (1 - m / R) * 5.5;
          d.vx += dx / m * f; d.vy += dy / m * f;
        }
        d.vx += (d.hx - d.x) * 0.055; d.vy += (d.hy - d.y) * 0.055;
        d.vx *= 0.86; d.vy *= 0.86;
        d.x += d.vx; d.y += d.vy;
        if (Math.abs(d.vx) + Math.abs(d.vy) > .02 || Math.abs(d.hx - d.x) > .3) busy = true;
        ctx.fillStyle = d.c;
        ctx.fillRect(d.x - d.r / 2, d.y - d.r / 2, d.r, d.r);
      }
      return busy || px > -900;
    });
    function place(e) {
      var r = box.getBoundingClientRect();
      px = e.clientX - r.left; py = e.clientY - r.top; wake();
    }
    box.addEventListener("pointermove", place);
    box.addEventListener("pointerdown", place);
    box.addEventListener("pointerleave", function () { px = py = -999; });
    box.addEventListener("pointerup", function (e) { if (e.pointerType !== "mouse") px = py = -999; });
    box.addEventListener("pointercancel", function () { px = py = -999; });
    var t;
    window.addEventListener("resize", function () { clearTimeout(t); t = setTimeout(function () { build(); wake(); }, 200); });
    build();
    if (!size) return;
    box.appendChild(cv);
    box.classList.add("live"); root.classList.add("fx-dust");
    wake();
  }

  /* ---- Theme pills + product card ---- */
  function initPills(list) {
    var pills = doc.querySelector(".pills"), card = $(".theme-card"), items = list.querySelectorAll(".acc-i");
    if (!pills || !card) return;
    pills.hidden = false; card.hidden = false;
    function sync() {
      var on = list.querySelector(".acc-i.open:not([hidden])") || list.querySelector(".acc-i:not([hidden])");
      if (!on) return;
      var name = on.querySelector(".acc-h b").textContent, dots = on.getAttribute("data-dots").split(","), h = "";
      for (var i = 0; i < dots.length; i++) h += '<i style="background:' + dots[i] + '"></i>';
      card.firstChild.textContent = name;
      card.lastChild.innerHTML = h;
    }
    var mo = new MutationObserver(sync);
    for (var i = 0; i < items.length; i++) mo.observe(items[i], { attributes: true, attributeFilter: ["class"] });
    pills.addEventListener("click", function (e) {
      var b = e.target.closest ? e.target.closest(".pill") : null;
      if (!b) return;
      var bs = pills.querySelectorAll(".pill"), f = b.getAttribute("data-f");
      for (var k = 0; k < bs.length; k++) { var on = bs[k] === b; bs[k].classList.toggle("on", on); bs[k].setAttribute("aria-pressed", on ? "true" : "false"); }
      function apply() {
        var first = null;
        for (var j = 0; j < items.length; j++) {
          var show = !f || items[j].getAttribute("data-g") === f;
          items[j].hidden = !show;
          if (show && !first) first = items[j];
        }
        var cur = list.querySelector(".acc-i.open:not([hidden])");
        if (!cur && first) { var bb = first.querySelector(".acc-b"); first.classList.add("open"); for (var m = 0; m < items.length; m++) if (items[m] !== first) items[m].classList.remove("open"); bb.setAttribute("aria-expanded", "true"); }
        sync();
      }
      if (reduce) { apply(); return; }
      list.classList.add("swap");
      setTimeout(function () { apply(); list.classList.remove("swap"); }, 200);
    });
    sync();
  }

  /* ---- Staggered fade-up ---- */
  function initStagger() {
    if (reduce || !hasIO) return;
    var els = doc.querySelectorAll("[data-stag]");
    if (!els.length) return;
    root.classList.add("st");
    var io = new IntersectionObserver(function (en) {
      for (var i = 0; i < en.length; i++) if (en[i].isIntersecting) { en[i].target.classList.add("in"); io.unobserve(en[i].target); }
    }, { rootMargin: "0px 0px -8% 0px", threshold: 0.12 });
    for (var i = 0; i < els.length; i++) {
      var kids = els[i].children;
      for (var k = 0; k < kids.length; k++) kids[k].style.setProperty("--i", k);
      io.observe(els[i]);
    }
  }

  /* ---- First-visit counter: 024, then gone in under a second ---- */
  function initLoader() {
    if (reduce) return;
    try { if (localStorage.getItem("o24-seen")) return; localStorage.setItem("o24-seen", "1"); } catch (x) { return; }
    var el = doc.createElement("div");
    el.className = "o24-load"; el.setAttribute("aria-hidden", "true");
    el.innerHTML = "<div><span>000</span><small></small></div>";
    doc.body.appendChild(el);
    var n = $("span", el), lab = $("small", el), t0 = performance.now(), D = 650;
    (function tick(now) {
      var p = clamp((now - t0) / D, 0, 1), v = Math.round(24 * (1 - Math.pow(1 - p, 3)));
      n.textContent = (v < 10 ? "00" : "0") + v;
      if (p < 1) return requestAnimationFrame(tick);
      lab.textContent = "ready";
      setTimeout(function () { el.classList.add("out"); setTimeout(function () { el.remove(); }, 320); }, 180);
    })(t0);
  }

  function init() {
    initLoader();
    root.classList.add("fx");
    var e;
    if ((e = $("[data-ba]"))) initBA(e);
    if ((e = $("[data-explode]"))) initExplode(e);
    if ((e = $(".acc"))) { initAcc(e); initPills(e); }
    initStagger();
    if ((e = $("[data-dust]"))) initDust(e);
  }
  if (doc.readyState === "loading") doc.addEventListener("DOMContentLoaded", init); else init();
})();
