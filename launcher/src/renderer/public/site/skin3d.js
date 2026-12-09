/* Скопировано с сайта arbuzikland.fun (репозиторий arbuzikland-website, site/js/skin3d.js).
   Изменения для лаунчера помечены «ЛАУНЧЕР:». Обновляя файл с сайта, перенесите эти правки. */
/* =====================================================================
   ARBUZIK LAND — 3D-СКИН ИГРОКА (three.js + общий движок voxel.js)
   ---------------------------------------------------------------------
   • Модель — точно по модели игрока Minecraft: голова 8×8×8, тело
     8×12×4, руки 4×12×4 (3×12×4 у «тонкой» модели), ноги 4×12×4;
     внешний слой: голова +0,5 px, тело/руки/ноги +0,25 px на сторону.
     Скин 64×64 (оба слоя) ложится один-в-один, старые 64×32 тоже.
   • Источник скина: GET /api/skin?nick=… (бэкенд берёт его у Mojang,
     SkinsRestorer или скин-системы лаунчера и отдаёт со своего домена).
     В демо-режиме или если скин не найден — встроенный скин сервера.
   • Предмет в руке выбирается сам — по тому, в чём игрок сильнее всего
     по статистике (сражения → меч, добыча → кирка, ферма → мотыга,
     рыбалка → удочка, стройка → блок арбуза, путешествия → компас).
     Предметы 16×16, выдавлены в объём на 1 пиксель, держатся как в игре.
   • Свет — как от уличного фонаря ночью: тёплый прожектор сверху с
     видимым конусом, снег в луче, пятно света на снегу, мягкие тени.
   • Поворот — перетаскиванием (с инерцией), голова следит за курсором.
   ===================================================================== */
"use strict";

