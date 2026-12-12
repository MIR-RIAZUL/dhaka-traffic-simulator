# OSM Transition Audit

Classification of all 48 simulator road-to-road transitions against OSM XML (`logs/osm-junctions/`).

## Summary Counts

- **NO_CONNECTION**: 17
- **SHARED_MID**: 4
- **SHARED_RING**: 12
- **SHARED_START**: 7
- **UNMATCHED**: 3
- **VIA_LINK**: 5

## Full Transition Table

| Junction | Incoming | Outgoing | In OSM Way | Out OSM Way | Class | Detail | Sim Gap (m) | Sim Entry Pos (m) |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | ---: | ---: |
| I1 | `R_MAIN_SB_0` | `R_MAIN_SB_1` | `142049043` | `528310084` | `NO_CONNECTION` | route=110.10 m | 39.94 | 0.00 |
| I1 | `R_MAIN_SB_0` | `R_FG_W_OUT` | `142049043` | `26642183` | `SHARED_START` | node=1554752677 | 0.00 | 0.00 |
| I1 | `R_MAIN_SB_0` | `R_FG_SW_OUT` | `142049043` | `None` | `UNMATCHED` | in_way=142049043, out_way=None | 0.38 | 0.00 |
| I1 | `R_MAIN_NB_1` | `R_MAIN_NB_0` | `528310083` | `13848342` | `NO_CONNECTION` | route=84.03 m | 64.08 | 0.00 |
| I1 | `R_MAIN_NB_1` | `R_FG_W_OUT` | `528310083` | `26642183` | `SHARED_START` | node=1554752677 | 0.00 | 0.00 |
| I1 | `R_MAIN_NB_1` | `R_FG_SW_OUT` | `528310083` | `None` | `UNMATCHED` | in_way=528310083, out_way=None | 0.38 | 0.00 |
| I1 | `R_FG_W_IN` | `R_MAIN_NB_0` | `343016048` | `13848342` | `VIA_LINK` | way=698209679 (13.92 m) | 13.84 | 0.00 |
| I1 | `R_FG_W_IN` | `R_MAIN_SB_1` | `343016048` | `528310084` | `NO_CONNECTION` | route=39.99 m | 36.21 | 0.00 |
| I1 | `R_FG_W_IN` | `R_FG_SW_OUT` | `343016048` | `None` | `UNMATCHED` | in_way=343016048, out_way=None | 70.42 | 0.00 |
| I1 | `R_FG_SW_IN` | `R_MAIN_NB_0` | `511980874` | `13848342` | `NO_CONNECTION` | route=137.04 m | 116.08 | 0.00 |
| I1 | `R_FG_SW_IN` | `R_MAIN_SB_1` | `511980874` | `528310084` | `NO_CONNECTION` | route=163.11 m | 90.56 | 0.00 |
| I1 | `R_FG_SW_IN` | `R_FG_W_OUT` | `511980874` | `26642183` | `NO_CONNECTION` | route=53.01 m | 53.01 | 0.00 |
| I2 | `R_MAIN_SB_1` | `R_MAIN_SB_2` | `528310084` | `155271803` | `SHARED_RING` | ring_arc=37.64 m (318321916->318321932) | 33.47 | 0.00 |
| I2 | `R_MAIN_SB_1` | `R_KB_E_OUT` | `528310084` | `188459714` | `SHARED_RING` | ring_arc=12.65 m (318321916->318321939) | 12.47 | 0.00 |
| I2 | `R_MAIN_SB_1` | `R_KB_W_OUT` | `528310084` | `402366745` | `SHARED_RING` | ring_arc=93.85 m (318321916->318321922) | 40.64 | 0.00 |
| I2 | `R_MAIN_NB_2` | `R_MAIN_NB_1` | `235293033` | `528310083` | `SHARED_RING` | ring_arc=64.99 m (3003410491->2446124121) | 45.33 | 0.00 |
| I2 | `R_MAIN_NB_2` | `R_KB_E_OUT` | `235293033` | `188459714` | `SHARED_RING` | ring_arc=97.62 m (3003410491->318321939) | 38.77 | 0.00 |
| I2 | `R_MAIN_NB_2` | `R_KB_W_OUT` | `235293033` | `402366745` | `SHARED_RING` | ring_arc=35.17 m (3003410491->318321922) | 31.87 | 0.00 |
| I2 | `R_KB_E_IN` | `R_MAIN_NB_1` | `33791740` | `528310083` | `SHARED_RING` | ring_arc=100.45 m (2478209117->2446124121) | 37.13 | 0.00 |
| I2 | `R_KB_E_IN` | `R_MAIN_SB_2` | `33791740` | `155271803` | `SHARED_RING` | ring_arc=14.42 m (2478209117->318321932) | 14.17 | 0.00 |
| I2 | `R_KB_E_IN` | `R_KB_W_OUT` | `33791740` | `402366745` | `SHARED_RING` | ring_arc=70.62 m (2478209117->318321922) | 45.84 | 0.00 |
| I2 | `R_KB_W_IN` | `R_MAIN_NB_1` | `511980877` | `528310083` | `SHARED_RING` | ring_arc=17.80 m (1313566015->2446124121) | 17.40 | 0.00 |
| I2 | `R_KB_W_IN` | `R_MAIN_SB_2` | `511980877` | `155271803` | `SHARED_RING` | ring_arc=75.42 m (1313566015->318321932) | 45.57 | 0.00 |
| I2 | `R_KB_W_IN` | `R_KB_E_OUT` | `511980877` | `188459714` | `SHARED_RING` | ring_arc=50.43 m (1313566015->318321939) | 40.90 | 0.00 |
| I3 | `R_MAIN_SB_2` | `R_MAIN_SB_3` | `155271803` | `691209729` | `SHARED_START` | node=2320185600 | 9.49 | 0.00 |
| I3 | `R_MAIN_SB_2` | `R_BM_E_OUT` | `155271803` | `343245804` | `SHARED_START` | node=2320185600 | 10.66 | 0.00 |
| I3 | `R_MAIN_SB_2` | `R_BM_W_OUT` | `155271803` | `223077997` | `SHARED_MID` | node=2320185600, s=0.00 m | 0.00 | 0.00 |
| I3 | `R_MAIN_NB_3` | `R_MAIN_NB_2` | `235293033` | `235293033` | `SHARED_MID` | node=1720308864, s=0.00 m | 0.00 | 0.00 |
| I3 | `R_MAIN_NB_3` | `R_BM_E_OUT` | `235293033` | `343245804` | `NO_CONNECTION` | route=35.96 m | 28.23 | 0.00 |
| I3 | `R_MAIN_NB_3` | `R_BM_W_OUT` | `235293033` | `223077997` | `NO_CONNECTION` | route=25.30 m | 18.32 | 0.00 |
| I3 | `R_BM_E_IN` | `R_MAIN_NB_2` | `367207873` | `235293033` | `NO_CONNECTION` | route=26.77 m | 26.77 | 0.00 |
| I3 | `R_BM_E_IN` | `R_MAIN_SB_3` | `367207873` | `691209729` | `NO_CONNECTION` | route=10.43 m | 10.43 | 0.00 |
| I3 | `R_BM_E_IN` | `R_BM_W_OUT` | `367207873` | `223077997` | `NO_CONNECTION` | route=52.07 m | 14.30 | 0.00 |
| I3 | `R_BM_W_IN` | `R_MAIN_NB_2` | `156019127` | `235293033` | `NO_CONNECTION` | route=16.35 m | 16.35 | 0.00 |
| I3 | `R_BM_W_IN` | `R_MAIN_SB_3` | `156019127` | `691209729` | `SHARED_MID` | node=225181943, s=0.00 m | 0.00 | 0.00 |
| I3 | `R_BM_W_IN` | `R_BM_E_OUT` | `156019127` | `343245804` | `NO_CONNECTION` | route=52.30 m | 14.27 | 0.00 |
| I4 | `R_MAIN_SB_3` | `R_MAIN_SB_4` | `691209729` | `24403714` | `NO_CONNECTION` | route=6.07 m | 6.07 | 0.00 |
| I4 | `R_MAIN_SB_3` | `R_SB_E_OUT` | `691209729` | `691209737` | `SHARED_MID` | node=10016425302, s=6.41 m | 6.41 | 0.00 |
| I4 | `R_MAIN_SB_3` | `R_SB_W_OUT` | `691209729` | `691209726` | `NO_CONNECTION` | route=16.15 m | 14.04 | 0.00 |
| I4 | `R_MAIN_NB_4` | `R_MAIN_NB_3` | `142214388` | `235293033` | `SHARED_START` | node=1720308788 | 6.20 | 0.00 |
| I4 | `R_MAIN_NB_4` | `R_SB_E_OUT` | `142214388` | `691209737` | `VIA_LINK` | way=1093622657 (38.97 m) | 9.02 | 0.00 |
| I4 | `R_MAIN_NB_4` | `R_SB_W_OUT` | `142214388` | `691209726` | `VIA_LINK` | way=1093622657 (38.97 m) | 8.39 | 0.00 |
| I4 | `R_SB_E_IN` | `R_MAIN_NB_3` | `691209734` | `235293033` | `NO_CONNECTION` | route=15.37 m | 13.36 | 0.00 |
| I4 | `R_SB_E_IN` | `R_MAIN_SB_4` | `691209734` | `24403714` | `VIA_LINK` | way=1093622657 (38.97 m) | 9.04 | 0.00 |
| I4 | `R_SB_E_IN` | `R_SB_W_OUT` | `691209734` | `691209726` | `SHARED_START` | node=10016425278 | 0.00 | 0.00 |
| I4 | `R_SB_W_IN` | `R_MAIN_NB_3` | `691209732` | `235293033` | `NO_CONNECTION` | route=16.24 m | 5.91 | 0.00 |
| I4 | `R_SB_W_IN` | `R_MAIN_SB_4` | `691209732` | `24403714` | `VIA_LINK` | way=1093622657 (38.97 m) | 8.76 | 0.00 |
| I4 | `R_SB_W_IN` | `R_SB_E_OUT` | `691209732` | `691209737` | `SHARED_START` | node=2320154919 | 0.00 | 0.00 |

