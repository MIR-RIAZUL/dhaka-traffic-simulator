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
