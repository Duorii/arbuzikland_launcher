import * as THREE from 'three';

/**
 * Живой зимний закатный пейзаж (как на главной сайта): горы со снежными шапками,
 * замёрзшее озеро с дорожкой заката, домики с тёплыми окнами, ёлки, фонари и снег.
 * Всё процедурное — без внешних файлов (CSP: никаких загрузок из сети).
 *
 * Если у вас есть оригинальный js/world.js с сайта — его можно положить рядом и
 * вызвать из Background.tsx вместо createWorld: интерфейс тот же (start/stop/dispose).
 */
export interface World {
  start(): void;
  stop(): void;
  renderOnce(): void;
  dispose(): void;
}

const C = {
  skyTop: new THREE.Color('#1c1430'),
  skyMid: new THREE.Color('#3a2a5c'),
  skyLow: new THREE.Color('#b5617f'),
  horizon: new THREE.Color('#ffb45a'),
  sun: new THREE.Color('#ffd38a'),
  lantern: new THREE.Color('#ffb45a'),
  snow: new THREE.Color('#efe6f4'),
  snowShade: new THREE.Color('#9b8bb8'),
  rock: new THREE.Color('#4a3a68'),
  rockFar: new THREE.Color('#6d5585'),
  pine: new THREE.Color('#24413a'),
  wood: new THREE.Color('#5a3a35'),
  ice: new THREE.Color('#6c5d96'),
};

function hash(x: number, y: number): number {
  const s = Math.sin(x * 127.1 + y * 311.7) * 43758.5453;
  return s - Math.floor(s);
}
function noise(x: number, y: number): number {
  const xi = Math.floor(x), yi = Math.floor(y);
  const xf = x - xi, yf = y - yi;
  const u = xf * xf * (3 - 2 * xf), v = yf * yf * (3 - 2 * yf);
  const a = hash(xi, yi), b = hash(xi + 1, yi), c = hash(xi, yi + 1), d = hash(xi + 1, yi + 1);
  return a + (b - a) * u + (c - a) * v + (a - b - c + d) * u * v;
}
function fbm(x: number, y: number): number {
  let v = 0, amp = 0.5, f = 1;
  for (let i = 0; i < 4; i++) {
    v += noise(x * f, y * f) * amp;
    f *= 2.1;
    amp *= 0.5;
  }
  return v;
}

function glowTexture(inner: string, outer: string): THREE.CanvasTexture {
  const c = document.createElement('canvas');
  c.width = c.height = 128;
  const g = c.getContext('2d')!;
  const grd = g.createRadialGradient(64, 64, 0, 64, 64, 64);
  grd.addColorStop(0, inner);
  grd.addColorStop(0.25, outer);
  grd.addColorStop(1, 'rgba(0,0,0,0)');
  g.fillStyle = grd;
  g.fillRect(0, 0, 128, 128);
  const t = new THREE.CanvasTexture(c);
  t.colorSpace = THREE.SRGBColorSpace;
  return t;
}

function makeSky(): THREE.Mesh {
  const geo = new THREE.SphereGeometry(900, 32, 16);
  const mat = new THREE.ShaderMaterial({
    side: THREE.BackSide,
    depthWrite: false,
    uniforms: {
      top: { value: C.skyTop },
      mid: { value: C.skyMid },
      low: { value: C.skyLow },
      hor: { value: C.horizon },
      sunDir: { value: new THREE.Vector3(70, 34, -560).normalize() },
    },
    vertexShader: `varying vec3 vDir; void main(){ vDir = normalize(position); gl_Position = projectionMatrix * modelViewMatrix * vec4(position,1.0); }`,
    fragmentShader: `
      uniform vec3 top; uniform vec3 mid; uniform vec3 low; uniform vec3 hor; uniform vec3 sunDir;
      varying vec3 vDir;
      void main(){
        float h = clamp(vDir.y, -0.2, 1.0);
        vec3 col = mix(hor, low, smoothstep(-0.02, 0.10, h));
        col = mix(col, mid, smoothstep(0.08, 0.32, h));
        col = mix(col, top, smoothstep(0.30, 0.85, h));
        float s = max(dot(normalize(vDir), sunDir), 0.0);
        col += vec3(1.0, 0.72, 0.42) * pow(s, 18.0) * 0.55 + vec3(1.0, 0.85, 0.6) * pow(s, 400.0) * 1.2;
        gl_FragColor = vec4(col, 1.0);
      }`,
  });
  return new THREE.Mesh(geo, mat);
}