## Node 1554752677 Endpoint Ways (`R_FG_SW_OUT` Investigation)

| OSM Way | Endpoint | `highway` | `name` | `oneway` | Length (m) |
| :--- | :--- | :--- | :--- | :--- | ---: |
| `142049043` | START | `trunk` | বিমানবন্দর সড়ক | `yes` | 655.97 |
| `26642183` | START | `trunk` | ইন্দিরা রোড | `yes` | 639.33 |
| `528310083` | END | `trunk` | কাজী নজরুল ইসলাম সরণী | `yes` | 988.53 |

## Direction Audit (26 Sim Roads vs Matched OSM Ways)

- **OPPOSITE**: 4
- **SAME**: 21
- **UNMATCHED**: 1

| Sim Road | OSM Way | `oneway` | Direction Match |
| :--- | :--- | :--- | :--- |
| `R_MAIN_SB_0` | `142049043` | `yes` | `OPPOSITE` |
| `R_MAIN_NB_0` | `13848342` | `yes` | `OPPOSITE` |
| `R_MAIN_SB_1` | `528310084` | `yes` | `SAME` |
| `R_MAIN_NB_1` | `528310083` | `yes` | `SAME` |
| `R_MAIN_SB_2` | `155271803` | `yes` | `SAME` |
| `R_MAIN_NB_2` | `235293033` | `yes` | `SAME` |
| `R_MAIN_SB_3` | `691209729` | `yes` | `SAME` |
| `R_MAIN_NB_3` | `235293033` | `yes` | `SAME` |
| `R_MAIN_SB_4` | `24403714` | `yes` | `SAME` |
| `R_MAIN_NB_4` | `142214388` | `yes` | `SAME` |
| `R_FG_W_IN` | `343016048` | `yes` | `SAME` |
| `R_FG_W_OUT` | `26642183` | `yes` | `SAME` |
| `R_FG_SW_IN` | `511980874` | `yes` | `SAME` |
| `R_FG_SW_OUT` | `UNMATCHED` | `-` | `UNMATCHED` |
| `R_KB_E_IN` | `33791740` | `yes` | `SAME` |
| `R_KB_E_OUT` | `188459714` | `yes` | `SAME` |
| `R_KB_W_IN` | `511980877` | `yes` | `SAME` |
| `R_KB_W_OUT` | `402366745` | `yes` | `SAME` |
| `R_BM_E_IN` | `367207873` | `yes` | `SAME` |
| `R_BM_E_OUT` | `343245804` | `yes` | `SAME` |
| `R_BM_W_IN` | `156019127` | `yes` | `OPPOSITE` |
| `R_BM_W_OUT` | `223077997` | `yes` | `OPPOSITE` |
| `R_SB_E_IN` | `691209734` | `yes` | `SAME` |
| `R_SB_E_OUT` | `691209737` | `yes` | `SAME` |
| `R_SB_W_IN` | `691209732` | `yes` | `SAME` |
| `R_SB_W_OUT` | `691209726` | `yes` | `SAME` |

