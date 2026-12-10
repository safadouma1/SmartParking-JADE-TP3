// =====================================================================================
//  Smart Parking 3D — la page affiche ce que le ParkingManagerAgent sait du parking.
//
//  Toutes les 300 ms, on lit /api/etat (JSON) :
//    - une place prend une voiture  -> une voiture 3D arrive par l'ENTRÉE et se gare ;
//    - une place se libère          -> la voiture sort par la SORTIE ;
//    - un nouveau paiement          -> "+1,000 DT" s'affiche à la sortie.
//  Les boutons appellent /api/ajouter et /api/quitter : le serveur les transforme en
//  GuiEvent pour le manager, qui envoie ensuite les messages JADE (Contract Net, etc.).
// =====================================================================================
import * as THREE from 'three';
import { OrbitControls } from 'three/addons/OrbitControls.js';

// ------------------------------------------------------------------ scène, caméra, lumières
const container = document.getElementById('scene');
const renderer = new THREE.WebGLRenderer({ antialias: true });
renderer.setPixelRatio(Math.min(window.devicePixelRatio, 2));
renderer.setSize(window.innerWidth, window.innerHeight);
renderer.shadowMap.enabled = true;
renderer.shadowMap.type = THREE.PCFSoftShadowMap;
container.appendChild(renderer.domElement);

const scene = new THREE.Scene();
scene.background = new THREE.Color(0x9fc9ea);
scene.fog = new THREE.Fog(0x9fc9ea, 60, 120);

const camera = new THREE.PerspectiveCamera(45, window.innerWidth / window.innerHeight, 0.1, 300);
const VIEWS = [
  { pos: [-7, 24, 30], target: [-7, 0, 3] },  // vue d'ensemble
  { pos: [-3, 42, 0.01], target: [-3, 0, 0] }, // vue de dessus
  { pos: [-26, 7, 10], target: [-6, 0, 0] },   // depuis l'entrée
];
let view = 0;
camera.position.set(...VIEWS[0].pos);
const controls = new OrbitControls(camera, renderer.domElement);
controls.target.set(...VIEWS[0].target);
controls.enableDamping = true;
controls.maxPolarAngle = Math.PI / 2.1;
controls.minDistance = 8;
controls.maxDistance = 90;

scene.add(new THREE.HemisphereLight(0xdff1ff, 0x55606b, 0.9));
const sun = new THREE.DirectionalLight(0xffffff, 1.6);
sun.position.set(-18, 30, 14);
sun.castShadow = true;
sun.shadow.mapSize.set(2048, 2048);
Object.assign(sun.shadow.camera, { left: -30, right: 30, top: 30, bottom: -30 });
scene.add(sun);

// ------------------------------------------------------------------ outils
const mat = (color, extra = {}) => new THREE.MeshStandardMaterial({ color, roughness: 0.8, ...extra });
function box(w, h, d, material, x = 0, y = 0, z = 0) {
  const m = new THREE.Mesh(new THREE.BoxGeometry(w, h, d), material);
  m.position.set(x, y, z);
  m.castShadow = true;
  m.receiveShadow = true;
  return m;
}
/** Un texte dessiné sur un canvas, utilisé comme texture (numéros, panneaux, étiquettes). */
function textCanvas(lines, { w = 256, h = 128, bg = null, color = '#ffffff', size = 48, bold = true } = {}) {
  const c = document.createElement('canvas');
  c.width = w; c.height = h;
  const g = c.getContext('2d');
  if (bg) { g.fillStyle = bg; roundRect(g, 4, 4, w - 8, h - 8, 18); g.fill(); }
  g.fillStyle = color;
  g.textAlign = 'center';
  g.textBaseline = 'middle';
  const arr = Array.isArray(lines) ? lines : [lines];
  arr.forEach((t, i) => {
    const s = i === 0 ? size : size * 0.62;
    g.font = `${bold && i === 0 ? 'bold ' : ''}${s}px Segoe UI, Arial`;
    g.fillText(t, w / 2, h / 2 + (i - (arr.length - 1) / 2) * size * 0.85);
  });
  return c;
}
function roundRect(g, x, y, w, h, r) {
  g.beginPath(); g.moveTo(x + r, y); g.arcTo(x + w, y, x + w, y + h, r); g.arcTo(x + w, y + h, x, y + h, r);
  g.arcTo(x, y + h, x, y, r); g.arcTo(x, y, x + w, y, r); g.closePath();
}
function sprite(canvas, scale) {
  const s = new THREE.Sprite(new THREE.SpriteMaterial({ map: new THREE.CanvasTexture(canvas), depthTest: false }));
  s.scale.set(scale, scale * canvas.height / canvas.width, 1);
  s.renderOrder = 10;
  return s;
}
function setSpriteText(s, canvas) {
  s.material.map.dispose();
  s.material.map = new THREE.CanvasTexture(canvas);
  s.material.needsUpdate = true;
}
const fmt = (v) => v.toFixed(3).replace('.', ',');
// Le plan du parking (identique à PlanParking.java) : grille 7 lignes × 15 colonnes
const TYPES = { 1: 'PMR', 2: 'STANDARD', 3: 'STANDARD', 4: 'COUVERTE', 5: 'ELECTRIQUE',
  6: 'PMR', 7: 'COUVERTE', 8: 'COUVERTE', 9: 'STANDARD', 10: 'ELECTRIQUE' };
