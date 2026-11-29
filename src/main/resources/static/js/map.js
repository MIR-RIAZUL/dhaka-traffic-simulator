(() => {
    const canvas = document.getElementById("map");
    const mapEl = document.getElementById("leaflet-map");
    if (!canvas || !mapEl || typeof L === "undefined") {
        return;
    }
    const ctx = canvas.getContext("2d");

    const params = new URLSearchParams(window.location.search);
    const initialView = (params.get("view") || "corridor").toLowerCase();
    const initialZoom = parseInt(params.get("zoom") || "19", 10);
    const initialBase = (params.get("base") || "satellite").toLowerCase();

    const BASE_LAYERS = {
        satellite: L.tileLayer(
            "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}",
            { maxZoom: 20, maxNativeZoom: 19, attribution: "Tiles &copy; Esri &mdash; Esri, Maxar, Earthstar Geographics" }
        ),
        light: L.tileLayer(
            "https://{s}.basemaps.cartocdn.com/light_all/{z}/{x}/{y}{r}.png",
            { maxZoom: 20, maxNativeZoom: 19, attribution: "&copy; OpenStreetMap contributors &copy; CARTO" }
        ),
        street: L.tileLayer(
            "https://tile.openstreetmap.org/{z}/{x}/{y}.png",
            { maxZoom: 20, maxNativeZoom: 19, attribution: "&copy; OpenStreetMap contributors" }
        )
    };

    const CAMERA_TARGETS = {
        "farmgate": [23.75847, 90.38994],
        "karwan-bazar": [23.74989, 90.39323],
        "bangla-motor": [23.74582, 90.39497],
        "shahbag": [23.73818, 90.39590]
    };

    const map = L.map("leaflet-map", {
        center: CAMERA_TARGETS[initialView] || [23.7483, 90.3932],
        zoom: CAMERA_TARGETS[initialView] ? initialZoom : 15,
        maxZoom: 20,
        zoomControl: true
    });

    let activeBaseKey = BASE_LAYERS[initialBase] ? initialBase : "satellite";
    BASE_LAYERS[activeBaseKey].addTo(map);
    document.querySelectorAll(".base-btn").forEach((b) => {
        b.classList.toggle("active", b.getAttribute("data-base") === activeBaseKey);
    });
    document.querySelectorAll(".cam-btn").forEach((b) => {
        b.classList.toggle("active", b.getAttribute("data-view") === initialView);
    });

    setTimeout(() => map.invalidateSize(), 120);
    window.addEventListener("resize", () => map.invalidateSize());

    let networkData = null;
    let simState = null;
    let showLaneOverlay = true;
    let showCongestion = true;
    let showTimers = false;
    let showLiveOverlay = false;
    let liveTrafficByRoadId = new Map();
    let selectedVehicleId = null;
    let followingVehicleId = null;

    const interpVehicles = new Map();
    const INTERP_DURATION_MS = 45;

    const CAR_PALETTE = ["#e2e8f0", "#64748b", "#38bdf8", "#0284c7", "#991b1b", "#334155"];
    const BUS_PALETTE = ["#2563eb", "#dc2626", "#059669", "#d97706"];
    const RICKSHAW_PALETTE = ["#ea580c", "#16a34a", "#e11d48", "#eab308"];

    function hashColor(id, palette) {
        let h = 0;
        for (let i = 0; i < id.length; i++) {
            h = (h * 31 + id.charCodeAt(i)) | 0;
        }
        return palette[Math.abs(h) % palette.length];
    }

    function latLonToPoint(lat, lon) {
        return map.latLngToContainerPoint([lat, lon]);
    }

    function metersPerPixel() {
        const center = map.getCenter();
        const p1 = map.latLngToContainerPoint(center);
        const p2 = L.point(p1.x + 100, p1.y);
        return Math.max(0.05, center.distanceTo(map.containerPointToLatLng(p2)) / 100.0);
    }

    function getRoadScreenPoints(road, nodeById) {
        if (road.shapePoints && road.shapePoints.length >= 2) {
            return road.shapePoints.map((pt) => latLonToPoint(pt.lat, pt.lon));
        }
        const fromNode = nodeById.get(road.fromNodeId);
        const toNode = nodeById.get(road.toNodeId);
        if (!fromNode || !toNode) return [];
        return [latLonToPoint(fromNode.lat, fromNode.lon), latLonToPoint(toNode.lat, toNode.lon)];
    }

    function strokePolylineOffset(pts, offsetPx) {
        ctx.beginPath();
        for (let i = 0; i < pts.length; i++) {
            const p = pts[i];
            let dx = 0;
            let dy = 0;
            if (i < pts.length - 1) {
                dx = pts[i + 1].x - p.x;
                dy = pts[i + 1].y - p.y;
            } else {
                dx = p.x - pts[i - 1].x;
                dy = p.y - pts[i - 1].y;
            }
            const len = Math.hypot(dx, dy) || 1;
            const px = p.x + (dy / len) * offsetPx;
            const py = p.y + (-dx / len) * offsetPx;
            if (i === 0) ctx.moveTo(px, py);
            else ctx.lineTo(px, py);
        }
        ctx.stroke();
    }

    function drawRoads(roads, nodeById, mPerPx) {
        const lanePx = Math.max(2.0, 3.0 / mPerPx);
        const guideColor = activeBaseKey === "light" ? "rgba(51, 65, 85, 0.42)" : "rgba(255, 255, 255, 0.40)";

        const queuedByRoad = new Map();
        if (showCongestion && simState && simState.vehicles) {
            for (const v of simState.vehicles) {
                if (v.state === "WAITING") {
                    queuedByRoad.set(v.roadId, (queuedByRoad.get(v.roadId) || 0) + 1);
                }
            }
        }

        for (const road of roads) {
            const pts = getRoadScreenPoints(road, nodeById);
            if (pts.length < 2) continue;

            const roadWidth = road.lanes * lanePx;
            const queueCount = queuedByRoad.get(road.id) || 0;

            if (showLiveOverlay && liveTrafficByRoadId.has(road.id)) {
                const s = liveTrafficByRoadId.get(road.id);
                const ff = s.freeFlowSpeedKmh > 0 ? s.freeFlowSpeedKmh : 50;
                const ratio = Math.max(0, Math.min(1, 1 - s.currentSpeedKmh / ff));
                const liveColor = ratio >= 0.60
                    ? "rgba(239, 68, 68, 0.55)"
                    : (ratio >= 0.30 ? "rgba(250, 204, 21, 0.55)" : "rgba(34, 197, 94, 0.50)");
                ctx.save();
                ctx.strokeStyle = liveColor;
                ctx.lineWidth = roadWidth;
                ctx.lineCap = "round";
                ctx.lineJoin = "round";
                strokePolylineOffset(pts, 0);
                ctx.restore();
            } else if (showCongestion && queueCount > 0) {
                ctx.save();
                ctx.strokeStyle = `rgba(239, 68, 68, ${Math.min(0.42, 0.12 + queueCount * 0.025)})`;
                ctx.lineWidth = roadWidth;
                ctx.lineCap = "round";
                ctx.lineJoin = "round";
                strokePolylineOffset(pts, 0);
                ctx.restore();
            }

            if (!showLaneOverlay) continue;

            ctx.save();
            ctx.strokeStyle = road.assumed ? "rgba(245, 158, 11, 0.55)" : guideColor;
            ctx.lineWidth = Math.max(1.0, lanePx * 0.14);
            ctx.setLineDash(road.assumed ? [6, 5] : []);
            strokePolylineOffset(pts, -roadWidth / 2);
            strokePolylineOffset(pts, roadWidth / 2);

            if (road.lanes > 1) {
                ctx.strokeStyle = guideColor;
                ctx.lineWidth = Math.max(0.8, lanePx * 0.10);
                ctx.setLineDash([5, 6]);
                for (let l = 1; l < road.lanes; l++) {
                    const shift = (l - road.lanes / 2.0) * lanePx;
                    strokePolylineOffset(pts, shift);
                }
            }
            ctx.restore();
        }
    }

    function phaseColor(phase) {
        if (phase === "GREEN") return "#22c55e";
        if (phase === "YELLOW") return "#facc15";
        return "#ef4444";
    }

    function drawIntersections(intersections, nodeById, roadById, mPerPx) {
        const signalByIntersection = new Map();
        if (simState && simState.signals) {
            for (const sig of simState.signals) {
                signalByIntersection.set(sig.intersectionId, sig);
            }
        }

        const lanePx = Math.max(2.0, 3.0 / mPerPx);
        const zebraLen = Math.max(4, 3.5 / mPerPx);

        for (const intersection of intersections) {
            const node = nodeById.get(intersection.nodeId);
            if (!node) continue;
            const centerPt = latLonToPoint(node.lat, node.lon);
            const sigState = signalByIntersection.get(intersection.id);
            const phases = sigState ? sigState.approachPhases : {};

            for (const roadId of intersection.incomingRoadIds || []) {
                const road = roadById.get(roadId);
                if (!road) continue;
                const pts = getRoadScreenPoints(road, nodeById);
                if (pts.length < 2) continue;
                const pEnd = pts[pts.length - 1];
                const pPrev = pts[pts.length - 2];
                const dx = pEnd.x - pPrev.x;
                const dy = pEnd.y - pPrev.y;
                const segLen = Math.hypot(dx, dy);
                if (segLen < 1) continue;

                const ux = dx / segLen;
                const uy = dy / segLen;
                const angle = Math.atan2(dy, dx);
                const stopOffsetPx = Math.min(segLen * 0.45, 12.0 / mPerPx);
                const sx = pEnd.x - ux * stopOffsetPx;
                const sy = pEnd.y - uy * stopOffsetPx;
                const roadWidth = road.lanes * lanePx;

                ctx.save();
                ctx.translate(sx, sy);
                ctx.rotate(angle);

                ctx.strokeStyle = "rgba(255, 255, 255, 0.85)";
                ctx.lineWidth = Math.max(1.5, lanePx * 0.22);
                ctx.beginPath();
                ctx.moveTo(0, -roadWidth / 2);
                ctx.lineTo(0, roadWidth / 2);
                ctx.stroke();

                ctx.fillStyle = "rgba(255, 255, 255, 0.55)";
                const stripePitch = Math.max(2.5, lanePx * 0.45);
                for (let y = -roadWidth / 2 + 1; y < roadWidth / 2 - 1; y += stripePitch) {
                    ctx.fillRect(3, y, zebraLen, stripePitch * 0.52);
                }

                const phase = phases[roadId] || "RED";
                const lightColor = phaseColor(phase);
                ctx.fillStyle = "#0f172a";
                ctx.fillRect(-3, -roadWidth / 2 - 8, 6, 7);
                ctx.shadowColor = lightColor;
                ctx.shadowBlur = 7;
                ctx.fillStyle = lightColor;
                ctx.beginPath();
                ctx.arc(0, -roadWidth / 2 - 4.5, 2.6, 0, Math.PI * 2);
                ctx.fill();
                ctx.shadowBlur = 0;

                if (showTimers) {
                    ctx.font = "600 9px system-ui, sans-serif";
                    ctx.fillStyle = lightColor;
                    ctx.textAlign = "center";
                    ctx.fillText(phase[0], 0, -roadWidth / 2 - 11);
                }
                ctx.restore();
            }

            const label = intersection.name || intersection.id;
            ctx.save();
            ctx.font = "600 12px Inter, system-ui, sans-serif";
            ctx.textAlign = "left";
            ctx.textBaseline = "middle";
            const lx = centerPt.x + 14;
            const ly = centerPt.y - 14;
            ctx.lineWidth = 3.5;
            ctx.strokeStyle = "rgba(15, 23, 42, 0.9)";
            ctx.strokeText(label, lx, ly);
            ctx.fillStyle = "#f8fafc";
            ctx.fillText(label, lx, ly);
            ctx.restore();
        }
    }

    function drawDetailedVehicle(v, len, wid) {
        const pt = latLonToPoint(v.lat, v.lon);
        ctx.save();
        ctx.translate(pt.x, pt.y);
        ctx.rotate(v.heading);

        if (v.id === selectedVehicleId) {
            ctx.strokeStyle = "#38bdf8";
            ctx.lineWidth = 2;
            ctx.beginPath();
            ctx.arc(0, 0, Math.max(len, wid) * 0.85, 0, Math.PI * 2);
            ctx.stroke();
        }

        ctx.fillStyle = "rgba(0, 0, 0, 0.35)";
        ctx.beginPath();
        ctx.roundRect(-len / 2 + 1.2, -wid / 2 + 1.2, len, wid, 2);
        ctx.fill();

        if (v.type === "BUS") {
            const color = hashColor(v.id, BUS_PALETTE);
            ctx.fillStyle = color;
            ctx.beginPath();
            ctx.roundRect(-len / 2, -wid / 2, len, wid, 2.2);
            ctx.fill();
            ctx.fillStyle = "rgba(255,255,255,0.3)";
            ctx.fillRect(-len * 0.28, -wid * 0.34, len * 0.45, wid * 0.68);
            ctx.fillStyle = "#0f172a";
            ctx.fillRect(len * 0.32, -wid * 0.38, len * 0.14, wid * 0.76);
        } else if (v.type === "CAR") {
            const color = hashColor(v.id, CAR_PALETTE);
            ctx.fillStyle = color;
            ctx.beginPath();
            ctx.roundRect(-len / 2, -wid / 2, len, wid, 2.5);
            ctx.fill();
            ctx.fillStyle = "#0f172a";
            ctx.fillRect(-len * 0.18, -wid * 0.34, len * 0.42, wid * 0.68);
            ctx.fillStyle = color;
            ctx.fillRect(-len * 0.08, -wid * 0.28, len * 0.22, wid * 0.56);
        } else if (v.type === "CNG") {
            ctx.fillStyle = "#16a34a";
            ctx.beginPath();
            ctx.roundRect(-len / 2, -wid / 2, len, wid, 3.2);
            ctx.fill();
            ctx.fillStyle = "#1e293b";
            ctx.fillRect(-len * 0.35, -wid * 0.36, len * 0.5, wid * 0.72);
        } else if (v.type === "RICKSHAW") {
            const canopy = hashColor(v.id, RICKSHAW_PALETTE);
            ctx.fillStyle = canopy;
            ctx.beginPath();
            ctx.roundRect(-len / 2, -wid / 2, len * 0.65, wid, 2);
            ctx.fill();
            ctx.fillStyle = "#cbd5e1";
            ctx.beginPath();
            ctx.arc(len * 0.26, 0, Math.max(1.5, wid * 0.28), 0, Math.PI * 2);
            ctx.fill();
        } else if (v.type === "MOTORBIKE") {
            ctx.fillStyle = "#0f172a";
            ctx.beginPath();
            ctx.roundRect(-len / 2, -wid / 2, len, wid, 1.5);
            ctx.fill();
            ctx.fillStyle = "#ec4899";
            ctx.beginPath();
            ctx.arc(0, 0, Math.max(1.6, wid * 0.42), 0, Math.PI * 2);
            ctx.fill();
        } else if (v.type === "AMBULANCE") {
            ctx.fillStyle = "#f8fafc";
            ctx.beginPath();
            ctx.roundRect(-len / 2, -wid / 2, len, wid, 2);
            ctx.fill();
            ctx.fillStyle = "#ef4444";
            ctx.fillRect(-len * 0.14, -wid * 0.34, len * 0.28, wid * 0.18);
            ctx.fillRect(-len * 0.05, -wid * 0.44, len * 0.10, wid * 0.38);
            const flashRed = Math.floor(Date.now() / 180) % 2 === 0;
            ctx.fillStyle = flashRed ? "#ef4444" : "#3b82f6";
            ctx.shadowColor = ctx.fillStyle;
            ctx.shadowBlur = 10;
            ctx.beginPath();
            ctx.arc(len * 0.18, 0, Math.max(2.2, wid * 0.35), 0, Math.PI * 2);
            ctx.fill();
            ctx.shadowBlur = 0;
        }

        ctx.fillStyle = "rgba(254, 240, 138, 0.9)";
        ctx.fillRect(len / 2 - 1, -wid * 0.36, 1.4, wid * 0.22);
        ctx.fillRect(len / 2 - 1, wid * 0.14, 1.4, wid * 0.22);

        if (v.braking) {
            ctx.fillStyle = "#ef4444";
            ctx.shadowColor = "#ef4444";
            ctx.shadowBlur = 5;
            ctx.fillRect(-len / 2 - 0.5, -wid * 0.38, 1.5, wid * 0.24);
            ctx.fillRect(-len / 2 - 0.5, wid * 0.14, 1.5, wid * 0.24);
            ctx.shadowBlur = 0;
        }

        ctx.restore();
    }

    function lerpAngle(a, b, t) {
        let diff = b - a;
        while (diff > Math.PI) diff -= Math.PI * 2;
        while (diff < -Math.PI) diff += Math.PI * 2;
        return a + diff * t;
    }

    function drawVehicles(mPerPx) {
        const now = performance.now();
        for (const item of interpVehicles.values()) {
            const t = Math.min(1.0, (now - item.lastUpdateMs) / INTERP_DURATION_MS);
            const lat = item.prevLat + (item.targetLat - item.prevLat) * t;
            const lon = item.prevLon + (item.targetLon - item.prevLon) * t;
            const heading = lerpAngle(item.prevHeading, item.targetHeading, t);
            const lenPx = Math.max(4.5, (item.length || 4.0) / mPerPx);
            const widPx = Math.max(2.4, (item.width || 1.8) / mPerPx);

            drawDetailedVehicle({ ...item, lat, lon, heading }, lenPx, widPx);

            if (item.id === followingVehicleId) {
                map.panTo([lat, lon], { animate: false });
            }
        }
    }

    function drawLegend(mPerPx, height) {
        const boxX = 12;
        const boxW = 248;
        const boxH = 138;
        const boxY = Math.max(12, height - boxH - 26);

        ctx.save();
        ctx.fillStyle = "rgba(15, 23, 42, 0.88)";
        ctx.strokeStyle = "#334155";
        ctx.lineWidth = 1;
        ctx.beginPath();
        ctx.roundRect(boxX, boxY, boxW, boxH, 6);
        ctx.fill();
        ctx.stroke();

        ctx.font = "500 10.5px Inter, system-ui, sans-serif";
        ctx.textAlign = "left";
        ctx.textBaseline = "middle";

        // Vehicle sprite swatches (2 rows of 3)
        const sprites = [
            ["Bus", "#2563eb", 14, 7],
            ["Car", "#38bdf8", 10, 5],
            ["CNG", "#16a34a", 8, 5],
            ["Rickshaw", "#ea580c", 7, 5],
            ["Moto", "#ec4899", 6, 3],
            ["Ambulance", "#f8fafc", 11, 5]
        ];
        sprites.forEach(([label, color, w, h], idx) => {
            const col = idx % 3;
            const row = Math.floor(idx / 3);
            const sx = boxX + 12 + col * 78;
            const sy = boxY + 18 + row * 20;
            ctx.fillStyle = color;
            ctx.fillRect(sx, sy - h / 2, w, h);
            if (label === "Ambulance") {
                ctx.fillStyle = "#ef4444";
                ctx.fillRect(sx + 4, sy - h / 2, 3, h);
            }
            ctx.fillStyle = "#e2e8f0";
            ctx.fillText(label, sx + w + 5, sy);
        });

        ctx.fillStyle = "#22c55e";
        ctx.beginPath();
        ctx.arc(boxX + 16, boxY + 62, 3.8, 0, Math.PI * 2);
        ctx.fill();
        ctx.fillStyle = "#cbd5e1";
        ctx.fillText("Signal heads (G/Y/R) & lane guides", boxX + 26, boxY + 62);

        const targetMeters = [25, 50, 100, 200, 250, 500].find((m) => m / mPerPx >= 45 && m / mPerPx <= 125) || 100;
        const barPx = targetMeters / mPerPx;
        const barY = boxY + 106;
        ctx.strokeStyle = "#f8fafc";
        ctx.lineWidth = 2;
        ctx.beginPath();
        ctx.moveTo(boxX + 12, barY - 4);
        ctx.lineTo(boxX + 12, barY + 4);
        ctx.moveTo(boxX + 12, barY);
        ctx.lineTo(boxX + 12 + barPx, barY);
        ctx.moveTo(boxX + 12 + barPx, barY - 4);
        ctx.lineTo(boxX + 12 + barPx, barY + 4);
        ctx.stroke();
        ctx.fillStyle = "#f8fafc";
        ctx.fillText(`${targetMeters} m`, boxX + 18 + barPx, barY);

        const naX = boxX + boxW - 20;
        ctx.beginPath();
        ctx.moveTo(naX, boxY + 118);
        ctx.lineTo(naX, boxY + 94);
        ctx.lineTo(naX - 4, boxY + 100);
        ctx.moveTo(naX, boxY + 94);
        ctx.lineTo(naX + 4, boxY + 100);
        ctx.stroke();
        ctx.textAlign = "center";
        ctx.fillText("N", naX, boxY + 86);

        ctx.restore();
    }

    function updateSelectedCard() {
        const card = document.getElementById("vehicle-card");
        if (!card) return;
        if (!selectedVehicleId || !interpVehicles.has(selectedVehicleId)) {
            card.style.display = "none";
            return;
        }
        const v = interpVehicles.get(selectedVehicleId);
        card.style.display = "block";
        document.getElementById("vc-title").textContent = v.id;
        document.getElementById("vc-type").textContent = v.type;
        document.getElementById("vc-speed").textContent = `${Number(v.speedKmh || 0).toFixed(1)} km/h`;
        document.getElementById("vc-driver").textContent = v.driverStyle || "-";
        document.getElementById("vc-state").textContent = v.state;
        document.getElementById("vc-road").textContent = v.roadId;
        document.getElementById("vc-wait").textContent = `${Number(v.waitSeconds || 0).toFixed(1)} s`;
        document.getElementById("vc-follow").textContent = followingVehicleId === v.id ? "Unfollow" : "Follow";
    }

    map.on("click", (e) => {
        let bestId = null;
        let bestDist = 18;
        for (const v of interpVehicles.values()) {
            const pt = latLonToPoint(v.targetLat, v.targetLon);
            const d = Math.hypot(pt.x - e.containerPoint.x, pt.y - e.containerPoint.y);
            if (d < bestDist) {
                bestDist = d;
                bestId = v.id;
            }
        }
        selectedVehicleId = bestId;
        if (!bestId) followingVehicleId = null;
        updateSelectedCard();
    });

    map.on("dragstart", () => {
        followingVehicleId = null;
        updateSelectedCard();
    });

    document.getElementById("vc-follow")?.addEventListener("click", () => {
        followingVehicleId = followingVehicleId === selectedVehicleId ? null : selectedVehicleId;
        updateSelectedCard();
    });
    document.getElementById("vc-close")?.addEventListener("click", () => {
        selectedVehicleId = null;
        followingVehicleId = null;
        updateSelectedCard();
    });

    function renderLoop() {
        const dpr = window.devicePixelRatio || 1;
        const width = canvas.clientWidth;
        const height = canvas.clientHeight;
        if (canvas.width !== Math.floor(width * dpr) || canvas.height !== Math.floor(height * dpr)) {
            canvas.width = Math.floor(width * dpr);
            canvas.height = Math.floor(height * dpr);
        }
        ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
        ctx.clearRect(0, 0, width, height);

        if (networkData) {
            const nodes = networkData.nodes || [];
            const roads = networkData.roads || [];
            const intersections = networkData.intersections || [];
            const nodeById = new Map(nodes.map((n) => [n.id, n]));
            const roadById = new Map(roads.map((r) => [r.id, r]));
            const mPerPx = metersPerPixel();

            drawRoads(roads, nodeById, mPerPx);
            drawIntersections(intersections, nodeById, roadById, mPerPx);
            drawVehicles(mPerPx);
            drawLegend(mPerPx, height);
        }
        requestAnimationFrame(renderLoop);
    }

    requestAnimationFrame(renderLoop);

    document.querySelectorAll(".base-btn").forEach((btn) => {
        btn.addEventListener("click", () => {
            const key = btn.getAttribute("data-base");
            if (!BASE_LAYERS[key] || key === activeBaseKey) return;
            map.removeLayer(BASE_LAYERS[activeBaseKey]);
            BASE_LAYERS[key].addTo(map);
            activeBaseKey = key;
            document.querySelectorAll(".base-btn").forEach((b) => b.classList.remove("active"));
            btn.classList.add("active");
        });
    });

    document.querySelectorAll(".cam-btn").forEach((btn) => {
        btn.addEventListener("click", () => {
            const view = btn.getAttribute("data-view");
            followingVehicleId = null;
            document.querySelectorAll(".cam-btn").forEach((b) => b.classList.remove("active"));
            btn.classList.add("active");
            if (view === "corridor" && networkData) {
                const nodeById = new Map((networkData.nodes || []).map((n) => [n.id, n]));
                const coords = (networkData.intersections || [])
                    .map((i) => nodeById.get(i.nodeId))
                    .filter(Boolean)
                    .map((n) => [n.lat, n.lon]);
                if (coords.length > 0) map.flyToBounds(L.latLngBounds(coords), { padding: [55, 55] });
            } else if (CAMERA_TARGETS[view]) {
                map.flyTo(CAMERA_TARGETS[view], 19);
            }
        });
    });

    document.getElementById("chk-lanes")?.addEventListener("change", (e) => { showLaneOverlay = e.target.checked; });
    document.getElementById("chk-congestion")?.addEventListener("change", (e) => { showCongestion = e.target.checked; });
    document.getElementById("chk-timers")?.addEventListener("change", (e) => { showTimers = e.target.checked; });
    document.getElementById("chk-live-overlay")?.addEventListener("change", (e) => { showLiveOverlay = e.target.checked; });

    function syncLiveTraffic(data) {
        liveTrafficByRoadId.clear();
        if (data && data.configured && Array.isArray(data.stretches)) {
            for (const s of data.stretches) {
                if (s.roadId) {
                    liveTrafficByRoadId.set(s.roadId, s);
                }
            }
        }
    }
    window.onLiveTrafficUpdate = syncLiveTraffic;
    if (window.latestLiveTraffic) {
        syncLiveTraffic(window.latestLiveTraffic);
    }

    function applyState(state) {
        simState = state;
        const now = performance.now();
        const seen = new Set();
        for (const v of state.vehicles || []) {
            seen.add(v.id);
            const existing = interpVehicles.get(v.id);
            if (existing) {
                const t = Math.min(1.0, (now - existing.lastUpdateMs) / INTERP_DURATION_MS);
                existing.prevLat = existing.prevLat + (existing.targetLat - existing.prevLat) * t;
                existing.prevLon = existing.prevLon + (existing.targetLon - existing.prevLon) * t;
                existing.prevHeading = lerpAngle(existing.prevHeading, existing.targetHeading, t);
                existing.targetLat = v.lat;
                existing.targetLon = v.lon;
                existing.targetHeading = v.heading;
                existing.length = v.length;
                existing.width = v.width;
                existing.braking = v.braking;
                existing.state = v.state;
                existing.speedKmh = v.speedKmh;
                existing.driverStyle = v.driverStyle;
                existing.waitSeconds = v.waitSeconds;
                existing.roadId = v.roadId;
                existing.lastUpdateMs = now;
            } else {
                interpVehicles.set(v.id, {
                    ...v,
                    prevLat: v.lat,
                    prevLon: v.lon,
                    prevHeading: v.heading,
                    targetLat: v.lat,
                    targetLon: v.lon,
                    targetHeading: v.heading,
                    lastUpdateMs: now
                });
            }
        }
        for (const id of interpVehicles.keys()) {
            if (!seen.has(id)) interpVehicles.delete(id);
        }

        updateSelectedCard();

        const telemetryEl = document.getElementById("telemetry");
        if (telemetryEl) {
            const count = (state.vehicles || []).length;
            telemetryEl.textContent = `t=${state.simTimeSeconds.toFixed(1)}s | Vehicles: ${count} | ${state.strategyName}`;
        }
        if (typeof window.onSimStateUpdate === "function") {
            window.onSimStateUpdate(state);
        }
    }

    document.getElementById("btn-play")?.addEventListener("click", () => fetch("/api/sim/start", { method: "POST" }));
    document.getElementById("btn-pause")?.addEventListener("click", () => fetch("/api/sim/pause", { method: "POST" }));
    document.getElementById("btn-reset")?.addEventListener("click", () => fetch("/api/sim/reset", { method: "POST" }));
    document.querySelectorAll(".speed-btn").forEach((btn) => {
        btn.addEventListener("click", () => {
            const mult = btn.getAttribute("data-speed");
            document.querySelectorAll(".speed-btn").forEach((b) => b.classList.remove("active"));
            btn.classList.add("active");
            fetch(`/api/sim/speed?multiplier=${mult}`, { method: "POST" });
        });
    });
    document.getElementById("strategy-select")?.addEventListener("change", (e) => {
        fetch(`/api/sim/strategy?type=${e.target.value}`, { method: "POST" });
    });

    fetch("/api/network")
        .then((res) => res.json())
        .then((data) => {
            networkData = data;
            if (!CAMERA_TARGETS[initialView]) {
                const nodeById = new Map((data.nodes || []).map((n) => [n.id, n]));
                const coords = (data.intersections || [])
                    .map((i) => nodeById.get(i.nodeId))
                    .filter(Boolean)
                    .map((n) => [n.lat, n.lon]);
                if (coords.length > 0) {
                    map.fitBounds(L.latLngBounds(coords), { padding: [55, 55] });
                }
            }
        });

    fetch("/api/sim/state")
        .then((res) => res.json())
        .then(applyState);

    const wsProtocol = window.location.protocol === "https:" ? "wss:" : "ws:";
    const ws = new WebSocket(`${wsProtocol}//${window.location.host}/ws/simulation`);
    ws.onmessage = (event) => applyState(JSON.parse(event.data));
})();
