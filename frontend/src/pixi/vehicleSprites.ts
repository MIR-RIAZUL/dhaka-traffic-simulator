import { Texture } from "pixi.js";
import type { VehicleType } from "../types/sim";

export interface VehicleTextureBank {
  cars: Texture[];
  buses: Texture[];
  cng: Texture;
  rickshaws: Texture[];
  motorbikes: Texture[];
  ambulance: Texture;
  shadow: Texture;
  headlight: Texture;
  brakelight: Texture;
  flashRed: Texture;
  flashBlue: Texture;
}

const CAR_PALETTE = ["#e5e7eb", "#9ca3af", "#1f2937", "#4b5563", "#1e3a5f", "#6b2737"];
const BUS_LIVERIES = [
  { body: "#e2e8f0", stripe: "#b91c1c" },
  { body: "#e2e8f0", stripe: "#1d4ed8" },
  { body: "#991b1b", stripe: "#f8fafc" },
  { body: "#1e40af", stripe: "#cbd5e1" },
  { body: "#0f766e", stripe: "#e2e8f0" },
];
const RICKSHAW_HOODS = ["#b45309", "#0f766e", "#9f1239", "#1d4ed8", "#854d0e"];
const HELMET_PALETTE = ["#334155", "#7c2d12", "#1e3a8a", "#3f3f46"];

// Generate high-res (3x = 36 px/m) procedural sprites
const PX_PER_M = 36;

function makeCanvas(wMeters: number, hMeters: number): [HTMLCanvasElement, CanvasRenderingContext2D, number, number] {
  const w = Math.max(24, Math.round(wMeters * PX_PER_M));
  const h = Math.max(16, Math.round(hMeters * PX_PER_M));
  const canvas = document.createElement("canvas");
  canvas.width = w;
  canvas.height = h;
  const ctx = canvas.getContext("2d")!;
  ctx.translate(w / 2, h / 2);
  return [canvas, ctx, wMeters * PX_PER_M, hMeters * PX_PER_M];
}

function makeCarTexture(color: string): Texture {
  const [canvas, ctx, len, wid] = makeCanvas(4.4, 1.9);
  ctx.fillStyle = color;
  ctx.beginPath();
  ctx.roundRect(-len / 2, -wid / 2, len, wid, wid * 0.24);
  ctx.fill();

  // Side mirrors
  ctx.fillStyle = color;
  ctx.fillRect(len * 0.12, -wid / 2 - 2.5, len * 0.06, 3);
  ctx.fillRect(len * 0.12, wid / 2 - 0.5, len * 0.06, 3);

  // Windshield & rear window
  ctx.fillStyle = "#0f172a";
  ctx.fillRect(len * 0.07, -wid * 0.36, len * 0.17, wid * 0.72);
  ctx.fillRect(-len * 0.32, -wid * 0.34, len * 0.12, wid * 0.68);

  // Roof highlight
  const roofGrad = ctx.createLinearGradient(-len * 0.16, 0, len * 0.06, 0);
  roofGrad.addColorStop(0, "rgba(255,255,255,0.16)");
  roofGrad.addColorStop(0.5, "rgba(255,255,255,0.30)");
  roofGrad.addColorStop(1, "rgba(255,255,255,0.14)");
  ctx.fillStyle = roofGrad;
  ctx.fillRect(-len * 0.16, -wid * 0.29, len * 0.22, wid * 0.58);

  return Texture.from(canvas);
}

function makeBusTexture(body: string, stripe: string): Texture {
  const [canvas, ctx, len, wid] = makeCanvas(10.5, 2.5);
  const grad = ctx.createLinearGradient(0, -wid / 2, 0, wid / 2);
  grad.addColorStop(0, body);
  grad.addColorStop(0.5, "#f8fafc");
  grad.addColorStop(1, body);
  ctx.fillStyle = grad;
  ctx.beginPath();
  ctx.roundRect(-len / 2, -wid / 2, len, wid, wid * 0.18);
  ctx.fill();

  ctx.fillStyle = stripe;
  ctx.fillRect(-len * 0.45, -wid * 0.44, len * 0.82, wid * 0.14);
  ctx.fillRect(-len * 0.45, wid * 0.30, len * 0.82, wid * 0.14);

  // Roof AC panels
  ctx.fillStyle = "rgba(100, 116, 139, 0.48)";
  ctx.fillRect(-len * 0.28, -wid * 0.22, len * 0.18, wid * 0.44);
  ctx.fillRect(len * 0.02, -wid * 0.22, len * 0.18, wid * 0.44);

  // Windshield
  ctx.fillStyle = "#0f172a";
  ctx.fillRect(len * 0.35, -wid * 0.38, len * 0.12, wid * 0.76);

  return Texture.from(canvas);
}

function makeCngTexture(): Texture {
  const [canvas, ctx, len, wid] = makeCanvas(2.8, 1.45);
  ctx.fillStyle = "#2f6f4e";
  ctx.beginPath();
  ctx.roundRect(-len / 2, -wid / 2, len, wid, wid * 0.32);
  ctx.fill();

  ctx.fillStyle = "#1e293b";
  ctx.beginPath();
  ctx.roundRect(-len * 0.40, -wid * 0.38, len * 0.58, wid * 0.76, 4);
  ctx.fill();

  ctx.fillStyle = "#0f172a";
  ctx.fillRect(len * 0.20, -wid * 0.30, len * 0.14, wid * 0.60);

  return Texture.from(canvas);
}

