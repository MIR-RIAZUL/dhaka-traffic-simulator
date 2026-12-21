import glob
import json
import math
import os
import xml.etree.ElementTree as ET
from collections import defaultdict

LAT0, LON0 = 23.748325, 90.39292
R_EARTH = 6371000.0
COS0 = math.cos(math.radians(LAT0))


def to_xy(lat, lon):
    return (
        math.radians(lon - LON0) * R_EARTH * COS0,
        math.radians(lat - LAT0) * R_EARTH,
    )


def dist_pt_seg(px, py, ax, ay, bx, by):
    dx, dy = bx - ax, by - ay
    l2 = dx * dx + dy * dy
    if l2 < 1e-12:
        return math.hypot(px - ax, py - ay)
    t = max(0.0, min(1.0, ((px - ax) * dx + (py - ay) * dy) / l2))
    return math.hypot(px - (ax + t * dx), py - (ay + t * dy))


def dist_pt_poly(px, py, poly):
    return min(
        dist_pt_seg(px, py, poly[i][0], poly[i][1], poly[i + 1][0], poly[i + 1][1])
        for i in range(len(poly) - 1)
    )


def project_onto_poly(px, py, poly):
    best_d, best_s, cum = 1e18, 0.0, 0.0
    for i in range(len(poly) - 1):
        ax, ay = poly[i]
        bx, by = poly[i + 1]
        dx, dy = bx - ax, by - ay
        seg_len = math.hypot(dx, dy)
        if seg_len > 1e-9:
            t = max(0.0, min(1.0, ((px - ax) * dx + (py - ay) * dy) / (seg_len * seg_len)))
            d = math.hypot(px - (ax + t * dx), py - (ay + t * dy))
            if d < best_d:
                best_d, best_s = d, cum + t * seg_len
        cum += seg_len
    return best_d, best_s


def load_osm(osm_dir="data/osm"):
    osm_nodes = {}
    way_nodes = {}
    way_tags = {}
    node_to_ways = defaultdict(set)
    for path in sorted(glob.glob(os.path.join(osm_dir, "*.osm"))):
        root = ET.parse(path).getroot()
        for el in root:
            if el.tag == "node":
                osm_nodes[el.attrib["id"]] = (float(el.attrib["lat"]), float(el.attrib["lon"]))
            elif el.tag == "way":
                tags = {t.attrib["k"]: t.attrib["v"] for t in el.findall("tag")}
                if "highway" in tags:
                    nds = [nd.attrib["ref"] for nd in el.findall("nd") if nd.attrib["ref"] in osm_nodes]
                    if len(nds) >= 2:
                        wid = el.attrib["id"]
                        way_nodes[wid] = nds
                        way_tags[wid] = tags
                        for nd in nds:
                            node_to_ways[nd].add(wid)
    way_polys = {wid: [to_xy(*osm_nodes[nd]) for nd in nds] for wid, nds in way_nodes.items()}
    return osm_nodes, way_nodes, way_tags, way_polys, node_to_ways


def load_sim_network():
    with open("src/main/resources/network/corridor.json", encoding="utf-8") as f:
        corridor = json.load(f)
    with open("src/main/resources/network/geometry.json", encoding="utf-8") as f:
        geom = json.load(f)
    road_polys = {
        rid: [to_xy(pt[0], pt[1]) for pt in pts]
        for rid, pts in geom.items()
        if rid != "ROUNDABOUT_I2"
    }
    return corridor, geom, road_polys


def match_sim_roads(corridor, road_polys, way_polys, threshold_m=4.0, min_pct=80.0):
    matches = {}
    for r in corridor["roads"]:
        rid = r["id"]
        pts = road_polys[rid]
        best_wid, best_pct = None, 0.0
        for wid, wpoly in way_polys.items():
            pct = 100.0 * sum(1 for (px, py) in pts if dist_pt_poly(px, py, wpoly) <= threshold_m) / len(pts)
            if pct > best_pct:
                best_pct, best_wid = pct, wid
        matches[rid] = (best_wid if best_pct >= min_pct else None, best_pct)
    return matches