### `OPPOSITE` Roads Detail

- `R_MAIN_SB_0` (way `142049043`, `oneway=yes`): sim `(23.75978, 90.38957) -> (23.75847, 90.38994)`; OSM node `1554752677` `(23.75847, 90.38994) -> 10027077018 (23.76429, 90.38896)`
- `R_MAIN_NB_0` (way `13848342`, `oneway=yes`): sim `(23.75905, 90.38989) -> (23.75980, 90.38967)`; OSM node `1554731343` `(23.76430, 90.38910) -> 292225029 (23.75905, 90.38989)`
- `R_BM_W_IN` (way `156019127`, `oneway=yes`): sim `(23.74571, 90.39365) -> (23.74588, 90.39477)`; OSM node `225181943` `(23.74588, 90.39477) -> 3501255628 (23.74592, 90.39260)`
- `R_BM_W_OUT` (way `223077997`, `oneway=yes`): sim `(23.74596, 90.39475) -> (23.74581, 90.39354)`; OSM node `372746954` `(23.74600, 90.39261) -> 2320185600 (23.74596, 90.39475)`

## Unmatched OSM Highway Ways Within 150 m of `N_FG`

| Way ID | `highway` | `oneway` | Nearest Node to `N_FG` (m) | Length (m) | First Node | Last Node | Name |
| :--- | :--- | :--- | ---: | ---: | :--- | :--- | :--- |
| `1558255166` | `motorway_link` | `yes` | 7.3 | 403.8 | `(23.75765, 90.39200)` | `(23.75847, 90.38827)` |  |
| `1561039838` | `pedestrian` | `` | 9.5 | 164.5 | `(23.75820, 90.39037)` | `(23.75820, 90.39037)` | Farmgate Foot Over-Bridge |
| `1561039839` | `steps` | `` | 19.3 | 11.8 | `(23.75839, 90.38977)` | `(23.75839, 90.38965)` |  |
| `1561039840` | `steps` | `` | 20.7 | 11.9 | `(23.75836, 90.38965)` | `(23.75837, 90.38977)` |  |
| `1561039841` | `steps` | `` | 21.3 | 4.9 | `(23.75832, 90.38980)` | `(23.75828, 90.38980)` |  |
| `223100430` | `trunk` | `yes` | 30.3 | 108.0 | `(23.75883, 90.38998)` | `(23.75799, 90.39026)` |  |
| `33783092` | `trunk` | `yes` | 39.7 | 120.8 | `(23.75905, 90.38989)` | `(23.75819, 90.39034)` | কাজী নজরুল ইসলাম সরণী |
| `1561039842` | `steps` | `` | 46.8 | 8.3 | `(23.75822, 90.39032)` | `(23.75829, 90.39035)` |  |
| `1561039843` | `steps` | `` | 48.5 | 8.1 | `(23.75822, 90.39033)` | `(23.75828, 90.39037)` |  |
| `1561039844` | `footway` | `` | 51.6 | 18.8 | `(23.75821, 90.39037)` | `(23.75822, 90.39050)` |  |
| `296533950` | `tertiary` | `` | 53.2 | 459.4 | `(23.75617, 90.39402)` | `(23.75837, 90.39045)` | Satrasta Road |
| `33783094` | `residential` | `` | 53.2 | 724.7 | `(23.75837, 90.39045)` | `(23.76324, 90.39507)` | Nakhalpara Road |
| `1561039845` | `steps` | `` | 58.4 | 19.3 | `(23.75822, 90.39050)` | `(23.75826, 90.39046)` |  |
| `698209679` | `trunk` | `yes` | 64.4 | 13.9 | `(23.75908, 90.38976)` | `(23.75905, 90.38989)` | বিমানবন্দর সড়ক |
| `223100550` | `trunk_link` | `yes` | 67.6 | 143.5 | `(23.75704, 90.39048)` | `(23.75790, 90.39017)` |  |
| `723183859` | `residential` | `` | 74.1 | 287.5 | `(23.75913, 90.38984)` | `(23.76120, 90.39015)` |  |
| `1055297794` | `trunk` | `yes` | 91.1 | 606.2 | `(23.75897, 90.38380)` | `(23.75932, 90.38968)` |  |
| `737473714` | `steps` | `` | 106.5 | 12.7 | `(23.75953, 90.38979)` | `(23.75942, 90.38983)` |  |
| `737473715` | `steps` | `` | 107.5 | 11.9 | `(23.75947, 90.38953)` | `(23.75937, 90.38955)` |  |
| `698180281` | `living_street` | `` | 111.3 | 15.4 | `(23.75826, 90.38884)` | `(23.75840, 90.38885)` |  |
| `296558614` | `living_street` | `` | 114.0 | 420.4 | `(23.75814, 90.38693)` | `(23.75624, 90.38870)` | ইন্দিরা রোড |
| `343023581` | `pedestrian` | `` | 119.0 | 27.1 | `(23.75947, 90.38953)` | `(23.75953, 90.38979)` | Foot Over Bridge |
| `343023584` | `steps` | `` | 119.0 | 11.7 | `(23.75964, 90.38978)` | `(23.75953, 90.38979)` |  |
| `343023587` | `steps` | `` | 119.2 | 10.3 | `(23.75956, 90.38950)` | `(23.75947, 90.38953)` |  |

