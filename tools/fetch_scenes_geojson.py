#!/usr/bin/env python3
"""
Fetches offline vector map features from OpenStreetMap (Overpass API) for every scene
defined in src/main/resources/network/scenes.json and stores them as static GeoJSON files
in src/main/resources/network/scenes/<scene-id>.geojson.

Usage:
    python tools/fetch_scenes_geojson.py
"""

import json
import math
import time
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
SCENES_JSON = ROOT / "src" / "main" / "resources" / "network" / "scenes.json"
OUT_DIR = ROOT / "src" / "main" / "resources" / "network" / "scenes"

OVERPASS_URLS = [
    "https://overpass-api.de/api/interpreter",
    "https://overpass.private.coffee/api/interpreter",
]

FOOTWAY_HIGHWAYS = {"footway", "sidewalk", "pedestrian", "path", "steps", "cycleway"}
NON_CAR_HIGHWAYS = FOOTWAY_HIGHWAYS | {"construction", "proposed", "platform", "corridor"}


def compute_bbox(lat: float, lon: float, radius_m: float):
    d_lat = radius_m / 111320.0
    d_lon = radius_m / (111320.0 * math.cos(math.radians(lat)))
    return (lat - d_lat, lon - d_lon, lat + d_lat, lon + d_lon)


def fetch_overpass(bbox):
    s, w, n, e = bbox
    query = f"""
    [out:json][timeout:45];
    (
      way["building"]({s},{w},{n},{e});
      way["highway"]({s},{w},{n},{e});
      way["natural"="water"]({s},{w},{n},{e});
      way["waterway"]({s},{w},{n},{e});
      way["leisure"~"park|garden"]({s},{w},{n},{e});
      way["landuse"~"grass|recreation_ground"]({s},{w},{n},{e});
      way["railway"]({s},{w},{n},{e});
    );
    out geom;
    """
    data = urllib.parse.urlencode({"data": query}).encode("utf-8")
    last_err = None
    for url in OVERPASS_URLS:
        for attempt in range(3):
            try:
                req = urllib.request.Request(
                    url,
                    data=data,
                    headers={"User-Agent": "dhaka-traffic-simulator/1.0 (offline scene builder)"},
                )
                with urllib.request.urlopen(req, timeout=60) as resp:
                    return json.loads(resp.read().decode("utf-8"))
            except (urllib.error.URLError, TimeoutError, json.JSONDecodeError) as exc:
                last_err = exc
                time.sleep(2.0 * (attempt + 1))
    raise RuntimeError(f"Overpass fetch failed for bbox {bbox}: {last_err}")


def classify_way(tags: dict):
    if "building" in tags:
        return "building", True
    if tags.get("natural") == "water" or "waterway" in tags:
        is_poly = tags.get("natural") == "water" or tags.get("area") == "yes"
        return "water", is_poly
    if tags.get("leisure") in {"park", "garden"} or tags.get("landuse") in {"grass", "recreation_ground"}:
        return "park", True
    if "railway" in tags:
        return "railway_metro", False

    hw = tags.get("highway", "")
    layer_str = tags.get("layer", "0")
    try:
        layer = int(layer_str)
    except ValueError:
        layer = 0
    is_bridge = tags.get("bridge") in {"yes", "viaduct", "flyover"} or layer > 0

    if hw in FOOTWAY_HIGHWAYS:
        return "footway", False
    if is_bridge:
        return "bridge_flyover", False
    if hw and hw not in NON_CAR_HIGHWAYS:
        return "other_road", False
    return None, False


def to_geojson(scene: dict, osm_data: dict, bbox):
    features = []
    for el in osm_data.get("elements", []):
        if el.get("type") != "way":
            continue
        geom = el.get("geometry")
        if not geom or len(geom) < 2:
            continue
        tags = el.get("tags", {})
        category, is_poly = classify_way(tags)
        if not category:
            continue

        coords = [[pt["lon"], pt["lat"]] for pt in geom]
        if is_poly and len(coords) >= 3:
            if coords[0] != coords[-1]:
                coords.append(coords[0])
            geometry = {"type": "Polygon", "coordinates": [coords]}
        else:
            geometry = {"type": "LineString", "coordinates": coords}

        features.append(
            {
                "type": "Feature",
                "properties": {
                    "osmId": el.get("id"),
                    "category": category,
                    "name": tags.get("name", ""),
                    "highway": tags.get("highway", ""),
                    "railway": tags.get("railway", ""),
                    "layer": tags.get("layer", "0"),
                    "bridge": tags.get("bridge", ""),
                    "lanes": tags.get("lanes", ""),
                },
                "geometry": geometry,
            }
        )

    s, w, n, e = bbox
    return {
        "type": "FeatureCollection",
        "metadata": {
            "sceneId": scene["id"],
            "name": scene["name"],
            "bbox": [s, w, n, e],
            "attribution": "© OpenStreetMap contributors (ODbL)",
            "featureCount": len(features),
        },
        "features": features,
    }


def feature_in_bbox(geom, bbox):
    s, w, n, e = bbox
    for pt in geom:
        if s <= pt["lat"] <= n and w <= pt["lon"] <= e:
            return True
    return False


def main():
    OUT_DIR.mkdir(parents=True, exist_ok=True)
    with open(SCENES_JSON, "r", encoding="utf-8") as f:
        config = json.load(f)

    missing = []
    for scene in config["scenes"]:
        out_path = OUT_DIR / f"{scene['id']}.geojson"
        if not (out_path.exists() and out_path.stat().st_size > 100):
            missing.append(scene)

    if not missing:
        print("All 8 scene GeoJSON files already exist.", flush=True)
        return

    for idx, scene in enumerate(missing):
        total_r = scene["radiusMeters"] + scene["borderMeters"]
        bbox = compute_bbox(scene["centerLat"], scene["centerLon"], total_r)
        print(f"[{idx + 1}/{len(missing)}] Fetching Overpass data for {scene['id']} (r={total_r}m)...", flush=True)
        osm_data = fetch_overpass(bbox)
        geojson = to_geojson(scene, osm_data, bbox)
        out_path = OUT_DIR / f"{scene['id']}.geojson"
        with open(out_path, "w", encoding="utf-8") as out:
            json.dump(geojson, out, separators=(",", ":"))
        print(f"    -> Wrote {geojson['metadata']['featureCount']} features to {out_path.name}", flush=True)
        if idx < len(missing) - 1:
            time.sleep(3.0)


if __name__ == "__main__":
    main()
