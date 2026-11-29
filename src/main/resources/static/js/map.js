(() => {
    const canvas = document.getElementById("map");
    const mapEl = document.getElementById("leaflet-map");
    if (!canvas || !mapEl || typeof L === "undefined") {
        return;
    }
    const ctx = canvas.getContext("2d");

    const params = new URLSearchParams(window.location.search);
    const requestedScene = (params.get("scene") || params.get("view") || "farmgate").toLowerCase();
    const initialBaseParam = (params.get("base") || "vector").toLowerCase();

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

    const map = L.map("leaflet-map", {
        center: [23.75847, 90.38994],
        zoom: 20,
        minZoom: 18,
        maxZoom: 20,
        maxBoundsViscosity: 0.9,
        zoomControl: true
    });

    let activeBaseKey = ["vector", "light", "street"].includes(initialBaseParam) ? initialBaseParam : "vector";
    let satelliteRef = false;

    function applyBaseLayer() {
        Object.values(BASE_LAYERS).forEach((layer) => {
            if (map.hasLayer(layer)) map.removeLayer(layer);
        });
        if (satelliteRef) {
            BASE_LAYERS.satellite.addTo(map);
        } else if (activeBaseKey !== "vector" && BASE_LAYERS[activeBaseKey]) {
            BASE_LAYERS[activeBaseKey].addTo(map);
        }
        const osmAttr = document.getElementById("osm-attribution");
        if (osmAttr) {
            osmAttr.style.display = (!satelliteRef && activeBaseKey === "vector") ? "block" : "none";
        }
        document.querySelectorAll(".base-btn").forEach((b) => {
            b.classList.toggle("active", b.getAttribute("data-base") === activeBaseKey);
        });
    }

    setTimeout(() => map.invalidateSize(), 120);
    window.addEventListener("resize", () => map.invalidateSize());

    let networkData = null;
    let simState = null;
    let scenesList = [];
    let activeScene = null;
    const geoJsonCache = new Map();

    let showLaneOverlay = true;
    let showCongestion = false; // off by default
    let showTimers = false;
    let selectedVehicleId = null;
    let followingVehicleId = null;

    const interpVehicles = new Map();
    const INTERP_DURATION_MS = 45;

    // Muted realistic Dhaka vehicle palettes
    const CAR_PALETTE = ["#e5e7eb", "#9ca3af", "#1f2937", "#4b5563", "#1e3a5f", "#6b2737"];
    const BUS_LIVERIES = [
        { body: "#e2e8f0", stripe: "#b91c1c" }, // Dhaka white/red
        { body: "#e2e8f0", stripe: "#1d4ed8" }, // Dhaka white/blue
        { body: "#991b1b", stripe: "#f8fafc" }, // BRTC/red
        { body: "#1e40af", stripe: "#cbd5e1" }, // Blue/silver
        { body: "#0f766e", stripe: "#e2e8f0" }  // Teal/cream
    ];
    const RICKSHAW_HOODS = ["#b45309", "#0f766e", "#9f1239", "#1d4ed8", "#854d0e"];
    const HELMET_PALETTE = ["#334155", "#7c2d12", "#1e3a8a", "#3f3f46"];

    // Pre-generated subtle asphalt noise pattern
    const asphaltPattern = (() => {
        const off = document.createElement("canvas");
        off.width = 64;
        off.height = 64;
        const octx = off.getContext("2d");
        octx.fillStyle = "#374151";
        octx.fillRect(0, 0, 64, 64);
        for (let i = 0; i < 420; i++) {
            const x = (i * 37) % 64;
            const y = (i * 53) % 64;
            octx.fillStyle = i % 2 === 0 ? "rgba(255,255,255,0.035)" : "rgba(0,0,0,0.06)";
            octx.fillRect(x, y, 1, 1);
        }
        return ctx.createPattern(off, "repeat");
    })();

    function hashIndex(id, len) {
        let h = 0;
        for (let i = 0; i < id.length; i++) {
            h = (h * 31 + id.charCodeAt(i)) | 0;
        }
        return Math.abs(h) % len;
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

    function distanceMeters(lat1, lon1, lat2, lon2) {
        const dLat = (lat2 - lat1) * 111320.0;
        const dLon = (lon2 - lon1) * 111320.0 * Math.cos((lat1 * Math.PI) / 180.0);
        return Math.hypot(dLat, dLon);
    }

    function isInsideScene(lat, lon, extraMeters = 0) {
        if (!activeScene) return true;
        const maxR = (activeScene.radiusMeters || 240) + extraMeters;
        return distanceMeters(activeScene.centerLat, activeScene.centerLon, lat, lon) <= maxR;
    }

    function sceneBounds(scene, extraMeters = 0) {
        const r = (scene.radiusMeters || 240) + extraMeters;
        const dLat = r / 111320.0;
        const dLon = r / (111320.0 * Math.cos((scene.centerLat * Math.PI) / 180.0));
        return L.latLngBounds(
            [scene.centerLat - dLat, scene.centerLon - dLon],
            [scene.centerLat + dLat, scene.centerLon + dLon]
        );
    }

    function activateScene(scene) {
        if (!scene) return;
        activeScene = scene;
        followingVehicleId = null;

        const panBounds = sceneBounds(scene, scene.borderMeters || 70);
        map.setMaxBounds(null);
        map.setMinZoom(scene.minZoom || 18);
        map.setMaxZoom(scene.maxZoom || 20);
        map.setView([scene.centerLat, scene.centerLon], scene.zoom || 19, { animate: false });
        map.setMaxBounds(panBounds);

        document.querySelectorAll(".scene-btn").forEach((b) => {
            b.classList.toggle("active", b.getAttribute("data-scene") === scene.id);
        });

        const pill = document.getElementById("scene-title-pill");
        if (pill) pill.textContent = scene.name;

        // Highlight schematic node/segment
        document.querySelectorAll("#corridor-schematic circle").forEach((c) => {
            c.setAttribute("fill", "#64748b");
            c.setAttribute("stroke", "none");
        });
        document.querySelectorAll("#corridor-schematic rect").forEach((r) => {
            r.setAttribute("fill", "transparent");
        });
        const nodeEl = document.getElementById(`schem-node-${scene.id}`);
        if (nodeEl) {
            nodeEl.setAttribute("fill", "#38bdf8");
            nodeEl.setAttribute("stroke", "#f8fafc");
            nodeEl.setAttribute("stroke-width", "1.5");
        }
        const segEl = document.getElementById(`schem-seg-${scene.id}`);
        if (segEl) {
            segEl.setAttribute("fill", "#38bdf8");
        }

        if (!geoJsonCache.has(scene.id)) {
            fetch(`/api/scenes/${scene.id}/geojson`)
                .then((res) => res.json())
                .then((gj) => {
                    geoJsonCache.set(scene.id, gj);
                })
                .catch(() => {});
        }
    }

    let baseCacheCanvas = null;
    let baseCacheKey = "";

    function drawOfflineVectorBase(width, height, mPerPx, dpr) {
        if (satelliteRef || activeBaseKey !== "vector") return;

        const gj = activeScene ? geoJsonCache.get(activeScene.id) : null;
        const center = map.getCenter();
        const key = `${activeScene?.id || ""}|${map.getZoom()}|${center.lat.toFixed(6)}|${center.lng.toFixed(6)}|${width}|${height}|${dpr}|${gj ? gj.features?.length : 0}`;

        if (!baseCacheCanvas) {
            baseCacheCanvas = document.createElement("canvas");
        }
        if (baseCacheKey !== key) {
            baseCacheCanvas.width = Math.floor(width * dpr);
            baseCacheCanvas.height = Math.floor(height * dpr);
            const bctx = baseCacheCanvas.getContext("2d");
            bctx.setTransform(dpr, 0, 0, dpr, 0, 0);

            // Calm muted ground
            bctx.fillStyle = "#e4e6e8";
            bctx.fillRect(0, 0, width, height);

            if (gj && gj.features) {
                const byCategory = {
                    park: [],
                    water: [],
                    building: [],
                    footway: [],
                    other_road: []
                };
                for (const f of gj.features) {
                    const cat = f.properties?.category;
                    if (byCategory[cat]) byCategory[cat].push(f);
                }

                const traceRing = (coords, dx = 0, dy = 0) => {
                    bctx.beginPath();
                    coords.forEach((c, idx) => {
                        const pt = latLonToPoint(c[1], c[0]);
                        if (idx === 0) bctx.moveTo(pt.x + dx, pt.y + dy);
                        else bctx.lineTo(pt.x + dx, pt.y + dy);
                    });
                };

                // 1. Parks
                bctx.fillStyle = "#cfe1cf";
                bctx.strokeStyle = "#b4ccb4";
                bctx.lineWidth = 1;
                for (const f of byCategory.park) {
                    if (f.geometry.type !== "Polygon") continue;
                    traceRing(f.geometry.coordinates[0]);
                    bctx.closePath();
                    bctx.fill();
                    bctx.stroke();
                }

                // 2. Water
                bctx.fillStyle = "#bfd6e8";
                bctx.strokeStyle = "#9abdd8";
                bctx.lineWidth = Math.max(1.5, 2.5 / mPerPx);
                for (const f of byCategory.water) {
                    if (f.geometry.type === "Polygon") {
                        traceRing(f.geometry.coordinates[0]);
                        bctx.closePath();
                        bctx.fill();
                        bctx.stroke();
                    } else if (f.geometry.type === "LineString") {
                        traceRing(f.geometry.coordinates);
                        bctx.stroke();
                    }
                }

                // 3. Buildings with subtle offset drop shadow (fast, no shadowBlur)
                bctx.fillStyle = "rgba(15, 23, 42, 0.14)";
                for (const f of byCategory.building) {
                    if (f.geometry.type !== "Polygon") continue;
                    traceRing(f.geometry.coordinates[0], 2, 2);
                    bctx.closePath();
                    bctx.fill();
                }
                bctx.fillStyle = "#d5d1c8";
                bctx.strokeStyle = "#beb9ae";
                bctx.lineWidth = 0.8;
                for (const f of byCategory.building) {
                    if (f.geometry.type !== "Polygon") continue;
                    traceRing(f.geometry.coordinates[0]);
                    bctx.closePath();
                    bctx.fill();
                    bctx.stroke();
                }

                // 4. Footways / sidewalks
                bctx.strokeStyle = "#cbd5e1";
                bctx.lineWidth = Math.max(1, 1.5 / mPerPx);
                bctx.lineCap = "round";
                for (const f of byCategory.footway) {
                    if (f.geometry.type !== "LineString") continue;
                    traceRing(f.geometry.coordinates);
                    bctx.stroke();
                }

                // 5. Other non-simulated roads (plain asphalt, no markings)
                bctx.strokeStyle = "#9ca3af";
                bctx.lineCap = "round";
                bctx.lineJoin = "round";
                for (const f of byCategory.other_road) {
                    if (f.geometry.type !== "LineString") continue;
                    const lanes = parseInt(f.properties?.lanes || "2", 10) || 2;
                    bctx.lineWidth = Math.max(2.5, Math.min(4, lanes) * (2.6 / mPerPx));
                    traceRing(f.geometry.coordinates);
                    bctx.stroke();
                }
            }
            baseCacheKey = key;
        }

        ctx.drawImage(baseCacheCanvas, 0, 0, width, height);
    }

    function drawElevatedStructures(mPerPx) {
        if (satelliteRef || activeBaseKey !== "vector") return;
        const gj = activeScene ? geoJsonCache.get(activeScene.id) : null;
        if (!gj || !gj.features) return;

        const traceLine = (coords) => {
            ctx.beginPath();
            coords.forEach((c, idx) => {
                const pt = latLonToPoint(c[1], c[0]);
                if (idx === 0) ctx.moveTo(pt.x, pt.y);
                else ctx.lineTo(pt.x, pt.y);
            });
        };

        // Bridges / flyovers (layer > 0) as raised grey structures with soft offset shadow
        const bridges = gj.features.filter((f) => f.properties?.category === "bridge_flyover" && f.geometry.type === "LineString");
        if (bridges.length > 0) {
            ctx.save();
            ctx.lineCap = "butt";
            ctx.lineJoin = "round";
            ctx.strokeStyle = "rgba(15, 23, 42, 0.24)";
            ctx.lineWidth = Math.max(7, 9.5 / mPerPx);
            for (const f of bridges) {
                traceLine(f.geometry.coordinates);
                ctx.stroke();
            }
            ctx.strokeStyle = "rgba(100, 116, 139, 0.78)";
            for (const f of bridges) {
                ctx.lineWidth = Math.max(5, 7.5 / mPerPx);
                traceLine(f.geometry.coordinates);
                ctx.stroke();
            }
            ctx.strokeStyle = "rgba(203, 213, 225, 0.75)";
            ctx.lineWidth = 1;
            for (const f of bridges) {
                traceLine(f.geometry.coordinates);
                ctx.stroke();
            }
            ctx.restore();
        }

        // Metro viaduct / railway lines
        const rails = gj.features.filter((f) => f.properties?.category === "railway_metro" && f.geometry.type === "LineString");
        if (rails.length > 0) {
            ctx.save();
            ctx.lineCap = "butt";
            ctx.lineJoin = "round";
            ctx.strokeStyle = "rgba(15, 23, 42, 0.26)";
            ctx.lineWidth = Math.max(8, 11.5 / mPerPx);
            for (const f of rails) {
                traceLine(f.geometry.coordinates);
                ctx.stroke();
            }
            ctx.strokeStyle = "rgba(148, 163, 184, 0.82)";
            ctx.lineWidth = Math.max(6, 9.0 / mPerPx);
            for (const f of rails) {
                traceLine(f.geometry.coordinates);
                ctx.stroke();
            }
            ctx.strokeStyle = "rgba(71, 85, 105, 0.85)";
            ctx.lineWidth = Math.max(1.2, 1.5 / mPerPx);
            ctx.setLineDash([4, 4]);
            for (const f of rails) {
                traceLine(f.geometry.coordinates);
                ctx.stroke();
            }
            ctx.restore();
        }
    }

    function drawSceneBorderFade(width, height) {
        if (!activeScene) return;
        const b = sceneBounds(activeScene, 0);
        const nw = map.latLngToContainerPoint(b.getNorthWest());
        const se = map.latLngToContainerPoint(b.getSouthEast());

        ctx.save();
        ctx.fillStyle = "rgba(15, 23, 42, 0.48)";
        ctx.beginPath();
        ctx.rect(0, 0, width, height);
        ctx.rect(nw.x, nw.y, se.x - nw.x, se.y - nw.y);
        ctx.fill("evenodd");

        ctx.strokeStyle = "rgba(148, 163, 184, 0.45)";
        ctx.lineWidth = 1.5;
        ctx.strokeRect(nw.x, nw.y, se.x - nw.x, se.y - nw.y);
        ctx.restore();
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

    function roadTouchesScene(road, nodeById) {
        if (!activeScene) return true;
        if (road.shapePoints && road.shapePoints.length > 0) {
            return road.shapePoints.some((pt) => isInsideScene(pt.lat, pt.lon, 160));
        }
        const fromNode = nodeById.get(road.fromNodeId);
        const toNode = nodeById.get(road.toNodeId);
        return (fromNode && isInsideScene(fromNode.lat, fromNode.lon, 160))
            || (toNode && isInsideScene(toNode.lat, toNode.lon, 160));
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
        const lanePx = Math.max(2.5, 3.0 / mPerPx);
        const shoulderPx = Math.max(0.8, 0.55 / mPerPx);
        const sidewalkPx = Math.max(2.0, 2.0 / mPerPx);

        const queuedByRoad = new Map();
        if (showCongestion && simState && simState.vehicles) {
            for (const v of simState.vehicles) {
                if (v.state === "WAITING") {
                    queuedByRoad.set(v.roadId, (queuedByRoad.get(v.roadId) || 0) + 1);
                }
            }
        }

        const visibleRoads = roads.filter((r) => roadTouchesScene(r, nodeById));

        // Pass 1: Sidewalk & curb base
        for (const road of visibleRoads) {
            const pts = getRoadScreenPoints(road, nodeById);
            if (pts.length < 2) continue;
            const roadWidth = road.lanes * lanePx + shoulderPx * 2;
            ctx.save();
            ctx.lineCap = "round";
            ctx.lineJoin = "round";
            ctx.strokeStyle = "#cbd5e1";
            ctx.lineWidth = roadWidth + sidewalkPx * 2;
            strokePolylineOffset(pts, 0);
            ctx.strokeStyle = "#64748b";
            ctx.lineWidth = roadWidth + 2;
            strokePolylineOffset(pts, 0);
            ctx.restore();
        }

        // Pass 2: Asphalt deck with subtle noise texture
        for (const road of visibleRoads) {
            const pts = getRoadScreenPoints(road, nodeById);
            if (pts.length < 2) continue;
            const roadWidth = road.lanes * lanePx + shoulderPx * 2;
            ctx.save();
            ctx.lineCap = "round";
            ctx.lineJoin = "round";
            ctx.strokeStyle = asphaltPattern || "#374151";
            ctx.lineWidth = roadWidth;
            strokePolylineOffset(pts, 0);
            ctx.restore();
        }

        // Pass 3: Markings (edge lines, lane dividers, median/center, congestion curb strip)
        for (const road of visibleRoads) {
            const pts = getRoadScreenPoints(road, nodeById);
            if (pts.length < 2) continue;

            const innerWidth = road.lanes * lanePx;
            const queueCount = queuedByRoad.get(road.id) || 0;

            if (showLaneOverlay) {
                ctx.save();
                ctx.lineCap = "butt";
                ctx.lineJoin = "round";

                // Solid edge lines
                ctx.strokeStyle = road.assumed ? "rgba(245, 158, 11, 0.75)" : "rgba(248, 250, 252, 0.72)";
                ctx.lineWidth = Math.max(1.0, lanePx * 0.08);
                ctx.setLineDash(road.assumed ? [6, 5] : []);
                strokePolylineOffset(pts, -innerWidth / 2);
                strokePolylineOffset(pts, innerWidth / 2);

                // Median / centre divider on inner edge of divided carriageways
                if (road.id.includes("_MAIN_") || road.id.includes("_CROSS_")) {
                    ctx.strokeStyle = "rgba(251, 191, 36, 0.72)";
                    ctx.lineWidth = Math.max(1.0, lanePx * 0.09);
                    ctx.setLineDash([]);
                    strokePolylineOffset(pts, -innerWidth / 2 - shoulderPx * 0.5);
                }

                // White dashed lane dividers between same-direction lanes
                if (road.lanes > 1) {
                    ctx.strokeStyle = "rgba(248, 250, 252, 0.72)";
                    ctx.lineWidth = Math.max(0.9, lanePx * 0.07);
                    const dashPx = Math.max(4, 3.0 / mPerPx);
                    const gapPx = Math.max(5, 4.5 / mPerPx);
                    ctx.setLineDash([dashPx, gapPx]);
                    for (let l = 1; l < road.lanes; l++) {
                        const shift = (l - road.lanes / 2.0) * lanePx;
                        strokePolylineOffset(pts, shift);
                    }
                }
                ctx.restore();
            }

            // Thin curb congestion strip + queue label (when toggle is on)
            if (showCongestion) {
                const stripColor = queueCount >= 7 ? "#ef4444" : (queueCount >= 3 ? "#f59e0b" : "#22c55e");
                ctx.save();
                ctx.strokeStyle = stripColor;
                ctx.lineWidth = Math.max(2.0, lanePx * 0.22);
                ctx.lineCap = "round";
                strokePolylineOffset(pts, innerWidth / 2 + shoulderPx * 0.8);
                if (queueCount > 0) {
                    const mid = pts[Math.floor(pts.length * 0.75)];
                    ctx.font = "700 9.5px Inter, system-ui, sans-serif";
                    const label = `Q:${queueCount}`;
                    const tw = ctx.measureText(label).width + 8;
                    ctx.fillStyle = "rgba(15, 23, 42, 0.85)";
                    ctx.beginPath();
                    ctx.roundRect(mid.x - tw / 2, mid.y - 8, tw, 15, 3);
                    ctx.fill();
                    ctx.fillStyle = stripColor;
                    ctx.textAlign = "center";
                    ctx.textBaseline = "middle";
                    ctx.fillText(label, mid.x, mid.y - 0.5);
                }
                ctx.restore();
            }
        }
    }

    function drawSignalHead(x, y, phase, showTimer) {
        ctx.save();
        // Pole
        ctx.strokeStyle = "#1e293b";
        ctx.lineWidth = 2.2;
        ctx.beginPath();
        ctx.moveTo(x, y + 6);
        ctx.lineTo(x, y - 10);
        ctx.stroke();

        // 3-light housing
        ctx.fillStyle = "#0f172a";
        ctx.strokeStyle = "#475569";
        ctx.lineWidth = 0.8;
        ctx.beginPath();
        ctx.roundRect(x - 4, y - 22, 8, 18, 2);
        ctx.fill();
        ctx.stroke();

        const lights = [
            { key: "RED", cy: y - 18, on: "#ef4444", off: "#450a0a" },
            { key: "YELLOW", cy: y - 13, on: "#facc15", off: "#422006" },
            { key: "GREEN", cy: y - 8, on: "#22c55e", off: "#052e16" }
        ];
        for (const l of lights) {
            const active = phase === l.key;
            if (active) {
                ctx.fillStyle = l.on + "44";
                ctx.beginPath();
                ctx.arc(x, l.cy, 4.2, 0, Math.PI * 2);
                ctx.fill();
            }
            ctx.fillStyle = active ? l.on : l.off;
            ctx.beginPath();
            ctx.arc(x, l.cy, 2.0, 0, Math.PI * 2);
            ctx.fill();
        }

        if (showTimer) {
            const c = phase === "GREEN" ? "#22c55e" : (phase === "YELLOW" ? "#facc15" : "#ef4444");
            ctx.font = "700 9px system-ui, sans-serif";
            ctx.fillStyle = c;
            ctx.textAlign = "center";
            ctx.fillText(phase[0], x, y - 26);
        }
        ctx.restore();
    }

    function drawIntersections(intersections, nodeById, roadById, mPerPx) {
        const signalByIntersection = new Map();
        if (simState && simState.signals) {
            for (const sig of simState.signals) {
                signalByIntersection.set(sig.intersectionId, sig);
            }
        }

        const lanePx = Math.max(2.5, 3.0 / mPerPx);
        const zebraLen = Math.max(5, 3.6 / mPerPx);

        for (const intersection of intersections) {
            const node = nodeById.get(intersection.nodeId);
            if (!node || !isInsideScene(node.lat, node.lon, 140)) continue;

            const centerPt = latLonToPoint(node.lat, node.lon);

            // Karwan Bazar roundabout island (SAARC Sonargaon Circle)
            if (intersection.id === "I_KARWAN_BAZAR") {
                const islandR = Math.max(10, 14.0 / mPerPx);
                ctx.save();
                ctx.fillStyle = "#64748b";
                ctx.beginPath();
                ctx.arc(centerPt.x, centerPt.y, islandR + 2.5, 0, Math.PI * 2);
                ctx.fill();
                ctx.fillStyle = "#9db89d";
                ctx.beginPath();
                ctx.arc(centerPt.x, centerPt.y, islandR, 0, Math.PI * 2);
                ctx.fill();
                ctx.fillStyle = "#93c5fd";
                ctx.beginPath();
                ctx.arc(centerPt.x, centerPt.y, islandR * 0.42, 0, Math.PI * 2);
                ctx.fill();
                ctx.restore();
            }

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

                // Solid stop line
                ctx.strokeStyle = "rgba(248, 250, 252, 0.92)";
                ctx.lineWidth = Math.max(1.8, lanePx * 0.16);
                ctx.beginPath();
                ctx.moveTo(0, -roadWidth / 2);
                ctx.lineTo(0, roadWidth / 2);
                ctx.stroke();

                // Zebra crossing
                ctx.fillStyle = "rgba(248, 250, 252, 0.72)";
                const stripePitch = Math.max(3.0, lanePx * 0.42);
                for (let y = -roadWidth / 2 + 1; y < roadWidth / 2 - 1; y += stripePitch) {
                    ctx.fillRect(3.5, y, zebraLen, stripePitch * 0.52);
                }
                ctx.restore();

                // 3-light signal head on upright pole at curb
                const nx = -uy;
                const ny = ux;
                const headX = sx + nx * (roadWidth / 2 + 7);
                const headY = sy + ny * (roadWidth / 2 + 7);
                const phase = phases[roadId] || "RED";
                drawSignalHead(headX, headY, phase, showTimers);
            }

            // Junction label
            const label = intersection.name || intersection.id;
            ctx.save();
            ctx.font = "600 11.5px Inter, system-ui, sans-serif";
            ctx.textAlign = "left";
            ctx.textBaseline = "middle";
            const lx = centerPt.x + 14;
            const ly = centerPt.y - 16;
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

        // Soft vehicle shadow
        ctx.fillStyle = "rgba(15, 23, 42, 0.34)";
        ctx.beginPath();
        ctx.roundRect(-len / 2 + 1.5, -wid / 2 + 1.5, len, wid, 2.2);
        ctx.fill();

        if (v.type === "BUS") {
            const liv = BUS_LIVERIES[hashIndex(v.id, BUS_LIVERIES.length)];
            const grad = ctx.createLinearGradient(0, -wid / 2, 0, wid / 2);
            grad.addColorStop(0, liv.body);
            grad.addColorStop(0.5, "#f1f5f9");
            grad.addColorStop(1, liv.body);
            ctx.fillStyle = grad;
            ctx.beginPath();
            ctx.roundRect(-len / 2, -wid / 2, len, wid, 2.5);
            ctx.fill();

            // Dhaka side/roof stripe
            ctx.fillStyle = liv.stripe;
            ctx.fillRect(-len * 0.44, -wid * 0.44, len * 0.80, wid * 0.14);
            ctx.fillRect(-len * 0.44, wid * 0.30, len * 0.80, wid * 0.14);

            // AC / roof panels
            ctx.fillStyle = "rgba(100, 116, 139, 0.45)";
            ctx.fillRect(-len * 0.25, -wid * 0.22, len * 0.18, wid * 0.44);
            ctx.fillRect(len * 0.02, -wid * 0.22, len * 0.18, wid * 0.44);

            // Front windshield
            ctx.fillStyle = "#0f172a";
            ctx.fillRect(len * 0.34, -wid * 0.38, len * 0.12, wid * 0.76);
        } else if (v.type === "CAR") {
            const color = CAR_PALETTE[hashIndex(v.id, CAR_PALETTE.length)];
            const grad = ctx.createLinearGradient(-len / 2, 0, len / 2, 0);
            grad.addColorStop(0, color);
            grad.addColorStop(0.5, color);
            grad.addColorStop(1, color);
            ctx.fillStyle = grad;
            ctx.beginPath();
            ctx.roundRect(-len / 2, -wid / 2, len, wid, 2.8);
            ctx.fill();

            // Side mirrors
            ctx.fillStyle = color;
            ctx.fillRect(len * 0.12, -wid / 2 - 1.1, len * 0.07, 1.2);
            ctx.fillRect(len * 0.12, wid / 2 - 0.1, len * 0.07, 1.2);

            // Windshield & rear window
            ctx.fillStyle = "#0f172a";
            ctx.fillRect(len * 0.08, -wid * 0.36, len * 0.16, wid * 0.72);
            ctx.fillRect(-len * 0.30, -wid * 0.34, len * 0.12, wid * 0.68);

            // Roof highlight
            ctx.fillStyle = "rgba(255, 255, 255, 0.24)";
            ctx.fillRect(-len * 0.15, -wid * 0.28, len * 0.22, wid * 0.56);
        } else if (v.type === "CNG") {
            // Green body + dark roof
            ctx.fillStyle = "#2f6f4e";
            ctx.beginPath();
            ctx.roundRect(-len / 2, -wid / 2, len, wid, 3.0);
            ctx.fill();
            ctx.fillStyle = "#1e293b";
            ctx.beginPath();
            ctx.roundRect(-len * 0.40, -wid * 0.38, len * 0.58, wid * 0.76, 1.8);
            ctx.fill();
            ctx.fillStyle = "#0f172a";
            ctx.fillRect(len * 0.20, -wid * 0.30, len * 0.14, wid * 0.60);
        } else if (v.type === "RICKSHAW") {
            const hood = RICKSHAW_HOODS[hashIndex(v.id, RICKSHAW_HOODS.length)];
            // Frame & hood
            ctx.fillStyle = "#334155";
            ctx.fillRect(-len * 0.10, -wid * 0.20, len * 0.55, wid * 0.40);
            ctx.fillStyle = hood;
            ctx.beginPath();
            ctx.roundRect(-len / 2, -wid / 2, len * 0.58, wid, 2.0);
            ctx.fill();
            // Rider torso & head
            ctx.fillStyle = "#94a3b8";
            ctx.beginPath();
            ctx.arc(len * 0.22, 0, Math.max(1.6, wid * 0.32), 0, Math.PI * 2);
            ctx.fill();
        } else if (v.type === "MOTORBIKE") {
            const helmet = HELMET_PALETTE[hashIndex(v.id, HELMET_PALETTE.length)];
            ctx.fillStyle = "#1e293b";
            ctx.beginPath();
            ctx.roundRect(-len / 2, -wid / 2, len, wid, 1.4);
            ctx.fill();
            // Rider & helmet
            ctx.fillStyle = "#475569";
            ctx.fillRect(-len * 0.18, -wid * 0.42, len * 0.28, wid * 0.84);
            ctx.fillStyle = helmet;
            ctx.beginPath();
            ctx.arc(len * 0.06, 0, Math.max(1.5, wid * 0.46), 0, Math.PI * 2);
            ctx.fill();
        } else if (v.type === "AMBULANCE") {
            ctx.fillStyle = "#f8fafc";
            ctx.beginPath();
            ctx.roundRect(-len / 2, -wid / 2, len, wid, 2.2);
            ctx.fill();
            // Red cross
            ctx.fillStyle = "#dc2626";
            ctx.fillRect(-len * 0.16, -wid * 0.12, len * 0.26, wid * 0.24);
            ctx.fillRect(-len * 0.07, -wid * 0.32, len * 0.08, wid * 0.64);
            // Flashing red/blue lightbar
            const flashRed = Math.floor(Date.now() / 180) % 2 === 0;
            ctx.fillStyle = flashRed ? "#ef4444" : "#3b82f6";
            ctx.shadowColor = ctx.fillStyle;
            ctx.shadowBlur = 9;
            ctx.beginPath();
            ctx.arc(len * 0.20, 0, Math.max(2.0, wid * 0.32), 0, Math.PI * 2);
            ctx.fill();
            ctx.shadowBlur = 0;
        }

        // Headlights
        ctx.fillStyle = "rgba(254, 240, 138, 0.88)";
        ctx.fillRect(len / 2 - 1, -wid * 0.36, 1.3, wid * 0.22);
        ctx.fillRect(len / 2 - 1, wid * 0.14, 1.3, wid * 0.22);

        // Brake lights (glow when braking)
        if (v.braking) {
            ctx.fillStyle = "rgba(239, 68, 68, 0.45)";
            ctx.fillRect(-len / 2 - 1.4, -wid * 0.44, 2.4, wid * 0.34);
            ctx.fillRect(-len / 2 - 1.4, wid * 0.10, 2.4, wid * 0.34);
            ctx.fillStyle = "#ef4444";
            ctx.fillRect(-len / 2 - 0.6, -wid * 0.38, 1.5, wid * 0.24);
            ctx.fillRect(-len / 2 - 0.6, wid * 0.14, 1.5, wid * 0.24);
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
        let inSceneCount = 0;
        let speedSum = 0;

        for (const item of interpVehicles.values()) {
            const t = Math.min(1.0, (now - item.lastUpdateMs) / INTERP_DURATION_MS);
            const lat = item.prevLat + (item.targetLat - item.prevLat) * t;
            const lon = item.prevLon + (item.targetLon - item.prevLon) * t;
            if (!isInsideScene(lat, lon, 20)) continue;

            inSceneCount++;
            speedSum += Number(item.speedKmh || 0);

            const heading = lerpAngle(item.prevHeading, item.targetHeading, t);
            const lenPx = Math.max(5.0, (item.length || 4.0) / mPerPx);
            const widPx = Math.max(2.6, (item.width || 1.8) / mPerPx);

            drawDetailedVehicle({ ...item, lat, lon, heading }, lenPx, widPx);

            if (item.id === followingVehicleId) {
                map.panTo([lat, lon], { animate: false });
            }
        }

        const scVeh = document.getElementById("sc-veh");
        const scSpd = document.getElementById("sc-spd");
        const scQ = document.getElementById("sc-q");
        if (scVeh) scVeh.textContent = String(inSceneCount);
        if (scSpd) scSpd.textContent = `${inSceneCount > 0 ? (speedSum / inSceneCount).toFixed(1) : "0.0"} km/h`;
        if (scQ && activeScene && simState?.metrics?.queueLengthByIntersection) {
            const qMap = simState.metrics.queueLengthByIntersection;
            const jNameMap = {
                I_FARMGATE: "Farmgate",
                I_KARWAN_BAZAR: "Karwan Bazar",
                I_BANGLA_MOTOR: "Bangla Motor",
                I_SHAHBAG: "Shahbag"
            };
            const qVal = qMap[activeScene.junctionId] ?? qMap[jNameMap[activeScene.junctionId]] ?? qMap[activeScene.name] ?? 0;
            scQ.textContent = String(qVal);
        }
    }

    function drawLegend(mPerPx, height) {
        const boxX = 12;
        const boxW = 248;
        const boxH = 126;
        const boxY = Math.max(12, height - boxH - 18);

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

        const sprites = [
            ["Bus", "#991b1b", 14, 7],
            ["Car", "#4b5563", 10, 5],
            ["CNG", "#2f6f4e", 8, 5],
            ["Rickshaw", "#b45309", 7, 5],
            ["Moto", "#334155", 6, 3],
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
                ctx.fillStyle = "#dc2626";
                ctx.fillRect(sx + 4, sy - h / 2, 3, h);
            }
            ctx.fillStyle = "#e2e8f0";
            ctx.fillText(label, sx + w + 5, sy);
        });

        ctx.fillStyle = "#22c55e";
        ctx.beginPath();
        ctx.arc(boxX + 16, boxY + 60, 3.5, 0, Math.PI * 2);
        ctx.fill();
        ctx.fillStyle = "#cbd5e1";
        ctx.fillText("3-light signal heads & lane markings", boxX + 26, boxY + 60);

        const targetMeters = [10, 25, 50, 100, 200].find((m) => m / mPerPx >= 45 && m / mPerPx <= 120) || 25;
        const barPx = targetMeters / mPerPx;
        const barY = boxY + 96;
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
        ctx.moveTo(naX, boxY + 108);
        ctx.lineTo(naX, boxY + 86);
        ctx.lineTo(naX - 4, boxY + 92);
        ctx.moveTo(naX, boxY + 86);
        ctx.lineTo(naX + 4, boxY + 92);
        ctx.stroke();
        ctx.textAlign = "center";
        ctx.fillText("N", naX, boxY + 78);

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
            if (!isInsideScene(v.targetLat, v.targetLon, 20)) continue;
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
        const dpr = Math.max(2, window.devicePixelRatio || 1);
        const width = canvas.clientWidth;
        const height = canvas.clientHeight;
        if (canvas.width !== Math.floor(width * dpr) || canvas.height !== Math.floor(height * dpr)) {
            canvas.width = Math.floor(width * dpr);
            canvas.height = Math.floor(height * dpr);
        }
        ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
        ctx.clearRect(0, 0, width, height);

        const mPerPx = metersPerPixel();
        drawOfflineVectorBase(width, height, mPerPx, dpr);

        if (networkData) {
            const nodes = networkData.nodes || [];
            const roads = networkData.roads || [];
            const intersections = networkData.intersections || [];
            const nodeById = new Map(nodes.map((n) => [n.id, n]));
            const roadById = new Map(roads.map((r) => [r.id, r]));

            drawRoads(roads, nodeById, mPerPx);
            drawIntersections(intersections, nodeById, roadById, mPerPx);
            drawElevatedStructures(mPerPx);
            drawVehicles(mPerPx);
            drawSceneBorderFade(width, height);
            drawLegend(mPerPx, height);
        }
        requestAnimationFrame(renderLoop);
    }

    requestAnimationFrame(renderLoop);

    document.querySelectorAll(".base-btn").forEach((btn) => {
        btn.addEventListener("click", () => {
            const key = btn.getAttribute("data-base");
            if (!key) return;
            activeBaseKey = key;
            applyBaseLayer();
        });
    });

    document.getElementById("chk-satellite")?.addEventListener("change", (e) => {
        satelliteRef = e.target.checked;
        applyBaseLayer();
    });

    document.querySelectorAll(".scene-btn").forEach((btn) => {
        btn.addEventListener("click", () => {
            const id = btn.getAttribute("data-scene");
            const scene = scenesList.find((s) => s.id === id);
            if (scene) activateScene(scene);
        });
    });

    document.getElementById("chk-lanes")?.addEventListener("change", (e) => { showLaneOverlay = e.target.checked; });
    document.getElementById("chk-congestion")?.addEventListener("change", (e) => { showCongestion = e.target.checked; });
    document.getElementById("chk-timers")?.addEventListener("change", (e) => { showTimers = e.target.checked; });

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

    applyBaseLayer();

    fetch("/api/scenes")
        .then((res) => res.json())
        .then((cfg) => {
            scenesList = cfg.scenes || [];
            const match = scenesList.find((s) => s.id === requestedScene) || scenesList[0];
            if (match) activateScene(match);
        })
        .catch(() => {});

    fetch("/api/network")
        .then((res) => res.json())
        .then((data) => {
            networkData = data;
        });

    fetch("/api/sim/state")
        .then((res) => res.json())
        .then(applyState);

    const wsProtocol = window.location.protocol === "https:" ? "wss:" : "ws:";
    const ws = new WebSocket(`${wsProtocol}//${window.location.host}/ws/simulation`);
    ws.onmessage = (event) => applyState(JSON.parse(event.data));
})();