function makeStars(): THREE.Points {
  const n = 500;
  const pos = new Float32Array(n * 3);
  for (let i = 0; i < n; i++) {
    const th = Math.random() * Math.PI * 2;
    const y = 0.25 + Math.random() * 0.75;
    const r = Math.sqrt(1 - y * y);
    pos.set([Math.cos(th) * r * 800, y * 800, Math.sin(th) * r * 800], i * 3);
  }
  const g = new THREE.BufferGeometry();
  g.setAttribute('position', new THREE.BufferAttribute(pos, 3));
  return new THREE.Points(g, new THREE.PointsMaterial({ color: '#fff6ec', size: 1.6, sizeAttenuation: false, transparent: true, opacity: 0.55, depthWrite: false }));
}

/** Хребет гор: полоса с высотами по fbm, снег на вершинах и северных склонах. */
function makeRidge(z: number, width: number, height: number, seed: number, rock: THREE.Color, snowLine: number): THREE.Mesh {
  const segX = 90, segZ = 8, depth = 60;
  const geo = new THREE.PlaneGeometry(width, depth, segX, segZ);
  geo.rotateX(-Math.PI / 2);
  const p = geo.attributes.position as THREE.BufferAttribute;
  const colors: number[] = [];
  for (let i = 0; i < p.count; i++) {
    const x = p.getX(i), zz = p.getZ(i);
    const edge = 1 - Math.abs(zz) / (depth / 2); // 0 по краям полосы, 1 по центру
    const ridge = Math.pow(fbm(x * 0.012 + seed, seed * 0.37), 1.6) * height * 1.8;
    const peak = Math.max(0, 1 - Math.abs(fbm(x * 0.004 + seed * 2, 1.3) - 0.5) * 2.2);
    const y = Math.max(0, ridge * (0.55 + peak * 0.7) * Math.pow(edge, 0.7)) - 2;
    p.setY(i, y);
    const t = THREE.MathUtils.smoothstep(y, snowLine * 0.85, snowLine * 1.15);
    const c = rock.clone().lerp(C.snow, t * 0.9);
    colors.push(c.r, c.g, c.b);
  }
  geo.setAttribute('color', new THREE.Float32BufferAttribute(colors, 3));
  geo.computeVertexNormals();
  const mesh = new THREE.Mesh(geo, new THREE.MeshLambertMaterial({ vertexColors: true, flatShading: true }));
  mesh.position.z = z;
  return mesh;
}

function makePine(h: number): THREE.Group {
  const g = new THREE.Group();
  const trunk = new THREE.Mesh(new THREE.CylinderGeometry(0.12 * h, 0.15 * h, 0.3 * h, 5), new THREE.MeshLambertMaterial({ color: C.wood }));
  trunk.position.y = 0.15 * h;
  g.add(trunk);
  const green = new THREE.MeshLambertMaterial({ color: C.pine, flatShading: true });
  const snow = new THREE.MeshLambertMaterial({ color: C.snow, flatShading: true });
  for (let i = 0; i < 3; i++) {
    const r = (0.55 - i * 0.14) * h;
    const cone = new THREE.Mesh(new THREE.ConeGeometry(r, 0.5 * h, 7), green);
    cone.position.y = 0.45 * h + i * 0.28 * h;
    g.add(cone);
    const cap = new THREE.Mesh(new THREE.ConeGeometry(r * 0.55, 0.2 * h, 7), snow);
    cap.position.y = cone.position.y + 0.17 * h;
    g.add(cap);
  }
  return g;
}

