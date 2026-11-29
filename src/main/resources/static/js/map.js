(() => {
    const canvas = document.getElementById("map");
    const mapEl = document.getElementById("leaflet-map");
    if (!canvas || !mapEl || typeof L === "undefined") {
        return;
    }
    const ctx = canvas.getContext("2d");

    const map = L.map("leaflet-map", {
        center: [23.7483, 90.3932],
        zoom: 15,
        zoomControl: true
    });

    L.tileLayer("https://tile.openstreetmap.org/{z}/{x}/{y}.png", {
        maxZoom: 19,
        attribution: "&copy; OpenStreetMap contributors"
    }).addTo(map);

    let networkData = null;
    let simState = null;

    const VEHICLE_STYLES = {
        MOTORBIKE: { color: "#ec4899", len: 5, wid: 2.5 },
        RICKSHAW: { color: "#f97316", len: 6.5, wid: 3.5 },
        CNG: { color: "#22c55e", len: 7.5, wid: 4 },
        CAR: { color: "#38bdf8", len: 10.5, wid: 4.8 },
        BUS: { color: "#3b82f6", len: 20, wid: 6.2 },
        AMBULANCE: { color: "#f8fafc", len: 12, wid: 5.2 }
    };

    function latLonToPoint(lat, lon) {
        return map.latLngToContainerPoint([lat, lon]);
    }

    function metersPerPixel() {
        const center = map.getCenter();
        const p1 = map.latLngToContainerPoint(center);
        const p2 = L.point(p1.x + 100, p1.y);
        const latLng2 = map.containerPointToLatLng(p2);
        return center.distanceTo(latLng2) / 100.0;
    }

    function buildDirectedPairSet(roads) {
        const pairs = new Set();
        for (const road of roads) {
            pairs.add(`${road.fromNodeId}->${road.toNodeId}`);
        }
        return pairs;
    }

    function drawRoads(roads, nodeById, mPerPx) {
        const pairs = buildDirectedPairSet(roads);
        const lanePx = Math.max(2.6, Math.min(7.5, 3.2 / Math.max(mPerPx, 0.1)));

        for (const road of roads) {
            const fromNode = nodeById.get(road.fromNodeId);
            const toNode = nodeById.get(road.toNodeId);
            if (!fromNode || !toNode) {
                continue;
            }
            const p1 = latLonToPoint(fromNode.lat, fromNode.lon);
            const p2 = latLonToPoint(toNode.lat, toNode.lon);
            const dx = p2.x - p1.x;
            const dy = p2.y - p1.y;
            const len = Math.hypot(dx, dy);
            if (len < 1) {
                continue;
            }

            const roadWidth = road.lanes * lanePx;
            const hasOpposite = road.oneWay && pairs.has(`${road.toNodeId}->${road.fromNodeId}`);
            const offsetPx = hasOpposite ? roadWidth * 0.62 : 0;
            const nx = (dy / len) * offsetPx;
            const ny = (-dx / len) * offsetPx;

            const sx = p1.x + nx;
            const sy = p1.y + ny;
            const ex = p2.x + nx;
            const ey = p2.y + ny;

            // Assumed road dashed outline
            if (road.assumed) {
                ctx.save();
                ctx.strokeStyle = "#f59e0b";
                ctx.lineWidth = roadWidth + 3;
                ctx.setLineDash([7, 5]);
                ctx.beginPath();
                ctx.moveTo(sx, sy);
                ctx.lineTo(ex, ey);
                ctx.stroke();
                ctx.restore();
            }

            // Dark asphalt carriageway
            ctx.save();
            ctx.strokeStyle = "#1f2937";
            ctx.lineWidth = roadWidth;
            ctx.lineCap = "butt";
            ctx.setLineDash([]);
            ctx.beginPath();
            ctx.moveTo(sx, sy);
            ctx.lineTo(ex, ey);
            ctx.stroke();

            // White dashed lane dividers
            if (road.lanes > 1) {
                ctx.strokeStyle = "rgba(255, 255, 255, 0.55)";
                ctx.lineWidth = 1;
                ctx.setLineDash([5, 5]);
                for (let l = 1; l < road.lanes; l++) {
                    const laneShift = (l - road.lanes / 2.0) * lanePx;
                    const lnx = (dy / len) * laneShift;
                    const lny = (-dx / len) * laneShift;
                    ctx.beginPath();
                    ctx.moveTo(sx + lnx, sy + lny);
                    ctx.lineTo(ex + lnx, ey + lny);
                    ctx.stroke();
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

    function drawIntersections(intersections, nodeById, roadById) {
        const signalByIntersection = new Map();
        if (simState && simState.signals) {
            for (const sig of simState.signals) {
                signalByIntersection.set(sig.intersectionId, sig);
            }
        }

        ctx.font = "600 12px system-ui, -apple-system, Segoe UI, Roboto, sans-serif";
        ctx.textAlign = "left";
        ctx.textBaseline = "bottom";

        for (const intersection of intersections) {
            const node = nodeById.get(intersection.nodeId);
            if (!node) {
                continue;
            }
            const pt = latLonToPoint(node.lat, node.lon);

            // Junction box
            ctx.save();
            ctx.fillStyle = "rgba(31, 41, 55, 0.9)";
            ctx.strokeStyle = "#f59e0b";
            ctx.lineWidth = 2;
            ctx.beginPath();
            ctx.roundRect(pt.x - 11, pt.y - 11, 22, 22, 4);
            ctx.fill();
            ctx.stroke();
            ctx.restore();

            // Signal-light icon per incoming approach
            const sigState = signalByIntersection.get(intersection.id);
            const phases = sigState ? sigState.approachPhases : {};
            for (const roadId of intersection.incomingRoadIds || []) {
                const road = roadById.get(roadId);
                if (!road) continue;
                const fromNode = nodeById.get(road.fromNodeId);
                if (!fromNode) continue;
                const fp = latLonToPoint(fromNode.lat, fromNode.lon);
                const dx = fp.x - pt.x;
                const dy = fp.y - pt.y;
                const d = Math.hypot(dx, dy);
                if (d < 1) continue;

                const iconDist = 18;
                const ix = pt.x + (dx / d) * iconDist;
                const iy = pt.y + (dy / d) * iconDist;
                const phase = phases[roadId] || "RED";

                ctx.beginPath();
                ctx.arc(ix, iy, 4.2, 0, Math.PI * 2);
                ctx.fillStyle = phaseColor(phase);
                ctx.fill();
                ctx.lineWidth = 1.2;
                ctx.strokeStyle = "#111827";
                ctx.stroke();
            }

            // Real intersection label
            const label = intersection.name || intersection.id;
            const lx = pt.x + 18;
            const ly = pt.y - 10;
            ctx.lineWidth = 4;
            ctx.strokeStyle = "#111827";
            ctx.strokeText(label, lx, ly);
            ctx.fillStyle = "#f9fafb";
            ctx.fillText(label, lx, ly);
        }
    }

    function drawVehicles(vehicles, mPerPx) {
        const zoomScale = Math.max(0.75, Math.min(1.6, 1.8 / Math.max(mPerPx, 0.4)));
        for (const v of vehicles) {
            const pt = latLonToPoint(v.lat, v.lon);
            const style = VEHICLE_STYLES[v.type] || VEHICLE_STYLES.CAR;
            const len = style.len * zoomScale;
            const wid = style.wid * zoomScale;

            ctx.save();
            ctx.translate(pt.x, pt.y);
            ctx.rotate(v.heading || 0);

            ctx.fillStyle = style.color;
            ctx.strokeStyle = "#0f172a";
            ctx.lineWidth = 1;
            ctx.beginPath();
            ctx.roundRect(-len / 2, -wid / 2, len, wid, 1.5);
            ctx.fill();
            ctx.stroke();

            if (v.type === "AMBULANCE") {
                ctx.fillStyle = "#ef4444";
                ctx.fillRect(-2, -wid / 2 + 0.5, 4, wid - 1);
                if (Math.floor(Date.now() / 220) % 2 === 0) {
                    ctx.strokeStyle = "#ef4444";
                    ctx.lineWidth = 2;
                    ctx.beginPath();
                    ctx.arc(0, 0, Math.max(len, wid) * 0.85, 0, Math.PI * 2);
                    ctx.stroke();
                }
            }
            ctx.restore();
        }
    }

    function drawLegend(mPerPx, height) {
        const boxX = 12;
        const boxW = 228;
        const boxH = 148;
        const boxY = Math.max(12, height - boxH - 28);

        ctx.save();
        ctx.fillStyle = "rgba(17, 24, 39, 0.88)";
        ctx.strokeStyle = "#374151";
        ctx.lineWidth = 1;
        ctx.beginPath();
        ctx.roundRect(boxX, boxY, boxW, boxH, 6);
        ctx.fill();
        ctx.stroke();

        ctx.font = "500 11px system-ui, -apple-system, Segoe UI, Roboto, sans-serif";
        ctx.textAlign = "left";
        ctx.textBaseline = "middle";

        // Row 1: Signal junction
        ctx.fillStyle = "#f59e0b";
        ctx.fillRect(boxX + 12, boxY + 14, 10, 10);
        ctx.fillStyle = "#e5e7eb";
        ctx.fillText("Signal junction (G/Y/R lights)", boxX + 30, boxY + 19);

        // Row 2: Verified vs Assumed road
        ctx.strokeStyle = "#1f2937";
        ctx.lineWidth = 5;
        ctx.beginPath();
        ctx.moveTo(boxX + 10, boxY + 40);
        ctx.lineTo(boxX + 26, boxY + 40);
        ctx.stroke();
        ctx.fillStyle = "#e5e7eb";
        ctx.fillText("Verified OSM road", boxX + 30, boxY + 40);

        ctx.strokeStyle = "#f59e0b";
        ctx.lineWidth = 2;
        ctx.setLineDash([4, 3]);
        ctx.beginPath();
        ctx.moveTo(boxX + 10, boxY + 60);
        ctx.lineTo(boxX + 26, boxY + 60);
        ctx.stroke();
        ctx.setLineDash([]);
        ctx.fillStyle = "#e5e7eb";
        ctx.fillText("Assumed road (missing tag)", boxX + 30, boxY + 60);

        // Row 3: Vehicle swatches
        const swatches = [
            ["Bus", "#3b82f6"],
            ["Car", "#38bdf8"],
            ["CNG", "#22c55e"],
            ["Rick", "#f97316"],
            ["Moto", "#ec4899"]
        ];
        let sx = boxX + 12;
        for (const [label, color] of swatches) {
            ctx.fillStyle = color;
            ctx.fillRect(sx, boxY + 78, 8, 8);
            ctx.fillStyle = "#cbd5e1";
            ctx.fillText(label, sx + 11, boxY + 82);
            sx += 42;
        }

        // Row 4: Scale bar & North arrow
        const targetMeters = [100, 200, 250, 500].find((m) => m / mPerPx >= 50 && m / mPerPx <= 130) || 250;
        const barPx = targetMeters / Math.max(mPerPx, 0.1);
        const barY = boxY + 120;
        ctx.strokeStyle = "#f9fafb";
        ctx.lineWidth = 2;
        ctx.beginPath();
        ctx.moveTo(boxX + 12, barY - 4);
        ctx.lineTo(boxX + 12, barY + 4);
        ctx.moveTo(boxX + 12, barY);
        ctx.lineTo(boxX + 12 + barPx, barY);
        ctx.moveTo(boxX + 12 + barPx, barY - 4);
        ctx.lineTo(boxX + 12 + barPx, barY + 4);
        ctx.stroke();
        ctx.fillStyle = "#f9fafb";
        ctx.fillText(`${targetMeters} m`, boxX + 18 + barPx, barY);

        const naX = boxX + boxW - 20;
        ctx.beginPath();
        ctx.moveTo(naX, boxY + 132);
        ctx.lineTo(naX, boxY + 108);
        ctx.lineTo(naX - 4, boxY + 114);
        ctx.moveTo(naX, boxY + 108);
        ctx.lineTo(naX + 4, boxY + 114);
        ctx.stroke();
        ctx.textAlign = "center";
        ctx.fillText("N", naX, boxY + 100);

        ctx.restore();
    }

    function render() {
        const dpr = window.devicePixelRatio || 1;
        const width = canvas.clientWidth;
        const height = canvas.clientHeight;
        canvas.width = Math.floor(width * dpr);
        canvas.height = Math.floor(height * dpr);
        ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
        ctx.clearRect(0, 0, width, height);

        if (!networkData) {
            return;
        }
        const nodes = networkData.nodes || [];
        const roads = networkData.roads || [];
        const intersections = networkData.intersections || [];
        const nodeById = new Map(nodes.map((n) => [n.id, n]));
        const roadById = new Map(roads.map((r) => [r.id, r]));
        const mPerPx = metersPerPixel();

        drawRoads(roads, nodeById, mPerPx);
        drawIntersections(intersections, nodeById, roadById);
        if (simState && simState.vehicles) {
            drawVehicles(simState.vehicles, mPerPx);
        }
        drawLegend(mPerPx, height);
    }

    map.on("move zoom resize viewreset", render);
    window.addEventListener("resize", () => {
        map.invalidateSize();
        render();
    });

    function updateTelemetry(state) {
        const telemetryEl = document.getElementById("telemetry");
        if (telemetryEl && state) {
            const count = (state.vehicles || []).length;
            telemetryEl.textContent = `t=${state.simTimeSeconds.toFixed(1)}s | Vehicles: ${count} | ${state.strategyName}`;
        }
        if (typeof window.onSimStateUpdate === "function" && state) {
            window.onSimStateUpdate(state);
        }
    }

    // Wire up control bar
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

    // Load network & fit Leaflet view to the 4 intersections
    fetch("/api/network")
        .then((res) => res.json())
        .then((data) => {
            networkData = data;
            const nodeById = new Map((data.nodes || []).map((n) => [n.id, n]));
            const coords = (data.intersections || [])
                .map((i) => nodeById.get(i.nodeId))
                .filter(Boolean)
                .map((n) => [n.lat, n.lon]);
            if (coords.length > 0) {
                map.fitBounds(L.latLngBounds(coords), { padding: [55, 55] });
            }
            render();
        });

    fetch("/api/sim/state")
        .then((res) => res.json())
        .then((state) => {
            simState = state;
            updateTelemetry(state);
            render();
        });

    const wsProtocol = window.location.protocol === "https:" ? "wss:" : "ws:";
    const ws = new WebSocket(`${wsProtocol}//${window.location.host}/ws/simulation`);
    ws.onmessage = (event) => {
        simState = JSON.parse(event.data);
        updateTelemetry(simState);
        render();
    };
})();
