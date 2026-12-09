/* =====================================================================
   ARBUZIK LAND — ВОКСЕЛЬНЫЙ ДВИЖОК (общий для фона, витрины и кабинета)
   ---------------------------------------------------------------------
   • Текстуры блоков 16×16 пикселей на грань — оригинальная пиксель-арт
     отрисовка в манере Minecraft (собственные рисунки, не файлы игры).
     Хранятся в DataArrayTexture: каждая текстура — свой слой, без
     просачивания соседей; вблизи пиксели чёткие (Nearest), вдали —
     сглаженные мипмапы, чтобы не рябило при движении камеры.
   • Единый шейдер освещения: небо + луна + до 32 тёплых источников
     с мерцанием, ambient occlusion по углам, туман.
   • Мешер: только видимые грани, снег на верхних гранях.
   • Гуманоид по формату скина 64×64 (оба слоя, Steve/Alex),
     предметы 16×16, выдавленные в объём толщиной 1 пиксель.
   Canvas-часть (текстуры, лого) работает и без three.js.
   ===================================================================== */
"use strict";

(function () {
  /* ================= ТЕКСТУРЫ 16×16 ================= */
  function rng(seed) { let s = seed >>> 0; return () => { s = (s + 0x6d2b79f5) >>> 0; let t = Math.imul(s ^ (s >>> 15), s | 1); t ^= t + Math.imul(t ^ (t >>> 7), t | 61); return ((t ^ (t >>> 14)) >>> 0) / 4294967296; }; }
  const hex = (h) => [parseInt(h.slice(1, 3), 16), parseInt(h.slice(3, 5), 16), parseInt(h.slice(5, 7), 16)];
  const clamp = (v) => Math.max(0, Math.min(255, v | 0));

  /** Холст 16×16 и инструменты рисования */
  function T16(seed, paint) {
    const data = new Uint8ClampedArray(16 * 16 * 4);
    const r = rng(seed);
    const px = (x, y, c, a) => {
      if (x < 0 || y < 0 || x > 15 || y > 15) return;
      const i = (y * 16 + x) * 4, cc = typeof c === "string" ? hex(c) : c;
      data[i] = clamp(cc[0]); data[i + 1] = clamp(cc[1]); data[i + 2] = clamp(cc[2]); data[i + 3] = a === undefined ? 255 : a;
    };
    const get = (x, y) => { const i = (y * 16 + x) * 4; return [data[i], data[i + 1], data[i + 2], data[i + 3]]; };
    const fill = (pal, w) => { for (let y = 0; y < 16; y++) for (let x = 0; x < 16; x++) px(x, y, pick(pal, w)); };
    const pick = (pal, w) => {
      if (!w) return pal[Math.floor(r() * pal.length)];
      let s = r() * w.reduce((a, b) => a + b, 0);
      for (let i = 0; i < pal.length; i++) { s -= w[i]; if (s <= 0) return pal[i]; }
      return pal[pal.length - 1];
    };
    const shade = (x, y, k) => { const c = get(x, y); px(x, y, [c[0] * k, c[1] * k, c[2] * k], c[3]); };
    paint({ px, get, fill, pick, shade, r });
    return data;
  }

  /* --- Палитры --- */
  const P = {
    snow: ["#f2f5fc", "#e6ecf7", "#dbe3f2", "#ffffff"],
    dirt: ["#7a5536", "#6b4a2f", "#86603e", "#5e3f27", "#93694a"],
    stone: ["#8a8a92", "#7f7f87", "#94949c", "#73737b", "#9c9ca4"],
    leaf: ["#2c4a37", "#36583f", "#24402f", "#1c3326", "#3f6a4b"],
    ice: ["#9cc4f5", "#a9cdf7", "#8fb8ef", "#b8d6fa"],
    plank: ["#7b5a3a", "#73543a", "#836240"],
    dark: ["#4a3222", "#432d1e", "#523828"]
  };

  /* Снежная «шапка» на боковой грани */
  function snowFringe(t, depth) {
    for (let x = 0; x < 16; x++) {
      const d = depth + Math.floor(t.r() * 3) - (x % 5 === 2 ? 1 : 0);
      for (let y = 0; y < d; y++) t.px(x, y, t.pick(P.snow, [5, 3, 2, 1]));
      t.px(x, d, "#c9d3e6");
    }
  }

  const PAINT = {
    snow_top: (t) => { t.fill(P.snow, [6, 4, 2, 1]); for (let i = 0; i < 6; i++) t.px(Math.floor(t.r() * 16), Math.floor(t.r() * 16), "#d0d9ec"); },
    dirt: (t) => { t.fill(P.dirt, [4, 3, 2, 2, 1]); for (let i = 0; i < 5; i++) t.px(Math.floor(t.r() * 16), Math.floor(t.r() * 16), "#9a9a9a"); },
    snow_side: (t) => { PAINT.dirt(t); snowFringe(t, 4); },
    stone: (t) => {
      t.fill(P.stone, [5, 4, 3, 2, 1]);
      for (let i = 0; i < 4; i++) { const x = Math.floor(t.r() * 13), y = Math.floor(t.r() * 15); for (let k = 0; k < 3; k++) t.px(x + k, y + (k === 2 ? 1 : 0), "#66666e"); }
    },
    stone_snow: (t) => { PAINT.stone(t); snowFringe(t, 3); },
    cobble: (t) => {
      t.fill(["#5c5c64"]);
      const stones = [[0, 0, 6, 5], [7, 0, 9, 4], [0, 6, 4, 5], [5, 5, 6, 6], [12, 5, 4, 5], [0, 12, 7, 4], [8, 12, 8, 4], [12, 11, 4, 1]];
      stones.forEach(([x0, y0, w, h]) => {
        const base = t.pick(["#8c8c94", "#9a9aa2", "#7e7e86"]);
        for (let y = y0; y < Math.min(16, y0 + h - 1); y++) for (let x = x0; x < Math.min(16, x0 + w - 1); x++) {
          const edgeT = y === y0, edgeL = x === x0, edgeB = y === y0 + h - 2, edgeR = x === x0 + w - 2;
          let c = hex(base); const k = edgeT || edgeL ? 1.15 : edgeB || edgeR ? .78 : .92 + t.r() * .16;
          t.px(x, y, [c[0] * k, c[1] * k, c[2] * k]);
        }
      });
    },
    cobble_snow: (t) => { PAINT.cobble(t); snowFringe(t, 3); },
    ice: (t) => {
      t.fill(P.ice, [5, 3, 3, 1]);
      for (let i = 0; i < 16; i++) { if ((i + 3) % 7 < 2) continue; t.px(i, (i * 2 + 3) % 16, "#d2e4ff"); t.px(i, (i * 2 + 4) % 16, "#c4dcff"); }
      for (let i = 0; i < 6; i++) t.px(11 - i, 2 + i, "#eef5ff");
    },
    ice_deep: (t) => { t.fill(["#6f95d6", "#7aa0de", "#668ccd", "#82a8e4"]); for (let i = 0; i < 10; i++) t.px((i * 5) % 16, (i * 3) % 16, "#a4c2f0"); },
    log: (t) => {
      for (let x = 0; x < 16; x++) {
        const col = ["#3d2a1a", "#4a3320", "#2f2014", "#45301e"][(x * 7 + 3) % 4];
        for (let y = 0; y < 16; y++) t.px(x, y, t.r() < .82 ? col : t.pick(["#2a1c11", "#553b25"]));
      }
      for (let i = 0; i < 5; i++) { const x = Math.floor(t.r() * 16), y = Math.floor(t.r() * 12); for (let k = 0; k < 4; k++) t.px(x, y + k, "#24180e"); }
    },
    log_top: (t) => {
      for (let y = 0; y < 16; y++) for (let x = 0; x < 16; x++) {
        const d = Math.max(Math.abs(x - 7.5), Math.abs(y - 7.5));
        let c = d > 6.5 ? "#3d2a1a" : (Math.floor(d) % 2 ? "#8a6440" : "#a07a52");
        t.px(x, y, c);
      }
      t.px(7, 7, "#6e4e30"); t.px(8, 8, "#6e4e30");
    },
    leaves: (t) => {
      t.fill(P.leaf, [4, 3, 3, 2, 1]);
      for (let i = 0; i < 14; i++) t.px(Math.floor(t.r() * 16), Math.floor(t.r() * 16), "#14261b");
      for (let i = 0; i < 8; i++) t.px(Math.floor(t.r() * 16), Math.floor(t.r() * 16), "#4f7d5c");
    },
    leaves_snow: (t) => { PAINT.leaves(t); snowFringe(t, 4); },
    leaves_top: (t) => { t.fill(P.snow, [6, 4, 2, 1]); for (let i = 0; i < 22; i++) t.px(Math.floor(t.r() * 16), Math.floor(t.r() * 16), t.pick(P.leaf)); },
    planks: (t) => {
      for (let y = 0; y < 16; y++) {
        const row = Math.floor(y / 4), tint = [1, .93, 1.05, .97][row], seam = y % 4 === 3;
        for (let x = 0; x < 16; x++) {
          const b = hex(t.pick(P.plank)), k = seam ? .62 : tint * (.94 + t.r() * .1);
          t.px(x, y, [b[0] * k, b[1] * k, b[2] * k]);
        }
        if (!seam) { const gx = Math.floor(t.r() * 14); t.px(gx, y, "#5e4329"); t.px(gx + 1, y, "#5e4329"); }
      }
      [[1, 1], [14, 1], [6, 5], [9, 9], [1, 13], [14, 13]].forEach(([x, y]) => t.px(x, y, "#9a7a54"));
    },
    planks_dark: (t) => { PAINT.planks(t); for (let y = 0; y < 16; y++) for (let x = 0; x < 16; x++) t.shade(x, y, .62); },
    window: (t) => {
      for (let y = 0; y < 16; y++) for (let x = 0; x < 16; x++) {
        const frame = x === 0 || y === 0 || x === 15 || y === 15 || x === 7 || x === 8 || y === 7 || y === 8;
        if (frame) t.px(x, y, (x === 0 || y === 0) ? "#6a4a2e" : "#4e3520");
        else { const g = .82 + (1 - y / 16) * .25; t.px(x, y, [255 * g, 200 * g, 120 * g]); }
      }
      [[2, 2], [3, 2], [2, 3], [10, 10], [11, 10]].forEach(([x, y]) => t.px(x, y, "#fff4d8"));
    },
    path: (t) => { t.fill(["#8b6a45", "#7d5f3d", "#967450", "#6f5434"], [4, 3, 2, 1]); for (let i = 0; i < 10; i++) t.px(Math.floor(t.r() * 16), Math.floor(t.r() * 16), t.pick(["#e6ecf7", "#a3a3a3"])); },
    door: (t) => {
      PAINT.planks(t);
      for (let y = 0; y < 16; y++) { t.px(0, y, "#3e2a18"); t.px(15, y, "#3e2a18"); }
      for (let x = 0; x < 16; x++) { t.px(x, 0, "#3e2a18"); t.px(x, 8, "#4e3520"); }
      t.px(12, 9, "#d9b45a"); t.px(12, 10, "#b8923a");
      for (let y = 2; y < 6; y++) for (let x = 3; x < 13; x++) t.px(x, y, (x === 7 || x === 8) ? "#4e3520" : "#ffd590");
    },
    lantern: (t) => {
      t.fill(["#2a2a30"]);
      for (let y = 3; y < 13; y++) for (let x = 3; x < 13; x++) t.px(x, y, (x + y) % 5 ? "#ffcf7a" : "#ffe7b0");
      for (let x = 2; x < 14; x++) { t.px(x, 2, "#3a3a42"); t.px(x, 13, "#3a3a42"); }
    },
    orn_r: (t) => ornament(t, ["#ff5a6e", "#d9334e", "#a51d32"]),
    orn_b: (t) => ornament(t, ["#7ab8ff", "#4a8ae8", "#2a5fb8"]),
    orn_g: (t) => ornament(t, ["#7be0a0", "#3fae6a", "#1f7a44"]),
    star: (t) => {
      for (let y = 0; y < 16; y++) for (let x = 0; x < 16; x++) {
        const d = Math.abs(x - 7.5) + Math.abs(y - 7.5), c = Math.max(Math.abs(x - 7.5), Math.abs(y - 7.5));
        t.px(x, y, d < 3.2 ? "#fffbe6" : d < 5.2 ? "#ffe79a" : (Math.abs(x - 7.5) < 1 || Math.abs(y - 7.5) < 1) ? "#ffd56a" : c > 6.6 ? "#c98a1c" : t.pick(["#f2b84a", "#eaa93a", "#f6c45a"]));
      }
    },
    fire: (t) => {
      t.fill(["#2a1408"]);
      for (let x = 0; x < 16; x++) { const h = 6 + Math.floor(Math.abs(Math.sin(x * 1.7)) * 8 + t.r() * 3); for (let y = 16 - h; y < 16; y++) t.px(x, y, y > 16 - h * .4 ? "#ffd36a" : y > 16 - h * .7 ? "#ff9a3a" : "#e8501e"); }
    },
    bell: (t) => { t.fill(["#e0a83a", "#f0bd52", "#c98d24"]); for (let x = 0; x < 16; x++) { t.px(x, 0, "#8a5f14"); t.px(x, 15, "#8a5f14"); } for (let y = 2; y < 8; y++) t.px(4, y, "#ffe29a"); },
    melon: (t) => {
      for (let x = 0; x < 16; x++) {
        const stripe = [1, 2, 6, 7, 11, 12].includes(x), edge = [0, 3, 5, 8, 10, 13].includes(x);
        for (let y = 0; y < 16; y++) {
          const jag = (y * 7 + x * 3) % 9 === 0;
          t.px(x, y, stripe !== jag ? t.pick(["#3f9a4a", "#388f44", "#46a452"]) : edge ? t.pick(["#68be62", "#62b85c"]) : t.pick(["#82d474", "#7acc6c", "#8ada7c", "#74c666"]));
        }
      }
    },
    melon_top: (t) => { PAINT.melon(t); for (let y = 5; y < 11; y++) for (let x = 5; x < 11; x++) t.shade(x, y, 1.1); t.px(7, 7, "#7a5a2a"); t.px(8, 8, "#7a5a2a"); },
    melon_cut: (t) => {
      for (let y = 0; y < 16; y++) for (let x = 0; x < 16; x++) {
        const e = Math.min(x, y, 15 - x, 15 - y);
        t.px(x, y, e === 0 ? "#2f8a54" : e === 1 ? "#cfe8c4" : t.pick(["#ff5a6e", "#f0485d", "#ff6e80", "#e8404f"], [4, 3, 2, 1]));
      }
      [[4, 5], [9, 4], [6, 9], [11, 9], [4, 12], [9, 12], [7, 6]].forEach(([x, y]) => { t.px(x, y, "#2a1a22"); t.px(x, y + 1, "#3a2a2e"); });
    },
    farmland: (t) => {
      for (let y = 0; y < 16; y++) for (let x = 0; x < 16; x++) t.px(x, y, y % 4 === 0 ? "#3e2818" : t.pick(["#5a3a22", "#64432a", "#4e321d"]));
    },
    water: (t) => { t.fill(["#2a4f9a", "#2f58a4", "#264890", "#3460aa"], [4, 3, 2, 1]); for (let i = 0; i < 12; i++) { const x = Math.floor(t.r() * 14), y = Math.floor(t.r() * 16); t.px(x, y, "#5a86d0"); t.px(x + 1, y, "#5a86d0"); } },
    wool_red: (t) => { t.fill(["#c4263c", "#b8223a", "#d02c44", "#a81e34"]); },
    wool_green: (t) => { t.fill(["#3f9a52", "#368a48", "#48a85c", "#2f7c40"]); },
    wool_white: (t) => { t.fill(["#eceef4", "#e2e5ec", "#f6f7fb", "#d8dce6"]); },
    gold: (t) => { t.fill(["#f2c94c", "#e8b93a", "#ffd866", "#d9a52a"]); for (let x = 0; x < 16; x++) { t.px(x, 0, "#fff0a8"); t.px(x, 15, "#a8781a"); } },
    chest: (t) => {
      PAINT.planks(t);
      for (let i = 0; i < 16; i++) { t.px(i, 0, "#2a1c11"); t.px(i, 15, "#2a1c11"); t.px(0, i, "#2a1c11"); t.px(15, i, "#2a1c11"); t.px(i, 5, "#2a1c11"); }
      for (let y = 4; y < 8; y++) for (let x = 7; x < 9; x++) t.px(x, y, "#d9d9e0");
    },
    barrel: (t) => {
      for (let x = 0; x < 16; x++) for (let y = 0; y < 16; y++) t.px(x, y, x % 4 === 0 ? "#4a3220" : t.pick(P.plank));
      for (let x = 0; x < 16; x++) { t.px(x, 2, "#3a3a42"); t.px(x, 13, "#3a3a42"); }
    },
    barrel_top: (t) => { PAINT.log_top(t); for (let y = 0; y < 16; y++) for (let x = 0; x < 16; x++) if (Math.max(Math.abs(x - 7.5), Math.abs(y - 7.5)) > 6.5) t.px(x, y, "#3a3a42"); },
    hay: (t) => { for (let y = 0; y < 16; y++) for (let x = 0; x < 16; x++) t.px(x, y, (y === 3 || y === 12) ? "#7a3a1a" : t.pick(["#d9b44a", "#c9a03a", "#e6c45a", "#b88e2e"])); },
    snow_block: (t) => PAINT.snow_top(t),
    coal: (t) => { PAINT.stone(t); for (let i = 0; i < 8; i++) { const x = Math.floor(t.r() * 14), y = Math.floor(t.r() * 14); t.px(x, y, "#1a1a1e"); t.px(x + 1, y, "#26262c"); } },
    gift_r: (t) => { t.fill(["#d6283e", "#c4223a"]); for (let i = 0; i < 16; i++) { t.px(7, i, "#ffd36a"); t.px(8, i, "#f0bd52"); t.px(i, 7, "#ffd36a"); t.px(i, 8, "#f0bd52"); } },
    gift_b: (t) => { t.fill(["#3a6ad8", "#3460c8"]); for (let i = 0; i < 16; i++) { t.px(7, i, "#fff6ec"); t.px(8, i, "#e6e6ee"); t.px(i, 7, "#fff6ec"); t.px(i, 8, "#e6e6ee"); } },
    gift_g: (t) => { t.fill(["#2f9a5c", "#2a8a52"]); for (let i = 0; i < 16; i++) { t.px(7, i, "#ff5a6e"); t.px(8, i, "#d9334e"); t.px(i, 7, "#ff5a6e"); t.px(i, 8, "#d9334e"); } },
    emerald_ore: (t) => {
      PAINT.stone(t);
      [[2, 3], [9, 2], [5, 8], [11, 9], [3, 12], [12, 13]].forEach(([x, y]) => {
        t.px(x, y, "#1fa860"); t.px(x + 1, y, "#4ae08e"); t.px(x, y + 1, "#178a4a"); t.px(x + 1, y + 1, "#2fd07a");
        if (x % 2) { t.px(x + 2, y + 1, "#178a4a"); t.px(x + 1, y - 1, "#b8ffd8"); } else t.px(x, y - 1, "#b8ffd8");
      });
    },
    emerald: (t) => { t.fill(["#2fd07a", "#24b866", "#4ae08e"]); for (let x = 0; x < 16; x++) { t.px(x, 0, "#9af0c0"); t.px(x, 15, "#178a4a"); } },
    redstone: (t) => { t.fill(["#ff3a3a", "#d92a2a"]); },
    stem: (t) => { t.fill(["#6fc24a", "#5aa83a", "#86d65e"]); for (let y = 0; y < 16; y += 3) t.px((y * 5) % 16, y, "#3f8a2a"); },
    iron: (t) => { t.fill(["#d8dbe2", "#cfd2da", "#e4e6ec", "#c4c8d0"], [4, 3, 2, 1]); for (let i = 0; i < 16; i++) { t.px(i, 0, "#f2f3f7"); t.px(0, i, "#f2f3f7"); t.px(i, 15, "#9a9ea8"); t.px(15, i, "#9a9ea8"); } [[3, 3], [12, 3], [3, 12], [12, 12]].forEach(([x, y]) => { t.px(x, y, "#8a8e98"); t.px(x + 1, y + 1, "#f6f7fa"); }); },
    copper: (t) => { t.fill(["#c8724a", "#b8653e", "#d6825a", "#a85a36"], [4, 3, 2, 1]); for (let i = 0; i < 16; i++) { t.px(i, 0, "#e8a07a"); t.px(0, i, "#e8a07a"); t.px(i, 15, "#7a3e22"); t.px(15, i, "#7a3e22"); } for (let i = 0; i < 6; i++) t.px(Math.floor(t.r() * 16), Math.floor(t.r() * 16), "#5fb89a"); },
    paper: (t) => { t.fill(["#f4ecd8", "#efe5ce", "#f8f2e2"]); for (let y = 4; y < 14; y += 2) for (let x = 3; x < 13; x++) if (t.r() > .25) t.px(x, y, "#8a7a64"); for (let x = 0; x < 16; x++) { t.px(x, 0, "#d9cdb2"); t.px(x, 15, "#c9bc9e"); } },
    melon_snow: (t) => { PAINT.melon(t); snowFringe(t, 3); },
    melon_cut_snow: (t) => { PAINT.melon_cut(t); snowFringe(t, 2); },
    carrot: (t) => { t.fill(["#f08a24", "#e07a1a", "#ff9a3a"]); for (let x = 0; x < 16; x += 4) t.px(x, (x * 3) % 16, "#b8601a"); },
    wreath: (t) => { t.fill(P.leaf, [4, 3, 3, 2, 1]); for (let i = 0; i < 9; i++) t.px(Math.floor(t.r() * 16), Math.floor(t.r() * 16), t.pick(["#ff5a6e", "#ffd36a"])); },
    glass_green: (t) => { t.fill(["#5fd08a"]); for (let x = 0; x < 16; x++) { t.px(x, 0, "#c8f5d8"); t.px(0, x, "#c8f5d8"); t.px(x, 15, "#2f9a5c"); t.px(15, x, "#2f9a5c"); } }
  };
  function ornament(t, c) {
    t.fill(["#1c3326"]);
    for (let y = 0; y < 16; y++) for (let x = 0; x < 16; x++) {
      const d = Math.hypot(x - 7.5, y - 7.5);
      if (d < 7.5) t.px(x, y, d < 2.5 && x < 8 && y < 8 ? "#ffffff" : d < 5 ? c[0] : d < 6.6 ? c[1] : c[2]);
    }
  }

  /* --- Слои (каждый — отдельная текстура массива) --- */
  const LAYER_NAMES = Object.keys(PAINT);
  const L = {}; LAYER_NAMES.forEach((n, i) => (L[n] = i));
  const EMIT_LAYERS = new Set(["window", "lantern", "orn_r", "orn_b", "orn_g", "star", "fire", "bell", "glass_green", "redstone"].map((n) => L[n]));
  const TEX = {}; LAYER_NAMES.forEach((n, i) => (TEX[n] = T16(1000 + i * 77, PAINT[n])));

  /** Рисует текстуру в canvas (для лого, превью, витрины) */
  function texCanvas(name, scale) {
    const s = scale || 1, c = document.createElement("canvas");
    c.width = c.height = 16 * s;
    const g = c.getContext("2d"), d = TEX[name];
    for (let y = 0; y < 16; y++) for (let x = 0; x < 16; x++) { const i = (y * 16 + x) * 4; g.fillStyle = `rgba(${d[i]},${d[i + 1]},${d[i + 2]},${d[i + 3] / 255})`; g.fillRect(x * s, y * s, s, s); }
    return c;
  }

  /* ================= БЛОКИ ================= */
  /* id → { t: верх, s: бок, b: низ, snow: можно ли покрыть снегом, ss: бок под снегом } */
  const BLOCKS = {
    1: { t: "snow_top", s: "snow_side", b: "dirt" },
    2: { t: "dirt", s: "dirt", b: "dirt", snow: 1, ss: "snow_side" },
    3: { t: "stone", s: "stone", b: "stone", snow: 1, ss: "stone_snow" },
    4: { t: "ice", s: "ice", b: "ice" },
    5: { t: "log_top", s: "log", b: "log_top", snow: 1 },
    6: { t: "leaves", s: "leaves", b: "leaves", snow: 1, ss: "leaves_snow", st: "leaves_top" },
    7: { t: "planks", s: "planks", b: "planks", snow: 1 },
    8: { t: "planks_dark", s: "planks_dark", b: "planks_dark", snow: 1 },
    9: { t: "window", s: "window", b: "window" },
    10: { t: "lantern", s: "lantern", b: "lantern" },
    11: { t: "cobble", s: "cobble", b: "cobble", snow: 1, ss: "cobble_snow" },
    12: { t: "path", s: "dirt", b: "dirt" },
    13: { t: "planks", s: "planks", b: "planks", snow: 1 },
    14: { t: "door", s: "door", b: "door" },
    15: { t: "orn_r", s: "orn_r", b: "orn_r" }, 16: { t: "orn_b", s: "orn_b", b: "orn_b" }, 17: { t: "star", s: "star", b: "star" },
    18: { t: "fire", s: "fire", b: "fire" }, 19: { t: "orn_g", s: "orn_g", b: "orn_g" }, 20: { t: "ice_deep", s: "ice_deep", b: "ice_deep" },
    21: { t: "bell", s: "bell", b: "bell" },
    22: { t: "barrel_top", s: "barrel", b: "barrel_top", snow: 1 }, 23: { t: "hay", s: "hay", b: "hay", snow: 1 },
    24: { t: "snow_block", s: "snow_block", b: "snow_block" }, 25: { t: "coal", s: "coal", b: "coal" },
    26: { t: "gift_r", s: "gift_r", b: "gift_r" }, 27: { t: "gift_b", s: "gift_b", b: "gift_b" }, 28: { t: "gift_g", s: "gift_g", b: "gift_g" },
    29: { t: "melon_top", s: "melon", b: "melon" }, 30: { t: "farmland", s: "dirt", b: "dirt" }, 31: { t: "water", s: "water", b: "water" },
    32: { t: "wool_red", s: "wool_red", b: "wool_red" }, 33: { t: "wool_white", s: "wool_white", b: "wool_white" }, 34: { t: "gold", s: "gold", b: "gold" },
    35: { t: "chest", s: "chest", b: "chest" }, 36: { t: "emerald", s: "emerald", b: "emerald" }, 37: { t: "glass_green", s: "glass_green", b: "glass_green" },
    38: { t: "redstone", s: "redstone", b: "redstone" }, 39: { t: "log_top", s: "log", b: "log_top" },
    40: { t: "iron", s: "iron", b: "iron", snow: 0 }, 41: { t: "copper", s: "copper", b: "copper" },
    42: { t: "emerald_ore", s: "emerald_ore", b: "emerald_ore" }
  };
  const ID = { AIR: 0, SNOW: 1, DIRT: 2, STONE: 3, ICE: 4, LOG: 5, LEAF: 6, PLANK: 7, ROOF: 8, WIN: 9, LANT: 10, COBBLE: 11, PATH: 12, FENCE: 13, DOOR: 14, ORN_R: 15, ORN_B: 16, STAR: 17, FIRE: 18, ORN_G: 19, DEEPICE: 20, BELL: 21, BARREL: 22, HAY: 23, SNOWBLOCK: 24, COAL: 25, GIFT_R: 26, GIFT_B: 27, GIFT_G: 28, MELON: 29, FARM: 30, WATER: 31, WOOL_R: 32, WOOL_W: 33, GOLD: 34, CHEST: 35, EMERALD: 36, GREEN: 37, RED: 38, LOGX: 39, IRON: 40, COPPER: 41, EMERALD_ORE: 42 };

  /* ================= ШЕЙДЕРЫ ================= */
  const MAXL = 32;
  const LIGHT_GLSL = `
    uniform float uTime; uniform int uCount; uniform vec4 uL[${MAXL}]; uniform vec3 uLC[${MAXL}];
    uniform vec3 uMoon; uniform vec3 uMoonC; uniform vec3 uAmb; uniform vec3 uCam; uniform vec3 uFog; uniform float uFogD;
    vec3 lightAt(vec3 p, vec3 n){
      vec3 l = uAmb * (0.55 + 0.45*max(n.y,0.0)) + uMoonC * max(dot(n, uMoon), 0.0);
      for (int i = 0; i < ${MAXL}; i++) {
        if (i >= uCount) break;
        vec3 d = uL[i].xyz - p; float dist = length(d); float r = uL[i].w;
        if (dist < r) { float att = 1.0 - dist/r; att *= att; float ndl = max(dot(n, d/max(dist,0.001)), 0.0)*0.8 + 0.2; l += uLC[i]*att*ndl; }
      }
      return l;
    }
    vec3 fogIt(vec3 c, vec3 p){ if (uFogD <= 0.0) return c; float f = 1.0 - exp(-pow(length(p-uCam)*uFogD, 1.5)); return mix(c, uFog, f); }`;

  function lightUniforms(o) {
    o = o || {};
    return {
      uTime: { value: 0 }, uCount: { value: 0 },
      uL: { value: Array.from({ length: MAXL }, () => new THREE.Vector4()) },
      uLC: { value: Array.from({ length: MAXL }, () => new THREE.Vector3()) },
      uMoon: { value: new THREE.Vector3(-0.45, 0.62, -0.64).normalize() },
      uMoonC: { value: new THREE.Vector3(...(o.moon || [0.33, 0.37, 0.52])) },
      uAmb: { value: new THREE.Vector3(...(o.amb || [0.25, 0.3, 0.5])) },
      uCam: { value: new THREE.Vector3() },
      uFog: { value: new THREE.Color(...(o.fog || [0.035, 0.05, 0.11])) },
      uFogD: { value: o.fogD === undefined ? 0.0085 : o.fogD }
    };
  }

  let ARRAY_TEX = null;
  function arrayTexture() {
    if (ARRAY_TEX) return ARRAY_TEX;
    const n = LAYER_NAMES.length, data = new Uint8Array(16 * 16 * 4 * n);
    LAYER_NAMES.forEach((name, i) => {
      // слои в DataArrayTexture идут снизу вверх — переворачиваем строки
      const src = TEX[name];
      for (let y = 0; y < 16; y++) data.set(src.subarray((15 - y) * 64, (16 - y) * 64), i * 1024 + y * 64);
    });
    const t = new THREE.DataArrayTexture(data, 16, 16, n);
    t.magFilter = THREE.NearestFilter;
    t.minFilter = THREE.NearestMipmapLinearFilter;
    t.generateMipmaps = true;
    t.colorSpace = THREE.NoColorSpace;
    t.needsUpdate = true;
    ARRAY_TEX = t;
    return t;
  }

  /** Материал блоков: текстура 16×16 + свет + AO + туман.
   *  UV приходят атрибутом в «блочных» единицах (1 блок = 1), поэтому
   *  у любой коробки — хоть целый блок, хоть столбик забора 4×16 px —
   *  плотность пикселей одна и та же, как в игре. */
  function blockMaterial(uniforms, opts) {
    opts = opts || {};
    uniforms.uTex = { value: arrayTexture() };
    return new THREE.ShaderMaterial({
      uniforms, vertexColors: true, transparent: !!opts.transparent, depthWrite: !opts.transparent,
      vertexShader: `attribute vec3 aux; varying vec3 vCol; varying vec3 vN; varying vec3 vW; varying vec3 vAux; varying vec2 vUv;
        void main(){ vCol = color; vUv = uv; vN = normalize(mat3(modelMatrix) * normal); vAux = aux; vec4 w = modelMatrix * vec4(position,1.0); vW = w.xyz; gl_Position = projectionMatrix * viewMatrix * w; }`,
      fragmentShader: `precision highp sampler2DArray; uniform sampler2DArray uTex; ${LIGHT_GLSL}
        #define WATER_L ${L.water}.0
        varying vec3 vCol; varying vec3 vN; varying vec3 vW; varying vec3 vAux; varying vec2 vUv;
        void main(){
          vec3 n = normalize(vN);
          vec2 uv = vUv;
          if (abs(vAux.x - WATER_L) < 0.5) uv += vec2(sin(uTime*0.6 + vUv.y*1.3)*0.05, uTime*0.09);
          vec2 f = clamp(fract(uv), 0.0005, 0.9995);
          vec4 tx = textureGrad(uTex, vec3(f, vAux.x), dFdx(vUv), dFdy(vUv));
          ${opts.cutout ? "if (tx.a < 0.5) discard;" : ""}
          vec3 col;
          if (vAux.y > 0.5) {
            float fl = 0.9 + 0.1*sin(uTime*6.0 + vAux.z*1.7)*sin(uTime*2.3 + vAux.z*0.9);
            col = tx.rgb * vCol * 1.3 * fl;
          } else {
            col = tx.rgb * vCol * lightAt(vW, n);
            if (n.y > 0.5 && tx.b > 0.86 && tx.r > 0.84) {             // искры на снегу
              float s = fract(sin(dot(floor(vW*16.0), vec3(12.9898,78.233,37.719)))*43758.5453);
              if (s > 0.995) col += vec3(0.8,0.88,1.0) * pow(0.5+0.5*sin(uTime*2.5 + s*300.0), 8.0) * 0.9;
            }
          }
          gl_FragColor = vec4(fogIt(col, vW), ${opts.alpha ? opts.alpha.toFixed(3) : "1.0"});
        }`
    });
  }

  /** Материал сущностей (скины, духи): текстура 2D + тот же свет */
  function entityMaterial(uniforms, map, o) {
    o = o || {};
    const u = Object.assign({}, uniforms, { uMap: { value: map }, uEmit: { value: o.emit || 0 }, uAlpha: { value: o.alpha === undefined ? 1 : o.alpha } });
    return new THREE.ShaderMaterial({
      uniforms: u, transparent: !!o.transparent, side: o.double ? THREE.DoubleSide : THREE.FrontSide, depthWrite: !o.transparent,
      vertexColors: !!o.vcol,
      vertexShader: `varying vec2 vUv; varying vec3 vN; varying vec3 vW; varying vec3 vC;
        void main(){ vUv = uv; ${o.vcol ? "vC = color;" : "vC = vec3(1.0);"} vN = normalize(mat3(modelMatrix) * normal); vec4 w = modelMatrix * vec4(position,1.0); vW = w.xyz; gl_Position = projectionMatrix * viewMatrix * w; }`,
      fragmentShader: `uniform sampler2D uMap; uniform float uEmit; uniform float uAlpha; ${LIGHT_GLSL}
        varying vec2 vUv; varying vec3 vN; varying vec3 vW; varying vec3 vC;
        void main(){
          vec4 tx = ${o.vcol ? "vec4(vC, 1.0)" : "texture2D(uMap, vUv)"};
          if (tx.a < 0.5) discard;
          vec3 n = normalize(vN);
          ${o.double ? "if (!gl_FrontFacing) n = -n;" : ""}
          vec3 col = tx.rgb * lightAt(vW, n);
          col = mix(col, tx.rgb * 1.15, uEmit);
          gl_FragColor = vec4(fogIt(col, vW), uAlpha * ${o.transparent ? "tx.a" : "1.0"});
        }`
    });
  }

  /* ================= ГЕОМЕТРИЯ ================= */
  /* Грани коробки [x0..x1]×[y0..y1]×[z0..z1]; углы против часовой (снаружи):
     низ-лево, низ-право, верх-право, верх-лево. tu/tv — откуда брать UV. */
  const FACES = [
    { n: [1, 0, 0], c: [[1, 0, 1], [1, 0, 0], [1, 1, 0], [1, 1, 1]], u: [2, -1], v: [1, 1] },
    { n: [-1, 0, 0], c: [[0, 0, 0], [0, 0, 1], [0, 1, 1], [0, 1, 0]], u: [2, 1], v: [1, 1] },
    { n: [0, 1, 0], c: [[0, 1, 1], [1, 1, 1], [1, 1, 0], [0, 1, 0]], u: [0, 1], v: [2, -1] },
    { n: [0, -1, 0], c: [[0, 0, 0], [1, 0, 0], [1, 0, 1], [0, 0, 1]], u: [0, 1], v: [2, 1] },
    { n: [0, 0, 1], c: [[0, 0, 1], [1, 0, 1], [1, 1, 1], [0, 1, 1]], u: [0, 1], v: [1, 1] },
    { n: [0, 0, -1], c: [[1, 0, 0], [0, 0, 0], [0, 1, 0], [1, 1, 0]], u: [0, -1], v: [1, 1] }
  ];
  const FIT_UV = [[0, 0], [1, 0], [1, 1], [0, 1]];

  function GeoBuilder() {
    const pos = [], nor = [], col = [], aux = [], uv = [], idx = [];
    return {
      /** quad: 4 угла, нормаль, слой, свечение, яркость по углам, uv по углам */
      quad(pts, n, layer, emis, shade, uvs, seed) {
        const b = pos.length / 3;
        for (let i = 0; i < 4; i++) {
          pos.push(pts[i][0], pts[i][1], pts[i][2]); nor.push(n[0], n[1], n[2]);
          const s = shade[i]; col.push(s, s, s);
          aux.push(layer, emis, seed || 0); uv.push(uvs[i][0], uvs[i][1]);
        }
        // разворот диагонали, чтобы AO ложился ровно
        if (shade[0] + shade[2] < shade[1] + shade[3]) idx.push(b + 1, b + 2, b + 3, b + 1, b + 3, b);
        else idx.push(b, b + 1, b + 2, b, b + 2, b + 3);
      },
      build() {
        const geo = new THREE.BufferGeometry();
        geo.setAttribute("position", new THREE.Float32BufferAttribute(pos, 3));
        geo.setAttribute("normal", new THREE.Float32BufferAttribute(nor, 3));
        geo.setAttribute("color", new THREE.Float32BufferAttribute(col, 3));
        geo.setAttribute("aux", new THREE.Float32BufferAttribute(aux, 3));
        geo.setAttribute("uv", new THREE.Float32BufferAttribute(uv, 2));
        geo.setIndex(pos.length / 3 > 65535 ? new THREE.Uint32BufferAttribute(idx, 1) : new THREE.Uint16BufferAttribute(idx, 1));
        geo.computeBoundingSphere();
        return geo;
      }
    };
  }
  const projUV = (f, p) => [p[f.u[0]] * f.u[1], p[f.v[0]] * f.v[1]];

  /**
   * Мешер сетки блоков. get(x,y,z) → id (0 — воздух).
   * o: { sx, sy, sz, ox, oy, oz, snow, builder }
   */
  function meshGrid(o) {
    const { sx, sy, sz, get } = o, ox = o.ox || 0, oy = o.oy || 0, oz = o.oz || 0;
    const solid = (x, y, z) => { const id = get(x, y, z); return id !== 0 && !(BLOCKS[id] && BLOCKS[id].glass); };
    const gb = o.builder || GeoBuilder();
    const AO = [0.5, 0.7, 0.86, 1.0];
    for (let y = 0; y < sy; y++) for (let z = 0; z < sz; z++) for (let x = 0; x < sx; x++) {
      const id = get(x, y, z);
      if (!id) continue;
      const def = BLOCKS[id] || BLOCKS[3];
      const capped = def.snow && !get(x, y + 1, z) && o.snow !== false;
      const jitter = 0.95 + (((x * 73856093) ^ (y * 19349663) ^ (z * 83492791)) & 255) / 255 * 0.1;
      for (const f of FACES) {
        const n = f.n;
        if (y === 0 && n[1] < 0 && !o.bottom) continue;
        if (get(x + n[0], y + n[1], z + n[2])) continue;
        let layerName = n[1] > 0 ? def.t : n[1] < 0 ? def.b : def.s;
        if (capped) { if (n[1] > 0) layerName = def.st || "snow_top"; else if (n[1] === 0 && def.ss) layerName = def.ss; }
        const layer = L[layerName], emis = EMIT_LAYERS.has(layer) ? 1 : 0;
        const a = n[0] ? 0 : n[1] ? 1 : 2, t1 = (a + 1) % 3, t2 = (a + 2) % 3;
        const pts = [], sh = [], uvs = [];
        for (const c of f.c) {
          const p = [x + c[0] + ox, y + c[1] + oy, z + c[2] + oz];
          const ob = [x + n[0], y + n[1], z + n[2]];
          const d1 = [0, 0, 0], d2 = [0, 0, 0]; d1[t1] = c[t1] ? 1 : -1; d2[t2] = c[t2] ? 1 : -1;
          const s1 = solid(ob[0] + d1[0], ob[1] + d1[1], ob[2] + d1[2]) ? 1 : 0, s2 = solid(ob[0] + d2[0], ob[1] + d2[1], ob[2] + d2[2]) ? 1 : 0;
          const cr = solid(ob[0] + d1[0] + d2[0], ob[1] + d1[1] + d2[1], ob[2] + d1[2] + d2[2]) ? 1 : 0;
          const ao = emis ? 1 : AO[s1 && s2 ? 0 : 3 - (s1 + s2 + cr)];
          pts.push(p); sh.push(ao * jitter); uvs.push(projUV(f, [x + c[0], y + c[1], z + c[2]]));
        }
        gb.quad(pts, n, layer, emis, sh, uvs, (x * 13.1 + y * 7.7 + z * 3.3) % 100);
      }
    }
    return o.builder ? gb : gb.build();
  }

  /**
   * Мелкие детали (столбики, фонари, сосульки, скамейки): список коробок.
   * p: { x,y,z, w,h,d, t,s,b — имена текстур (s — все бока, t/b — верх/низ),
   *      e — светится, fit — растянуть всю текстуру на грань, k — яркость, skip:[индексы граней] }
   * Без fit пиксели ложатся по мировой сетке 16 на блок — как в игре.
   */
  function propsGeometry(list, builder) {
    const gb = builder || GeoBuilder();
    list.forEach((p, i) => {
      const lo = [p.x, p.y, p.z], sz = [p.w, p.h, p.d];
      FACES.forEach((f, fi) => {
        if (p.skip && p.skip.includes(fi)) return;
        const nm = f.n[1] > 0 ? (p.t || p.s) : f.n[1] < 0 ? (p.b || p.t || p.s) : (f.n[0] && p.sx) ? p.sx : (f.n[2] && p.sz) ? p.sz : p.s;
        const layer = L[nm], emis = p.e ? 1 : 0, k = p.k || 1;
        const shade = (f.n[1] > 0 ? 1 : f.n[1] < 0 ? .62 : f.n[0] ? .86 : .93) * k;
        const pts = f.c.map((c) => [lo[0] + c[0] * sz[0], lo[1] + c[1] * sz[1], lo[2] + c[2] * sz[2]]);
        const uvs = p.fit ? FIT_UV : f.c.map((c) => projUV(f, [lo[0] + c[0] * sz[0], lo[1] + c[1] * sz[1], lo[2] + c[2] * sz[2]]));
        gb.quad(pts, f.n, layer, emis, [shade, shade, shade, shade], uvs, p.seed === undefined ? i % 100 : p.seed);
      });
    });
    return builder ? gb : gb.build();
  }

  /** Один блок как отдельный меш (центр в 0,0,0) — для движущихся объектов */
  const blockGeoCache = {};
  function blockGeometry(id) {
    if (!blockGeoCache[id]) blockGeoCache[id] = meshGrid({ sx: 1, sy: 1, sz: 1, ox: -.5, oy: -.5, oz: -.5, snow: false, bottom: true, get: (x, y, z) => (x === 0 && y === 0 && z === 0 ? id : 0) });
    return blockGeoCache[id];
  }

  /* ================= СКИН 64×64 ================= */
  /** Оригинальный скин игрока (по нику — свои цвета), с новогодней шапкой во внешнем слое */
  function defaultSkin(seedNick, o) {
    o = o || {};
    const c = document.createElement("canvas"); c.width = 64; c.height = 64;
    const g = c.getContext("2d");
    let h = 7; for (const ch of String(seedNick || "Arbuzik")) h = (h * 31 + ch.charCodeAt(0)) >>> 0;
    const rr = rng(h);
    const pick = (a) => a[Math.floor(rr() * a.length)];
    const skin = o.skin || pick(["#f2c9a1", "#e3b28a", "#c98d62", "#8d5a3c", "#ffdcc0"]);
    const hair = o.hair || pick(["#3b2a1d", "#1e1619", "#c99a3a", "#7a3f1d", "#d4d4e0", "#a8452a"]);
    const shirt = o.shirt || pick(["#3f6fb8", "#2f8a54", "#7a4fd1", "#c4384a", "#d98a2a", "#2a8a9a"]);
    const pants = o.pants || pick(["#2a3352", "#3a2c24", "#24342a", "#3a3a48"]);
    const eye = o.eye || pick(["#2b5a9e", "#2f8a54", "#5a3a1a", "#6a4ab8"]);
    const R = (x, y, w, hh, col) => { g.fillStyle = col; g.fillRect(x, y, w, hh); };
    const tone = (x, y, w, hh, a) => { for (let i = x; i < x + w; i++) for (let j = y; j < y + hh; j++) { const v = rr(); if (v < .35) { g.fillStyle = `rgba(0,0,0,${a * v})`; g.fillRect(i, j, 1, 1); } else if (v > .85) { g.fillStyle = `rgba(255,255,255,${a * .5})`; g.fillRect(i, j, 1, 1); } } };
    // голова: верх, низ, правый бок, лицо, левый бок, затылок
    R(8, 0, 8, 8, hair); R(16, 0, 8, 8, skin);
    R(0, 8, 8, 8, skin); R(0, 8, 8, 3, hair); R(4, 11, 4, 3, hair);
    R(8, 8, 8, 8, skin); R(8, 8, 8, 2, hair); R(8, 10, 1, 1, hair); R(15, 10, 1, 1, hair);
    R(16, 8, 8, 8, skin); R(16, 8, 8, 3, hair); R(16, 11, 4, 3, hair);
    R(24, 8, 8, 8, hair);
    R(9, 12, 2, 1, "#ffffff"); R(13, 12, 2, 1, "#ffffff"); R(10, 12, 1, 1, eye); R(13, 12, 1, 1, eye);
    R(9, 11, 2, 1, "rgba(0,0,0,.25)"); R(13, 11, 2, 1, "rgba(0,0,0,.25)");
    R(11, 13, 2, 1, "rgba(0,0,0,.18)"); R(10, 14, 4, 1, "#9a5a4a"); R(11, 14, 2, 1, "#b8706a");
    tone(0, 0, 32, 16, .1);
    // новогодняя шапка — внешний слой головы
    if (o.hat !== false) {
      g.fillStyle = "#d6283e"; g.fillRect(40, 0, 8, 8); g.fillRect(32, 8, 32, 2);
      g.fillStyle = "#b81e34"; g.fillRect(40, 6, 8, 2); g.fillRect(32, 9, 32, 1);
      g.fillStyle = "#fff6ec"; g.fillRect(32, 10, 32, 2); g.fillRect(44, 1, 3, 3);
      g.fillStyle = "#e6dcd6"; g.fillRect(32, 11, 32, 1);
    }
    // тело
    R(20, 16, 8, 4, shirt); R(28, 16, 8, 4, shirt);
    R(16, 20, 4, 12, shirt); R(20, 20, 8, 12, shirt); R(28, 20, 4, 12, shirt); R(32, 20, 8, 12, shirt);
    R(23, 20, 2, 2, skin); R(20, 30, 8, 2, "#2a1a14"); R(23, 30, 2, 2, "#d9b45a"); R(32, 30, 8, 2, "#2a1a14");
    tone(16, 16, 24, 16, .14);
    // руки
    const arm = (x, y) => { R(x + 4, y, 4, 4, shirt); R(x + 8, y, 4, 4, skin); R(x, y + 4, 16, 12, shirt); R(x, y + 12, 16, 4, skin); tone(x, y, 16, 16, .14); };
    arm(40, 16); arm(32, 48);
    // ноги
    const leg = (x, y) => { R(x + 4, y, 4, 4, pants); R(x + 8, y, 4, 4, "#2a1a14"); R(x, y + 4, 16, 12, pants); R(x, y + 13, 16, 3, "#3a2a20"); R(x, y + 15, 16, 1, "#241812"); tone(x, y, 16, 16, .14); };
    leg(0, 16); leg(16, 48);
    // шарф — внешний слой тела
    if (o.scarf !== false) {
      g.fillStyle = "#d6283e"; g.fillRect(20, 36, 8, 2); g.fillRect(16, 36, 4, 2); g.fillRect(28, 36, 12, 2); g.fillRect(25, 38, 2, 4);
      g.fillStyle = "#fff6ec"; g.fillRect(22, 36, 1, 2); g.fillRect(26, 36, 1, 2); g.fillRect(25, 41, 2, 1);
    }
    return c;
  }

  /** UV-развёртка коробки по раскладке скина Minecraft */
  function skinBoxGeometry(w, h, d, u, v, inflate) {
    const geo = new THREE.BoxGeometry(w + inflate * 2, h + inflate * 2, d + inflate * 2);
    const uv = geo.getAttribute("uv");
    const rect = (face, x, y, rw, rh, flipX, flipY) => {
      const u0 = x / 64, u1 = (x + rw) / 64, vt = 1 - y / 64, vb = 1 - (y + rh) / 64;
      const A = flipX ? [u1, u0] : [u0, u1], B = flipY ? [vb, vt] : [vt, vb];
      uv.setXY(face * 4, A[0], B[0]); uv.setXY(face * 4 + 1, A[1], B[0]); uv.setXY(face * 4 + 2, A[0], B[1]); uv.setXY(face * 4 + 3, A[1], B[1]);
    };
    rect(0, u + d + w, v + d, d, h);          // +x: левая сторона персонажа
    rect(1, u, v + d, d, h);                  // -x: правая сторона
    rect(2, u + d, v, w, d);                  // верх
    rect(3, u + d + w, v, w, d, false, true); // низ
    rect(4, u + d, v + d, w, h);              // лицо
    rect(5, u + 2 * d + w, v + d, w, h);      // спина
    uv.needsUpdate = true;
    return geo;
  }

  /**
   * Гуманоид точно по модели игрока: голова 8³, тело 8×12×4, руки 4 (или 3 — slim) ×12×4,
   * ноги 4×12×4; внешний слой: голова +0.5, остальное +0.25 на сторону (как в игре).
   * Начало координат — у ступней. matFn(texture, isOuter) → материал.
   */
  function human(skinCanvas, matFn, o) {
    o = o || {};
    const tex = new THREE.CanvasTexture(skinCanvas);
    tex.magFilter = THREE.NearestFilter; tex.minFilter = THREE.NearestFilter; tex.generateMipmaps = false; tex.colorSpace = o.srgb ? THREE.SRGBColorSpace : THREE.NoColorSpace;
    const inner = matFn(tex, false), outer = matFn(tex, true);
    const aw = o.slim ? 3 : 4;
    const root = new THREE.Group();
    const part = (w, h, d, u, v, ou, ov, inf, py) => {
      const g = new THREE.Group();
      const a = new THREE.Mesh(skinBoxGeometry(w, h, d, u, v, 0), inner);
      const b = new THREE.Mesh(skinBoxGeometry(w, h, d, ou, ov, inf), outer);
      a.position.y = b.position.y = py; a.castShadow = b.castShadow = true;
      g.add(a, b);
      return g;
    };
    const head = part(8, 8, 8, 0, 0, 32, 0, .5, 4); head.position.y = 24;
    const body = part(8, 12, 4, 16, 16, 16, 32, .25, -6); body.position.y = 24;
    const armR = part(aw, 12, 4, 40, 16, 40, 32, .25, -4); armR.position.set(-4 - aw / 2, 22, 0);
    const armL = part(aw, 12, 4, 32, 48, 48, 48, .25, -4); armL.position.set(4 + aw / 2, 22, 0);
    const legR = part(4, 12, 4, 0, 16, 0, 32, .25, -6); legR.position.set(-2, 12, 0);
    const legL = part(4, 12, 4, 16, 48, 0, 48, .25, -6); legL.position.set(2, 12, 0);
    root.add(head, body, armR, armL, legR, legL);
    root.userData = { head, body, armR, armL, legR, legL, tex };
    return root;
  }
  /** Ходьба/стойка: phase — фаза шага, amp — размах (0 — стоит) */
  function pose(h, phase, amp, o) {
    const p = h.userData, s = Math.sin(phase) * amp;
    p.legR.rotation.x = s; p.legL.rotation.x = -s;
    p.armR.rotation.x = -s * .9 + ((o && o.armR) || 0); p.armL.rotation.x = s * .9 + ((o && o.armL) || 0);
    p.armR.rotation.z = (o && o.armRz) || 0; p.armL.rotation.z = 0;
  }

  /* ================= ПРЕДМЕТЫ 16×16 ================= */
  const ITEMS = {
    sword: { hand: true, title: "Меч", grip: [2, 13], rows: ["..............##", ".............#ww", "............#wl#", "...........#wl#.", "..........#wl#..", ".........#wl#...", "........#wl#....", ".......#wl#.....", "..#...#wl#......", "..##.#wl#.......", "...##wl#........", "...#gg#.........", "..#bbg##........", ".#bb#..##.......", "#bb#............", "##.............."], pal: { "#": "#1e1e26", w: "#e6f0ff", l: "#a8c4e8", b: "#6e4426", g: "#c9a03a" } },
    pickaxe: { hand: true, title: "Кирка", grip: [2, 12], rows: ["....######......", "...#wwllww#.....", "..#wl####lw#....", ".#w#....#b#w#...", ".##.....#b#.##..", "........#b#.....", ".......#b#......", "......#b#.......", ".....#b#........", "....#b#.........", "...#b#..........", "..#b#...........", ".#b#............", "#b#.............", "##..............", "................"], pal: { "#": "#1e1e26", w: "#8ff0f0", l: "#4ac4cc", b: "#6e4426" } },
    hoe: { hand: true, title: "Мотыга", grip: [2, 10], rows: ["....#######.....", "...#wwwwll#.....", "...#####lw#.....", "........#b#.....", ".......#b#......", "......#b#.......", ".....#b#........", "....#b#.........", "...#b#..........", "..#b#...........", ".#b#............", "#b#.............", "##..............", "................", "................", "................"], pal: { "#": "#1e1e26", w: "#d8dee8", l: "#9aa4b4", b: "#6e4426" } },
    rod: { hand: true, title: "Удочка", grip: [2, 13], tip: [14, 1], rows: ["..............##", ".............#b#", "............#b#s", "...........#b#.s", "..........#b#..s", ".........#b#...s", "........#b#....s", ".......#b#.....s", "......#b#......s", ".....#b#.......s", "....#b#........r", "...#b#........rw", "..#b#...........", ".#b#............", "#b#.............", "##.............."], pal: { "#": "#1e1e26", b: "#7a4e2c", s: "#e6e6ee", r: "#d6283e", w: "#fff6ec" } },
    block: { title: "Арбуз", block: "melon", blockId: 29 },
    compass: { title: "Компас", grip: [8, 9], rows: ["................", ".....######.....", "...##wwwwww##...", "..#wwwwwwwwww#..", "..#wwwwwrwwww#..", ".#wwwwwrrwwwww#.", ".#wwwwrrrwwwww#.", ".#wwwww#wwwwww#.", ".#wwwwwbbwwwww#.", ".#wwwwwbbbwwww#.", "..#wwwwwbwwww#..", "..#wwwwwwwwww#..", "...##wwwwww##...", ".....######.....", "................", "................"], pal: { "#": "#6a5a50", w: "#d9dde6", r: "#d6283e", b: "#3a3a48" } },
    fish: { title: "Рыба", grip: [8, 8], rows: ["................", "................", "................", "..........##....", "....#####.#o#...", "...#ooooo##oo#..", "..#oollooooo#...", ".#oo#looooooo#..", ".#oooooooooo#...", "..#oooooo#oo#...", "...####.#.#o#...", "..........##....", "................", "................", "................", "................"], pal: { "#": "#5a2a10", o: "#ff9a3a", l: "#1e1e26" } },
    coin: { title: "Монета", grip: [8, 8], rows: ["................", "................", ".....######.....", "....#yyyyyy#....", "...#yllyyyyy#...", "...#ylyyyyyy#...", "...#yyyyyyyy#...", "...#yyyyyyyy#...", "...#yyyyyyyd#...", "...#yyyyyydd#...", "....#yyyyyy#....", ".....######.....", "................", "................", "................", "................"], pal: { "#": "#8a5f14", y: "#f2c94c", l: "#fff0a8", d: "#c99a2a" } }
  };
  ITEMS.slice = { title: "Долька арбуза", grip: [8, 9], rows: ["................", "................", "................", "................", "................", "..##########....", ".#gwrrrrrrrrw#..", ".#gwrkrrkrrw##..", "..#gwrrrrrwg#...", "...#gwrkrwg#....", "....#gwrrwg#....", ".....#gwwg#.....", "......#gg#......", ".......##.......", "................", "................"], pal: { "#": "#1e3a22", g: "#3f9a52", w: "#cfe8c4", r: "#ff5a6e", k: "#2a1a22" } };
  ITEMS.emerald = { title: "Изумруд", grip: [8, 9], rows: ["................", "................", "......####......", ".....#llgg#.....", "....#lllggg#....", "...#llgggggd#...", "...#lggggggd#...", "...#ggggggdd#...", "...#gggggddd#...", "....#ggggdd#....", ".....#gddd#.....", "......####......", "................", "................", "................", "................"], pal: { "#": "#0e4a2a", l: "#b8ffd8", g: "#2fd07a", d: "#178a4a" } };
  ITEMS.emerald_ore = { title: "Изумрудная руда", block: "emerald_ore", blockId: 42 };
  ITEMS.star = { title: "Звезда", grip: [8, 9], rows: ["................", ".......##.......", ".......#y#......", "......#yy#......", "######yyyy######", "#yyyyyyyyyyyyyy#", ".#yyyyywwyyyyy#.", "..#yyyywyyyyy#..", "...#yyyyyyyy#...", "...#yyy##yyy#...", "..#yyy#..#yyy#..", "..#yy#....#yy#..", ".#y##......##y#.", ".##..........##.", "................", "................"], pal: { "#": "#8a5f14", y: "#ffd36a", w: "#fffbe6" } };
  function itemCanvas(name, scale) {
    const it = ITEMS[name];
    if (it.block) return texCanvas(it.block, scale);
    const s = scale || 1, c = document.createElement("canvas"); c.width = c.height = 16 * s;
    const g = c.getContext("2d");
    it.rows.forEach((row, y) => [...row].forEach((ch, x) => { if (it.pal[ch]) { g.fillStyle = it.pal[ch]; g.fillRect(x * s, y * s, s, s); } }));
    return c;
  }
  /** Предмет, выдавленный в объём: каждый пиксель — кубик 1×1×1, видимые грани только */
  const itemGeoCache = {};
  function itemGeometry(name, o) {
    o = o || {};
    const key = name + JSON.stringify(o);
    if (itemGeoCache[key]) return itemGeoCache[key];
    const it = ITEMS[name], pal = Object.assign({}, it.pal, o.pal || {});
    const px = (x, y) => (x >= 0 && y >= 0 && x < 16 && y < 16 && pal[it.rows[y][x]]) ? pal[it.rows[y][x]] : null;
    const pos = [], nor = [], col = [], idx = [];
    const quad = (pts, n, c, k) => { const b = pos.length / 3; pts.forEach((p) => { pos.push(p[0], p[1], p[2]); nor.push(...n); col.push(c[0] * k, c[1] * k, c[2] * k); }); idx.push(b, b + 1, b + 2, b, b + 2, b + 3); };
    for (let y = 0; y < 16; y++) for (let x = 0; x < 16; x++) {
      const cHex = px(x, y); if (!cHex) continue;
      const c = hex(cHex).map((v) => o.linear ? Math.pow(v / 255, 2.2) : v / 255);
      const X = x - 8, Y = 8 - y, z0 = -.5, z1 = .5;
      quad([[X, Y - 1, z1], [X + 1, Y - 1, z1], [X + 1, Y, z1], [X, Y, z1]], [0, 0, 1], c, 1);
      quad([[X + 1, Y - 1, z0], [X, Y - 1, z0], [X, Y, z0], [X + 1, Y, z0]], [0, 0, -1], c, .9);
      if (!px(x, y - 1)) quad([[X, Y, z1], [X + 1, Y, z1], [X + 1, Y, z0], [X, Y, z0]], [0, 1, 0], c, 1.05);
      if (!px(x, y + 1)) quad([[X, Y - 1, z0], [X + 1, Y - 1, z0], [X + 1, Y - 1, z1], [X, Y - 1, z1]], [0, -1, 0], c, .7);
      if (!px(x + 1, y)) quad([[X + 1, Y - 1, z1], [X + 1, Y - 1, z0], [X + 1, Y, z0], [X + 1, Y, z1]], [1, 0, 0], c, .85);
      if (!px(x - 1, y)) quad([[X, Y - 1, z0], [X, Y - 1, z1], [X, Y, z1], [X, Y, z0]], [-1, 0, 0], c, .8);
    }
    const geo = new THREE.BufferGeometry();
    geo.setAttribute("position", new THREE.Float32BufferAttribute(pos, 3));
    geo.setAttribute("normal", new THREE.Float32BufferAttribute(nor, 3));
    geo.setAttribute("color", new THREE.Float32BufferAttribute(col, 3));
    geo.setIndex(idx);
    itemGeoCache[key] = geo;
    return geo;
  }

  /**
   * Предмет в правой руке — как в игре от третьего лица: плоскость предмета
   * вдоль руки, рукоять в кулаке, остриё вперёд и вверх.
   * mat: { item, block } — материалы для плоских предметов и блоков.
   */
  function holdItem(h, name, mat, o) {
    o = o || {};
    const arm = h.userData.armR, old = arm.userData.held;
    if (old) arm.remove(old);
    if (!name) { arm.userData.held = null; return null; }
    const it = ITEMS[name], holder = new THREE.Group();
    holder.position.set(0, -10, 1);          // кулак: низ руки, чуть вперёд
    if (it.blockId) {
      const m = new THREE.Mesh(blockGeometry(it.blockId), mat.block);
      m.scale.setScalar(6);                  // блок в руке — 6 пикселей, как в игре
      m.position.set(0, .5, 2.2);
      m.rotation.set(.2, .78, 0);
      holder.add(m);
    } else {
      const s = o.scale || (it.hand ? .85 : .55);   // как в игре: инструменты крупнее, прочее — мельче
      const m = new THREE.Mesh(itemGeometry(name, o.geo), mat.item);
      m.scale.setScalar(s);
      const g = it.grip || [8, 8], gx = g[0] - 8 + .5, gy = 8 - g[1] - .5;
      m.rotation.y = -Math.PI / 2;           // плоскость предмета — вдоль руки
      m.position.set(0, -gy * s, -gx * s);   // рукоять — в кулаке
      const tilt = new THREE.Group(); tilt.rotation.x = o.tilt === undefined ? .35 : o.tilt; tilt.add(m);
      holder.add(tilt);
      holder.userData.mesh = m;
    }
    arm.add(holder);
    arm.userData.held = holder;
    return holder;
  }

  /* ================= СНЕЖНЫЙ ДУХ (оригинальный персонаж) ================= */
  /** Текстуры 16×16 для духа: тело-кристалл, лицо, крылья, шапка */
  function spiritTextures() {
    const mk = (fn) => { const c = document.createElement("canvas"); c.width = c.height = 16; fn(c.getContext("2d")); const t = new THREE.CanvasTexture(c); t.magFilter = THREE.NearestFilter; t.minFilter = THREE.NearestFilter; t.generateMipmaps = false; t.colorSpace = THREE.NoColorSpace; return t; };
    const body = mk((g) => {
      for (let y = 0; y < 16; y++) for (let x = 0; x < 16; x++) { const d = Math.hypot(x - 7.5, y - 7.5); g.fillStyle = d < 4 ? "#ffffff" : d < 7 ? "#c9ecff" : "#8fd0ff"; g.fillRect(x, y, 1, 1); }
    });
    const face = mk((g) => {
      for (let y = 0; y < 16; y++) for (let x = 0; x < 16; x++) { const d = Math.hypot(x - 7.5, y - 9); g.fillStyle = d < 4 ? "#ffffff" : d < 7 ? "#d4f0ff" : "#9ad8ff"; g.fillRect(x, y, 1, 1); }
      g.fillStyle = "#1c2a4a"; g.fillRect(4, 7, 2, 3); g.fillRect(10, 7, 2, 3);
      g.fillStyle = "#ffffff"; g.fillRect(4, 7, 1, 1); g.fillRect(10, 7, 1, 1);
      g.fillStyle = "#ff8aa0"; g.fillRect(2, 11, 2, 1); g.fillRect(12, 11, 2, 1);
      g.fillStyle = "#1c2a4a"; g.fillRect(7, 12, 2, 1);
    });
    const wing = mk((g) => {
      g.clearRect(0, 0, 16, 16);
      for (let y = 0; y < 16; y++) for (let x = 0; x < 16; x++) { const inside = (x / 16) + Math.abs(y - 7.5) / 9 < 1.05 && x > 0; if (!inside) continue; g.fillStyle = (x + y) % 5 === 0 ? "rgba(255,255,255,.95)" : "rgba(200,236,255,.75)"; g.fillRect(x, y, 1, 1); }
    });
    const hat = mk((g) => { for (let y = 0; y < 16; y++) for (let x = 0; x < 16; x++) { g.fillStyle = (x * 3 + y * 7) % 11 === 0 ? "#b81e34" : "#d6283e"; g.fillRect(x, y, 1, 1); } });
    const fur = mk((g) => { for (let y = 0; y < 16; y++) for (let x = 0; x < 16; x++) { g.fillStyle = (x + y * 3) % 4 === 0 ? "#e6e6f0" : "#fff8f0"; g.fillRect(x, y, 1, 1); } });
    return { body, face, wing, hat, fur };
  }
  /** Дух: тело 6×6×6 «пикселей», шапка с помпоном, крылья. 1 пиксель = 1/16 блока. */
  function spirit(uniforms, T) {
    const px = 1 / 16, g = new THREE.Group();
    const m = (tex, o) => entityMaterial(uniforms, tex, Object.assign({ emit: .55 }, o));
    const box = (w, h, d, mats, x, y, z) => { const b = new THREE.Mesh(new THREE.BoxGeometry(w * px, h * px, d * px), mats); b.position.set(x * px, y * px, z * px); g.add(b); return b; };
    const bodyM = m(T.body), faceM = m(T.face);
    box(6, 6, 6, [bodyM, bodyM, bodyM, bodyM, faceM, bodyM], 0, 0, 0);
    box(4, 3, 4, m(T.body, { emit: .7 }), 0, -4.5, 0);
    const hatM = m(T.hat, { emit: .15 }), furM = m(T.fur, { emit: .2 });
    box(7, 1.6, 7, furM, 0, 3.6, 0);
    box(5.6, 2.4, 5.6, hatM, .3, 5.4, 0);
    box(4, 2, 4, hatM, 1.2, 7.2, 0);
    box(2.6, 2, 2.6, hatM, 2.6, 8.6, 0);
    box(2, 2, 2, furM, 3.9, 9.4, 0);
    const wm = m(T.wing, { transparent: true, double: true, emit: .5, alpha: .9 });
    const w1 = new THREE.Mesh(new THREE.PlaneGeometry(8 * px, 6 * px), wm); w1.geometry.translate(4 * px, 0, 0); w1.position.set(2.5 * px, 1 * px, -3.2 * px);
    const w2 = new THREE.Mesh(new THREE.PlaneGeometry(8 * px, 6 * px), wm); w2.geometry.translate(-4 * px, 0, 0); w2.position.set(-2.5 * px, 1 * px, -3.2 * px);
    g.add(w1, w2);
    g.userData = { w1, w2 };
    return g;
  }

  /* ================= ЛОГО: изометрический блок из текстур 16×16 =================
     Снежный арбузный блок: верх — снег, левая грань — корка арбуза,
     правая — срез с мякотью и семечками; по краям — снежная бахрома.
     Каждый тексель — свой ромбик, как у блока в инвентаре игры.
     Векторный (SVG): чёткий в шапке, в кнопке и во вкладке браузера. */
  let LOGO_SVG = null;
  function logoSVG() {
    if (LOGO_SVG) return LOGO_SVG;
    const c30 = Math.cos(Math.PI / 6), s = 1.72, T0 = [32, 5.5];
    const r = [c30 * s, .5 * s], l = [-c30 * s, .5 * s], dn = [0, s];
    const add = (p, v, k) => [p[0] + v[0] * k, p[1] + v[1] * k];
    const groups = new Map();
    const quad = (o, u, v, i, j, col) => {
      const a = add(add(o, u, i), v, j), b = add(a, u, 1), c = add(b, v, 1), d = add(a, v, 1);
      const f = (p) => +p[0].toFixed(1) + " " + +p[1].toFixed(1);
      if (!groups.has(col)) groups.set(col, []);
      groups.get(col).push("M" + f(a) + "L" + f(b) + "L" + f(c) + "L" + f(d) + "Z");
    };
    const face = (name, o, u, v, k) => {
      const d = TEX[name];
      for (let j = 0; j < 16; j++) for (let i = 0; i < 16; i++) {
        const q = (j * 16 + i) * 4;
        const h = (x) => Math.max(0, Math.min(255, Math.round(x * k))).toString(16).padStart(2, "0");
        quad(o, u, v, i, j, "#" + h(d[q]) + h(d[q + 1]) + h(d[q + 2]));
      }
    };
    const Lv = add(T0, l, 16), F = add(Lv, r, 16);
    face("snow_top", T0, r, l, 1.04);                     // верх
    face("melon_snow", Lv, r, dn, .8);                   // левая грань (в тени)
    face("melon_cut_snow", F, [-l[0], -l[1]], dn, .97);  // правая грань (к свету)
    let paths = "";
    groups.forEach((list, col) => { paths += `<path fill="${col}" stroke="${col}" stroke-width=".32" stroke-linejoin="round" d="${list.join("")}"/>`; });
    // контур и блик ребра — как у иконки блока
    const R = add(T0, r, 16), B = add(F, dn, 16), BL = add(Lv, dn, 16), BR = add(R, dn, 16);
    const P = (p) => p[0].toFixed(2) + " " + p[1].toFixed(2);
    const edge = `<path fill="none" stroke="#fff" stroke-opacity=".55" stroke-width=".6" d="M${P(Lv)}L${P(T0)}L${P(R)}"/>`;
    const out = `<path fill="none" stroke="#0e1a14" stroke-opacity=".5" stroke-width=".8" stroke-linejoin="round" d="M${P(T0)}L${P(R)}L${P(BR)}L${P(B)}L${P(BL)}L${P(Lv)}Z"/>`;
    const spark = `<g class="logo-spark" fill="#fff4cf"><rect x="54" y="2" width="2" height="6"/><rect x="52" y="4" width="6" height="2"/><rect x="47" y="10" width="1.6" height="1.6" opacity=".8"/></g>`;
    LOGO_SVG = `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 64 64"><g class="logo-cube">${paths}${out}${edge}</g>${spark}</svg>`;
    return LOGO_SVG;
  }

  window.VOX = Object.freeze({
    TEX, L, LAYER_NAMES, BLOCKS, ID, ITEMS, texCanvas, itemCanvas, logoSVG, defaultSkin, rng,
    get three() { return !!window.THREE; },
    lightUniforms, blockMaterial, entityMaterial, meshGrid, propsGeometry, GeoBuilder, blockGeometry, skinBoxGeometry, human, pose, itemGeometry, holdItem, spiritTextures, spirit, MAXL
  });
})();
