import heapq
import math
from collections import defaultdict
from common import load_osm, load_sim_network, match_sim_roads, project_onto_poly, to_xy


def main():
    osm_nodes, way_nodes, way_tags, way_polys, node_to_ways = load_osm()
    corridor, _, road_polys = load_sim_network()
    road_matches = {rid: wid for rid, (wid, _) in match_sim_roads(corridor, road_polys, way_polys).items()}

    adj = defaultdict(list)
    way_len = {}
    for wid, nds in way_nodes.items():
        tags = way_tags[wid]
        ow = tags.get("oneway", "")
        is_rb = tags.get("junction", "") == "roundabout"
        fwd = ow in ("yes", "1", "true") or (is_rb and ow != "no")
        rev = ow == "-1"
        wlen = 0.0
        for i in range(len(nds) - 1):
            u, v = nds[i], nds[i + 1]
            ux, uy = to_xy(*osm_nodes[u])
            vx, vy = to_xy(*osm_nodes[v])
            d = math.hypot(vx - ux, vy - uy)
            wlen += d
            if rev:
                adj[v].append((u, d, wid))
            elif fwd:
                adj[u].append((v, d, wid))
            else:
                adj[u].append((v, d, wid))
                adj[v].append((u, d, wid))
        way_len[wid] = wlen

    def dijkstra(src, dst, max_dist=300.0):
        if src == dst:
            return 0.0
        pq = [(0.0, src)]
        seen = {}
        while pq:
            d, u = heapq.heappop(pq)
            if d > max_dist:
                return None
            if u == dst:
                return d
            if u in seen and seen[u] <= d:
                continue
            seen[u] = d
            for v, w, _ in adj[u]:
                nd = d + w
                if nd <= max_dist and (v not in seen or nd < seen[v]):
                    heapq.heappush(pq, (nd, v))
        return None

    ring_nds = way_nodes["565194019"]
    ring_cum = [0.0]
    for i in range(len(ring_nds) - 1):
        ux, uy = to_xy(*osm_nodes[ring_nds[i]])
        vx, vy = to_xy(*osm_nodes[ring_nds[i + 1]])
        ring_cum.append(ring_cum[-1] + math.hypot(vx - ux, vy - uy))
    ring_total = ring_cum[-1]

    def ring_arc(n1, n2):
        if n1 not in ring_nds or n2 not in ring_nds:
            return None
        d = ring_cum[ring_nds.index(n2)] - ring_cum[ring_nds.index(n1)]
        return d + ring_total if d < 0 else d

    def nearest_node_on_way(wid, pt_xy):
        return min(
            way_nodes[wid],
            key=lambda nid: math.hypot(pt_xy[0] - to_xy(*osm_nodes[nid])[0], pt_xy[1] - to_xy(*osm_nodes[nid])[1]),
        )

    roads_by_to = defaultdict(list)
    roads_by_from = defaultdict(list)
    for r in corridor["roads"]:
        roads_by_to[r["toNodeId"]].append(r)
        roads_by_from[r["fromNodeId"]].append(r)

    counts = defaultdict(int)
    for inter in corridor["intersections"]:
        nid = inter["nodeId"]
        for in_r in roads_by_to[nid]:
            for out_r in roads_by_from[nid]:
                if in_r["id"] == out_r["id"] or in_r["fromNodeId"] == out_r["toNodeId"]:
                    continue
                in_id, out_id = in_r["id"], out_r["id"]
                in_end = road_polys[in_id][-1]
                out_start = road_polys[out_id][0]
                gap = math.hypot(in_end[0] - out_start[0], in_end[1] - out_start[1])
                in_wid, out_wid = road_matches[in_id], road_matches[out_id]

                if in_wid is None or out_wid is None:
                    cls, detail = "UNMATCHED", f"in={in_wid}, out={out_wid}"
                else:
                    in_nd = nearest_node_on_way(in_wid, in_end)
                    out_nd = nearest_node_on_way(out_wid, out_start)
                    out_nds = way_nodes[out_wid]
                    if in_nd == out_nds[0]:
                        cls, detail = "SHARED_START", f"node={in_nd}"
                    elif in_nd in out_nds and in_nd != out_nds[0]:
                        nx, ny = to_xy(*osm_nodes[in_nd])
                        _, s_proj = project_onto_poly(nx, ny, road_polys[out_id])
                        cls, detail = "SHARED_MID", f"node={in_nd}, s={s_proj:.2f} m"
                    elif "565194019" in node_to_ways[in_nd] and "565194019" in node_to_ways[out_nd]:
                        cls, detail = "SHARED_RING", f"arc={ring_arc(in_nd, out_nd):.2f} m"
                    else:
                        via = None
                        for _, _, lwid in adj[in_nd]:
                            if way_len[lwid] <= 40.0 and out_nd in way_nodes[lwid]:
                                lnds = way_nodes[lwid]
                                ltags = way_tags[lwid]
                                ow = ltags.get("oneway", "")
                                is_rb = ltags.get("junction", "") == "roundabout"
                                fwd = ow in ("yes", "1", "true") or (is_rb and ow != "no")
                                rev = ow == "-1"
                                i1, i2 = lnds.index(in_nd), lnds.index(out_nd)
                                if (not fwd and not rev) or (fwd and i1 < i2) or (rev and i1 > i2):
                                    via = (lwid, way_len[lwid])
                                    break
                        if via is not None:
                            cls, detail = "VIA_LINK", f"way={via[0]} ({via[1]:.2f} m)"
                        else:
                            sp = dijkstra(in_nd, out_nd, 300.0)
                            cls = "NO_CONNECTION"
                            detail = f"route={sp:.2f} m" if sp is not None else "UNREACHABLE (>300 m)"
                counts[cls] += 1
                print(f"{inter['id']} | {in_id:12s} -> {out_id:12s} | {cls:13s} | gap={gap:6.2f} m | {detail}")

    print("COUNTS:", dict(sorted(counts.items())))


if __name__ == "__main__":
    main()