## Demand Share for `R_MAIN_SB_0 -> R_MAIN_SB_1` and `NO_CONNECTION` Pairs

Routing rule (`VehicleSpawner.java:189-231, 286-306`, `SimulationEngine.java:690-692, 759-778`): each vehicle is assigned a fixed full route at spawn by picking an entry arm proportional to `peakVehiclesPerHour` in `profiles/demand.json`, then picking uniformly at random among that entry arm's configured routes (`1/N` per route). At junctions, vehicles follow their assigned route deterministically.

| Pair | Incoming Arm Flow (veh/h) | Share of Arm (%) | Peak Flow (veh/h) |
| :--- | ---: | ---: | ---: |
| `R_MAIN_SB_0 -> R_MAIN_SB_1` | 3800.0 | 100.0% | 3800.0 |
| `R_MAIN_NB_1 -> R_MAIN_NB_0` | 4950.0 | 65.7% | 3250.0 |
| `R_FG_W_IN -> R_MAIN_SB_1` | 1650.0 | 100.0% | 1650.0 |
| `R_FG_SW_IN -> R_MAIN_NB_0` | 1050.0 | 0.0% | 0.0 |
| `R_FG_SW_IN -> R_MAIN_SB_1` | 1050.0 | 100.0% | 1050.0 |
| `R_FG_SW_IN -> R_FG_W_OUT` | 1050.0 | 0.0% | 0.0 |
| `R_MAIN_NB_3 -> R_BM_E_OUT` | 6850.0 | 25.5% | 1750.0 |
| `R_MAIN_NB_3 -> R_BM_W_OUT` | 6850.0 | 24.1% | 1650.0 |
| `R_BM_E_IN -> R_MAIN_NB_2` | 1250.0 | 100.0% | 1250.0 |
| `R_BM_E_IN -> R_MAIN_SB_3` | 1250.0 | 0.0% | 0.0 |
| `R_BM_E_IN -> R_BM_W_OUT` | 1250.0 | 0.0% | 0.0 |
| `R_BM_W_IN -> R_MAIN_NB_2` | 1150.0 | 0.0% | 0.0 |
| `R_BM_W_IN -> R_BM_E_OUT` | 1150.0 | 0.0% | 0.0 |
| `R_MAIN_SB_3 -> R_MAIN_SB_4` | 4900.0 | 62.2% | 3050.0 |
| `R_MAIN_SB_3 -> R_SB_W_OUT` | 4900.0 | 0.0% | 0.0 |
| `R_SB_E_IN -> R_MAIN_NB_3` | 1650.0 | 100.0% | 1650.0 |
| `R_SB_W_IN -> R_MAIN_NB_3` | 1700.0 | 100.0% | 1700.0 |

