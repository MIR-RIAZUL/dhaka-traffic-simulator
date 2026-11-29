import { useEffect } from "react";
import { api } from "../api/client";
import { useSimStore } from "../store/useSimStore";
import type { SimulationSnapshot } from "../types/sim";

export function useSimulationSocket() {
  const setConnected = useSimStore((s) => s.setConnected);
  const setNetwork = useSimStore((s) => s.setNetwork);
  const setScenes = useSimStore((s) => s.setScenes);
  const setSimState = useSimStore((s) => s.setSimState);
  const cacheGeoJson = useSimStore((s) => s.cacheGeoJson);

  useEffect(() => {
    const params = new URLSearchParams(window.location.search);
    const reqScene = (params.get("scene") || params.get("view") || "farmgate").toLowerCase();

    api.getNetwork().then(setNetwork).catch(() => {});
    api
      .getScenes()
      .then((cfg) => {
        const list = cfg.scenes || [];
        const match = list.find((s) => s.id === reqScene) || list[0];
        if (match) {
          setScenes(list, match.id);
          api.getSceneGeoJson(match.id).then((gj) => cacheGeoJson(match.id, gj)).catch(() => {});
        }
      })
      .catch(() => {});

    api.getSimState().then(setSimState).catch(() => {});

    let ws: WebSocket | null = null;
    let timer: number | null = null;
    let disposed = false;

    const connect = () => {
      if (disposed) return;
      const proto = window.location.protocol === "https:" ? "wss:" : "ws:";
      ws = new WebSocket(`${proto}//${window.location.host}/ws/simulation`);
      ws.onopen = () => setConnected(true);
      ws.onclose = () => {
        setConnected(false);
        if (!disposed) {
          timer = window.setTimeout(connect, 1500);
        }
      };
      ws.onerror = () => ws?.close();
      ws.onmessage = (ev) => {
        try {
          const snap = JSON.parse(ev.data) as SimulationSnapshot;
          setSimState(snap);
        } catch {
          // ignore malformed frame
        }
      };
    };

    connect();

    return () => {
      disposed = true;
      if (timer !== null) window.clearTimeout(timer);
      ws?.close();
    };
  }, [cacheGeoJson, setConnected, setNetwork, setScenes, setSimState]);
}