(function () {
  const T = window.THREE, V = window.VOX;
  if (!T || !V) return;
  // ЛАУНЧЕР: «меньше движения» — из настроек лаунчера (window.AL), а не из Windows.
  const rq = { get matches() { return !!(window.AL && window.AL.prefersReduced()); } };

  /* ================= СЦЕНА ================= */
  function mount(host, opts) {
    const canvas = document.createElement("canvas");
    canvas.className = "skin-canvas";
    host.prepend(canvas);
    const renderer = new T.WebGLRenderer({ canvas, antialias: true, alpha: true });
    renderer.outputColorSpace = T.SRGBColorSpace;
    renderer.shadowMap.enabled = true; renderer.shadowMap.type = T.PCFSoftShadowMap;
    renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));
    const scene = new T.Scene();
    scene.fog = new T.Fog(0x05070f, 60, 140);
    const cam = new T.PerspectiveCamera(32, 1, 1, 300);
    cam.position.set(0, 17, 82);

    // пол: утоптанный снег
    const floor = new T.Mesh(new T.CircleGeometry(80, 48), new T.MeshStandardMaterial({ color: 0xc9d2e6, roughness: 1 }));
    floor.rotation.x = -Math.PI / 2; floor.receiveShadow = true; scene.add(floor);
    // свет: тёплый прожектор-фонарь сверху, слабая луна сзади, почти без заполняющего
    scene.add(new T.HemisphereLight(0x2a3a6a, 0x05060c, .6));
    const spot = new T.SpotLight(0xffc27a, 2600, 0, .42, .55, 1.6);
    spot.position.set(-6, 64, 26); spot.target.position.set(0, 0, 0);
    spot.castShadow = true; spot.shadow.mapSize.set(1024, 1024); spot.shadow.bias = -.0004; spot.shadow.radius = 4;
    scene.add(spot, spot.target);
    const rim = new T.DirectionalLight(0x6f8cff, .35); rim.position.set(20, 30, -40); scene.add(rim);

    // видимый конус света
    const coneH = 70;
    const cone = new T.Mesh(new T.ConeGeometry(coneH * Math.tan(.42) * 1.05, coneH, 48, 1, true), new T.ShaderMaterial({
      transparent: true, depthWrite: false, blending: T.AdditiveBlending, side: T.DoubleSide,
      uniforms: { uTime: { value: 0 } },
      vertexShader: `varying float vY; varying vec3 vN; varying vec3 vV; void main(){ vY = uv.y; vec4 mv = modelViewMatrix*vec4(position,1.0); vN = normalize(normalMatrix*normal); vV = normalize(-mv.xyz); gl_Position = projectionMatrix*mv; }`,
      fragmentShader: `uniform float uTime; varying float vY; varying vec3 vN; varying vec3 vV;
        void main(){ float edge = pow(1.0 - abs(dot(vN, vV)), 1.6); float fall = smoothstep(0.0, 0.85, vY) * 0.9 + 0.1;
          float a = (1.0 - edge) * fall * 0.26 * (0.92 + 0.08*sin(uTime*1.3));
          gl_FragColor = vec4(vec3(1.0,0.78,0.46)*a, a); }`
    }));
    cone.position.copy(spot.position).add(new T.Vector3(0, 0, 0));
    cone.lookAt(spot.target.position); cone.rotateX(Math.PI / 2);
    cone.translateY(-coneH / 2);
    scene.add(cone);
    // лампа-источник: маленькое тёплое пятно у вершины конуса (сам столб не рисуем)
    const lamp = new T.Mesh(new T.SphereGeometry(1.1, 16, 8), new T.MeshBasicMaterial({ color: 0xfff0d0 }));
    lamp.position.copy(spot.position); scene.add(lamp);

    // снег в луче
    const N = 420, p = new Float32Array(N * 3), sp = new Float32Array(N);
    for (let i = 0; i < N; i++) { p[i * 3] = (Math.random() - .5) * 60; p[i * 3 + 1] = Math.random() * 60; p[i * 3 + 2] = (Math.random() - .5) * 40; sp[i] = 2 + Math.random() * 4; }
    const sg = new T.BufferGeometry(); sg.setAttribute("position", new T.BufferAttribute(p, 3)); sg.setAttribute("aSp", new T.BufferAttribute(sp, 1));
    const snowU = { uTime: { value: 0 }, uLamp: { value: spot.position }, uPR: { value: renderer.getPixelRatio() } };
    const snow = new T.Points(sg, new T.ShaderMaterial({
      transparent: true, depthWrite: false, blending: T.AdditiveBlending, uniforms: snowU,
      vertexShader: `attribute float aSp; uniform float uTime; uniform vec3 uLamp; uniform float uPR; varying float vL;
        void main(){ vec3 q = position; q.y = mod(position.y - uTime*aSp, 60.0); q.x += sin(uTime*0.6 + position.z)*1.5;
          // яркость: внутри конуса снежинки светятся
          vec3 d = q - uLamp; vec3 axis = normalize(vec3(6.0,-64.0,-26.0)); float c = dot(normalize(d), axis);
          vL = smoothstep(0.88, 0.97, c) * 0.9 + 0.12;
          vec4 mv = modelViewMatrix*vec4(q,1.0); gl_PointSize = uPR * (1.0 + aSp*0.25) * (90.0 / -mv.z); gl_Position = projectionMatrix*mv; }`,
      fragmentShader: `varying float vL; void main(){ float d = length(gl_PointCoord-0.5); float a = smoothstep(0.5,0.1,d)*vL; gl_FragColor = vec4(vec3(1.0,0.9,0.75)*a, a); }`
    }));
    scene.add(snow);

    /* ---------- Модель ---------- */
    const skinCanvas = V.defaultSkin(opts.nick);
    const inner = [], outer = [];
    const player = V.human(skinCanvas, (tex, isOuter) => {
      const m = isOuter
        ? new T.MeshStandardMaterial({ map: tex, roughness: .9, alphaTest: .5, side: T.DoubleSide })
        : new T.MeshStandardMaterial({ map: tex, roughness: .9 });
      (isOuter ? outer : inner).push(m);
      return m;
    }, { srgb: true, slim: !!opts.slim });
    player.traverse((o) => { if (o.isMesh) { o.castShadow = true; } });
    scene.add(player);
    const { head, body, armR, armL, legR, legL } = player.userData;
    const tex = player.userData.tex;

    // предмет в руке: материалы под освещение этой сцены
    const melonTex = new T.CanvasTexture(V.texCanvas("melon"));
    melonTex.magFilter = T.NearestFilter; melonTex.minFilter = T.NearestFilter; melonTex.colorSpace = T.SRGBColorSpace;
    melonTex.wrapS = melonTex.wrapT = T.RepeatWrapping;
    const HELD = {
      item: new T.MeshStandardMaterial({ vertexColors: true, roughness: .55, metalness: .08 }),
      block: new T.MeshStandardMaterial({ map: melonTex, roughness: .8 })
    };
    function setItem(name) {
      const h = V.holdItem(player, name, HELD, { geo: { linear: true } });
      if (h) h.traverse((o) => { if (o.isMesh) o.castShadow = true; });
    }
    setItem(opts.item || "sword");

    // скин с сервера (если есть)
    // ЛАУНЧЕР: скин приходит data:-URL из main-процесса (рендерер сам в сеть не ходит), грузим через <img>.
    if (opts.skinUrl) {
      new Promise((res, rej) => { const im = new Image(); im.onload = () => res(im); im.onerror = rej; im.src = opts.skinUrl; }).then((img) => {
        const c = document.createElement("canvas"); c.width = 64; c.height = 64;
        const g = c.getContext("2d");
        if (img.height === 32) { // старый формат 64×32: зеркалим левую руку и ногу
          g.drawImage(img, 0, 0);
          g.save(); g.scale(-1, 1); g.drawImage(c, 0, 16, 16, 16, -32, 48, 16, 16); g.drawImage(c, 40, 16, 16, 16, -48, 48, 16, 16); g.restore();
        } else g.drawImage(img, 0, 0, 64, 64);
        tex.image = c; tex.needsUpdate = true;
      }).catch(() => { /* остаётся встроенный скин */ });
    }

    /* ---------- Взаимодействие ---------- */
    let rotY = .68, vel = 0, drag = false, lastX = 0, idleAt = 0, mx = 0, my = 0, swap = 0;
    host.addEventListener("pointerdown", (e) => { drag = true; lastX = e.clientX; vel = 0; host.setPointerCapture(e.pointerId); host.classList.add("grab"); });
    host.addEventListener("pointermove", (e) => {
      const r = host.getBoundingClientRect(); mx = (e.clientX - r.left) / r.width - .5; my = (e.clientY - r.top) / r.height - .5;
      if (!drag) return;
      const dx = e.clientX - lastX; lastX = e.clientX; rotY += dx * .012; vel = dx * .7;
    });
    const up = () => { drag = false; idleAt = performance.now() + 2500; host.classList.remove("grab"); };
    host.addEventListener("pointerup", up); host.addEventListener("pointercancel", up); host.addEventListener("pointerleave", () => { mx = my = 0; });
    host.tabIndex = 0;
    host.addEventListener("keydown", (e) => { if (e.key === "ArrowLeft") rotY -= .3; if (e.key === "ArrowRight") rotY += .3; idleAt = performance.now() + 2500; });

    function resize() {
      const r = host.getBoundingClientRect();
      renderer.setSize(r.width, r.height, false);
      cam.aspect = r.width / r.height; cam.updateProjectionMatrix();
      cam.lookAt(0, 14, 0);
    }
    resize(); window.addEventListener("resize", resize);
    const ro = new ResizeObserver(resize); ro.observe(host); // ЛАУНЧЕР

    let raf = 0, last = performance.now(), running = false;
    const t0 = performance.now();
    function frame(now) {
      const dt = Math.min(.05, (now - last) / 1000); last = now;
      const t = (now - t0) / 1000;
      if (!drag) { rotY += vel * dt * .02; vel *= Math.pow(.04, dt); if (Math.abs(vel) < .5 && now > idleAt) rotY += Math.sin(t * .35) * .0025; }
      player.rotation.y = rotY;
      // дыхание, руки, взгляд за курсором
      // дыхание, как в игре: лёгкое покачивание рук; рука с предметом чуть вперёд
      body.position.y = 24;
      head.rotation.y += ((mx * 1.1) - head.rotation.y) * Math.min(1, dt * 6);
      head.rotation.x += ((my * .6) - head.rotation.x) * Math.min(1, dt * 6);
      const bobZ = Math.cos(t * 1.8) * .05 + .05, bobX = Math.sin(t * 1.34) * .05;
      armL.rotation.x = -bobX; armL.rotation.z = -bobZ;
      armR.rotation.x = bobX - Math.PI / 10 - Math.sin(Math.min(1, swap) * Math.PI) * 1.1;
      armR.rotation.z = bobZ;
      if (swap > 0) swap = Math.max(0, swap - dt * 2.2);
      snowU.uTime.value = t; cone.material.uniforms.uTime.value = t;
      spot.intensity = 2600 * (.96 + .04 * Math.sin(t * 7) * Math.sin(t * 3.1));
      renderer.render(scene, cam);
      if (running) raf = requestAnimationFrame(frame);
    }
    function start() { if (running) return; running = true; last = performance.now(); raf = requestAnimationFrame(frame); }
    function stop() { running = false; cancelAnimationFrame(raf); }
    document.addEventListener("visibilitychange", () => (document.hidden ? stop() : start()));
    start();

    return {
      setItem(name) { swap = 1; setTimeout(() => setItem(name), 220); if (!running) setTimeout(() => frame(performance.now()), 240); },
      pause: stop, resume: start,
      destroy() { stop(); ro.disconnect(); window.removeEventListener("resize", resize); renderer.dispose(); renderer.forceContextLoss(); canvas.remove(); }
    };
  }

  window.SKIN3D = Object.freeze({ mount, ITEMS: V.ITEMS, itemCanvas: V.itemCanvas });
})();
