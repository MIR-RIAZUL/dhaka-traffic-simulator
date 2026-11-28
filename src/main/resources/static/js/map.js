(() => {
    const canvas = document.getElementById("map");
    if (!canvas) {
        return;
    }
    const ctx = canvas.getContext("2d");

    const PADDING_PX = 64;
    const BASE_LANE_WIDTH_METERS = 3.5;
    const MIN_LANE_WIDTH_PX = 3.5;
    const MAX_LANE_WIDTH_PX = 9;
    const INTERSECTION_RADIUS_PX = 10;

    let networkData = null;
    let loadError = null;

    function computeViewport(nodes, width, height) {
        let minX = Infinity;
        let maxX = -Infinity;
        let minY = Infinity;
        let maxY = -Infinity;

        for (const node of nodes) {
            if (node.x < minX) minX = node.x;
            if (node.x > maxX) maxX = node.x;
            if (node.y < minY) minY = node.y;
            if (node.y > maxY) maxY = node.y;
        }

        const spanX = Math.max(maxX - minX, 1);
        const spanY = Math.max(maxY - minY, 1);
        const usableWidth = Math.max(width - PADDING_PX * 2, 1);
        const usableHeight = Math.max(height - PADDING_PX * 2, 1);
        const scale = Math.min(usableWidth / spanX, usableHeight / spanY);

        const drawnWidth = spanX * scale;
        const drawnHeight = spanY * scale;
        const offsetX = (width - drawnWidth) / 2 - minX * scale;
        const offsetY = (height - drawnHeight) / 2 - minY * scale;

        return {
            scale,
            toCanvasX: (x) => x * scale + offsetX,
            toCanvasY: (y) => y * scale + offsetY
        };
    }

    function buildDirectedPairSet(roads) {
        const pairs = new Set();
        for (const road of roads) {
            pairs.add(`${road.fromNodeId}->${road.toNodeId}`);
        }
        return pairs;
    }

    function drawRoads(roads, nodeById, viewport) {
        const pairs = buildDirectedPairSet(roads);
        const lanePx = Math.max(
            MIN_LANE_WIDTH_PX,
            Math.min(MAX_LANE_WIDTH_PX, viewport.scale * BASE_LANE_WIDTH_METERS)
        );

        ctx.lineCap = "butt";
        ctx.strokeStyle = "#6b7280";

        for (const road of roads) {
            const fromNode = nodeById.get(road.fromNodeId);
            const toNode = nodeById.get(road.toNodeId);
            if (!fromNode || !toNode) {
                continue;
            }

            const x1 = viewport.toCanvasX(fromNode.x);
            const y1 = viewport.toCanvasY(fromNode.y);
            const x2 = viewport.toCanvasX(toNode.x);
            const y2 = viewport.toCanvasY(toNode.y);

            const dx = x2 - x1;
            const dy = y2 - y1;
            const len = Math.hypot(dx, dy);
            if (len === 0) {
                continue;
            }

            const roadWidth = road.lanes * lanePx;
            const hasOpposite = road.oneWay && pairs.has(`${road.toNodeId}->${road.fromNodeId}`);
            // Offset dual one-way carriageways perpendicular to travel direction (left-hand drive in canvas y-down space).
            const offsetPx = hasOpposite ? roadWidth * 0.62 : 0;
            const nx = (dy / len) * offsetPx;
            const ny = (-dx / len) * offsetPx;

            ctx.lineWidth = roadWidth;
            ctx.beginPath();
            ctx.moveTo(x1 + nx, y1 + ny);
            ctx.lineTo(x2 + nx, y2 + ny);
            ctx.stroke();
        }
    }

    function drawIntersections(intersections, nodeById, viewport) {
        ctx.font = "600 13px system-ui, -apple-system, Segoe UI, Roboto, sans-serif";
        ctx.textAlign = "left";
        ctx.textBaseline = "bottom";

        for (const intersection of intersections) {
            const node = nodeById.get(intersection.nodeId);
            if (!node) {
                continue;
            }

            const cx = viewport.toCanvasX(node.x);
            const cy = viewport.toCanvasY(node.y);
            const isSignalized = Boolean(intersection.hasSignal);

            ctx.beginPath();
            ctx.arc(cx, cy, INTERSECTION_RADIUS_PX, 0, Math.PI * 2);
            ctx.fillStyle = isSignalized ? "#f59e0b" : "#60a5fa";
            ctx.fill();
            ctx.lineWidth = 2;
            ctx.strokeStyle = "#111827";
            ctx.stroke();

            const label = intersection.name || intersection.id;
            const labelX = cx + INTERSECTION_RADIUS_PX + 5;
            const labelY = cy - INTERSECTION_RADIUS_PX - 2;

            ctx.lineWidth = 4;
            ctx.strokeStyle = "#1f2937";
            ctx.strokeText(label, labelX, labelY);
            ctx.fillStyle = "#f9fafb";
            ctx.fillText(label, labelX, labelY);
        }
    }

    function drawMessage(message, color) {
        ctx.font = "500 14px system-ui, -apple-system, Segoe UI, Roboto, sans-serif";
        ctx.fillStyle = color;
        ctx.textAlign = "center";
        ctx.textBaseline = "middle";
        ctx.fillText(message, canvas.clientWidth / 2, canvas.clientHeight / 2);
    }

    function render() {
        const dpr = window.devicePixelRatio || 1;
        const width = canvas.clientWidth;
        const height = canvas.clientHeight;

        canvas.width = Math.floor(width * dpr);
        canvas.height = Math.floor(height * dpr);
        ctx.setTransform(dpr, 0, 0, dpr, 0, 0);

        ctx.fillStyle = "#1f2937";
        ctx.fillRect(0, 0, width, height);

        if (loadError) {
            drawMessage(`Failed to load road network: ${loadError}`, "#f87171");
            return;
        }
        if (!networkData) {
            drawMessage("Loading road network...", "#9ca3af");
            return;
        }

        const nodes = networkData.nodes || [];
        const roads = networkData.roads || [];
        const intersections = networkData.intersections || [];
        if (nodes.length === 0) {
            drawMessage("Road network is empty.", "#9ca3af");
            return;
        }

        const nodeById = new Map(nodes.map((node) => [node.id, node]));
        const viewport = computeViewport(nodes, width, height);

        drawRoads(roads, nodeById, viewport);
        drawIntersections(intersections, nodeById, viewport);
    }

    window.addEventListener("resize", render);
    render();

    fetch("/api/network")
        .then((response) => {
            if (!response.ok) {
                throw new Error(`HTTP ${response.status}`);
            }
            return response.json();
        })
        .then((data) => {
            networkData = data;
            loadError = null;
            render();
        })
        .catch((err) => {
            loadError = err.message;
            render();
        });
})();