const PRIX = { STANDARD: 0.5, PMR: 0.25, ELECTRIQUE: 0.75, COUVERTE: 0.75 };   // DT par quart d'heure
const estimate = (min, type = 'STANDARD') => Math.max(1, Math.ceil(min / 15)) * (PRIX[type] || 0.5);
/** Case de la grille (ligne, colonne) -> position 3D (x, z). */
const gx = (col) => -9.6 + (col - 3) / 2 * 4.8;
const gz = (row) => ({ 1: -6.2, 2: -2.4, 3: 0, 4: 2.4, 5: 6.2 })[row] ?? 0;
const lireChemin = (t) => (t || '').trim().split(/\s+/).filter(Boolean).map((c) => c.split(',').map(Number));

// ------------------------------------------------------------------ le décor
// Coordonnées : l'allée de circulation est sur l'axe x (z = 0), l'ENTRÉE à gauche, la SORTIE à droite.
const ground = new THREE.Mesh(new THREE.PlaneGeometry(200, 200), mat(0x6f9e4f));
ground.rotation.x = -Math.PI / 2;
ground.receiveShadow = true;
scene.add(ground);
const asphalt = box(36, 0.1, 22, mat(0x3a3f45), 0, 0.05, 0);
scene.add(asphalt);
const road = box(70, 0.09, 5, mat(0x2f3338), 0, 0.04, 0);            // route qui traverse
scene.add(road);
for (let x = -34; x < 34; x += 3) scene.add(box(1.4, 0.02, 0.15, mat(0xffffff), x + 0.7, 0.11, 0)); // pointillés
// trottoirs
scene.add(box(36, 0.3, 0.6, mat(0xb7b9bc), 0, 0.15, -11.3));
scene.add(box(36, 0.3, 0.6, mat(0xb7b9bc), 0, 0.15, 11.3));

