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

    const sweep24hChart = new Chart(document.getElementById("chart-24h"), {
        type: "line",
        data: {
            labels: [],
            datasets: [
                { label: "Avg Speed (km/h)", data: [], borderColor: "#38bdf8", tension: 0.25, pointRadius: 2 },
                { label: "Jam Level (0-100)", data: [], borderColor: "#f59e0b", tension: 0.25, pointRadius: 2 }
            ]
        },
        options: baseChartOptions
    });

    const realVsSimChart = new Chart(document.getElementById("chart-real-vs-sim"), {
        type: "line",
        data: {
            labels: [],
            datasets: [
                { label: "Real (km/h)", data: [], borderColor: "#10b981", backgroundColor: "#10b981", tension: 0.2, pointRadius: 3 },
                { label: "Simulated (km/h)", data: [], borderColor: "#60a5fa", backgroundColor: "#60a5fa", tension: 0.2, pointRadius: 3 }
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
        const isOffPeak = profile === "OFF_PEAK";
        const minTarget = isRush ? 7.0 : (isOffPeak ? 20.0 : 5.0);
        const maxTarget = isRush ? 15.0 : (isOffPeak ? 35.0 : 35.0);
        const speed = metrics.avgSpeedKmh;
        const inRange = speed >= minTarget && speed <= maxTarget;

        document.getElementById("cal-sim").textContent = `${speed.toFixed(1)} km/h`;
        document.getElementById("cal-target").textContent = isRush
            ? "7–15 km/h"
            : (isOffPeak ? "20–35 km/h" : (profile === "REAL_MATCHED" ? "Real Matched" : "Time-of-Day"));
        const badge = document.getElementById("cal-badge");
        badge.textContent = inRange ? "IN RANGE" : "OUT OF RANGE";
        badge.className = inRange ? "badge-ok" : "badge-warn";
        const profileSelect = document.getElementById("profile-select");
        if (profileSelect && profileSelect.value !== profile) {
            profileSelect.value = profile;
        }

        const clockBadge = document.getElementById("sim-clock-badge");
        if (clockBadge && state.simClock) {
            clockBadge.textContent = `${state.dayType || "WEEKDAY"} ${state.simClock}`;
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
            // Time-of-Day Clock Controls
    document.getElementById("btn-clock-apply")?.addEventListener("click", () => {
        const dayType = document.getElementById("daytype-select")?.value || "WEEKDAY";
        const timeVal = document.getElementById("clock-input")?.value || "09:00";
        const [hStr, mStr] = timeVal.split(":");
        const hour = parseInt(hStr || "9", 10);
        const minute = parseInt(mStr || "0", 10);
        fetch(`/api/sim/clock?dayType=${dayType}&hour=${hour}&minute=${minute}`, { method: "POST" });
    });

    // 24-Hour Headless Sweep
    function run24HourSweep() {
        const sumEl = document.getElementById("sweep-summary");
        const dayType = document.getElementById("daytype-select")?.value || "WEEKDAY";
        const strategy = document.getElementById("strategy-select")?.value || "FIXED";
        if (sumEl) sumEl.textContent = "Running 24h sweep...";
        fetch(`/api/sim/run24h?dayType=${dayType}&strategy=${strategy}&seed=42`, { method: "POST" })
            .then((res) => res.json())
            .then((result) => {
                if (sumEl) sumEl.textContent = `${result.dayType} 24h avg: ${result.overallAvgSpeedKmh.toFixed(1)} km/h`;
                sweep24hChart.data.labels = result.hours.map((h) => h.clock);
                sweep24hChart.data.datasets[0].data = result.hours.map((h) => h.avgSpeedKmh);
                sweep24hChart.data.datasets[1].data = result.hours.map((h) => h.jamLevel);
                sweep24hChart.update();
            })
            .catch(() => {
                if (sumEl) sumEl.textContent = "24h sweep failed";
            });
    }
    document.getElementById("btn-run-24h")?.addEventListener("click", run24HourSweep);

    // Real-World Reference Check (H2) & Auto-Match
    const refHourSelect = document.getElementById("ref-hour");
    if (refHourSelect) {
        for (let h = 0; h < 24; h++) {
            const opt = document.createElement("option");
            opt.value = String(h);
            opt.textContent = `${String(h).padStart(2, "0")}:00`;
            if (h === 9) opt.selected = true;
            refHourSelect.appendChild(opt);
        }
    }

    function indicatorBadgeClass(indicator) {
        if (indicator === "GREEN") return "badge-ok";
        if (indicator === "YELLOW") return "badge-mid";
        return "badge-warn";
    }

    function refreshReferencePoints() {
        fetch("/api/reference")
            .then((res) => res.json())
            .then((rows) => {
                const listEl = document.getElementById("ref-list");
                if (listEl) {
                    listEl.innerHTML = "";
                    rows.forEach((r) => {
                        const div = document.createElement("div");
                        div.className = "ref-row";
                        const sign = r.diffPct >= 0 ? "+" : "";
                        const noteTxt = r.note ? ` · ${r.note}` : "";
                        div.innerHTML = `
                            <span style="flex:1; overflow:hidden; text-overflow:ellipsis; white-space:nowrap;" title="${r.source || ""}${noteTxt}">
                                <strong>${r.dayType.slice(0,3)} ${r.clock}</strong> Real ${r.observedSpeedKmh} / Sim ${r.simulatedSpeedKmh} km/h
                            </span>
                            <span class="${indicatorBadgeClass(r.indicator)}">${sign}${r.diffPct.toFixed(0)}%</span>
                        `;
                        const delBtn = document.createElement("button");
                        delBtn.textContent = "x";
                        delBtn.style.padding = "1px 5px";
                        delBtn.onclick = () => fetch(`/api/reference/${r.id}`, { method: "DELETE" }).then(refreshReferencePoints);
                        div.appendChild(delBtn);
                        listEl.appendChild(div);
                    });
                }

                realVsSimChart.data.labels = rows.map((r) => `${r.dayType.slice(0,3)} ${r.clock}`);
                realVsSimChart.data.datasets[0].data = rows.map((r) => r.observedSpeedKmh);
                realVsSimChart.data.datasets[1].data = rows.map((r) => r.simulatedSpeedKmh);
                realVsSimChart.update();
            })
            .catch(() => {});
    }

    document.getElementById("btn-ref-add")?.addEventListener("click", () => {
        const dayType = document.getElementById("ref-daytype")?.value || "WEEKDAY";
        const hourOfDay = parseInt(document.getElementById("ref-hour")?.value || "9", 10);
        const observedSpeedKmh = parseFloat(document.getElementById("ref-speed")?.value || "9.0");
        const note = document.getElementById("ref-note")?.value.trim() || "";
        const source = document.getElementById("ref-source")?.value.trim() || "";
        fetch("/api/reference", {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ dayType, hourOfDay, observedSpeedKmh, note, source })
        }).then(() => {
            if (document.getElementById("ref-note")) document.getElementById("ref-note").value = "";
            refreshReferencePoints();
        });
    });

    document.getElementById("btn-auto-match")?.addEventListener("click", () => {
        const resEl = document.getElementById("auto-match-result");
        if (resEl) {
            resEl.style.color = "#94a3b8";
            resEl.textContent = "Running headless auto-match...";
        }
        fetch("/api/reference/auto-match", { method: "POST" })
            .then((res) => res.json())
            .then((result) => {
                if (resEl) {
                    resEl.style.color = result.success ? "#6ee7b7" : "#fca5a5";
                    resEl.textContent = result.success
                        ? `${result.matchedSimSpeedKmh} vs ${result.targetAvgSpeedKmh} km/h (${result.errorPct}% diff)`
                        : result.message;
                }
            })
            .catch(() => {
                if (resEl) {
                    resEl.style.color = "#fca5a5";
                    resEl.textContent = "Auto-match failed";
                }
            });
    });

    refreshReferencePoints();
    refreshConfigs();
    run24HourSweep();

    if (new URLSearchParams(window.location.search).get("view") === "reference") {
        setTimeout(() => document.getElementById("details-24h")?.scrollIntoView({ block: "start" }), 300);
    }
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

    // Time-of-Day Clock Controls
    document.getElementById("btn-clock-apply")?.addEventListener("click", () => {
        const dayType = document.getElementById("daytype-select")?.value || "WEEKDAY";
        const timeVal = document.getElementById("clock-input")?.value || "09:00";
        const [hStr, mStr] = timeVal.split(":");
        const hour = parseInt(hStr || "9", 10);
        const minute = parseInt(mStr || "0", 10);
        fetch(`/api/sim/clock?dayType=${dayType}&hour=${hour}&minute=${minute}`, { method: "POST" });
    });

    // 24-Hour Headless Sweep
    function run24HourSweep() {
        const sumEl = document.getElementById("sweep-summary");
        const dayType = document.getElementById("daytype-select")?.value || "WEEKDAY";
        const strategy = document.getElementById("strategy-select")?.value || "FIXED";
        if (sumEl) sumEl.textContent = "Running 24h sweep...";
        fetch(`/api/sim/run24h?dayType=${dayType}&strategy=${strategy}&seed=42`, { method: "POST" })
            .then((res) => res.json())
            .then((result) => {
                if (sumEl) sumEl.textContent = `${result.dayType} 24h avg: ${result.overallAvgSpeedKmh.toFixed(1)} km/h`;
                sweep24hChart.data.labels = result.hours.map((h) => h.clock);
                sweep24hChart.data.datasets[0].data = result.hours.map((h) => h.avgSpeedKmh);
                sweep24hChart.data.datasets[1].data = result.hours.map((h) => h.jamLevel);
                sweep24hChart.update();
            })
            .catch(() => {
                if (sumEl) sumEl.textContent = "24h sweep failed";
            });
    }
    document.getElementById("btn-run-24h")?.addEventListener("click", run24HourSweep);

    // Real-World Reference Check (H2) & Auto-Match
    const refHourSelect = document.getElementById("ref-hour");
    if (refHourSelect) {
        for (let h = 0; h < 24; h++) {
            const opt = document.createElement("option");
            opt.value = String(h);
            opt.textContent = `${String(h).padStart(2, "0")}:00`;
            if (h === 9) opt.selected = true;
            refHourSelect.appendChild(opt);
        }
    }

    function indicatorBadgeClass(indicator) {
        if (indicator === "GREEN") return "badge-ok";
        if (indicator === "YELLOW") return "badge-mid";
        return "badge-warn";
    }

    function refreshReferencePoints() {
        fetch("/api/reference")
            .then((res) => res.json())
            .then((rows) => {
                const listEl = document.getElementById("ref-list");
                if (listEl) {
                    listEl.innerHTML = "";
                    rows.forEach((r) => {
                        const div = document.createElement("div");
                        div.className = "ref-row";
                        const sign = r.diffPct >= 0 ? "+" : "";
                        const noteTxt = r.note ? ` · ${r.note}` : "";
                        div.innerHTML = `
                            <span style="flex:1; overflow:hidden; text-overflow:ellipsis; white-space:nowrap;" title="${r.source || ""}${noteTxt}">
                                <strong>${r.dayType.slice(0,3)} ${r.clock}</strong> Real ${r.observedSpeedKmh} / Sim ${r.simulatedSpeedKmh} km/h
                            </span>
                            <span class="${indicatorBadgeClass(r.indicator)}">${sign}${r.diffPct.toFixed(0)}%</span>
                        `;
                        const delBtn = document.createElement("button");
                        delBtn.textContent = "x";
                        delBtn.style.padding = "1px 5px";
                        delBtn.onclick = () => fetch(`/api/reference/${r.id}`, { method: "DELETE" }).then(refreshReferencePoints);
                        div.appendChild(delBtn);
                        listEl.appendChild(div);
                    });
                }

                realVsSimChart.data.labels = rows.map((r) => `${r.dayType.slice(0,3)} ${r.clock}`);
                realVsSimChart.data.datasets[0].data = rows.map((r) => r.observedSpeedKmh);
                realVsSimChart.data.datasets[1].data = rows.map((r) => r.simulatedSpeedKmh);
                realVsSimChart.update();
            })
            .catch(() => {});
    }

    document.getElementById("btn-ref-add")?.addEventListener("click", () => {
        const dayType = document.getElementById("ref-daytype")?.value || "WEEKDAY";
        const hourOfDay = parseInt(document.getElementById("ref-hour")?.value || "9", 10);
        const observedSpeedKmh = parseFloat(document.getElementById("ref-speed")?.value || "9.0");
        const note = document.getElementById("ref-note")?.value.trim() || "";
        const source = document.getElementById("ref-source")?.value.trim() || "";
        fetch("/api/reference", {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ dayType, hourOfDay, observedSpeedKmh, note, source })
        }).then(() => {
            if (document.getElementById("ref-note")) document.getElementById("ref-note").value = "";
            refreshReferencePoints();
        });
    });

    document.getElementById("btn-auto-match")?.addEventListener("click", () => {
        const resEl = document.getElementById("auto-match-result");
        if (resEl) {
            resEl.style.color = "#94a3b8";
            resEl.textContent = "Running headless auto-match...";
        }
        fetch("/api/reference/auto-match", { method: "POST" })
            .then((res) => res.json())
            .then((result) => {
                if (resEl) {
                    resEl.style.color = result.success ? "#6ee7b7" : "#fca5a5";
                    resEl.textContent = result.success
                        ? `${result.matchedSimSpeedKmh} vs ${result.targetAvgSpeedKmh} km/h (${result.errorPct}% diff)`
                        : result.message;
                }
            })
            .catch(() => {
                if (resEl) {
                    resEl.style.color = "#fca5a5";
                    resEl.textContent = "Auto-match failed";
                }
            });
    });

    refreshReferencePoints();
    refreshConfigs();
    run24HourSweep();

    if (new URLSearchParams(window.location.search).get("view") === "reference") {
        setTimeout(() => document.getElementById("details-24h")?.scrollIntoView({ block: "start" }), 300);
    }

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
