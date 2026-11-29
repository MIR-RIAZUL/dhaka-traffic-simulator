(() => {
    if (typeof Chart === "undefined") {
        return;
    }

    const MAX_POINTS = 35;
    let lastChartUpdateMs = 0;

    const baseChartOptions = {
        responsive: true,
        maintainAspectRatio: false,
        animation: false,
        plugins: {
            legend: { labels: { color: "#d1d5db", boxWidth: 10, font: { size: 10 } } }
        },
        scales: {
            x: { ticks: { color: "#9ca3af", maxTicksLimit: 6, font: { size: 9 } }, grid: { color: "rgba(55,65,81,0.4)" } },
            y: { ticks: { color: "#9ca3af", font: { size: 9 } }, grid: { color: "rgba(55,65,81,0.4)" }, beginAtZero: true }
        }
    };

    const speedChart = new Chart(document.getElementById("chart-speed"), {
        type: "line",
        data: {
            labels: [],
            datasets: [{ label: "Avg Speed (km/h)", data: [], borderColor: "#38bdf8", tension: 0.25, pointRadius: 0 }]
        },
        options: baseChartOptions
    });

    const jamChart = new Chart(document.getElementById("chart-jam"), {
        type: "line",
        data: {
            labels: [],
            datasets: [{ label: "Jam Level (0-100)", data: [], borderColor: "#f59e0b", tension: 0.25, pointRadius: 0 }]
        },
        options: {
            ...baseChartOptions,
            scales: { ...baseChartOptions.scales, y: { ...baseChartOptions.scales.y, max: 100 } }
        }
    });

    const queueChart = new Chart(document.getElementById("chart-queues"), {
        type: "bar",
        data: {
            labels: ["Farmgate", "Karwan Bazar", "Bangla Motor", "Shahbag"],
            datasets: [{ label: "Waiting Queue", data: [0, 0, 0, 0], backgroundColor: "#ef4444" }]
        },
        options: baseChartOptions
    });

    const compareChart = new Chart(document.getElementById("chart-compare"), {
        type: "bar",
        data: {
            labels: ["Avg Speed (km/h)", "Avg Wait (s)", "Jam Level", "Completed"],
            datasets: [
                { label: "Fixed", data: [0, 0, 0, 0], backgroundColor: "#60a5fa" },
                { label: "Adaptive", data: [0, 0, 0, 0], backgroundColor: "#34d399" }
            ]
        },
        options: baseChartOptions
    });

    function pushPoint(chart, label, value) {
        chart.data.labels.push(label);
        chart.data.datasets[0].data.push(value);
        if (chart.data.labels.length > MAX_POINTS) {
            chart.data.labels.shift();
            chart.data.datasets[0].data.shift();
        }
        chart.update("none");
    }

    function updateCalibration(state, metrics) {
        if (!metrics) return;
        const profile = state.trafficProfile || "RUSH_HOUR";
        const isRush = profile === "RUSH_HOUR";
        const minTarget = isRush ? 7.0 : 20.0;
        const maxTarget = isRush ? 15.0 : 35.0;
        const speed = metrics.avgSpeedKmh;
        const inRange = speed >= minTarget && speed <= maxTarget;

        document.getElementById("cal-sim").textContent = `${speed.toFixed(1)} km/h`;
        document.getElementById("cal-target").textContent = isRush ? "7–15 km/h" : "20–35 km/h";
        const badge = document.getElementById("cal-badge");
        badge.textContent = inRange ? "IN RANGE" : "OUT OF RANGE";
        badge.className = inRange ? "badge-ok" : "badge-warn";
        const profileSelect = document.getElementById("profile-select");
        if (profileSelect && profileSelect.value !== profile) {
            profileSelect.value = profile;
        }
    }

    window.onSimStateUpdate = (state) => {
        const metrics = state.metrics;
        if (metrics) {
            document.getElementById("m-speed").textContent = `${metrics.avgSpeedKmh.toFixed(1)} km/h`;
            document.getElementById("m-vehicles").textContent = `${metrics.vehiclesInSystem}`;
            document.getElementById("m-jam").textContent = `${metrics.jamLevel} / 100`;
            document.getElementById("m-wait").textContent = `${metrics.avgWaitSeconds.toFixed(1)} s`;
            document.getElementById("m-completed").textContent = `${metrics.vehiclesCompleted}`;
            document.getElementById("m-ambulance").textContent =
                metrics.ambulanceTravelSeconds > 0 ? `${metrics.ambulanceTravelSeconds.toFixed(1)} s` : "--";
            updateCalibration(state, metrics);
        }

        const active = new Set(state.activeScenarios || []);
        document.querySelectorAll(".scenario-btn").forEach((btn) => {
            btn.classList.toggle("active", active.has(btn.getAttribute("data-scenario")));
        });

        const logEl = document.getElementById("event-log");
        if (logEl && state.eventLog) {
            logEl.innerHTML = state.eventLog.map((e) => `<div>${e}</div>`).join("");
        }

        const now = Date.now();
        if (metrics && now - lastChartUpdateMs >= 500) {
            lastChartUpdateMs = now;
            const label = `${state.simTimeSeconds.toFixed(0)}s`;
            pushPoint(speedChart, label, Number(metrics.avgSpeedKmh.toFixed(1)));
            pushPoint(jamChart, label, metrics.jamLevel);

            const qMap = metrics.queueLengthByIntersection || {};
            queueChart.data.datasets[0].data = [
                qMap["Farmgate"] || 0,
                qMap["Karwan Bazar (SAARC Fountain)"] || 0,
                qMap["Bangla Motor"] || 0,
                qMap["Shahbag"] || 0
            ];
            queueChart.update("none");
        }
    };

    // Chaos slider
    const chaosSlider = document.getElementById("chaos-slider");
    const chaosVal = document.getElementById("chaos-val");
    chaosSlider?.addEventListener("input", () => {
        if (chaosVal) chaosVal.textContent = chaosSlider.value;
    });
    chaosSlider?.addEventListener("change", () => {
        fetch(`/api/sim/chaos?level=${chaosSlider.value}`, { method: "POST" });
    });

    // Traffic profile selector
    document.getElementById("profile-select")?.addEventListener("change", (e) => {
        fetch(`/api/sim/profile?profile=${e.target.value}`, { method: "POST" });
    });

    // Scenarios
    document.querySelectorAll(".scenario-btn").forEach((btn) => {
        btn.addEventListener("click", () => {
            const type = btn.getAttribute("data-scenario");
            fetch(`/api/sim/scenarios/toggle?type=${type}`, { method: "POST" });
        });
    });

    // Ambulance dispatch
    document.getElementById("btn-ambulance")?.addEventListener("click", () => {
        fetch("/api/sim/ambulance", { method: "POST" });
    });

    // Demo Mode (scripted ~3 minute tour)
    let demoTimers = [];
    let demoRunning = false;
    const demoBtn = document.getElementById("btn-demo");
    const demoBanner = document.getElementById("demo-banner");

    function stopDemo() {
        demoTimers.forEach((t) => clearTimeout(t));
        demoTimers = [];
        demoRunning = false;
        if (demoBtn) {
            demoBtn.textContent = "Demo";
            demoBtn.classList.remove("demo-active");
        }
        if (demoBanner) demoBanner.style.display = "none";
    }

    function setCaption(text) {
        if (!demoBanner) return;
        demoBanner.style.display = "block";
        demoBanner.textContent = text;
    }

    demoBtn?.addEventListener("click", () => {
        if (demoRunning) {
            stopDemo();
            return;
        }
        demoRunning = true;
        demoBtn.textContent = "Stop Demo";
        demoBtn.classList.add("demo-active");

        fetch("/api/sim/profile?profile=RUSH_HOUR", { method: "POST" });
        fetch("/api/sim/strategy?type=FIXED", { method: "POST" });
        fetch("/api/sim/scenarios/toggle?type=NORMAL", { method: "POST" });
        fetch("/api/sim/start", { method: "POST" });
        setCaption("Demo (1/5): Dhaka Rush Hour with Fixed-Time Signals (55s / 35s) — observe queue buildup.");

        demoTimers.push(setTimeout(() => {
            fetch("/api/sim/strategy?type=ADAPTIVE", { method: "POST" });
            setCaption("Demo (2/5): Switching to Adaptive Signals — extending green for longest queues.");
        }, 40000));

        demoTimers.push(setTimeout(() => {
            fetch("/api/sim/scenarios/toggle?type=RAIN", { method: "POST" });
            setCaption("Demo (3/5): Monsoon Rain enabled — lower speeds, longer braking, riders sheltering.");
        }, 85000));

        demoTimers.push(setTimeout(() => {
            fetch("/api/sim/ambulance", { method: "POST" });
            setCaption("Demo (4/5): Emergency Ambulance dispatched — vehicles yield & signals preempt.");
        }, 125000));

        demoTimers.push(setTimeout(() => {
            fetch("/api/sim/scenarios/toggle?type=BROKEN_DOWN_BUS", { method: "POST" });
            setCaption("Demo (5/5): Broken-Down Bus near Karwan Bazar — lane blockage & upstream jam.");
        }, 155000));

        demoTimers.push(setTimeout(() => {
            stopDemo();
        }, 185000));
    });

    // Save / Load configurations
    function refreshConfigs() {
        fetch("/api/configs")
            .then((res) => res.json())
            .then((configs) => {
                const container = document.getElementById("saved-configs");
                if (!container) return;
                container.innerHTML = "";
                configs.forEach((cfg) => {
                    const row = document.createElement("div");
                    row.className = "saved-item";
                    row.innerHTML = `<span>${cfg.name} (${cfg.signalStrategy})</span>`;
                    const actions = document.createElement("div");
                    actions.style.display = "flex";
                    actions.style.gap = "4px";

                    const loadBtn = document.createElement("button");
                    loadBtn.textContent = "Load";
                    loadBtn.onclick = () => fetch(`/api/configs/${cfg.id}/load`, { method: "POST" });

                    const delBtn = document.createElement("button");
                    delBtn.textContent = "Del";
                    delBtn.onclick = () => fetch(`/api/configs/${cfg.id}`, { method: "DELETE" }).then(refreshConfigs);

                    actions.appendChild(loadBtn);
                    actions.appendChild(delBtn);
                    row.appendChild(actions);
                    container.appendChild(row);
                });
            });
    }

    document.getElementById("btn-save-config")?.addEventListener("click", () => {
        const input = document.getElementById("config-name");
        const name = input ? input.value.trim() : "";
        fetch("/api/configs", {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ name })
        }).then(() => {
            if (input) input.value = "";
            refreshConfigs();
        });
    });

    document.getElementById("btn-compare")?.addEventListener("click", () => {
        const progressEl = document.getElementById("compare-progress");
        const summaryEl = document.getElementById("compare-summary");
        if (progressEl) progressEl.textContent = "Running headless comparison...";
        fetch("/api/sim/compare", {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ strategyA: "FIXED", strategyB: "ADAPTIVE", durationSeconds: 120, seed: 42 })
        })
            .then((res) => res.json())
            .then((result) => {
                if (progressEl) progressEl.textContent = "Done (120s sim)";
                if (summaryEl) {
                    summaryEl.style.display = "block";
                    summaryEl.textContent = result.summary;
                }
                const a = result.metricsA;
                const b = result.metricsB;
                compareChart.data.datasets[0].data = [
                    Number(a.avgSpeedKmh.toFixed(1)),
                    Number(a.avgWaitSeconds.toFixed(1)),
                    a.jamLevel,
                    a.vehiclesCompleted
                ];
                compareChart.data.datasets[1].data = [
                    Number(b.avgSpeedKmh.toFixed(1)),
                    Number(b.avgWaitSeconds.toFixed(1)),
                    b.jamLevel,
                    b.vehiclesCompleted
                ];
                compareChart.update();
            })
            .catch(() => {
                if (progressEl) progressEl.textContent = "Comparison failed";
            });
    });

    refreshConfigs();

    const qParams = new URLSearchParams(window.location.search);
    if (qParams.get("compare") === "1" || qParams.get("view") === "compare") {
        const det = document.getElementById("details-compare");
        if (det) {
            det.open = true;
            setTimeout(() => det.scrollIntoView({ block: "end" }), 300);
        }
        document.getElementById("btn-compare")?.click();
    }
})();