// --- les places : P1 la plus proche de l'entrée, puis en zigzag (haut / bas) ---
const N = 10;
const SPOTS = {};             // nom de place -> { x, z, side, tile }
for (let i = 1; i <= N; i++) {
  const col = (i - 1) % 5;                           // P1..P5 en haut, P6..P10 en bas (comme PlanParking)
  const side = i <= 5 ? -1 : 1;                      // -1 = rangée du haut, +1 = rangée du bas
  const x = -9.6 + col * 4.8;
  const z = side * 6.2;
  // marquage blanc
  scene.add(box(0.15, 0.03, 6, mat(0xffffff), x - 2.2, 0.12, z));
  scene.add(box(0.15, 0.03, 6, mat(0xffffff), x + 2.2, 0.12, z));
  scene.add(box(4.55, 0.03, 0.15, mat(0xffffff), x, 0.12, z + side * 3));
  // dalle colorée (verte / rouge)
  const tile = new THREE.Mesh(new THREE.BoxGeometry(4.1, 0.04, 5.6),
    new THREE.MeshStandardMaterial({ color: 0x2ea043, emissive: 0x2ea043, emissiveIntensity: 0.35, transparent: true, opacity: 0.85 }));
  tile.position.set(x, 0.11, z + side * 0.1);
  tile.receiveShadow = true;
  scene.add(tile);
  // numéro peint au sol
  const num = new THREE.Mesh(new THREE.PlaneGeometry(2.2, 1.1),
    new THREE.MeshBasicMaterial({ map: new THREE.CanvasTexture(textCanvas('P' + i, { size: 84 })), transparent: true }));
  num.rotation.x = -Math.PI / 2;
  num.position.set(x, 0.14, z - side * 2.2);   // côté allée : reste visible quand la voiture est garée
  scene.add(num);
  SPOTS['place-' + i] = { x, z, side, tile, voiture: null, type: TYPES[i] };
  decorType(TYPES[i], x, z, side);
}

/** Les équipements selon le type de place : borne de recharge, toit, logo PMR. */
function decorType(type, x, z, side) {
  const fond = side * 2.9;                                       // le fond de la place (côté trottoir)
  if (type === 'ELECTRIQUE') {
    scene.add(box(0.6, 1.5, 0.4, mat(0x1f6feb), x + 1.6, 0.75, z + fond));
    scene.add(box(0.45, 0.3, 0.42, mat(0x7ee787, { emissive: 0x7ee787, emissiveIntensity: 0.8 }), x + 1.6, 1.25, z + fond));
  } else if (type === 'COUVERTE') {
    for (const dx of [-2.1, 2.1]) for (const dz of [-2.7, 2.7]) scene.add(box(0.15, 3.2, 0.15, mat(0x8b949e), x + dx, 1.6, z + dz));
    const toit = box(4.6, 0.12, 5.8, mat(0x6b4fd8, { transparent: true, opacity: 0.55 }), x, 3.25, z);
    toit.castShadow = false;
    scene.add(toit);
  }
  const lbl = type === 'PMR' ? '♿ PMR' : type === 'ELECTRIQUE' ? '⚡ EV' : type === 'COUVERTE' ? '☂ COUV.' : '';
  if (lbl) {
    const coul = type === 'PMR' ? '#1e5bd8' : type === 'ELECTRIQUE' ? '#d29922' : '#6b4fd8';
    const plaque = new THREE.Mesh(new THREE.PlaneGeometry(2.4, 0.8),
      new THREE.MeshBasicMaterial({ map: new THREE.CanvasTexture(textCanvas(lbl, { bg: coul, size: 52, w: 300, h: 100 })), transparent: true }));
    plaque.rotation.x = -Math.PI / 2;
    plaque.position.set(x, 0.15, z + side * 2.1);
    scene.add(plaque);
  }
}

// --- obstacles du plan : piliers et zone de travaux (le PathFinder A* les contourne) ---
for (const [r, c] of [[2, 4], [2, 10], [4, 4], [4, 10]]) scene.add(box(0.9, 3.4, 0.9, mat(0x9aa0a6), gx(c), 1.7, gz(r)));
{
  const cone = new THREE.Mesh(new THREE.ConeGeometry(0.55, 1.4, 16), mat(0xff7a1a));
  cone.position.set(gx(8), 0.8, gz(3));
  cone.castShadow = true;
  scene.add(cone);
  scene.add(box(1.6, 0.1, 1.6, mat(0x30363d), gx(8), 0.12, gz(3)));
  const panneau = sprite(textCanvas('TRAVAUX', { bg: '#d4600f', size: 50, w: 280, h: 90 }), 2.6);
  panneau.position.set(gx(8), 2.4, gz(3));
  scene.add(panneau);
}