## Post-Swap Audit (`R_MAIN_SB_0 <-> R_MAIN_NB_0`, `R_BM_W_IN <-> R_BM_W_OUT`)

Re-run against `data/osm/*.osm` after rebuilding `R_MAIN_SB_0` (`13848342`), `R_MAIN_NB_0` (`142049043`), `R_BM_W_IN` (`223077997`), and `R_BM_W_OUT` (`156019127`).

```text
Direction SUMMARY: {'SAME': 25, 'UNMATCHED': 1}
I1 | R_MAIN_SB_0  -> R_MAIN_SB_1  | SHARED_START  | gap= 26.07 m | node=292225029
I1 | R_MAIN_NB_1  -> R_MAIN_NB_0  | SHARED_START  | gap=  0.00 m | node=1554752677
Transition COUNTS: {'NO_CONNECTION': 15, 'SHARED_MID': 4, 'SHARED_RING': 12, 'SHARED_START': 10, 'UNMATCHED': 3, 'VIA_LINK': 4}

Top 12 gaps:
I1 | R_FG_SW_IN   -> R_MAIN_SB_1  | gap= 90.56 m
I1 | R_FG_W_IN    -> R_FG_SW_OUT  | gap= 70.42 m
I1 | R_FG_W_IN    -> R_MAIN_NB_0  | gap= 70.10 m
I1 | R_MAIN_SB_0  -> R_FG_SW_OUT  | gap= 64.44 m
I1 | R_MAIN_SB_0  -> R_FG_W_OUT   | gap= 64.08 m
I1 | R_FG_SW_IN   -> R_MAIN_NB_0  | gap= 53.01 m
I1 | R_FG_SW_IN   -> R_FG_W_OUT   | gap= 53.01 m
I2 | R_KB_E_IN    -> R_KB_W_OUT   | gap= 45.84 m
I2 | R_KB_W_IN    -> R_MAIN_SB_2  | gap= 45.57 m
I2 | R_MAIN_NB_2  -> R_MAIN_NB_1  | gap= 45.33 m
I2 | R_KB_W_IN    -> R_KB_E_OUT   | gap= 40.90 m
I2 | R_MAIN_SB_1  -> R_KB_W_OUT   | gap= 40.64 m
```
