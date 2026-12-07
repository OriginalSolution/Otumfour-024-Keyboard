/* Progressive enhancement: scroll reveals, Adinkra draw, a small Twi typeline.
   Without this file, or when the reader prefers less motion, everything is already visible. */
(function () {
  var reduce = window.matchMedia("(prefers-reduced-motion: reduce)");
  var typer = document.querySelector(".typer");

  function showTyper(done) {
    if (!typer) return;
    typer.textContent = done ? "Me pa wo kyɛw" : "Me pa wo kyew";
  }

  function typeLine() {
    if (!typer || reduce.matches) { showTyper(true); return; }
    var a = "Me pa wo kyew";
    var b = "Me pa wo kyɛw";
    var i = 0, phase = "type";
    typer.textContent = "";
    function tick() {
      if (reduce.matches) { showTyper(true); return; }
      if (phase === "type") {
        i += 1;
        typer.textContent = a.slice(0, i);
        if (i >= a.length) { phase = "fix"; setTimeout(tick, 700); return; }
        setTimeout(tick, 90);
      } else if (phase === "fix") {
        typer.textContent = b;
        phase = "hold";
        setTimeout(tick, 1800);
      } else {
        i = 0; phase = "type"; typer.textContent = "";
        setTimeout(tick, 400);
      }
    }
    tick();
  }

  function reveal() {
    var nodes = document.querySelectorAll(".reveal");
    if (!nodes.length) return;
    if (reduce.matches || !("IntersectionObserver" in window)) {
      for (var i = 0; i < nodes.length; i++) nodes[i].classList.add("in");
      return;
    }
    document.documentElement.classList.add("js");
    var io = new IntersectionObserver(function (entries) {
      for (var i = 0; i < entries.length; i++) {
        if (!entries[i].isIntersecting) continue;
        entries[i].target.classList.add("in");
        io.unobserve(entries[i].target);
      }
    }, { rootMargin: "0px 0px -10% 0px", threshold: 0.08 });
    for (var j = 0; j < nodes.length; j++) io.observe(nodes[j]);
  }

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", function () { reveal(); typeLine(); });
  } else {
    reveal(); typeLine();
  }
  if (reduce.addEventListener) {
    reduce.addEventListener("change", function () {
      if (reduce.matches) {
        document.documentElement.classList.remove("js");
        var nodes = document.querySelectorAll(".reveal");
        for (var i = 0; i < nodes.length; i++) nodes[i].classList.add("in");
        showTyper(true);
      }
    });
  }
})();