// --- le dernier trajet A* dessiné au sol ---
let traceAStar = null;
function dessinerTrajet(cases) {
  if (traceAStar) { scene.remove(traceAStar); traceAStar.geometry.dispose(); }
  const pts = cases.map(([r, c]) => new THREE.Vector3(gx(c), 0.25, gz(r)));
  if (pts.length < 2) return;
  const geo = new THREE.TubeGeometry(new THREE.CatmullRomCurve3(pts, false, 'catmullrom', 0.05), pts.length * 8, 0.16, 6, false);
  traceAStar = new THREE.Mesh(geo, new THREE.MeshBasicMaterial({ color: 0xa78bfa, transparent: true, opacity: 0.9 }));
  traceAStar.userData.t = 0;
  scene.add(traceAStar);
}

// --- entrée et sortie : guérite + barrière ---
function gate(x, label, color) {
  const g = new THREE.Group();
  g.add(box(1.6, 2.4, 1.6, mat(0xe6e6e6), 0, 1.2, 3.6));
  g.add(box(1.8, 0.2, 1.8, mat(color), 0, 2.5, 3.6));
  g.add(box(0.5, 1.1, 0.5, mat(0x30363d), 0, 0.55, 2.4));
  const pivot = new THREE.Group();
  pivot.position.set(0, 1.0, 2.4);
  const arm = box(0.16, 0.16, 4.6, mat(0xffffff), 0, 0, -2.3);
  for (let k = 0; k < 4; k++) arm.add(box(0.18, 0.18, 0.5, mat(0xcf222e), 0, 0, -2 + k * 1.2));
  pivot.add(arm);
  g.add(pivot);
  const panel = sprite(textCanvas(label, { bg: color === 0x2ea043 ? '#2ea043' : '#cf222e', size: 54, w: 320 }), 3.6);
  panel.position.set(0, 4.2, 3.6);
  g.add(panel);
  g.position.set(x, 0, 0);
  scene.add(g);
  return { pivot, x, panel };
}
const ENTREE = gate(-15.5, 'ENTRÉE', 0x2ea043);
const SORTIE = gate(15.5, 'SORTIE', 0xcf222e);

// panneau d'affichage des places libres, au-dessus de l'entrée
const board = sprite(textCanvas(['10 places', 'libres'], { bg: '#0d1117', color: '#7ee787', size: 50, w: 320 }), 4);
board.position.set(-15.5, 6.2, 3.6);
scene.add(board);

// --- arbres et lampadaires ---
function tree(x, z) {
  scene.add(box(0.35, 1.6, 0.35, mat(0x7a5230), x, 0.8, z));
  const leaves = new THREE.Mesh(new THREE.SphereGeometry(1.3, 12, 10), mat(0x2f7d32));
  leaves.position.set(x, 2.4, z);
  leaves.castShadow = true;
  scene.add(leaves);
}
[-19, -11, -3, 5, 13, 19].forEach((x) => { tree(x, -14); tree(x + 2, 14); });
for (const x of [-12, 0, 12]) {
  scene.add(box(0.15, 5, 0.15, mat(0x8b949e), x + 2.4, 2.5, -10.6));
  scene.add(box(1.2, 0.15, 0.4, mat(0xfff2b3, { emissive: 0xfff2b3, emissiveIntensity: 0.6 }), x + 2.4, 5, -10.3));
}

// ------------------------------------------------------------------ les voitures
const COLORS = [0x1f6feb, 0xf2a600, 0xe5534b, 0x8957e5, 0x2da44e, 0xf0f6fc, 0x24292f, 0x00a3a3, 0xbf3989, 0xd4a72c];
const cars = new Map();   // nom de voiture -> objet voiture

