/* Скопировано с сайта arbuzikland.fun (репозиторий arbuzikland-website, site/js/features.js).
   Изменения для лаунчера помечены «ЛАУНЧЕР:». Обновляя файл с сайта, перенесите эти правки. */
/* =====================================================================
   ARBUZIK LAND — ВИТРИНА ФИШЕК: живые воксельные диорамы (WebGL)
   ---------------------------------------------------------------------
   Каждая фишка — маленький кусочек мира на текстурах 16×16 (общий
   движок voxel.js): игроки в полный рост с предметами в руках,
   частицы, свет фонарей. В каждой сцене виден сам процесс: арбузы
   растут и ломаются на дольки, поплавок дёргается и рыба летит в руки,
   грифер отскакивает от привата, читер попадает в клетку…
   Подписи над головами — обычный текст в DOM (чёткий на любом экране).
   Рендер — только пока витрина на экране; 60 кадров/с.
   ===================================================================== */
"use strict";

// ЛАУНЧЕР: не самозапуск по #showcase, а функция монтирования — React зовёт её для своей разметки.
window.AL_mountShowcase = function (root) {
  if (!root || !window.THREE || !window.VOX) return null;
  const T = window.THREE, V = window.VOX, ID = V.ID;
  const { el, prefersReduced } = window.AL;
  const canvas = root.querySelector("canvas");
  const stage = root.querySelector(".sc-stage");
  const list = root.querySelector(".sc-list");
  const cap = root.querySelector(".sc-cap");
  const capT = cap.querySelector("h3"), capP = cap.querySelector("p"), capTag = cap.querySelector(".tag");
  const bar = root.querySelector(".sc-progress i");
  const labelsBox = el("div", { class: "sc-labels", "aria-hidden": "true" });
  stage.append(labelsBox);

  let renderer;
  try { renderer = new T.WebGLRenderer({ canvas, antialias: true, alpha: true, powerPreference: "high-performance" }); }
  catch (e) { stage.classList.add("no-webgl"); return; }
  renderer.outputColorSpace = T.LinearSRGBColorSpace;
  renderer.setClearColor(0x000000, 0);

  /* ---------- Общие ресурсы ---------- */
  const U = V.lightUniforms({ amb: [0.46, 0.5, 0.72], moon: [0.5, 0.52, 0.62], fogD: 0 });
  const blockMat = V.blockMaterial(U);
  const itemMat = V.entityMaterial(U, null, { vcol: true });
  const HELD = { item: itemMat, block: blockMat };
  const skinMats = new Map();
  const skinMat = (tex, outer) => V.entityMaterial(U, tex, { double: outer });
  const camera = new T.OrthographicCamera(-10, 10, 6, -6, -100, 200);
  const PX = 1 / 16, HS = PX * .94;            // 1 пиксель модели; игрок = 1.88 блока
  const clamp01 = (x) => Math.max(0, Math.min(1, x));
  const seg = (u, a, b) => clamp01((u - a) / (b - a));
  const eo = (x) => 1 - Math.pow(1 - clamp01(x), 3);
  const eio = (x) => { x = clamp01(x); return x < .5 ? 4 * x * x * x : 1 - Math.pow(-2 * x + 2, 3) / 2; };
  const back = (x) => { x = clamp01(x); const c = 1.7; return 1 + (c + 1) * Math.pow(x - 1, 3) + c * Math.pow(x - 1, 2); };
  const lerp = (a, b, k) => a + (b - a) * k;

  /* мягкая тень под персонажем */
  const blobTex = (() => {
    const c = document.createElement("canvas"); c.width = c.height = 64;
    const g = c.getContext("2d"), r = g.createRadialGradient(32, 32, 4, 32, 32, 30);
    r.addColorStop(0, "rgba(0,0,0,.55)"); r.addColorStop(1, "rgba(0,0,0,0)");
    g.fillStyle = r; g.fillRect(0, 0, 64, 64);
    const t = new T.CanvasTexture(c); return t;
  })();
  const blobMat = new T.MeshBasicMaterial({ map: blobTex, transparent: true, depthWrite: false });
  const blobGeo = new T.PlaneGeometry(1, 1).rotateX(-Math.PI / 2);

  /* ---------- Частицы (кубики, как в игре) ---------- */
  const PMAX = 500;
  const pMesh = new T.InstancedMesh(new T.BoxGeometry(1, 1, 1), new T.MeshBasicMaterial({ color: 0xffffff }), PMAX);
  pMesh.instanceColor = new T.InstancedBufferAttribute(new Float32Array(PMAX * 3), 3);
  pMesh.frustumCulled = false;
  const parts = [];
  const m4 = new T.Matrix4(), q = new T.Quaternion(), e3 = new T.Euler(), v3 = new T.Vector3(), s3 = new T.Vector3();
  const hexRGB = (h) => [parseInt(h.slice(1, 3), 16) / 255, parseInt(h.slice(3, 5), 16) / 255, parseInt(h.slice(5, 7), 16) / 255];
  function burst(p, cols, n, o) {
    o = o || {};
    for (let i = 0; i < n && parts.length < PMAX; i++) {
      const a = Math.random() * Math.PI * 2, sp = (o.speed || 2.4) * (.4 + Math.random() * .8), up = (o.up === undefined ? 2.6 : o.up) * (.5 + Math.random() * .8);
      parts.push({
        x: p.x + (Math.random() - .5) * (o.spread || .5), y: p.y + (Math.random() - .5) * (o.spread || .5), z: p.z + (Math.random() - .5) * (o.spread || .5),
        vx: Math.cos(a) * sp, vy: up, vz: Math.sin(a) * sp, g: o.g === undefined ? 9 : o.g, life: 0, max: (o.life || .9) * (.7 + Math.random() * .6),
        s: (o.size || 2.2) * PX * (.7 + Math.random() * .6), c: hexRGB(cols[i % cols.length]), rx: Math.random() * 6, spin: (Math.random() - .5) * 10, drag: o.drag || 0, glow: !!o.glow
      });
    }
  }
  function stepParts(dt) {
    let n = 0;
    for (let i = parts.length - 1; i >= 0; i--) {
      const p = parts[i];
      p.life += dt;
      if (p.life >= p.max) { parts.splice(i, 1); continue; }
      p.vy -= p.g * dt; const d = 1 - p.drag * dt; p.vx *= d; p.vz *= d; p.vy *= p.drag ? d : 1;
      p.x += p.vx * dt; p.y += p.vy * dt; p.z += p.vz * dt;
      if (p.floor !== undefined && p.y < p.floor) { p.y = p.floor; p.vy *= -.3; p.vx *= .6; p.vz *= .6; }
      p.rx += p.spin * dt;
    }
    for (const p of parts) {
      const k = 1 - Math.pow(p.life / p.max, 3);
      e3.set(p.rx, p.rx * .7, 0); q.setFromEuler(e3);
      m4.compose(v3.set(p.x, p.y, p.z), q, s3.setScalar(p.s * k));
      pMesh.setMatrixAt(n, m4);
      const b = p.glow ? 1.25 : 1;
      pMesh.instanceColor.setXYZ(n, p.c[0] * b, p.c[1] * b, p.c[2] * b);
      n++;
    }
    pMesh.count = n;
    pMesh.instanceMatrix.needsUpdate = true; pMesh.instanceColor.needsUpdate = true;
  }

  /* ---------- Снег над сценой ---------- */
  const snowPts = (() => {
    const n = 160, b = new Float32Array(n * 3), sp = new Float32Array(n);
    for (let i = 0; i < n; i++) { b[i * 3] = Math.random() * 18 - 9; b[i * 3 + 1] = Math.random() * 12; b[i * 3 + 2] = Math.random() * 18 - 9; sp[i] = .6 + Math.random() * .9; }
    const g = new T.BufferGeometry();
    g.setAttribute("position", new T.BufferAttribute(b, 3)); g.setAttribute("aSp", new T.BufferAttribute(sp, 1));
    const m = new T.ShaderMaterial({
      transparent: true, depthWrite: false, uniforms: { uTime: U.uTime, uPR: { value: 1 } },
      vertexShader: `attribute float aSp; uniform float uTime; uniform float uPR;
        void main(){ vec3 p = position; p.y = mod(p.y - uTime*aSp, 12.0) - 1.0; p.x += sin(uTime*0.8 + position.z)*0.3; gl_PointSize = (1.4 + aSp*1.1) * uPR; gl_Position = projectionMatrix * viewMatrix * vec4(p,1.0); }`,
      fragmentShader: `void main(){ vec2 d = abs(gl_PointCoord-0.5); if (max(d.x,d.y) > 0.4) discard; gl_FragColor = vec4(0.92,0.95,1.0,0.8); }`
    });
    const p = new T.Points(g, m); p.frustumCulled = false; return p;
  })();

  /* ---------- Подписи ---------- */
  function label(text, cls) {
    const e = el("div", { class: "sc-label " + (cls || ""), text });
    return { el: e, pos: new T.Vector3(), a: 0, set(t) { if (e.textContent !== t) e.textContent = t; } };
  }

  /* ---------- Конструктор сцены ---------- */
  function Kit(sx, sz, sy) {
    sy = sy || 10;
    const g = new T.Group(), vox = new Uint8Array(sx * sy * sz), props = [], lights = [], labels = [], humans = [];
    const ox = -sx / 2, oz = -sz / 2;
    const I = (x, y, z) => x + z * sx + y * sx * sz;
    const k = {
      g, sx, sz, lights, labels, humans,
      set(x, y, z, id) { if (x >= 0 && z >= 0 && y >= 0 && x < sx && z < sz && y < sy) vox[I(x, y, z)] = id; },
      get(x, y, z) { return (x >= 0 && z >= 0 && y >= 0 && x < sx && z < sz && y < sy) ? vox[I(x, y, z)] : 0; },
      fill(x0, y0, z0, x1, y1, z1, id) { for (let y = y0; y <= y1; y++) for (let z = z0; z <= z1; z++) for (let x = x0; x <= x1; x++) k.set(x, y, z, id); },
      /** земля: земля + снег сверху (снег с «бахромой» по краям, как в игре) */
      ground(h, id) { k.fill(0, 0, 0, sx - 1, h - 1, sz - 1, ID.DIRT); k.fill(0, h - 1, 0, sx - 1, h - 1, sz - 1, id || ID.SNOW); },
      prop(o) { props.push(Object.assign({}, o, { x: o.x + ox, z: o.z + oz })); },
      /** сетка → мир (центр клетки по умолчанию) */
      at(x, y, z, c) { const d = c === false ? 0 : .5; return new T.Vector3(x + ox + d, y, z + oz + d); },
      light(x, y, z, r, col, kind) { const l = { p: k.at(x, y, z), r, col, kind: kind || "lamp", seed: Math.random() * 10 }; lights.push(l); return l; },
      label(text, cls) { const l = label(text, cls); labels.push(l); return l; },
      lantern(x, z, y, post) {
        const P = PX;
        if (post) k.prop({ x: x + 6 * P, y, z: z + 6 * P, w: 4 * P, h: post, d: 4 * P, s: "planks_dark" });
        const ly = y + (post || 0);
        k.prop({ x: x + 5 * P, y: ly, z: z + 5 * P, w: 6 * P, h: 7 * P, d: 6 * P, s: "lantern", t: "lantern", fit: true, e: 1 });
        k.prop({ x: x + 6 * P, y: ly + 7 * P, z: z + 6 * P, w: 4 * P, h: 2 * P, d: 4 * P, s: "cobble", k: .55 });
        k.prop({ x: x + 6 * P, y: ly + 9 * P, z: z + 6 * P, w: 4 * P, h: 1.2 * P, d: 4 * P, s: "snow_top", t: "snow_top" });
        return k.light(x, ly + .3, z, 6.5, [1.0, 0.62, 0.3], "lamp");
      },
      fence(x0, z0, x1, z1, y) {
        const P = PX, n = Math.max(Math.abs(x1 - x0), Math.abs(z1 - z0)), dx = Math.sign(x1 - x0), dz = Math.sign(z1 - z0);
        for (let i = 0; i <= n; i++) {
          const x = x0 + dx * i, z = z0 + dz * i;
          k.prop({ x: x + 6 * P, y, z: z + 6 * P, w: 4 * P, h: 1, d: 4 * P, s: "planks" });
          k.prop({ x: x + 6 * P, y: y + 1, z: z + 6 * P, w: 4 * P, h: 1.5 * P, d: 4 * P, s: "snow_top", t: "snow_top" });
          if (i < n) for (const ry of [6, 12]) {
            if (dx) k.prop({ x: x + 10 * P, y: y + ry * P, z: z + 7 * P, w: 12 * P, h: 3 * P, d: 2 * P, s: "planks" });
            else k.prop({ x: x + 7 * P, y: y + ry * P, z: z + 10 * P, w: 2 * P, h: 3 * P, d: 12 * P, s: "planks" });
          }
        }
      },
      spruce(x, z, y, h) {
        for (let i = 0; i < h; i++) k.set(x, y + i, z, ID.LOG);
        [2, 1, 2, 1, 1, 0].forEach((r, j) => {
          const yy = y + h - 3 + j;
          for (let ax = -r; ax <= r; ax++) for (let az = -r; az <= r; az++) if (ax * ax + az * az <= r * r + .5 && !(r > 1 && Math.abs(ax) === r && Math.abs(az) === r) && !k.get(x + ax, yy, z + az)) k.set(x + ax, yy, z + az, ID.LEAF);
        });
      },
      /** игрок: ник → свой скин; предмет в руке */
      human(nick, skin, item) {
        const h = V.human(V.defaultSkin(nick, skin), skinMat, skin && skin.slim ? { slim: true } : {});
        const w = new T.Group(); w.add(h); h.scale.setScalar(HS);
        const blob = new T.Mesh(blobGeo, blobMat); blob.scale.setScalar(.95); blob.position.y = .02; w.add(blob);
        if (item) V.holdItem(h, item, HELD);
        w.userData = { h, blob, walk: 0 };
        g.add(w); humans.push(w);
        return w;
      },
      block(id, scale) { const m = new T.Mesh(V.blockGeometry(id), blockMat); if (scale) m.scale.setScalar(scale); g.add(m); return m; },
      item(name, o) { const m = new T.Mesh(V.itemGeometry(name, o), itemMat); m.scale.setScalar(PX * ((o && o.s) || .9)); g.add(m); return m; },
      done() {
        lastKit = k;
        const gb = V.GeoBuilder();
        V.meshGrid({ sx, sy, sz, ox, oy: 0, oz, get: k.get, builder: gb, bottom: false });
        V.propsGeometry(props, gb);
        g.add(new T.Mesh(gb.build(), blockMat));
        return k;
      }
    };
    return k;
  }
  /* поза игрока: шаг, взмах рукой, голова */
  function pose(w, o) {
    const h = w.userData.h.userData;
    const ph = o.walk || 0, amp = o.amp === undefined ? (o.walk ? .7 : 0) : o.amp;
    const s = Math.sin(ph) * amp;
    h.legR.rotation.x = o.sit ? -1.45 : s; h.legL.rotation.x = o.sit ? -1.45 : -s;
    h.legR.rotation.y = o.sit ? .12 : 0; h.legL.rotation.y = o.sit ? -.12 : 0;
    h.armL.rotation.x = (o.armL !== undefined ? o.armL : s * .9);
    h.armL.rotation.z = o.armLz || 0;
    // правая рука держит предмет: чуть вперёд + взмах (как удар в игре)
    let ar = (o.armR !== undefined ? o.armR : -s * .9 - (h.armR.userData.held ? .32 : 0));
    let az = o.armRz || 0;
    if (o.swing !== undefined && o.swing > 0 && o.swing < 1) { const k = Math.sin(o.swing * Math.PI); ar += -1.3 * k; az += .35 * Math.sin(o.swing * Math.PI * 2) * .5; }
    h.armR.rotation.x = ar; h.armR.rotation.z = az;
    h.head.rotation.y = o.yaw || 0; h.head.rotation.x = o.pitch || 0;
    h.body.rotation.y = 0;
    const bob = o.walk ? Math.abs(Math.cos(ph)) * .06 : 0;
    w.userData.h.position.y = (o.sit ? -.62 : 0) + bob + (o.hop || 0);
    w.userData.blob.visible = !o.sit;
  }
  const face = (w, x, z) => { w.rotation.y = Math.atan2(x - w.position.x, z - w.position.z); };
  /* дуга полёта предмета из a в b, k∈[0..1] */
  const arc = (a, b, k, hgt, out) => out.set(lerp(a.x, b.x, k), lerp(a.y, b.y, k) + Math.sin(k * Math.PI) * hgt, lerp(a.z, b.z, k));

  /* ================= СЦЕНЫ ================= */
  const SCENES = [
    /* ---------- 1. Ферма ---------- */
    {
      id: "farm", tag: "Ферма", title: "Арбузные грядки", P: 10, still: 6.2,
      text: "Сажай, поливай, собирай: арбузы растут по-настоящему, урожай сдаётся скупщику, а лучшие фермеры попадают в арбузный топ.",
      build() {
        const k = Kit(12, 10);
        k.ground(2);
        k.fill(2, 1, 2, 9, 1, 7, ID.FARM); k.fill(2, 1, 4, 9, 1, 5, ID.FARM);
        k.fill(3, 1, 5, 8, 1, 5, ID.WATER);
        k.fence(1, 0, 10, 0, 2); k.fence(10, 0, 10, 9, 2); k.fence(1, 9, 10, 9, 2);
        k.set(0, 2, 8, ID.CHEST); k.set(0, 2, 7, ID.BARREL); k.set(11, 2, 0, ID.HAY); k.set(11, 3, 0, ID.HAY); k.set(11, 2, 1, ID.HAY);
        k.set(0, 2, 9, ID.HAY);
        k.lantern(0, 0, 2, 2); k.lantern(11, 9, 2, 2); k.lantern(11, 5, 2, 2);
        k.spruce(0, 4, 2, 4);
        k.done();
        // стебли на z=3 и z=6, арбузы рядом (z=2 и z=7 — как в игре, на соседней клетке)
        const plots = [[3, 3, 2], [5, 3, 2], [7, 3, 2], [4, 6, 7], [6, 6, 7], [8, 6, 7]];
        const P = PX, stems = [], melons = [];
        plots.forEach(([x, z, mz], i) => {
          const stem = new T.Group(); stem.position.copy(k.at(x, 2, z));
          const st = new T.Mesh(V.propsGeometry([{ x: -1 * P, y: 0, z: -1 * P, w: 2 * P, h: 9 * P, d: 2 * P, s: "stem" }, { x: -3 * P, y: 7 * P, z: -1 * P, w: 6 * P, h: 1 * P, d: 2 * P, s: "stem" }, { x: -1 * P, y: 4 * P, z: -3 * P, w: 2 * P, h: 1 * P, d: 6 * P, s: "stem" }]), blockMat);
          stem.add(st); k.g.add(stem); stems.push(stem);
          const m = k.block(ID.MELON); m.position.copy(k.at(x, 2.5, mz)); melons.push({ m, base: m.position.clone(), i, z: mz });
        });
        const farmer = k.human("Arbuz_Max", { shirt: "#2f8a54", hair: "#7a3f1d" }, "hoe");
        const lb = k.label("", "gain");
        const drops = [0, 1, 2].map(() => k.item("slice", { s: .55 }));
        const tmp = new T.Vector3();
        return (t, dt) => {
          const u = t;
          // рост: стебель тянется, арбуз «наливается» с лёгкой отдачей
          stems.forEach((s, i) => { const g = eo(seg(u, .2 + i * .15, 1.2 + i * .15)); s.scale.set(1, Math.max(.05, g), 1); });
          melons.forEach((o, i) => {
            const grow = back(seg(u, 1.2 + i * .18, 2.0 + i * .18));
            const harvestAt = o.z === 2 ? 3.6 + (i % 3) * 1.85 : 99;
            const broken = u > harvestAt + .3;
            o.m.visible = !broken && grow > .01;
            o.m.scale.setScalar(Math.max(.01, grow * .98));
            o.m.position.y = o.base.y - .5 + grow * .49;
            if (u > harvestAt + .3 && !o.burst) { o.burst = 1; burst(o.base, ["#5fbf6e", "#2f8a54", "#ff5a6e", "#cfe8c4"], 26, { speed: 2.2, up: 3, size: 2.4, life: .8 }); parts.forEach((p) => (p.floor = 2.02)); }
            if (u < 1) o.burst = 0;
          });
          // фермер идёт вдоль ряда, у каждого арбуза — взмах
          const stops = [3, 5, 7];
          let x = 1.2, walk = 0, swing = -1, phase = u * 9;
          if (u < 3.2) { x = lerp(-.4, 2.6, eio(seg(u, 1.6, 3.2))); walk = u > 1.6 ? 1 : 0; }
          else {
            const s = Math.min(2, Math.floor((u - 3.2) / 1.85)), lt = (u - 3.2) - s * 1.85;
            const from = s === 0 ? 2.6 : stops[s - 1] - .4, to = stops[s] - .4;
            if (lt < .5 && s > 0) { x = lerp(from, to, eio(lt / .5)); walk = 1; } else x = to;
            if (lt >= .5 || s === 0) swing = seg(lt, s === 0 ? .1 : .55, s === 0 ? .5 : .95);
            if (u > 9.0) { x = lerp(stops[2] - .4, 11, eio(seg(u, 9, 10))); walk = 1; swing = -1; }
          }
          const fp = k.at(x, 2, 1.05);
          farmer.position.copy(fp);
          farmer.rotation.y = walk ? Math.PI / 2 : .12;
          pose(farmer, { walk: walk ? phase : 0, swing, pitch: walk ? 0 : .35 });
          // дольки летят к фермеру
          const hs = Math.floor((u - 3.5) / 1.85), ht = (u - 3.5) - hs * 1.85;
          drops.forEach((d, j) => {
            const on = hs >= 0 && hs < 3 && ht > .4 && ht < 1.3;
            d.visible = on;
            if (!on) return;
            const src = k.at(stops[hs], 2.3, 2), off = (j - 1) * .3;
            const pop = seg(ht, .4, .75), fly = seg(ht, .8, 1.25);
            tmp.set(src.x + off, src.y + .15 + Math.sin(pop * Math.PI) * .7 + Math.sin(u * 4 + j) * .05, src.z + (j - 1) * .2);
            d.position.copy(tmp).lerp(v3.copy(fp).setY(fp.y + 1), eio(fly));
            d.rotation.y = u * 3 + j; d.scale.setScalar(PX * .55 * (1 - fly * .6));
          });
          lb.pos.copy(k.at(Math.max(3, Math.min(7, x + .4)), 4.3, 1.05));
          lb.a = hs >= 0 && hs < 3 && ht > .9 && ht < 1.8 ? 1 : 0;
          lb.set("+3 дольки");
        };
      }
    },
    /* ---------- 2. Рыбалка ---------- */
    {
      id: "fishing", tag: "Новинка", title: "Кастомная рыбалка", P: 7.5, still: 5.3,
      text: "Свои виды рыб, редкие трофеи и удочки с улучшениями. Каждую неделю — турнир у озера: кто вытащит самую крупную рыбу.",
      build() {
        const k = Kit(13, 10);
        k.ground(2);
        k.fill(4, 1, 1, 12, 1, 8, ID.WATER); k.fill(4, 0, 1, 12, 0, 8, ID.DIRT);
        for (const [x, z] of [[4, 1], [5, 1], [4, 8], [12, 1], [12, 2], [11, 8], [12, 8], [12, 7], [4, 7]]) k.set(x, 1, z, ID.ICE);
        k.set(0, 2, 8, ID.BARREL); k.set(1, 2, 9, ID.BARREL); k.set(0, 2, 9, ID.CHEST);
        k.spruce(1, 1, 2, 4); k.spruce(0, 8, 2, 4);
        const P = PX;
        // мостки: полублоки досок на сваях
        for (let x = 2; x <= 8; x++) {
          k.prop({ x, y: 2, z: 4, w: 1, h: 6 * P, d: 2, s: "planks", t: "planks" });
          if (x % 3 === 2) for (const zz of [4, 5]) k.prop({ x: x + 6 * P, y: 1.2, z: zz + 6 * P + (zz === 5 ? 6 * P : -4 * P), w: 4 * P, h: .8, d: 4 * P, s: "log", t: "log_top", skip: [3] });
        }
        k.lantern(2, 4, 2.375, 1); k.lantern(2, 5, 2.375, 1);
        k.done();
        const fisher = k.human("RybakVasya", { shirt: "#3f6fb8", hair: "#3b2a1d" }, "rod");
        fisher.position.copy(k.at(7.7, 2.375, 4.95, false)); fisher.rotation.y = Math.PI / 2;
        const bob = new T.Mesh(V.propsGeometry([{ x: -1.5 * P, y: -1.5 * P, z: -1.5 * P, w: 3 * P, h: 2 * P, d: 3 * P, s: "redstone", e: 1 }, { x: -1.5 * P, y: .5 * P, z: -1.5 * P, w: 3 * P, h: 2 * P, d: 3 * P, s: "wool_white", e: 1 }, { x: -.5 * P, y: 2.5 * P, z: -.5 * P, w: 1 * P, h: 1.5 * P, d: 1 * P, s: "wool_white" }]), blockMat);
        k.g.add(bob);
        const lineGeo = new T.BufferGeometry(); lineGeo.setAttribute("position", new T.BufferAttribute(new Float32Array(20 * 3), 3));
        const line = new T.Line(lineGeo, new T.LineBasicMaterial({ color: 0xdde4f2, transparent: true, opacity: .85 })); line.frustumCulled = false;
        k.g.add(line);
        const FISH = [
          { n: "Арбузный карп", r: "обычная", pal: { o: "#ff8a5a", "#": "#6a2a1a" } },
          { n: "Ледяная щука", r: "редкая", pal: { o: "#8fd0ff", "#": "#1e4a7a" } },
          { n: "Золотой окунь", r: "эпическая", pal: { o: "#ffd36a", "#": "#8a5f14" } }
        ];
        const fishMeshes = FISH.map((f) => { const m = k.item("fish", { pal: f.pal, s: .9 }); m.visible = false; return m; });
        const lb = k.label("", "loot");
        const tip = new T.Vector3(), bp = new T.Vector3(), water = k.at(10.2, 2.02, 4.95, false), pos = lineGeo.attributes.position;
        const rodM = () => fisher.userData.h.userData.armR.userData.held.userData.mesh;
        let cycle = -1;
        return (t, dt, abs) => {
          const c = Math.floor(abs / 7.5) % 3, f = FISH[c];
          if (c !== cycle) { cycle = c; }
          const u = t;
          // заброс 0–1.0, ожидание, поклёвка 3.0–3.9, подсечка 3.9–4.6, рыба летит 4.6–5.6, подпись
          const cast = seg(u, .15, .75), bite = u > 3 && u < 3.9, reel = seg(u, 3.9, 4.5), fly = seg(u, 4.4, 5.4);
          let arm = -.4;
          if (u < .75) arm = -.4 - Math.sin(seg(u, 0, .75) * Math.PI) * 1.4 + (u < .3 ? -.9 * seg(u, 0, .3) : 0);
          if (u > 3.85) arm = -.4 - 1.5 * eo(reel) + 1.1 * eo(seg(u, 5.6, 6.6));
          pose(fisher, { armR: arm, armL: -.2, pitch: .35 - reel * .4 });
          fisher.updateMatrixWorld(true);
          const rm = rodM(); tip.set(14 - 8 + .5, 8 - 1 - .5, 0); rm.localToWorld(tip);
          // поплавок
          if (u < 3.9) {
            if (cast < 1) arc(tip, water, eo(cast), 1.6, bp);
            else { bp.copy(water); bp.y += Math.sin(u * 3) * .02 - (bite ? Math.abs(Math.sin((u - 3) * 22)) * .14 + .06 : 0); }
          } else bp.lerpVectors(water, tip, eio(reel)), bp.y += Math.sin(reel * Math.PI) * 1.2;
          bob.position.copy(bp); bob.visible = u < 4.5;
          if (bite && Math.floor(u * 7) !== Math.floor((u - dt) * 7)) burst(v3.copy(water).setY(2.05), ["#cfe4ff", "#8fb8ef", "#ffffff"], 7, { speed: 1.1, up: 1.8, size: 1.5, life: .5 });
          if (u > 3.9 && u - dt <= 3.9) burst(v3.copy(water).setY(2.1), ["#cfe4ff", "#8fb8ef", "#ffffff"], 30, { speed: 2.2, up: 3.2, size: 1.8, life: .8 });
          // леска с провисом
          for (let i = 0; i < 20; i++) {
            const kk = i / 19, sag = (u < 3.9 && cast >= 1 ? .45 : .15) * Math.sin(kk * Math.PI);
            pos.setXYZ(i, lerp(tip.x, bp.x, kk), lerp(tip.y, bp.y, kk) - sag, lerp(tip.z, bp.z, kk));
          }
          pos.needsUpdate = true; line.visible = u < 4.6;
          // рыба
          fishMeshes.forEach((m, i) => { m.visible = i === c && u > 4.3 && u < 6.4; });
          const fm = fishMeshes[c];
          if (fm.visible) {
            const from = v3.copy(water).setY(2.3), to = k.at(6.8, 3.9, 4.95, false);
            arc(from, to, eo(seg(u, 4.3, 5.2)), 1.4, fm.position);
            fm.position.y += Math.sin(u * 12) * .04 * (1 - seg(u, 5.2, 5.6));
            fm.rotation.set(Math.sin(u * 18) * .5 * (1 - seg(u, 5.2, 5.6)), Math.PI / 2 + u * .6, 0);
            fm.scale.setScalar(PX * .9 * (1 - seg(u, 6, 6.4)));
          }
          if (u > 5.2 && u - dt <= 5.2) burst(k.at(6.8, 3.9, 4.95, false), f.r === "эпическая" ? ["#ffd36a", "#fff4c0", "#ffb84a"] : ["#ffffff", "#cfe4ff"], f.r === "обычная" ? 8 : 22, { speed: 1.6, up: 1.6, size: 1.6, life: .9, g: 2, glow: true });
          lb.pos.copy(k.at(6.8, 4.6, 4.95, false));
          lb.a = u > 5.1 && u < 7.1 ? 1 : 0;
          lb.set(f.n + " · " + f.r);
          lb.el.dataset.r = c;
        };
      }
    },
    /* ---------- 3. Зимний ивент ---------- */
    {
      id: "event", tag: "Ивент", title: "Зимний ивент", P: 8, still: 3.6, cy: 5.2, extra: 2.2,
      text: "Подарки под ёлкой на спавне, снежные постройки и праздничные награды до 14 января. Каждый день под ёлкой — что-то новое.",
      build() {
        const k = Kit(11, 11, 16);
        k.ground(2);
        k.fill(4, 1, 4, 6, 1, 6, ID.PATH);
        const tx = 5, tz = 5;
        for (let y = 2; y <= 3; y++) k.set(tx, y, tz, ID.LOG);
        const orn = [ID.ORN_R, ID.ORN_B, ID.ORN_G, ID.LANT];
        [3, 2, 3, 2, 1, 2, 1, 1, 0].forEach((r, j) => {
          const y = 4 + j;
          for (let ax = -r; ax <= r; ax++) for (let az = -r; az <= r; az++) {
            if (ax * ax + az * az > r * r + .6) continue;
            const edge = ax * ax + az * az >= (r - .8) * (r - .8);
            k.set(tx + ax, y, tz + az, edge && r > 0 && (ax * 7 + az * 3 + j) % 5 === 0 ? orn[(ax + az + j + 8) % 4] : ID.LEAF);
          }
        });
        k.set(tx, 13, tz, ID.STAR);
        k.light(tx, 13.5, tz, 7, [1, .82, .4], "star");
        k.light(tx + 2, 6, tz + 2, 5, [1, .4, .45], "orn"); k.light(tx - 2, 7, tz + 1, 5, [.45, .7, 1], "orn");
        const P = PX;
        [["gift_b", 3, 7, 10], ["gift_g", 7, 3, 9], ["gift_r", 3, 3, 8], ["gift_g", 7.2, 6.6, 7]].forEach(([tex, x, z, s]) => {
          k.prop({ x: x + .5 - s * P / 2, y: 2, z: z + .5 - s * P / 2, w: s * P, h: s * P * .85, d: s * P, s: tex, t: tex, fit: true });
        });
        // снеговик
        const sx = 1.5, sz = 8.5;
        const ball = (s, y) => k.prop({ x: sx - s * P / 2, y, z: sz - s * P / 2, w: s * P, h: s * P, d: s * P, s: "snow_block", t: "snow_top", fit: true });
        ball(12, 2); ball(9, 2 + 12 * P); ball(7, 2 + 21 * P);
        k.prop({ x: sx - 2.5 * P, y: 2 + 25 * P, z: sz + 3.5 * P, w: P, h: P, d: P, s: "coal", k: .4 }); k.prop({ x: sx + 1.5 * P, y: 2 + 25 * P, z: sz + 3.5 * P, w: P, h: P, d: P, s: "coal", k: .4 });
        k.prop({ x: sx - .5 * P, y: 2 + 23.5 * P, z: sz + 3.5 * P, w: P, h: P, d: 3 * P, s: "carrot" });
        k.prop({ x: sx - 5 * P, y: 2 + 20 * P, z: sz - 5 * P, w: 10 * P, h: 2 * P, d: 10 * P, s: "wool_red" });
        k.lantern(0, 0, 2, 2); k.lantern(10, 10, 2, 2); k.lantern(10, 0, 2, 2);
        k.fence(0, 10, 4, 10, 2);
        k.done();
        // главный подарок: коробка + крышка отдельно
        const gx = 6.6, gz = 7.6, S = 12 * P;
        const box = new T.Mesh(V.propsGeometry([{ x: -S / 2, y: 0, z: -S / 2, w: S, h: S * .78, d: S, s: "gift_r", t: "gift_r", fit: true }]), blockMat);
        const lid = new T.Mesh(V.propsGeometry([{ x: -S / 2 - P, y: 0, z: -S / 2 - P, w: S + 2 * P, h: 3 * P, d: S + 2 * P, s: "gift_r", t: "gift_r", fit: true }, { x: -2 * P, y: 3 * P, z: -.5 * P, w: 4 * P, h: 2 * P, d: P, s: "gold", e: 1 }]), blockMat);
        const gp = k.at(gx, 2, gz, false); box.position.copy(gp); k.g.add(box); k.g.add(lid);
        const player = k.human("Snezhinka", { shirt: "#c4384a", hair: "#d4d4e0", slim: true }, null);
        const loot = ["emerald", "coin", "slice", "star"].map((n) => k.item(n, { s: .7 }));
        const spirit = V.spirit(U, V.spiritTextures()); spirit.scale.setScalar(1.3); k.g.add(spirit);
        const sl = { p: new T.Vector3(), r: 4, col: [.5, .75, 1], kind: "spirit", seed: 1 }; k.lights.push(sl);
        const lb = k.label("Подарок дня: 3 изумруда", "gain");
        return (t, dt) => {
          const u = t;
          // игрок подходит к подарку
          const wx = lerp(1.2, gx - 1.1, eio(seg(u, .2, 2)));
          player.position.copy(k.at(wx, 2, gz - .25, false));
          face(player, gp.x, gp.z);
          const open = seg(u, 2.6, 3.0);
          pose(player, { walk: u > .2 && u < 2 ? u * 9 : 0, swing: seg(u, 2.2, 2.7) > 0 && u < 2.7 ? seg(u, 2.2, 2.7) : -1, pitch: .3 });
          // крышка взлетает и вращается, падает рядом
          const lf = seg(u, 2.6, 4.2);
          lid.position.set(gp.x + lf * .9, gp.y + S * .78 + Math.sin(lf * Math.PI) * 1.4 + (lf >= 1 ? -S * .78 : -S * .78 * lf), gp.z + lf * .5);
          lid.rotation.set(lf * 3.2, lf * 2, 0);
          if (u < 2.6) { lid.position.set(gp.x, gp.y + S * .78, gp.z); lid.rotation.set(0, 0, 0); }
          if (u > 2.62 && u - dt <= 2.62) {
            burst(v3.copy(gp).setY(gp.y + .8), ["#ff5a6e", "#ffd36a", "#7ab8ff", "#7be0a0", "#ffffff"], 60, { speed: 2.6, up: 4.2, size: 1.8, life: 1.6, g: 5, drag: .8 });
          }
          loot.forEach((m, i) => {
            const kk = seg(u, 2.7 + i * .12, 3.8 + i * .12);
            m.visible = u > 2.7 && u < 7.4;
            const a = i / 4 * Math.PI * 2 + .6;
            m.position.set(gp.x + Math.cos(a) * .55 * eo(kk), gp.y + .5 + Math.sin(kk * Math.PI) * 1.1 + eo(kk) * .6 + Math.sin(u * 2.4 + i) * .06, gp.z + Math.sin(a) * .55 * eo(kk));
            m.rotation.y = u * 2 + i;
            m.scale.setScalar(PX * .7 * eo(seg(u, 2.7, 3)) * (1 - seg(u, 6.8, 7.4)));
          });
          // дух кружит вокруг ёлки
          const ak = u * .9;
          spirit.position.set(Math.cos(ak) * 3.2, 6 + Math.sin(u * 2) * .4, Math.sin(ak) * 3.2);
          spirit.rotation.y = -ak;
          const fl = Math.sin(u * 15) * .8; spirit.userData.w1.rotation.y = -.3 + fl; spirit.userData.w2.rotation.y = .3 - fl;
          sl.p.copy(spirit.position);
          lb.pos.copy(gp).setY(gp.y + 2.3); lb.a = u > 3.2 && u < 7 ? 1 : 0;
        };
      }
    },
    /* ---------- 4. Приваты: изумрудная руда → регион 12×12 на всю высоту ---------- */
    {
      id: "region", tag: "Защита", title: "Приват изумрудной рудой", P: 9.5, still: 4.6,
      text: "Поставь изумрудную руду — вокруг сразу появится приват 12×12 на всю высоту мира: от самого низа до неба. Без команд и без лимита по высоте.",
      build() {
        const k = Kit(16, 16, 10);
        k.ground(2);
        k.fill(5, 1, 9, 10, 1, 9, ID.COBBLE); k.fill(5, 1, 9, 5, 1, 12, ID.COBBLE);   // начатый фундамент
        k.set(5, 2, 12, ID.LOG); k.set(5, 3, 12, ID.LOG); k.set(6, 2, 9, ID.PLANK); k.set(7, 2, 9, ID.PLANK);
        k.set(11, 2, 11, ID.CHEST); k.set(12, 2, 11, ID.BARREL);
        k.lantern(0, 0, 2, 2); k.lantern(15, 0, 2, 2); k.lantern(0, 15, 2, 2);
        k.spruce(1, 1, 2, 4); k.spruce(14, 1, 2, 4); k.spruce(1, 14, 2, 4);
        k.done();
        const P = PX, C = k.at(8, 2, 8, false);                       // центр привата — угол клетки 8,8
        const ore = k.block(ID.EMERALD_ORE); ore.position.set(C.x + .5, 2.5, C.z + .5);
        const owner = k.human("Arbuz_Max", { shirt: "#2f8a54" }, "emerald_ore");
        const held = () => owner.userData.h.userData.armR.userData.held;
        // граница: светящаяся рамка на земле, стены-лучи вверх, столбы света в углах
        const gMat = new T.MeshBasicMaterial({ color: new T.Color(.37, 1, .55), transparent: true, opacity: 0, depthWrite: false });
        const lines = [0, 1, 2, 3].map(() => { const m = new T.Mesh(new T.BoxGeometry(1, 2 * P, 2 * P), gMat); k.g.add(m); return m; });
        const wallTex = (() => { const c = document.createElement("canvas"); c.width = 4; c.height = 64; const g = c.getContext("2d"); const gr = g.createLinearGradient(0, 64, 0, 0); gr.addColorStop(0, "rgba(95,208,138,.7)"); gr.addColorStop(.35, "rgba(95,208,138,.14)"); gr.addColorStop(1, "rgba(95,208,138,0)"); g.fillStyle = gr; g.fillRect(0, 0, 4, 64); for (let y = 0; y < 64; y += 3) { g.fillStyle = "rgba(210,255,225,.25)"; g.fillRect(0, y, 4, 1); } const t = new T.CanvasTexture(c); t.wrapT = T.RepeatWrapping; return t; })();
        const wMat = new T.MeshBasicMaterial({ map: wallTex, transparent: true, opacity: 0, side: T.DoubleSide, depthWrite: false, blending: T.AdditiveBlending });
        const walls = [0, 1, 2, 3].map((i) => { const m = new T.Mesh(new T.PlaneGeometry(1, 1), wMat); m.rotation.y = i < 2 ? 0 : Math.PI / 2; k.g.add(m); return m; });
        const pMat = new T.MeshBasicMaterial({ color: new T.Color(.6, 1, .75), transparent: true, opacity: 0, depthWrite: false, blending: T.AdditiveBlending });
        const pillars = [0, 1, 2, 3].map(() => { const m = new T.Mesh(new T.BoxGeometry(3 * P, 1, 3 * P), pMat); k.g.add(m); return m; });
        const glow = k.light(8, 3, 8, .01, [.4, 1, .6], "glow");
        const griefer = k.human("Griefer_228", { shirt: "#5a2a6a", hair: "#1e1619", pants: "#2a2a30" }, "pickaxe");
        const lb = k.label("Приват 12×12 · вся высота мира", "gain"), no = k.label("Территория Arbuz_Max", "warn");
        const HALF = 6;
        return (t, dt) => {
          const u = t;
          // 1) владелец подходит и ставит руду
          const ox = lerp(C.x - 7, C.x - 1.4, eio(seg(u, 0, 1.7)));
          owner.position.set(ox, 2, C.z + .5);
          owner.rotation.y = Math.PI / 2;
          const sw = seg(u, 1.75, 2.2);
          pose(owner, { walk: u < 1.7 ? u * 9 : 0, swing: sw > 0 && sw < 1 ? sw : -1, pitch: u > 1.6 && u < 3 ? .45 : 0, armL: u > 4 && u < 5.4 ? -2.7 + Math.sin(u * 12) * .25 : undefined, armLz: u > 4 && u < 5.4 ? -.3 : 0 });
          const h = held(); if (h) h.visible = u < 2.05;
          const pop = back(seg(u, 2.05, 2.35)) * (1 - eio(seg(u, 9.1, 9.5)));
          ore.visible = pop > .01; ore.scale.setScalar(Math.max(.01, pop));
          if (u > 2.07 && u - dt <= 2.07) burst(v3.set(C.x + .5, 2.6, C.z + .5), ["#9aa0a8", "#2fd07a", "#b8ffd8"], 16, { speed: 1.4, up: 2, size: 1.5, life: .6 });
          // 2) рамка разбегается от блока до 12×12
          const ex = eo(seg(u, 2.4, 3.5)), hs = .5 + (HALF - .5) * ex, fade = 1 - seg(u, 8.8, 9.4);
          const cx = C.x + .5, cz = C.z + .5;
          const on = u > 2.4 ? fade : 0;
          gMat.opacity = on * (.75 + .2 * Math.sin(u * 5));
          lines[0].scale.x = lines[1].scale.x = hs * 2; lines[2].scale.x = lines[3].scale.x = hs * 2;
          lines[0].position.set(cx, 2.02, cz - hs); lines[1].position.set(cx, 2.02, cz + hs);
          lines[2].rotation.y = lines[3].rotation.y = Math.PI / 2;
          lines[2].position.set(cx - hs, 2.02, cz); lines[3].position.set(cx + hs, 2.02, cz);
          // 3) стены и столбы уходят вверх — высота не ограничена
          const up = eo(seg(u, 3.2, 4.6)), H = .1 + up * 14;
          wMat.opacity = on * up * .42;
          wallTex.offset.y = -u * .25;
          walls.forEach((w, i) => {
            w.scale.set(hs * 2, H, 1);
            const z = i === 0 ? cz - hs : i === 1 ? cz + hs : cz, x = i === 2 ? cx - hs : i === 3 ? cx + hs : cx;
            w.position.set(x, 2 + H / 2, z);
          });
          pMat.opacity = on * up;
          pillars.forEach((p, i) => { const sx = i % 2 ? 1 : -1, sz = i < 2 ? 1 : -1; p.scale.y = .1 + up * 30; p.position.set(cx + sx * hs, 2 + p.scale.y / 2, cz + sz * hs); });
          if (u > 3.3 && u < 8.5 && Math.random() < .5) {
            const side = Math.floor(Math.random() * 4), q = (Math.random() * 2 - 1) * hs;
            v3.set(side < 2 ? cx + q : cx + (side === 2 ? -hs : hs), 2.2, side < 2 ? cz + (side === 0 ? -hs : hs) : cz + q);
            burst(v3, ["#b8ffd8", "#5fd08a"], 1, { speed: .1, up: 2.4, size: 1.2, life: 1.2, g: -.5, glow: true, spread: .1 });
          }
          glow.r = 4.5 * seg(u, 2.1, 2.6) * fade;
          // 4) грифер упирается в стену привата и отлетает
          const edge = cx - hs - .35;
          let gx = edge - 2.4, gw = 0, gs = -1, hop = 0;
          if (u > 5 && u < 6.6) { gx = lerp(edge - 2.4, edge, eio(seg(u, 5, 6.6))); gw = 1; }
          if (u >= 6.6 && u < 7.1) { gx = edge; gs = seg(u, 6.65, 7.05); }
          if (u >= 7.1 && u < 7.8) { const kk = seg(u, 7.1, 7.8); gx = edge - eo(kk) * 1.6; hop = Math.sin(kk * Math.PI) * .45; }
          if (u >= 7.8) { gx = lerp(edge - 1.6, edge - 2.4, eio(seg(u, 8, 9.3))); gw = u < 9.3 ? 1 : 0; }
          griefer.position.set(gx, 2, cz + 2.5); griefer.visible = u > 4.9 && u < 9.35;
          griefer.rotation.y = u >= 7.8 ? -Math.PI / 2 : Math.PI / 2;
          pose(griefer, { walk: gw ? u * 9 : 0, swing: gs, hop });
          if (u > 6.95 && u - dt <= 6.95) burst(v3.set(edge + .35, 3, cz + 2.5), ["#5fd08a", "#b8ffd8", "#ffffff"], 30, { speed: 2.2, up: 2, size: 1.6, life: .9, g: 3, glow: true });
          lb.pos.set(cx, 6.2, cz); lb.a = u > 4 && u < 8.6 ? 1 : 0;
          no.pos.set(edge - 1.2, 4.6, cz + 2.5); no.a = u > 7.1 && u < 8.6 ? 1 : 0;
        };
      }
    },
    /* ---------- 5. Экономика ---------- */
    {
      id: "economy", tag: "Экономика", title: "Честная экономика", P: 8, still: 2.4,
      text: "Цены задают игроки: торгуйте на рынке, договаривайтесь и обменивайтесь. Никаких серверных магазинов, ломающих выживание.",
      build() {
        const k = Kit(13, 10, 12);
        k.ground(2);
        k.fill(1, 1, 3, 11, 1, 6, ID.PATH);
        const P = PX;
        // лавка: столбы, прилавок, полосатый навес
        const stall = (x0, z0, wcol) => {
          for (const [x, z] of [[x0, z0], [x0 + 3, z0], [x0, z0 + 2], [x0 + 3, z0 + 2]]) k.prop({ x: x + 6 * P, y: 2, z: z + 6 * P, w: 4 * P, h: 3, d: 4 * P, s: "log", t: "log_top" });
          k.prop({ x: x0 + .2, y: 2, z: z0 + 2 + 2 * P, w: 3.6, h: 1, d: 12 * P, s: "planks", t: "planks" });
          for (let i = 0; i < 8; i++) k.prop({ x: x0 + i * .5 - .1, y: 5, z: z0 - .2, w: .5, h: 2 * P, d: 2.6, s: i % 2 ? "wool_white" : wcol, t: i % 2 ? "wool_white" : wcol });
          for (let i = 0; i < 8; i++) k.prop({ x: x0 + i * .5 - .1, y: 5 - 6 * P, z: z0 + 2.4 - P, w: .5, h: 6 * P, d: P, s: i % 2 ? "wool_white" : wcol });
        };
        stall(2, 1, "wool_red"); stall(7.5, 1, "wool_green");
        k.set(0, 2, 0, ID.BARREL); k.set(1, 2, 0, ID.BARREL); k.set(0, 3, 0, ID.BARREL); k.set(12, 2, 0, ID.CHEST); k.set(12, 2, 1, ID.HAY);
        k.set(6, 2, 0, ID.MELON); k.set(6, 3, 0, ID.MELON); k.set(5, 2, 0, ID.MELON);
        k.lantern(0, 8, 2, 2); k.lantern(12, 8, 2, 2); k.lantern(6, 9, 2, 1);
        k.done();
        // товары на прилавке
        [["slice", 2.8], ["slice", 3.5], ["fish", 4.4], ["emerald", 8.5], ["compass", 9.4], ["coin", 10.1]].forEach(([n, x]) => {
          const m = k.item(n, { s: .6 }); m.position.copy(k.at(x, 3.02, 3.4, false)); m.rotation.set(-Math.PI / 2, 0, (x * 1.7) % 1);
        });
        const seller = k.human("Torgovets", { shirt: "#d98a2a", hair: "#3b2a1d" }, null);
        seller.position.copy(k.at(4, 2, 2.45, false)); seller.rotation.y = 0;
        const buyer = k.human("Snezhinka", { shirt: "#7a4fd1", hair: "#c99a3a", slim: true }, null);
        const give = k.item("emerald", { s: .75 }), get = k.item("slice", { s: .75 });
        const lb = k.label("2 изумруда → 5 долек", "trade"), ok = k.label("Сделка!", "gain");
        return (t, dt) => {
          const u = t;
          const bx = lerp(-1, 4, eio(seg(u, 0, 1.8)));
          buyer.position.copy(k.at(bx, 2, 5.2, false));
          if (u > 6.2) buyer.position.copy(k.at(lerp(4, 13.5, eio(seg(u, 6.2, 8))), 2, 5.2, false));
          buyer.rotation.y = u < 1.8 || u > 6.2 ? Math.PI / 2 : Math.PI;
          pose(buyer, { walk: (u < 1.8 || u > 6.2) ? u * 9 : 0, armR: u > 2.2 && u < 3 ? -1.2 : u > 4.4 && u < 5.2 ? -1.1 : 0, pitch: .1 });
          face(seller, buyer.position.x, buyer.position.z);
          pose(seller, { armR: u > 3.4 && u < 4.4 ? -1.2 : 0, armL: u > 5.3 && u < 6 ? -2.5 + Math.sin(u * 14) * .25 : 0 });
          const a = k.at(4, 3.5, 4.8, false), b = k.at(4, 3.5, 2.7, false);
          const g1 = seg(u, 2.3, 3.2), g2 = seg(u, 3.6, 4.6);
          give.visible = u > 2.2 && u < 3.3; arc(a, b, eio(g1), .8, give.position); give.rotation.y = u * 4;
          get.visible = u > 3.5 && u < 4.8; arc(b, a, eio(g2), .8, get.position); get.rotation.y = -u * 4;
          if (u > 4.6 && u - dt <= 4.6) burst(k.at(4, 3.4, 4.9, false), ["#ffd36a", "#fff0a8", "#2fd07a"], 22, { speed: 1.6, up: 2.4, size: 1.5, life: .9, g: 4, glow: true });
          lb.pos.copy(k.at(4, 5.1, 3.6, false)); lb.a = u > 1.9 && u < 4.5 ? 1 : 0;
          ok.pos.copy(k.at(4, 5.1, 3.6, false)); ok.a = u > 4.6 && u < 6.4 ? 1 : 0;
        };
      }
    },
    /* ---------- 6. Квесты ---------- */
    {
      id: "quests", tag: "Квесты", title: "Сезонные квесты", P: 9, still: 6.6,
      text: "Каждый сезон — новые задания: от урожая до поиска подарков в снегу. Прошёл цепочку — получи сундук с наградой.",
      build() {
        const k = Kit(12, 9, 10);
        k.ground(2);
        const P = PX;
        // доска заданий
        k.fill(3, 2, 2, 8, 4, 2, ID.PLANK); k.set(3, 2, 2, ID.LOG); k.set(8, 2, 2, ID.LOG); k.set(3, 3, 2, ID.LOG); k.set(8, 3, 2, ID.LOG); k.set(3, 4, 2, ID.LOG); k.set(8, 4, 2, ID.LOG);
        for (let x = 2; x <= 9; x++) k.set(x, 5, 2, ID.ROOF);
        [[3.6, 3.1], [4.9, 3.6], [6.2, 3.0], [7.2, 3.5], [4.2, 2.4], [6.6, 2.3]].forEach(([x, y], i) => {
          k.prop({ x, y, z: 3, w: 11 * P, h: 13 * P, d: .5 * P, s: "paper", fit: true });
          k.prop({ x: x + 5 * P, y: y + 11 * P, z: 3.03, w: 2 * P, h: 2 * P, d: P, s: i % 2 ? "redstone" : "gold", e: 1 });
        });
        k.lantern(2, 3, 2, 2); k.lantern(9, 3, 2, 2);
        k.set(0, 2, 8, ID.BARREL); k.set(11, 2, 8, ID.HAY); k.spruce(0, 0, 2, 5); k.spruce(11, 0, 2, 4);
        k.done();
        // сундук: корпус и крышка на петле
        const cp = k.at(9.6, 2, 5.6, false), S = 14 * P;
        const body = new T.Mesh(V.propsGeometry([{ x: -S / 2, y: 0, z: -S / 2, w: S, h: 10 * P, d: S, s: "chest", t: "planks", fit: true }]), blockMat);
        body.position.copy(cp); k.g.add(body);
        const hinge = new T.Group(); hinge.position.set(cp.x, cp.y + 10 * P, cp.z - S / 2); k.g.add(hinge);
        const lid = new T.Mesh(V.propsGeometry([{ x: -S / 2, y: 0, z: 0, w: S, h: 5 * P, d: S, s: "chest", t: "planks", fit: true }, { x: -1 * P, y: -2 * P, z: S - .5 * P, w: 2 * P, h: 4 * P, d: P, s: "iron" }]), blockMat);
        hinge.add(lid);
        const glow = k.light(9.1, 3, 5.1, 0.01, [1, .8, .35], "glow");
        const hero = k.human("Arbuz_Max", { shirt: "#2f8a54" }, "compass");
        const lines = ["Собрать 16 арбузов", "Поймать 3 рыбы", "Найти подарок в снегу"];
        const ql = lines.map((s, i) => k.label("", "quest q" + i));
        const rw = k.label("Сундук сезона открыт", "gain");
        const loot = ["emerald", "star", "coin"].map((n) => k.item(n, { s: .7 }));
        return (t, dt) => {
          const u = t;
          const x = lerp(-.5, 5.5, eio(seg(u, 0, 1.6)));
          let px = x, pz = 4.6;
          if (u > 5.6) { px = lerp(5.5, 8.3, eio(seg(u, 5.6, 6.6))); pz = lerp(4.6, 5.6, eio(seg(u, 5.6, 6.6))); }
          hero.position.copy(k.at(px, 2, pz, false));
          hero.rotation.y = u < 1.6 ? Math.PI / 2 : u < 5.6 ? Math.PI : u < 6.6 ? Math.atan2(2.8, 1) : Math.PI / 2;
          pose(hero, { walk: (u < 1.6 || (u > 5.6 && u < 6.6)) ? u * 9 : 0, pitch: u > 1.6 && u < 5.6 ? -.15 : .3, swing: seg(u, 6.6, 7) > 0 && u < 7 ? seg(u, 6.6, 7) : -1 });
          // список задач с галочками
          ql.forEach((l, i) => {
            const done = u > 2.4 + i * 1.0;
            l.set((done ? "✓ " : "○ ") + lines[i]);
            l.el.classList.toggle("done", done);
            l.pos.copy(k.at(5.8, 6.7 - i * .62, 3, false));
            l.a = u > 1.7 && u < 5.9 ? 1 : 0;
          });
          // сундук открывается, награда выпрыгивает
          const op = eo(seg(u, 7, 7.5)) * (1 - eio(seg(u, 8.4, 8.9)));
          hinge.rotation.x = -op * 1.25;
          glow.r = 6 * op; glow.col = [1.4 * op, 1.1 * op, .5 * op];
          if (u > 7.05 && u - dt <= 7.05) burst(v3.copy(cp).setY(cp.y + .8), ["#ffd36a", "#fff0a8", "#ffffff"], 30, { speed: 1.4, up: 3.4, size: 1.6, life: 1.1, g: 4, glow: true });
          loot.forEach((m, i) => {
            const kk = seg(u, 7.1 + i * .1, 7.9 + i * .1);
            m.visible = u > 7.1 && u < 8.8;
            m.position.set(cp.x + (i - 1) * .45 * eo(kk), cp.y + .6 + eo(kk) * 1.0 + Math.sin(u * 3 + i) * .05, cp.z + .1);
            m.rotation.y = u * 2 + i; m.scale.setScalar(PX * .7 * (1 - seg(u, 8.4, 8.8)));
          });
          rw.pos.copy(cp).setY(cp.y + 2.4); rw.a = u > 7.3 && u < 8.8 ? 1 : 0;
        };
      }
    },
    /* ---------- 7. Топ ---------- */
    {
      id: "top", tag: "Рейтинг", title: "Арбузный топ", P: 8, still: 2.6,
      text: "Лучшие по наигранным часам, добыче, улову и выращенным арбузам. В конце сезона — награды и место на доске почёта у спавна.",
      build() {
        const k = Kit(11, 9, 12);
        k.ground(2);
        k.fill(2, 1, 2, 8, 1, 6, ID.COBBLE);
        k.fill(4, 2, 3, 6, 4, 5, ID.GOLD);
        k.fill(0, 2, 3, 2, 3, 5, ID.IRON); k.fill(8, 2, 3, 10, 2, 5, ID.COPPER);
        k.lantern(0, 0, 2, 2); k.lantern(10, 0, 2, 2); k.lantern(0, 8, 2, 2); k.lantern(10, 8, 2, 2);
        k.set(3, 2, 7, ID.GIFT_R); k.set(7, 2, 7, ID.GIFT_B);
        k.done();
        const P = PX;
        const top = [
          { n: "Arbuz_Max", s: "312 ч", x: 5, y: 5, sk: { shirt: "#2f8a54" }, it: "sword" },
          { n: "Snezhinka", s: "287 ч", x: 1, y: 4, sk: { shirt: "#c4384a", hair: "#d4d4e0", slim: true }, it: "rod" },
          { n: "Kirka_Pro", s: "254 ч", x: 9, y: 3, sk: { shirt: "#3f6fb8", hair: "#1e1619" }, it: "pickaxe" }
        ].map((o) => {
          const h = k.human(o.n, o.sk, o.it); h.position.copy(k.at(o.x, o.y, 4)); h.rotation.y = 0;
          const l = k.label(o.n + " · " + o.s, "rank"); l.pos.copy(k.at(o.x, o.y + (o.y === 5 ? 3.3 : 2.3), 4));
          return { h, l, o };
        });
        // фейерверки
        const rockets = [0, 1, 2].map((i) => ({ x: [2, 9, 5][i], z: [0, 1, 0][i], t0: .6 + i * 1.6, col: [["#ff5a6e", "#ffd36a"], ["#7ab8ff", "#ffffff"], ["#7be0a0", "#ffd36a"]][i] }));
        return (t, dt) => {
          const u = t;
          top.forEach(({ h, l }, i) => {
            const jump = i === 0 ? Math.max(0, Math.sin(u * 5.2)) * .45 * (u < 6 ? 1 : 0) : 0;
            pose(h, { hop: jump, armR: i === 0 ? -2.8 + Math.sin(u * 10) * .2 : -.3, armL: i === 0 ? -2.8 - Math.sin(u * 10) * .2 : i === 1 ? -2.6 + Math.sin(u * 8) * .3 : 0, armLz: i === 1 ? -.3 : 0, pitch: -.2 });
            l.a = u > .3 + i * .25 ? 1 : 0;
          });
          rockets.forEach((r) => {
            const lt = (u - r.t0 + 8) % 8, p = k.at(r.x, 2 + Math.min(lt, .9) * 7, r.z);
            if (lt < .9 && Math.random() < .7) burst(p, ["#ffd36a", "#ff9a3a"], 1, { speed: .2, up: -.5, size: 1.3, life: .45, g: 0, glow: true });
            if (lt >= .9 && lt - dt < .9) burst(p, r.col, 70, { speed: 3.6, up: 1.2, size: 1.6, life: 1.4, g: 1.6, drag: 1.4, spread: .1, glow: true });
          });
        };
      }
    },
    /* ---------- 8. Вход только через лаунчер ---------- */
    {
      id: "launcher", tag: "Лаунчер", title: "Вход только через лаунчер", P: 8.5, still: 2.3,
      text: "На сервер пускает только наш лаунчер: он сам ставит 1.21.11 и сверяет файлы игры. Сторонним клиентам и читам сюда просто не попасть.",
      build() {
        const k = Kit(13, 11, 12);
        k.ground(2);
        k.fill(5, 1, 0, 7, 1, 10, ID.PATH); k.fill(1, 1, 6, 11, 1, 8, ID.PATH);
        // арка-портал спавна: булыжник, брёвна, снежная крыша
        for (let y = 2; y <= 6; y++) { k.set(4, y, 2, y === 2 ? ID.COBBLE : ID.LOG); k.set(8, y, 2, y === 2 ? ID.COBBLE : ID.LOG); }
        for (let x = 3; x <= 9; x++) k.set(x, 7, 2, ID.COBBLE);
        for (let x = 4; x <= 8; x++) k.set(x, 8, 2, ID.ROOF);
        k.set(6, 9, 2, ID.STAR);
        k.light(6, 9.5, 2, 5, [1, .82, .4], "star");
        k.lantern(3, 3, 2, 2); k.lantern(9, 3, 2, 2); k.lantern(1, 9, 2, 1); k.lantern(11, 9, 2, 1);
        k.spruce(0, 0, 2, 4); k.spruce(12, 0, 2, 4); k.spruce(0, 10, 2, 3);
        k.set(1, 2, 3, ID.GIFT_R); k.set(11, 2, 4, ID.BARREL);
        k.done();
        // «окно» портала: тёплые пиксели арбузных цветов, плывут вверх
        const pt = (() => { const c = document.createElement("canvas"); c.width = 16; c.height = 32; const g = c.getContext("2d"); const cols = ["#ff5a6e", "#ff8a7a", "#ffb45a", "#ffd590", "#fff1d8"]; for (let y = 0; y < 32; y++) for (let x = 0; x < 16; x++) { const v = (Math.sin(x * .9 + y * .45) + Math.sin(y * .7 - x * .3)) * .5 + .5; g.fillStyle = cols[Math.min(4, Math.floor(v * 5))]; g.fillRect(x, y, 1, 1); } const t = new T.CanvasTexture(c); t.magFilter = t.minFilter = T.NearestFilter; t.wrapS = t.wrapT = T.RepeatWrapping; t.repeat.set(1.5, 1.6); return t; })();
        const pm = new T.MeshBasicMaterial({ map: pt, transparent: true, opacity: .78, side: T.DoubleSide, depthWrite: false, blending: T.AdditiveBlending });
        const portal = new T.Mesh(new T.PlaneGeometry(3, 4.6), pm); portal.position.copy(k.at(6, 4.35, 2)); k.g.add(portal);
        const pl = k.light(6, 4, 3.2, 6, [1, .55, .4], "portal");
        const arrivals = [
          { n: "Arbuz_Max", sk: { shirt: "#2f8a54" }, it: "sword", t0: .5, to: [3.6, 7.2] },
          { n: "Snezhinka", sk: { shirt: "#c4384a", hair: "#d4d4e0", slim: true }, it: "rod", t0: 3.4, to: [8.4, 7.2] }
        ].map((a) => ({ ...a, h: k.human(a.n, a.sk, a.it), l: k.label(a.n + " зашёл через лаунчер ✓", "gain") }));
        const from = k.at(6, 2, 2.6);
        return (t, dt) => {
          const u = t;
          pt.offset.y = u * .35; pt.offset.x = Math.sin(u * .8) * .1;
          pm.opacity = .5 + .12 * Math.sin(u * 3);
          pl.r = 6 + Math.sin(u * 4) * .5;
          arrivals.forEach((a, i) => {
            const lt = u - a.t0, on = lt > 0;
            a.h.visible = on;
            if (lt > 0 && lt - dt <= 0) burst(v3.copy(from).setY(3.2), ["#ffd590", "#ff8a7a", "#ffffff"], 34, { speed: 2, up: 1.6, size: 1.6, life: .8, g: 1, glow: true });
            const tx = a.to[0], tz = a.to[1], dest = k.at(tx, 2, tz, false);
            const kk = eio(seg(lt, .15, 2.2));
            a.h.position.lerpVectors(from, dest, kk);
            const moving = lt > .15 && lt < 2.2;
            if (moving) a.h.rotation.y = Math.atan2(dest.x - from.x, dest.z - from.z);
            else if (lt >= 2.2) { const o = arrivals[1 - i]; if (o.h.visible && u - o.t0 > 2.2) face(a.h, o.h.position.x, o.h.position.z); else a.h.rotation.y = 0; }
            else a.h.rotation.y = 0;
            const wave = u > 6 && u < 7.6;
            pose(a.h, { walk: moving ? u * 9 : 0, armL: wave ? -2.7 + Math.sin(u * 12 + i) * .25 : undefined, armLz: wave ? -.3 : 0, scale: 1 });
            a.h.userData.h.scale.setScalar(HS * (.6 + .4 * eo(seg(lt, 0, .25))));
            a.l.pos.copy(a.h.position).setY(a.h.position.y + 2.4); a.l.a = lt > .5 && lt < 2.9 ? 1 : 0;
          });
        };
      }
    },
    /* ---------- 9. Сообщество ---------- */
    {
      id: "community", tag: "Сообщество", title: "Живое сообщество", P: 10, still: 3.4,
      text: "Общий чат, совместные стройки, ивенты у костра и Telegram, где отвечают быстро и по-человечески.",
      build() {
        const k = Kit(11, 11, 12);
        k.ground(2);
        k.fill(3, 1, 3, 7, 1, 7, ID.PATH);
        const P = PX, c = 5;
        for (const [ax, az] of [[-1, 0], [1, 0], [0, -1], [0, 1], [-1, -1], [1, 1], [-1, 1], [1, -1]]) k.prop({ x: c + ax * .55 + 4 * P, y: 2, z: c + az * .55 + 4 * P, w: 8 * P, h: 3 * P, d: 8 * P, s: "cobble" });
        k.prop({ x: c + 1 * P, y: 2, z: c + 6 * P, w: 14 * P, h: 3 * P, d: 4 * P, s: "log", sx: "log_top", t: "log" });
        k.prop({ x: c + 6 * P, y: 2 + 3 * P, z: c + 1 * P, w: 4 * P, h: 3 * P, d: 14 * P, s: "log", sz: "log_top", t: "log" });
        k.prop({ x: c + 3 * P, y: 2 + 5 * P, z: c + 3 * P, w: 10 * P, h: 10 * P, d: 10 * P, s: "fire", t: "fire", fit: true, e: 1 });
        // брёвна-скамейки
        k.prop({ x: c - 2 + 2 * P, y: 2, z: c - 1, w: 12 * P, h: 8 * P, d: 3, s: "log", sz: "log_top", t: "log" });
        k.prop({ x: c + 2 + 2 * P, y: 2, z: c - 1, w: 12 * P, h: 8 * P, d: 3, s: "log", sz: "log_top", t: "log" });
        k.prop({ x: c - 1, y: 2, z: c - 2 + 2 * P, w: 3, h: 8 * P, d: 12 * P, s: "log", sx: "log_top", t: "log" });
        k.prop({ x: c - 1, y: 2, z: c + 2 + 2 * P, w: 3, h: 8 * P, d: 12 * P, s: "log", sx: "log_top", t: "log" });
        // палатка
        for (let i = 0; i < 5; i++) k.prop({ x: 7.6 + i * 5 * P, y: 2 + i * 5 * P, z: .6, w: 2.6 - i * 10 * P, h: 5 * P, d: 2.4, s: i % 2 ? "wool_white" : "wool_red", t: i % 2 ? "wool_white" : "wool_red" });
        k.lantern(0, 0, 2, 2); k.lantern(10, 10, 2, 2); k.lantern(0, 10, 2, 1);
        k.spruce(1, 9, 2, 4); k.spruce(10, 1, 2, 3);
        k.done();
        const fire = k.light(c, 2.8, c, 7, [1, .5, .2], "fire");
        const fp = k.at(c, 2.5, c);
        const seats = [[c - 1.5, c + .5, Math.PI / 2], [c + 2.5, c + .5, -Math.PI / 2], [c + .5, c - 1.5, 0], [c + .5, c + 2.5, Math.PI]];
        const people = [["Arbuz_Max", { shirt: "#2f8a54" }], ["Snezhinka", { shirt: "#c4384a", hair: "#d4d4e0", slim: true }], ["RybakVasya", { shirt: "#3f6fb8" }], ["Kirka_Pro", { shirt: "#d98a2a", hair: "#1e1619" }]].map(([n, s], i) => {
          const h = k.human(n, s, null); const [x, z, r] = seats[i]; h.position.copy(k.at(x - .5, 2.32, z - .5)); h.rotation.y = r; return h;
        });
        const msgs = ["Го строить мост?", "Я за арбузами 🍉", "Завтра ивент у ёлки!", "С наступающим!"];
        const bubbles = msgs.map((m) => k.label(m, "chat"));
        const spirit = V.spirit(U, V.spiritTextures()); spirit.scale.setScalar(1.2); k.g.add(spirit);
        return (t, dt) => {
          const u = t, who = Math.floor(u / 2.4) % 4, lt = u % 2.4;
          people.forEach((h, i) => {
            const talking = i === who;
            const dx = people[who].position.x - h.position.x, dz = people[who].position.z - h.position.z;
            const yawTo = talking ? 0 : Math.max(-1, Math.min(1, Math.atan2(dx, dz) - h.rotation.y));
            pose(h, { sit: true, yaw: Math.atan2(Math.sin(yawTo), Math.cos(yawTo)) * .8, armR: talking ? -1.1 + Math.sin(u * 9) * .35 : -.25, armL: -.25, pitch: talking ? -.1 : .1 });
          });
          bubbles.forEach((b, i) => { b.pos.copy(people[i].position).setY(people[i].position.y + 2.3); b.a = i === who && lt > .15 && lt < 2.25 ? 1 : 0; });
          if (Math.random() < .5) burst(v3.copy(fp).setY(fp.y + .3), ["#ffd36a", "#ff9a3a", "#ff6a2a"], 1, { speed: .25, up: 1.6, size: 1.1, life: .9, g: -.3, glow: true, spread: .3 });
          fire.r = 7 + Math.sin(u * 11) * .6;
          const ak = u * .7;
          spirit.position.set(Math.cos(ak) * 3, 5.2 + Math.sin(u * 2) * .3, Math.sin(ak) * 3);
          spirit.rotation.y = -ak; const fl = Math.sin(u * 15) * .8; spirit.userData.w1.rotation.y = -.3 + fl; spirit.userData.w2.rotation.y = .3 - fl;
        };
      }
    }
  ];

  /* ---------- Сцена three.js: общая обвязка ---------- */
  const scene = new T.Scene();
  scene.add(pMesh); scene.add(snowPts);
  const built = new Map();
  let lastKit = null;
  function buildScene(i) {
    if (built.has(i)) return built.get(i);
    const update = SCENES[i].build();
    const rec = { group: lastKit.g, update, kit: lastKit };
    built.set(i, rec);
    return rec;
  }

  /* ---------- Список ---------- */
  const buttons = SCENES.map((s, i) => {
    const b = el("button", { class: "sc-item", type: "button", role: "tab", "aria-selected": "false", "aria-controls": "sc-stage", id: "sc-" + s.id, tabindex: "-1" }, [
      el("span", { class: "sc-dot", "aria-hidden": "true" }), el("span", { class: "sc-name", text: s.title })
    ]);
    b.addEventListener("click", () => { select(i, true); });
    b.addEventListener("keydown", (e) => {
      const d = { ArrowDown: 1, ArrowRight: 1, ArrowUp: -1, ArrowLeft: -1 }[e.key];
      if (!d) return; e.preventDefault();
      const n = (i + d + SCENES.length) % SCENES.length; select(n, true); buttons[n].focus();
    });
    list.append(b);
    return b;
  });
  const pill = el("span", { class: "sc-pill", "aria-hidden": "true" }); list.prepend(pill);

  let cur = -1, rec = null, sceneT0 = 0, hold = 0, auto = true, startT = performance.now(), swapTimer = 0;
  const DUR = 9000;
  function movePill() {
    const b = buttons[Math.max(0, cur)];
    pill.style.transform = `translate3d(0, ${b.offsetTop}px, 0)`;
    pill.style.height = b.offsetHeight + "px";
  }
  function mount(i) {
    if (rec) { scene.remove(rec.group); rec.kit.labels.forEach((l) => l.el.remove()); }
    rec = buildScene(i);
    scene.add(rec.group);
    rec.kit.labels.forEach((l) => { l.a = 0; l.shown = -1; labelsBox.append(l.el); });
    parts.length = 0;
    sceneT0 = performance.now();
    fit();
  }
  function select(i, user) {
    if (i === cur) return;
    const first = cur < 0;
    cur = i; startT = performance.now();
    if (user) { auto = false; hold = performance.now() + 20000; }
    buttons.forEach((b, j) => { const on = j === i; b.setAttribute("aria-selected", String(on)); b.tabIndex = on ? 0 : -1; });
    const s = SCENES[i];
    cap.classList.remove("in"); void cap.offsetWidth;
    capTag.textContent = s.tag; capT.textContent = s.title; capP.textContent = s.text;
    cap.classList.add("in");
    movePill();
    clearTimeout(swapTimer);
    if (first) { mount(i); return; }
    stage.classList.add("swap");
    swapTimer = setTimeout(() => { mount(cur); stage.classList.remove("swap"); if (!running) frame(performance.now()); }, 170);
  }

  /* ---------- Камера и размер ---------- */
  let W = 1, Hh = 1;
  function fit() {
    if (!rec) return;
    const { sx, sz } = rec.kit, aspect = W / Hh;
    const span = (sx + sz) * .36 + .6;                    // половина ширины в изометрии
    const sc = SCENES[cur];
    let halfH = Math.max(span / aspect, (sx + sz) * .17 + 2.8 + (sc.extra || 0));
    camera.left = -halfH * aspect; camera.right = halfH * aspect; camera.top = halfH; camera.bottom = -halfH;
    camera.updateProjectionMatrix();
  }
  function resize() {
    const r = canvas.getBoundingClientRect();
    W = Math.max(1, r.width); Hh = Math.max(1, r.height);
    const pr = Math.min(window.devicePixelRatio || 1, 2);
    renderer.setPixelRatio(pr); renderer.setSize(W, Hh, false);
    snowPts.material.uniforms.uPR.value = pr;
    fit(); movePill();
  }

  /* ---------- Цикл ---------- */
  let running = false, raf = 0, visible = false, hover = false, lastNow = 0;
  const tmpV = new T.Vector3();
  function placeLabels() {
    for (const l of rec.kit.labels) {
      tmpV.copy(l.pos).project(camera);
      const x = (tmpV.x * .5 + .5) * W, y = (-tmpV.y * .5 + .5) * Hh;
      l.el.style.transform = `translate3d(${x.toFixed(1)}px, ${y.toFixed(1)}px, 0) translate(-50%, -100%)`;
      const on = l.a > .5 ? 1 : 0;
      if (on !== l.shown) { l.shown = on; l.el.classList.toggle("on", !!on); }
    }
  }
  function lightsUpdate(t) {
    const L = rec.kit.lights, n = Math.min(L.length, V.MAXL);
    for (let i = 0; i < n; i++) {
      const l = L[i];
      const fl = l.kind === "fire" ? .8 + .2 * Math.sin(t * 11 + l.seed) * Math.sin(t * 4.3) : l.kind === "lamp" ? .92 + .08 * Math.sin(t * 5 + l.seed) : 1;
      U.uL.value[i].set(l.p.x, l.p.y, l.p.z, Math.max(.01, l.r));
      const k = l.kind === "window" ? 1.1 : 1.5;
      U.uLC.value[i].set(l.col[0] * k * fl, l.col[1] * k * fl, l.col[2] * k * fl);
    }
    U.uCount.value = n;
  }
  function frame(now, still) {
    if (!rec) return;
    const dt = Math.min(.05, (now - lastNow) / 1000 || .016); lastNow = now;
    const abs = (now - sceneT0) / 1000, P = SCENES[cur].P;
    const t = still !== undefined ? still : abs % P;
    U.uTime.value = now / 1000;
    // камера: изометрия с лёгким покачиванием
    const a = Math.PI / 4 + (still !== undefined ? 0 : Math.sin(now / 1000 * .22) * .14), el2 = .58;
    camera.position.set(Math.sin(a) * Math.cos(el2) * 40, Math.sin(el2) * 40 + 2.4, Math.cos(a) * Math.cos(el2) * 40);
    const cy = SCENES[cur].cy || 3;
    camera.position.y += cy - 2.4;
    camera.lookAt(0, cy, 0);
    U.uCam.value.copy(camera.position);
    rec.update(t, still !== undefined ? 0 : dt, still !== undefined ? 0 : abs);
    lightsUpdate(now / 1000);
    stepParts(still !== undefined ? 0 : dt);
    renderer.render(scene, camera);
    placeLabels();
    // автопереключение
    if (still === undefined) {
      // при reduced motion сцены живут, но сами не перелистываются — только по клику
      if (!auto && now > hold && !prefersReduced()) { auto = true; startT = now; }
      if (hover && auto) startT = now - Math.min(1, (now - startT) / DUR) * DUR;
      bar.style.transform = `scaleX(${auto ? Math.min(1, (now - startT) / DUR) : 0})`;
      if (auto && !hover && now - startT >= DUR) select((cur + 1) % SCENES.length, false);
    }
    if (running) raf = requestAnimationFrame((n) => frame(n));
  }
  function start() { if (running || !visible || document.hidden) return; running = true; lastNow = performance.now(); raf = requestAnimationFrame((n) => frame(n)); }
  function stop() { running = false; cancelAnimationFrame(raf); }
  const drawStill = () => { if (rec) frame(performance.now(), SCENES[cur].still); };

  stage.addEventListener("pointerenter", () => { hover = true; });
  stage.addEventListener("pointerleave", () => { hover = false; });
  new IntersectionObserver((e) => { visible = e[0].isIntersecting; if (visible) start(); else stop(); }, { threshold: .05 }).observe(root);
  document.addEventListener("visibilitychange", () => (document.hidden ? stop() : start()));
  window.addEventListener("resize", () => { resize(); if (!running) drawStill(); });
  // ЛАУНЧЕР: вкладка может появиться уже после изменения размера окна — следим за самим холстом.
  new ResizeObserver(() => { resize(); if (!running) drawStill(); }).observe(canvas);

  resize();
  select(0, false);
  if (prefersReduced()) auto = false;
  return { select: (i) => select(i, true), count: SCENES.length };
};