function makeRickshawTexture(hood: string): Texture {
  const [canvas, ctx, len, wid] = makeCanvas(2.2, 1.25);
  ctx.fillStyle = "#334155";
  ctx.fillRect(-len * 0.10, -wid * 0.18, len * 0.54, wid * 0.36);

  ctx.fillStyle = hood;
  ctx.beginPath();
  ctx.roundRect(-len / 2, -wid / 2, len * 0.58, wid, 4);
  ctx.fill();

  ctx.fillStyle = "#94a3b8";
  ctx.beginPath();
  ctx.arc(len * 0.22, 0, wid * 0.30, 0, Math.PI * 2);
  ctx.fill();

  return Texture.from(canvas);
}

function makeMotorbikeTexture(helmet: string): Texture {
  const [canvas, ctx, len, wid] = makeCanvas(1.9, 0.85);
  ctx.fillStyle = "#1e293b";
  ctx.beginPath();
  ctx.roundRect(-len / 2, -wid / 2, len, wid, 4);
  ctx.fill();

  ctx.fillStyle = "#475569";
  ctx.fillRect(-len * 0.18, -wid * 0.42, len * 0.28, wid * 0.84);

  ctx.fillStyle = helmet;
  ctx.beginPath();
  ctx.arc(len * 0.06, 0, wid * 0.46, 0, Math.PI * 2);
  ctx.fill();

  return Texture.from(canvas);
}

function makeAmbulanceTexture(): Texture {
  const [canvas, ctx, len, wid] = makeCanvas(5.2, 2.0);
  ctx.fillStyle = "#f8fafc";
  ctx.beginPath();
  ctx.roundRect(-len / 2, -wid / 2, len, wid, wid * 0.22);
  ctx.fill();

  ctx.fillStyle = "#dc2626";
  ctx.fillRect(-len * 0.16, -wid * 0.11, len * 0.26, wid * 0.22);
  ctx.fillRect(-len * 0.07, -wid * 0.32, len * 0.08, wid * 0.64);

  ctx.fillStyle = "#0f172a";
  ctx.fillRect(len * 0.26, -wid * 0.36, len * 0.14, wid * 0.72);

  return Texture.from(canvas);
}

function makeSoftCircle(color: string, size = 32): Texture {
  const canvas = document.createElement("canvas");
  canvas.width = size;
  canvas.height = size;
  const ctx = canvas.getContext("2d")!;
  const grad = ctx.createRadialGradient(size / 2, size / 2, 1, size / 2, size / 2, size / 2);
  grad.addColorStop(0, color);
  grad.addColorStop(1, "rgba(0,0,0,0)");
  ctx.fillStyle = grad;
  ctx.fillRect(0, 0, size, size);
  return Texture.from(canvas);
}

function makeShadowTexture(): Texture {
  const canvas = document.createElement("canvas");
  canvas.width = 64;
  canvas.height = 32;
  const ctx = canvas.getContext("2d")!;
  ctx.fillStyle = "rgba(15, 23, 42, 0.36)";
  ctx.beginPath();
  ctx.roundRect(4, 4, 56, 24, 8);
  ctx.fill();
  return Texture.from(canvas);
}

function makeHeadlightTexture(): Texture {
  const canvas = document.createElement("canvas");
  canvas.width = 24;
  canvas.height = 16;
  const ctx = canvas.getContext("2d")!;
  const grad = ctx.createLinearGradient(0, 8, 22, 8);
  grad.addColorStop(0, "rgba(254, 240, 138, 0.36)");
  grad.addColorStop(0.55, "rgba(254, 240, 138, 0.14)");
  grad.addColorStop(1, "rgba(254, 240, 138, 0)");
  ctx.fillStyle = grad;
  ctx.beginPath();
  ctx.moveTo(0, 6);
  ctx.lineTo(22, 1);
  ctx.lineTo(22, 15);
  ctx.lineTo(0, 10);
  ctx.closePath();
  ctx.fill();
  return Texture.from(canvas);
}

export function createVehicleTextureBank(): VehicleTextureBank {
  return {
    cars: CAR_PALETTE.map(makeCarTexture),
    buses: BUS_LIVERIES.map((l) => makeBusTexture(l.body, l.stripe)),
    cng: makeCngTexture(),
    rickshaws: RICKSHAW_HOODS.map(makeRickshawTexture),
    motorbikes: HELMET_PALETTE.map(makeMotorbikeTexture),
    ambulance: makeAmbulanceTexture(),
    shadow: makeShadowTexture(),
    headlight: makeHeadlightTexture(),
    brakelight: makeSoftCircle("rgba(239, 68, 68, 0.95)", 24),
    flashRed: makeSoftCircle("rgba(239, 68, 68, 0.95)", 28),
    flashBlue: makeSoftCircle("rgba(59, 130, 246, 0.95)", 28),
  };
}

export function hashVehicleIndex(id: string, mod: number): number {
  let h = 0;
  for (let i = 0; i < id.length; i++) {
    h = (h * 31 + id.charCodeAt(i)) | 0;
  }
  return Math.abs(h) % mod;
}

export function pickVehicleTexture(bank: VehicleTextureBank, type: VehicleType, id: string): Texture {
  switch (type) {
    case "CAR":
      return bank.cars[hashVehicleIndex(id, bank.cars.length)];
    case "BUS":
      return bank.buses[hashVehicleIndex(id, bank.buses.length)];
    case "CNG":
      return bank.cng;
    case "RICKSHAW":
      return bank.rickshaws[hashVehicleIndex(id, bank.rickshaws.length)];
    case "MOTORBIKE":
      return bank.motorbikes[hashVehicleIndex(id, bank.motorbikes.length)];
    case "AMBULANCE":
      return bank.ambulance;
  }
}
