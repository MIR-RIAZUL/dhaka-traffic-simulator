from collections import defaultdict
from common import load_osm, load_sim_network, match_sim_roads, to_xy


def main():
    osm_nodes, way_nodes, way_tags, way_polys, _ = load_osm()
    corridor, geom, road_polys = load_sim_network()
    road_matches = match_sim_roads(corridor, road_polys, way_polys)

    counts = defaultdict(int)
    opp_rows = []
    for r in corridor["roads"]:
        rid = r["id"]
        wid, pct = road_matches[rid]
        if wid is None:
            counts["UNMATCHED"] += 1
            print(f"{rid:14s} | UNMATCHED ({pct:.1f}%)")
            continue
        tags = way_tags[wid]
        ow = tags.get("oneway", "")
        is_rb = tags.get("junction", "") == "roundabout"
        pts_xy = road_polys[rid]
        sim_dx = pts_xy[-1][0] - pts_xy[0][0]
        sim_dy = pts_xy[-1][1] - pts_xy[0][1]

        nds = way_nodes[wid]
        w0_xy = to_xy(*osm_nodes[nds[0]])
        w1_xy = to_xy(*osm_nodes[nds[-1]])
        osm_dx = w1_xy[0] - w0_xy[0]
        osm_dy = w1_xy[1] - w0_xy[1]

        if ow in ("yes", "1", "true") or (is_rb and ow != "no"):
            cls = "SAME" if (sim_dx * osm_dx + sim_dy * osm_dy) >= 0 else "OPPOSITE"
        elif ow == "-1":
            cls = "SAME" if (sim_dx * (-osm_dx) + sim_dy * (-osm_dy)) >= 0 else "OPPOSITE"
        else:
            cls = "BIDIRECTIONAL"

        counts[cls] += 1
        print(f"{rid:14s} | way={wid:10s} | ow={ow or '(none)':6s} | {cls}")
        if cls == "OPPOSITE":
            opp_rows.append((rid, wid, geom[rid][0], geom[rid][-1], nds[0], osm_nodes[nds[0]], nds[-1], osm_nodes[nds[-1]]))

    print("SUMMARY:", dict(sorted(counts.items())))
    for row in opp_rows:
        print("OPPOSITE:", row)


if __name__ == "__main__":
    main()