function makeCarMesh(name) {
  const n = parseInt(name.replace(/\D/g, ''), 10) || 0;
  const g = new THREE.Group();
  const paint = mat(COLORS[n % COLORS.length], { roughness: 0.35, metalness: 0.3 });
  const glass = mat(0x1b2430, { roughness: 0.1, metalness: 0.5 });
  g.add(box(3.2, 0.7, 1.7, paint, 0, 0.6, 0));          // carrosserie (longueur sur l'axe x)
  g.add(box(1.7, 0.6, 1.5, glass, -0.15, 1.2, 0));      // habitacle
  for (const [x, z] of [[1.05, 0.85], [-1.05, 0.85], [1.05, -0.85], [-1.05, -0.85]]) {
    const w = new THREE.Mesh(new THREE.CylinderGeometry(0.36, 0.36, 0.3, 14), mat(0x111111));
    w.rotation.x = Math.PI / 2;
    w.position.set(x, 0.36, z);
    w.castShadow = true;
    g.add(w);
  }
  for (const z of [0.55, -0.55]) {
    g.add(box(0.06, 0.18, 0.35, mat(0xfff7d6, { emissive: 0xfff7d6, emissiveIntensity: 0.8 }), 1.61, 0.7, z)); // phares
    g.add(box(0.06, 0.16, 0.35, mat(0xff3b30, { emissive: 0xff3b30, emissiveIntensity: 0.6 }), -1.61, 0.7, z)); // feux
  }
  const label = sprite(textCanvas([name], { bg: 'rgba(13,17,23,0.85)', size: 40, w: 300 }), 3.2);
  label.position.set(0, 2.7, 0);
  g.add(label);
  g.userData.carName = name;
  g.traverse((o) => { o.userData.carName = name; });
  scene.add(g);
  return { group: g, label, path: [], heading: 0, place: null, state: 'idle', lastText: '' };
}

/** Le chemin d'une voiture qui ENTRE : route -> entrée -> trajet A* calculé par le PathFinder -> sa place. */
function pathIn(spot, aller) {
  const cases = lireChemin(aller);
  if (cases.length < 2) {                                   // pas de trajet connu : chemin simple
    return [{ x: -30, z: 0 }, { x: -15.5, z: 0 }, { x: spot.x, z: 0 }, { x: spot.x, z: spot.z }];
  }
  return [{ x: -30, z: 0 }, { x: -15.5, z: 0 }, ...cases.slice(1).map(([r, c]) => ({ x: gx(c), z: gz(r) }))];
}
/** Le chemin d'une voiture qui SORT : marche arrière, puis trajet A* place -> sortie, puis la route. */
function pathOut(spot, retour) {
  const cases = lireChemin(retour);
  const milieu = cases.length >= 2
    ? cases.slice(1, -1).map(([r, c], k) => ({ x: gx(c), z: gz(r), reverse: k === 0 }))
    : [{ x: spot.x, z: 0, reverse: true }];
  return [...milieu, { x: 15.5, z: 0 }, { x: 32, z: 0 }];
}
/** Une voiture refusée (parking complet) : elle s'arrête devant la barrière puis repart. */
function pathRefused() {
  return [{ x: -30, z: 0 }, { x: -19.5, z: 0, wait: 1.2 }, { x: -32, z: 0, reverse: true }];
}

function spawnCar(name, spot, animate, aller) {
  const car = makeCarMesh(name);
  car.place = spot;
  if (animate) {
    car.path = pathIn(spot, aller);
    dessinerTrajet(lireChemin(aller));
    const p0 = car.path.shift();
    car.group.position.set(p0.x, 0, p0.z);
    car.state = 'in';
    // si d'autres voitures attendent encore sur la route, on attend son tour (pas de chevauchement)
    const enAttente = [...cars.values()].filter((c) => c.state === 'in' && c.group.position.x < -17).length;
    car.wait = enAttente * 0.9;
  } else {
    car.group.position.set(spot.x, 0, spot.z);
    car.heading = spot.side < 0 ? Math.PI / 2 : -Math.PI / 2;
    car.group.rotation.y = car.heading;
    car.state = 'parked';
  }
  cars.set(name, car);
  return car;
}

function refusedCar(name) {
  if (cars.has(name)) return;
  const car = makeCarMesh(name);
  car.path = pathRefused();
  const p0 = car.path.shift();
  car.group.position.set(p0.x, 0, p0.z);
  car.state = 'refused';
  cars.set(name, car);
  flash(ENTREE.x, 'COMPLET', '#cf222e');
}

