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
        }

        // Sync active scenario buttons
        const active = new Set(state.activeScenarios || []);
        document.querySelectorAll(".scenario-btn").forEach((btn) => {
            btn.classList.toggle("active", active.has(btn.getAttribute("data-scenario")));
        });

        // Sync event log
        const logEl = document.getElementById("event-log");
        if (logEl && state.eventLog) {
            logEl.innerHTML = state.eventLog.map((e) => `<div>${e}</div>`).join("");
        }

        // Throttle chart updates to ~2 Hz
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

    // What-If Comparison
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
})();
