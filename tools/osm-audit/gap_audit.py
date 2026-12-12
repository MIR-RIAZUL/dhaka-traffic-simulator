import math
from collections import defaultdict
from common import load_sim_network


def main():
    corridor, _, road_polys = load_sim_network()
    roads_by_to = defaultdict(list)
    roads_by_from = defaultdict(list)
    for r in corridor["roads"]:
        roads_by_to[r["toNodeId"]].append(r)
        roads_by_from[r["fromNodeId"]].append(r)

    gaps = []
    for inter in corridor["intersections"]:
        nid = inter["nodeId"]
        for in_r in roads_by_to[nid]:
            for out_r in roads_by_from[nid]:
                if in_r["id"] == out_r["id"] or in_r["fromNodeId"] == out_r["toNodeId"]:
                    continue
                p0 = road_polys[in_r["id"]][-1]
                p1 = road_polys[out_r["id"]][0]
                gap = math.hypot(p1[0] - p0[0], p1[1] - p0[1])
                gaps.append((gap, inter["id"], in_r["id"], out_r["id"]))

    gaps.sort(reverse=True)
    for gap, iid, in_id, out_id in gaps[:15]:
        print(f"{iid} | {in_id:12s} -> {out_id:12s} | gap={gap:6.2f} m")


if __name__ == "__main__":
    main()