// ------------------------------------------------------------------ animation
const SPEED = 7;   // unités par seconde
function moveCar(car, dt) {
  if (car.wait > 0) { car.wait -= dt; return; }
  const target = car.path[0];
  if (!target) {
    if (car.state === 'in') { car.state = 'parked'; }
    else if (car.state === 'out' || car.state === 'refused') { removeCar(car); }
    return;
  }
  const pos = car.group.position;
  const dx = target.x - pos.x, dz = target.z - pos.z;
  const dist = Math.hypot(dx, dz);
  const step = SPEED * dt;
  if (dist <= step) {
    pos.x = target.x; pos.z = target.z;
    if (target.wait) car.wait = target.wait;
    car.path.shift();
  } else {
    pos.x += dx / dist * step;
    pos.z += dz / dist * step;
  }
  if (dist > 0.01) {
    // l'avant de la voiture est vers +x : on l'oriente dans le sens du mouvement (ou l'inverse en marche arrière)
    let wanted = Math.atan2(-dz, dx);
    if (target.reverse) wanted += Math.PI;
    let diff = wanted - car.heading;
    while (diff > Math.PI) diff -= 2 * Math.PI;
    while (diff < -Math.PI) diff += 2 * Math.PI;
    car.heading += diff * Math.min(1, dt * 6);
    car.group.rotation.y = car.heading;
  }
}

function removeCar(car) {
  scene.remove(car.group);
  car.group.traverse((o) => { if (o.geometry) o.geometry.dispose(); });
  cars.delete(car.group.userData.carName);
}

// barrières : elles se lèvent quand une voiture est proche
function updateGate(gateObj, dt) {
  let near = false;
  for (const car of cars.values()) {
    const p = car.group.position;
    if (Math.abs(p.x - gateObj.x) < 5 && Math.abs(p.z) < 3 && car.state !== 'refused') near = true;
  }
  const wanted = near ? Math.PI / 2.2 : 0;
  gateObj.pivot.rotation.x += (wanted - gateObj.pivot.rotation.x) * Math.min(1, dt * 5);
}

// textes flottants ("+1,000 DT", "COMPLET")
const floaters = [];
function flash(x, text, color) {
  const s = sprite(textCanvas(text, { bg: color, size: 56, w: 340 }), 3.4);
  s.position.set(x, 5.5, 0);
  scene.add(s);
  floaters.push({ s, t: 0 });
}

// ------------------------------------------------------------------ lecture de l'état (toutes les 300 ms)
const ui = (id) => document.getElementById(id);
let first = true;
let lastPayments = 0;
let lastJournal = 0;
let selected = '';