function makeHouse(windowMat: THREE.Material): THREE.Group {
  const g = new THREE.Group();
  const w = 3 + Math.random() * 1.5, d = 2.6 + Math.random(), h = 2 + Math.random() * 0.6;
  const body = new THREE.Mesh(new THREE.BoxGeometry(w, h, d), new THREE.MeshLambertMaterial({ color: C.wood }));
  body.position.y = h / 2;
  g.add(body);
  const roofShape = new THREE.Shape([new THREE.Vector2(-w / 2 - 0.3, 0), new THREE.Vector2(w / 2 + 0.3, 0), new THREE.Vector2(0, 1.6)]);
  const roof = new THREE.Mesh(new THREE.ExtrudeGeometry(roofShape, { depth: d + 0.5, bevelEnabled: false }), new THREE.MeshLambertMaterial({ color: C.snow, flatShading: true }));
  roof.position.set(0, h, -d / 2 - 0.25);
  g.add(roof);
  for (const x of [-w / 4, w / 4]) {
    const win = new THREE.Mesh(new THREE.PlaneGeometry(0.6, 0.7), windowMat);
    win.position.set(x, h * 0.55, d / 2 + 0.01);
    g.add(win);
  }
  const chimney = new THREE.Mesh(new THREE.BoxGeometry(0.4, 1, 0.4), new THREE.MeshLambertMaterial({ color: '#3b2a3d' }));
  chimney.position.set(w / 4, h + 1, 0);
  g.add(chimney);
  return g;
}

