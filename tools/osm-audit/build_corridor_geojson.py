import json
import os
import xml.etree.ElementTree as ET

PARK_LEISURE = {"park", "garden", "playground", "pitch", "recreation_ground"}
PARK_LANDUSE = {"grass", "recreation_ground", "meadow", "forest", "village_green"}
URBAN_LANDUSE = {"residential", "commercial", "retail", "industrial", "institutional", "education", "military", "cemetery", "construction"}
URBAN_AMENITY = {"university", "college", "school", "hospital", "marketplace"}
POI_AMENITY = {
    "hospital": "hospital",
    "university": "edu",
    "college": "edu",
    "museum": "landmark",
    "theatre": "landmark",
    "marketplace": "mall",
}
POI_TOURISM = {"museum": "landmark", "attraction": "landmark", "hotel": "landmark"}
POI_SHOP = {"mall": "mall", "department_store": "mall"}
FOOTWAY_HW = {"footway", "pedestrian", "path", "steps"}
ROAD_HW = {
    "motorway", "trunk", "primary", "secondary", "tertiary",
    "unclassified", "residential", "service", "living_street",
    "motorway_link", "trunk_link", "primary_link", "secondary_link", "tertiary_link",
}


def main():
    in_path = "data/osm/corridor.osm"
    out_path = "src/main/resources/network/scenes/corridor.geojson"
    root = ET.parse(in_path).getroot()

    nodes = {}
    for el in root:
        if el.tag == "node":
            nodes[el.attrib["id"]] = (float(el.attrib["lon"]), float(el.attrib["lat"]))

    features = []
    counts = {}
    seen_pois = []  # (name_lower, lon, lat)
    min_lat, max_lat = 90.0, -90.0
    min_lon, max_lon = 180.0, -180.0

    def add_poi(name_str, poi_type, lo, la, osm_id):
        clean = (name_str or "").strip()
        if not clean or len(clean) > 42 or "\t" in clean or "\n" in clean:
            return
        nl = clean.lower()
        for sn, slo, sla in seen_pois:
            if sn == nl and abs(slo - lo) < 0.002 and abs(sla - la) < 0.002:
                return
        seen_pois.append((nl, lo, la))
        features.append({
            "type": "Feature",
            "properties": {"osmId": int(osm_id), "category": "poi", "name": clean, "poiType": poi_type},
            "geometry": {"type": "Point", "coordinates": [lo, la]},
        })
        counts["poi"] = counts.get("poi", 0) + 1

    for el in root:
        if el.tag == "node":
            tags = {t.attrib["k"]: t.attrib["v"] for t in el.findall("tag")}
            lo, la = nodes[el.attrib["id"]]
            nm = tags.get("name:en") or tags.get("name", "")
            if tags.get("natural") == "tree":
                features.append({
                    "type": "Feature",
                    "properties": {"osmId": int(el.attrib["id"]), "category": "tree", "name": ""},
                    "geometry": {"type": "Point", "coordinates": [lo, la]},
                })
                counts["tree"] = counts.get("tree", 0) + 1
            elif tags.get("railway") == "station" or tags.get("station") == "subway":
                features.append({
                    "type": "Feature",
                    "properties": {"osmId": int(el.attrib["id"]), "category": "metro_station", "name": nm, "railway": tags.get("railway", "station")},
                    "geometry": {"type": "Point", "coordinates": [lo, la]},
                })
                counts["metro_station"] = counts.get("metro_station", 0) + 1
                add_poi(nm, "metro", lo, la, el.attrib["id"])
            else:
                pt = (
                    POI_AMENITY.get(tags.get("amenity", ""))
                    or POI_TOURISM.get(tags.get("tourism", ""))
                    or POI_SHOP.get(tags.get("shop", ""))
                    or ("park" if tags.get("leisure") in PARK_LEISURE else None)
                )
                if pt and nm:
                    add_poi(nm, pt, lo, la, el.attrib["id"])
            continue
        if el.tag != "way":
            continue
        tags = {t.attrib["k"]: t.attrib["v"] for t in el.findall("tag")}
        nds = [nd.attrib["ref"] for nd in el.findall("nd") if nd.attrib["ref"] in nodes]
        if len(nds) < 2:
            continue
        coords = [[nodes[r][0], nodes[r][1]] for r in nds]
        is_closed = len(nds) >= 4 and nds[0] == nds[-1]

        cat = None
        geom_type = "LineString"
        if (tags.get("railway") in ("station", "platform") or tags.get("station") == "subway") and is_closed:
            cat = "metro_station"
            geom_type = "Polygon"
        elif "building" in tags and is_closed:
            cat = "building"
            geom_type = "Polygon"
        elif (tags.get("leisure") in PARK_LEISURE or tags.get("landuse") in PARK_LANDUSE or tags.get("natural") in ("wood", "scrub")) and is_closed:
            cat = "park"
            geom_type = "Polygon"
        elif (tags.get("landuse") in URBAN_LANDUSE or tags.get("amenity") in URBAN_AMENITY) and is_closed:
            cat = "landuse"
            geom_type = "Polygon"
        elif (tags.get("natural") == "water" or "waterway" in tags):
            cat = "water"
            geom_type = "Polygon" if is_closed else "LineString"
        elif "railway" in tags:
            cat = "railway_metro"
        elif tags.get("bridge") == "yes" and tags.get("highway") in ROAD_HW:
            cat = "bridge_flyover"
        elif tags.get("highway") in FOOTWAY_HW:
            cat = "footway"
        elif tags.get("highway") in ROAD_HW:
            cat = "other_road"

        if cat is None:
            continue

        for lo, la in coords:
            if la < min_lat: min_lat = la
            if la > max_lat: max_lat = la
            if lo < min_lon: min_lon = lo
            if lo > max_lon: max_lon = lo

        nm = tags.get("name:en") or tags.get("name", "")
        props = {
            "osmId": int(el.attrib["id"]),
            "category": cat,
            "name": nm,
            "highway": tags.get("highway", ""),
            "railway": tags.get("railway", ""),
            "landuse": tags.get("landuse", "") or tags.get("amenity", ""),
            "layer": tags.get("layer", "0"),
            "bridge": tags.get("bridge", ""),
            "lanes": tags.get("lanes", ""),
            "levels": tags.get("building:levels", ""),
        }
        geom = {
            "type": geom_type,
            "coordinates": [coords] if geom_type == "Polygon" else coords,
        }
        features.append({"type": "Feature", "properties": props, "geometry": geom})
        counts[cat] = counts.get(cat, 0) + 1

        if is_closed and nm:
            pt = None
            if cat == "metro_station":
                pt = "metro"
            elif cat == "park":
                pt = "park"
            else:
                pt = (
                    POI_AMENITY.get(tags.get("amenity", ""))
                    or POI_TOURISM.get(tags.get("tourism", ""))
                    or POI_SHOP.get(tags.get("shop", ""))
                )
            if pt:
                cx = sum(c[0] for c in coords[:-1]) / max(1, len(coords) - 1)
                cy = sum(c[1] for c in coords[:-1]) / max(1, len(coords) - 1)
                add_poi(nm, pt, cx, cy, el.attrib["id"])

    fc = {
        "type": "FeatureCollection",
        "metadata": {
            "sceneId": "corridor",
            "name": "Full Corridor (Farmgate to Shahbag)",
            "bbox": [min_lat, min_lon, max_lat, max_lon],
            "attribution": "\u00a9 OpenStreetMap contributors (ODbL)",
            "featureCount": len(features),
        },
        "features": features,
    }
    os.makedirs(os.path.dirname(out_path), exist_ok=True)
    with open(out_path, "w", encoding="utf-8") as f:
        json.dump(fc, f, separators=(",", ":"))

    print(f"Wrote {out_path} ({os.path.getsize(out_path)} bytes), features={len(features)}, counts={counts}")


if __name__ == "__main__":
    main()