async function poll() {
  let data;
  try {
    const r = await fetch('api/etat', { cache: 'no-store' });
    data = await r.json();
    ui('offline').classList.add('hidden');
  } catch (e) {
    ui('offline').classList.remove('hidden');
    return;
  }
  // 1) les places : voiture arrivée / partie
  let busy = 0;
  for (const p of data.places) {
    const spot = SPOTS[p.nom];
    if (!spot) continue;
    const before = spot.voiture;
    if (p.voiture) busy++;
    if (p.voiture !== before) {
      if (before && cars.has(before)) {                 // l'ancienne voiture part
        const car = cars.get(before);
        if (car.state !== 'out') {
          car.state = 'out';
          const ch = data.chemins && data.chemins[before];
          car.path = pathOut(spot, ch ? ch.retour : '');
        }
      }
      if (p.voiture && !cars.has(p.voiture)) spawnCar(p.voiture, spot, !first, p.aller);
      spot.voiture = p.voiture;
      const free = !p.voiture;
      spot.tile.material.color.set(free ? 0x2ea043 : 0xcf222e);
      spot.tile.material.emissive.set(free ? 0x2ea043 : 0xcf222e);
    }
    // étiquette au-dessus de la voiture : durée + prix estimé
    if (p.voiture && cars.has(p.voiture)) {
      const car = cars.get(p.voiture);
      const txt = `${p.voiture} · ${p.minutes} min · ≈ ${fmt(estimate(p.minutes, spot.type))} DT`;
      if (txt !== car.lastText && car.state === 'parked') {
        car.lastText = txt;
        setSpriteText(car.label, textCanvas([p.voiture, `${p.minutes} min · ≈ ${fmt(estimate(p.minutes, spot.type))} DT`],
          { bg: 'rgba(13,17,23,0.85)', size: 40, w: 300 }));
      }
    }
  }
  ui('kFree').textContent = data.nbPlaces - busy;
  ui('kBusy').textContent = busy;
  ui('kTotal').textContent = fmt(data.total);
  if (data.tarif) ui('tarif').textContent = data.tarif;
  setSpriteText(board, textCanvas([`${data.nbPlaces - busy} place${data.nbPlaces - busy > 1 ? 's' : ''}`, data.nbPlaces - busy > 0 ? 'libres' : 'COMPLET'],
    { bg: '#0d1117', color: data.nbPlaces - busy > 0 ? '#7ee787' : '#ff7b72', size: 50, w: 320 }));

  // 2) liste des voitures garées (pour le bouton "Quitter")
  const parked = data.places.filter((p) => p.voiture).map((p) => `${p.voiture}|${p.nom}`);
  const sel = ui('selCar');
  const key = parked.join(',');
  if (sel.dataset.key !== key) {
    sel.dataset.key = key;
    sel.innerHTML = '<option value="">— voiture garée —</option>' +
      parked.map((s) => { const [c, pl] = s.split('|'); return `<option value="${c}">${c} (${pl})</option>`; }).join('');
    if (parked.some((s) => s.startsWith(selected + '|'))) sel.value = selected;
  }

  // 3) paiements : nouvelles lignes -> "+x DT" à la sortie
  if (data.paiements.length !== lastPayments) {
    for (const pay of data.paiements.slice(lastPayments)) if (!first) flash(SORTIE.x, `+${fmt(pay.prix)} DT`, '#8957e5');
    lastPayments = data.paiements.length;
    ui('pay').innerHTML = data.paiements.slice().reverse().map((p) =>
      `<tr><td>${p.voiture}</td><td>${p.place.replace('place-', 'P')}</td><td>${p.minutes} min</td><td>${fmt(p.prix)}</td></tr>`).join('') +
      `<tr><td colspan="3"><b>Total</b></td><td><b>${fmt(data.total)} DT</b></td></tr>`;
  }

  // 4) journal : couleurs par agent ; une voiture refusée fait demi-tour à l'entrée
  if (data.journalNumero !== lastJournal) {
    const nouvelles = Math.min(data.journal.length, data.journalNumero - lastJournal);
    if (!first) {
      for (const l of data.journal.slice(data.journal.length - nouvelles)) {
        const m = l.match(/^\[(car-\d+)\] Parking complet/);
        if (m) refusedCar(m[1]);
      }
    }
    lastJournal = data.journalNumero;
    ui('logList').innerHTML = data.journal.map((l) => {
      const cls = l.startsWith('[car') ? 'log-car' : l.startsWith('[manager') ? 'log-manager'
        : l.startsWith('[place') ? 'log-place' : l.startsWith('[payment') ? 'log-payment' : '';
      return `<div class="${cls}">${l.replace(/</g, '&lt;')}</div>`;
    }).join('');
    ui('logList').scrollTop = 1e6;
  }
  // 5) la conversation avec l'assistant IA (LLMManagerAgent)
  if (data.modeAssistant) ui('chatMode').textContent = data.modeAssistant;
  const cle = (data.chat || []).length + '|' + ((data.chat || []).slice(-1)[0] || {}).texte;
  if (cle !== lastChat) {
    lastChat = cle;
    const esc = (t) => String(t).replace(/&/g, '&amp;').replace(/</g, '&lt;');
    ui('chatList').innerHTML = (data.chat || []).map((m) => `<div class="msg ${m.role}">${esc(m.texte)}`
      + (m.details && m.details.length ? `<details><summary>Raisonnement</summary>${m.details.map((d) => '• ' + esc(d)).join('<br>')}</details>` : '')
      + '</div>').join('') || '<div class="muted">Posez une question : « Je veux une place électrique près de la sortie pour 2 h »</div>';
    ui('chatList').scrollTop = 1e6;
  }
  first = false;
}
let lastChat = '';
setInterval(poll, 300);
poll();

