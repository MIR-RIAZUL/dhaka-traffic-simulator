import os
import time
import urllib.error
import urllib.request
import xml.etree.ElementTree as ET

CORRIDOR_PTS = [
    (23.75847, 90.38994),  # N_FG
    (23.74989, 90.39323),  # N_KB
    (23.74582, 90.39497),  # N_BM
    (23.73818, 90.39590),  # N_SB
]

LAT_MIN = CORRIDOR_PTS[-1][0] - 0.004
LAT_MAX = CORRIDOR_PTS[0][0] + 0.004
LON_PAD = 0.011
USER_AGENT = "DhakaTrafficSim-university-project"


def corridor_lon_at(lat):
    if lat >= CORRIDOR_PTS[0][0]:
        return CORRIDOR_PTS[0][1]
    if lat <= CORRIDOR_PTS[-1][0]:
        return CORRIDOR_PTS[-1][1]
    for i in range(len(CORRIDOR_PTS) - 1):
        la1, lo1 = CORRIDOR_PTS[i]
        la2, lo2 = CORRIDOR_PTS[i + 1]
        if la2 <= lat <= la1:
            t = (lat - la2) / (la1 - la2) if la1 != la2 else 0.0
            return lo2 + t * (lo1 - lo2)
    return CORRIDOR_PTS[0][1]


def fetch_tile(min_lon, min_lat, max_lon, max_lat, state):
    if state["req_count"] > 0:
        time.sleep(2.5)
    state["req_count"] += 1
    url = (
        f"https://api.openstreetmap.org/api/0.6/map"
        f"?bbox={min_lon:.6f},{min_lat:.6f},{max_lon:.6f},{max_lat:.6f}"
    )
    req = urllib.request.Request(url, headers={"User-Agent": USER_AGENT})
    try:
        with urllib.request.urlopen(req, timeout=45) as resp:
            raw = resp.read()
        root = ET.fromstring(raw)
        print(f"Tile ({min_lon:.5f},{min_lat:.5f})..({max_lon:.5f},{max_lat:.5f}): OK ({len(raw)} bytes)")
        return [root]
    except urllib.error.HTTPError as e:
        if e.code == 400 and (max_lat - min_lat > 0.0005 or max_lon - min_lon > 0.0005):
            print(f"Tile ({min_lon:.5f},{min_lat:.5f})..({max_lon:.5f},{max_lat:.5f}): HTTP 400, splitting")
            if (max_lat - min_lat) >= (max_lon - min_lon):
                mid = 0.5 * (min_lat + max_lat)
                return fetch_tile(min_lon, min_lat, max_lon, mid, state) + fetch_tile(min_lon, mid, max_lon, max_lat, state)
            mid = 0.5 * (min_lon + max_lon)
            return fetch_tile(min_lon, min_lat, mid, max_lat, state) + fetch_tile(mid, min_lat, max_lon, max_lat, state)
        raise


def main():
    os.makedirs("data/osm", exist_ok=True)
    n_strips = 8
    dlat = (LAT_MAX - LAT_MIN) / n_strips
    state = {"req_count": 0}
    roots = []

    for i in range(n_strips):
        la0 = LAT_MIN + i * dlat
        la1 = LAT_MIN + (i + 1) * dlat
        lons = [corridor_lon_at(la0), corridor_lon_at(la1)]
        for la, lo in CORRIDOR_PTS:
            if la0 <= la <= la1:
                lons.append(lo)
        lo0 = min(lons) - LON_PAD
        lo1 = max(lons) + LON_PAD
        roots.extend(fetch_tile(lo0, la0, lo1, la1, state))

    nodes, ways, rels = {}, {}, {}
    for root in roots:
        for el in root:
            eid = el.attrib.get("id")
            if el.tag == "node" and eid not in nodes:
                nodes[eid] = el
            elif el.tag == "way" and eid not in ways:
                ways[eid] = el
            elif el.tag == "relation" and eid not in rels:
                rels[eid] = el

    merged = ET.Element("osm", {"version": "0.6", "generator": "fetch_corridor.py"})
    for eid in sorted(nodes, key=int):
        merged.append(nodes[eid])
    for eid in sorted(ways, key=int):
        merged.append(ways[eid])
    for eid in sorted(rels, key=int):
        merged.append(rels[eid])

    out_path = "data/osm/corridor.osm"
    tree = ET.ElementTree(merged)
    tree.write(out_path, encoding="utf-8", xml_declaration=True)
    size = os.path.getsize(out_path)
    print(f"MERGED {out_path}: nodes={len(nodes)}, ways={len(ways)}, relations={len(rels)}, size={size} bytes")


if __name__ == "__main__":
    main()