export function createWorld(canvas: HTMLCanvasElement): World {
  const renderer = new THREE.WebGLRenderer({ canvas, antialias: true, powerPreference: 'low-power' });
  renderer.setPixelRatio(Math.min(window.devicePixelRatio, 1.5));
  renderer.outputColorSpace = THREE.SRGBColorSpace;
  renderer.toneMapping = THREE.ACESFilmicToneMapping;
  renderer.toneMappingExposure = 1.05;

  const scene = new THREE.Scene();
  scene.fog = new THREE.Fog('#7a4f7c', 140, 640);
  const camera = new THREE.PerspectiveCamera(50, 1, 0.5, 2000);
  const camBase = new THREE.Vector3(0, 9, 38);
  camera.position.copy(camBase);

  scene.add(makeSky(), makeStars());
  scene.add(new THREE.HemisphereLight('#8d78c0', '#ffb98a', 1.1));
  const sun = new THREE.DirectionalLight('#ffbf80', 1.6);
  sun.position.set(40, 25, -200);
  scene.add(sun);

  // солнце у горизонта
  const sunGlow = new THREE.Sprite(new THREE.SpriteMaterial({ map: glowTexture('rgba(255,236,200,1)', 'rgba(255,180,90,0.45)'), blending: THREE.AdditiveBlending, depthWrite: false, fog: false }));
  sunGlow.position.set(70, 34, -560);
  sunGlow.scale.set(260, 260, 1);
  scene.add(sunGlow);

  // горы: дальние → ближние
  scene.add(makeRidge(-330, 1400, 85, 3.1, C.rockFar, 48));
  scene.add(makeRidge(-230, 1100, 55, 7.7, C.rock, 34));
  const near = makeRidge(-150, 900, 30, 12.4, new THREE.Color('#3b2d55'), 22);
  scene.add(near);

  // снежная земля и озеро
  const ground = new THREE.Mesh(new THREE.PlaneGeometry(1400, 400, 60, 20), new THREE.MeshLambertMaterial({ color: C.snow }));
  ground.rotation.x = -Math.PI / 2;
  ground.position.set(0, -0.05, -40);
  const gp = ground.geometry.attributes.position as THREE.BufferAttribute;
  for (let i = 0; i < gp.count; i++) gp.setZ(i, fbm(gp.getX(i) * 0.03, gp.getY(i) * 0.03) * 2.2 - 0.6);
  ground.geometry.computeVertexNormals();
  scene.add(ground);

  const lake = new THREE.Mesh(
    new THREE.CircleGeometry(1, 48),
    new THREE.MeshPhongMaterial({ color: C.ice, specular: '#ffd8a8', shininess: 90, emissive: '#2a1f44', transparent: true, opacity: 0.96 }),
  );
  lake.rotation.x = -Math.PI / 2;
  lake.scale.set(70, 34, 1);
  lake.position.set(6, 0.25, -60);
  scene.add(lake);
  // дорожка заката на льду
  const path = new THREE.Mesh(
    new THREE.PlaneGeometry(14, 64),
    new THREE.MeshBasicMaterial({ map: glowTexture('rgba(255,214,150,0.85)', 'rgba(255,160,90,0.25)'), transparent: true, blending: THREE.AdditiveBlending, depthWrite: false }),
  );
  path.rotation.x = -Math.PI / 2;
  path.position.set(12, 0.3, -66);
  scene.add(path);

  // домики с тёплыми окнами
  const windowMat = new THREE.MeshBasicMaterial({ color: '#ffc46e' });
  const glowMat = new THREE.SpriteMaterial({ map: glowTexture('rgba(255,211,138,1)', 'rgba(255,180,90,0.35)'), blending: THREE.AdditiveBlending, depthWrite: false, transparent: true });
  const lanterns: THREE.Sprite[] = [];
  const houseSpots: [number, number, number][] = [
    [-34, -38, 0.5], [-24, -30, 0.2], [-44, -52, 0.9], [42, -34, -0.4], [52, -48, -0.2], [30, -96, 0.1], [-12, -104, 0.3],
  ];
  for (const [x, z, rot] of houseSpots) {
    const h = makeHouse(windowMat);
    h.position.set(x, 0, z);
    h.rotation.y = rot;
    scene.add(h);
    const glow = new THREE.Sprite(glowMat.clone());
    glow.position.set(x + Math.sin(rot) * 2, 1.3, z + Math.cos(rot) * 2.2);
    glow.scale.setScalar(6);
    scene.add(glow);
    lanterns.push(glow);
  }
  // фонари вдоль берега
  for (let i = 0; i < 9; i++) {
    const a = -0.4 + i * 0.35;
    const x = 6 + Math.cos(a + Math.PI) * 76, z = -60 + Math.sin(a + Math.PI) * -36;
    const post = new THREE.Mesh(new THREE.CylinderGeometry(0.08, 0.1, 2.4, 5), new THREE.MeshLambertMaterial({ color: '#2b2033' }));
    post.position.set(x, 1.2, z);
    scene.add(post);
    const s = new THREE.Sprite(glowMat.clone());
    s.position.set(x, 2.6, z);
    s.scale.setScalar(4);
    scene.add(s);
    lanterns.push(s);
  }

  // ёлки
  const rng = (i: number) => hash(i * 1.7, i * 9.1);
  for (let i = 0; i < 140; i++) {
    const x = (rng(i) - 0.5) * 300;
    const z = -20 - rng(i + 99) * 150;
    const dx = (x - 6) / 74, dz = (z + 60) / 36;
    if (dx * dx + dz * dz < 1.15) continue; // не на озере
    if (Math.abs(x) < 10 && z > -30) continue; // свободный передний план
    const t = makePine(3 + rng(i + 7) * 4.5);
    t.position.set(x, 0, z);
    t.rotation.y = rng(i + 3) * Math.PI;
    scene.add(t);
  }

  // снег
  const flakes = 1800;
  const snowPos = new Float32Array(flakes * 3);
  const snowVel = new Float32Array(flakes);
  for (let i = 0; i < flakes; i++) {
    snowPos.set([(Math.random() - 0.5) * 160, Math.random() * 60, -Math.random() * 120 + 30], i * 3);
    snowVel[i] = 1.2 + Math.random() * 2.2;
  }
  const snowGeo = new THREE.BufferGeometry();
  snowGeo.setAttribute('position', new THREE.BufferAttribute(snowPos, 3));
  const snow = new THREE.Points(
    snowGeo,
    new THREE.PointsMaterial({ map: glowTexture('rgba(255,255,255,1)', 'rgba(255,255,255,0.6)'), size: 0.55, transparent: true, depthWrite: false, opacity: 0.9 }),
  );
  scene.add(snow);

  // мышь → лёгкий параллакс
  const mouse = { x: 0, y: 0, tx: 0, ty: 0 };
  const onMove = (e: PointerEvent) => {
    mouse.tx = (e.clientX / window.innerWidth - 0.5) * 2;
    mouse.ty = (e.clientY / window.innerHeight - 0.5) * 2;
  };
  window.addEventListener('pointermove', onMove, { passive: true });

  const resize = () => {
    const w = canvas.clientWidth || window.innerWidth, h = canvas.clientHeight || window.innerHeight;
    renderer.setSize(w, h, false);
    camera.aspect = w / h;
    // на узких окнах отъезжаем, чтобы горы помещались
    camera.fov = w / h < 1.5 ? 58 : 50;
    camera.updateProjectionMatrix();
  };
  const ro = new ResizeObserver(resize);
  ro.observe(canvas);
  resize();

  let last = performance.now();
  let raf = 0;
  let running = false;
  let t = 0;

  const frame = (dt: number) => {
    t += dt;
    mouse.x += (mouse.tx - mouse.x) * Math.min(1, dt * 2);
    mouse.y += (mouse.ty - mouse.y) * Math.min(1, dt * 2);
    camera.position.set(camBase.x + Math.sin(t * 0.05) * 4 + mouse.x * 2.5, camBase.y + Math.sin(t * 0.07) * 0.6 - mouse.y * 1.2, camBase.z);
    camera.lookAt(6 + mouse.x * 4, 6, -120);

    const p = snowGeo.attributes.position as THREE.BufferAttribute;
    for (let i = 0; i < flakes; i++) {
      let y = p.getY(i) - snowVel[i] * dt;
      let x = p.getX(i) + Math.sin(t * 0.6 + i) * 0.4 * dt + 0.3 * dt;
      if (y < 0) {
        y = 60;
        x = (Math.random() - 0.5) * 160;
      }
      if (x > 80) x -= 160;
      p.setXY(i, x, y);
    }
    p.needsUpdate = true;

    for (let i = 0; i < lanterns.length; i++) {
      (lanterns[i].material as THREE.SpriteMaterial).opacity = 0.78 + Math.sin(t * 3.1 + i * 1.7) * 0.08 + Math.sin(t * 7.3 + i) * 0.05;
    }
    renderer.render(scene, camera);
  };

  const loop = () => {
    if (!running) return;
    const now = performance.now();
    frame(Math.min((now - last) / 1000, 0.05));
    last = now;
    raf = requestAnimationFrame(loop);
  };

  return {
    start() {
      if (running) return;
      running = true;
      last = performance.now();
      loop();
    },
    stop() {
      running = false;
      cancelAnimationFrame(raf);
    },
    renderOnce() {
      frame(0);
    },
    dispose() {
      running = false;
      cancelAnimationFrame(raf);
      ro.disconnect();
      window.removeEventListener('pointermove', onMove);
      scene.traverse((o) => {
        const m = o as THREE.Mesh;
        m.geometry?.dispose?.();
        const mat = m.material as THREE.Material | THREE.Material[] | undefined;
        (Array.isArray(mat) ? mat : mat ? [mat] : []).forEach((x) => {
          (x as THREE.MeshBasicMaterial).map?.dispose();
          x.dispose();
        });
      });
      renderer.dispose();
    },
  };
}