// ------------------------------------------------------------------ boutons
ui('btnAdd').onclick = () => fetch('api/ajouter');
function envoyerQuestion(q) {
  q = (q || '').trim();
  if (!q) return;
  ui('chatInput').value = '';
  fetch('api/question', { method: 'POST', body: q });
}
ui('chatForm').onsubmit = (e) => { e.preventDefault(); envoyerQuestion(ui('chatInput').value); };
document.querySelectorAll('.chip').forEach((b) => { b.onclick = () => envoyerQuestion(b.textContent); });
ui('selCar').onchange = (e) => { selected = e.target.value; };
ui('btnLeave').onclick = () => {
  const v = ui('selCar').value;
  if (v) fetch('api/quitter?voiture=' + encodeURIComponent(v));
};
ui('btnView').onclick = () => {
  view = (view + 1) % VIEWS.length;
  camera.position.set(...VIEWS[view].pos);
  controls.target.set(...VIEWS[view].target);
};
// démo automatique côté page : ajoute ou fait partir une voiture toutes les 2 secondes
let autoTimer = null;
ui('btnAuto').onclick = () => {
  if (autoTimer) { clearInterval(autoTimer); autoTimer = null; ui('btnAuto').textContent = '⏯ Démo auto : non'; return; }
  ui('btnAuto').textContent = '⏯ Démo auto : oui';
  autoTimer = setInterval(() => {
    const opts = [...ui('selCar').options].map((o) => o.value).filter(Boolean);
    if (opts.length < 4 || (Math.random() < 0.5 && opts.length < 10)) fetch('api/ajouter');
    else fetch('api/quitter?voiture=' + opts[Math.floor(Math.random() * opts.length)]);
  }, 2000);
};

// clic sur une voiture garée -> elle est sélectionnée pour partir
const ray = new THREE.Raycaster();
const mouse = new THREE.Vector2();
renderer.domElement.addEventListener('click', (ev) => {
  mouse.set((ev.clientX / window.innerWidth) * 2 - 1, -(ev.clientY / window.innerHeight) * 2 + 1);
  ray.setFromCamera(mouse, camera);
  const hits = ray.intersectObjects([...cars.values()].map((c) => c.group), true);
  const hit = hits.find((h) => h.object.userData.carName);
  if (hit) {
    selected = hit.object.userData.carName;
    ui('selCar').value = selected;
  }
});

// ------------------------------------------------------------------ boucle d'affichage
const clock = new THREE.Clock();
function loop() {
  const dt = Math.min(clock.getDelta(), 0.1);
  for (const car of [...cars.values()]) moveCar(car, dt);
  if (traceAStar) {
    traceAStar.userData.t += dt;
    traceAStar.material.opacity = Math.max(0, 0.9 - Math.max(0, traceAStar.userData.t - 6) / 3);
  }
  updateGate(ENTREE, dt);
  updateGate(SORTIE, dt);
  for (let i = floaters.length - 1; i >= 0; i--) {
    const f = floaters[i];
    f.t += dt;
    f.s.position.y = 5.5 + f.t * 1.5;
    f.s.material.opacity = Math.max(0, 1 - f.t / 2);
    if (f.t > 2) { scene.remove(f.s); floaters.splice(i, 1); }
  }
  // la voiture sélectionnée "clignote" légèrement
  for (const car of cars.values()) {
    const s = car.group.userData.carName === selected && car.state === 'parked' ? 1 + Math.sin(performance.now() / 150) * 0.04 : 1;
    car.group.scale.set(s, s, s);
  }
  controls.update();
  renderer.render(scene, camera);
  requestAnimationFrame(loop);
}
loop();

window.addEventListener('resize', () => {
  camera.aspect = window.innerWidth / window.innerHeight;
  camera.updateProjectionMatrix();
  renderer.setSize(window.innerWidth, window.innerHeight);
});
window.__parking = { cars, SPOTS };   // pour les tests
