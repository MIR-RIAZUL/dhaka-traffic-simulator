# Corridor-Wide OSM Tag Inventory

Source: `data/osm/corridor.osm` (`(c) OpenStreetMap contributors (ODbL)`, fetched `2026-12-12` via `tools/osm-audit/fetch_corridor.py`).

- **File size:** `6346127` bytes
- **Totals:** `24506` nodes, `4468` ways, `38` relations
- **Analysis zone:** within `250 m` of corridor polyline `N_FG - N_KB - N_BM - N_SB`

## 1. Drivable Ways (`199` ways in zone)

| `highway` | Count |
| :--- | ---: |
| `residential` | 54 |
| `service` | 54 |
| `living_street` | 23 |
| `trunk` | 19 |
| `secondary` | 14 |
| `primary` | 9 |
| `trunk_link` | 9 |
| `primary_link` | 6 |
| `secondary_link` | 5 |
| `tertiary` | 3 |
| `motorway_link` | 3 |

### Tag Coverage on Drivable Ways

| Tag | Count | Share (%) |
| :--- | ---: | ---: |
| `lanes` | 53 | 26.6% |
| `lanes:forward` | 0 | 0.0% |
| `lanes:backward` | 0 | 0.0% |
| `width` | 3 | 1.5% |
| `oneway` | 64 | 32.2% |
| `maxspeed` | 21 | 10.6% |
| `surface` | 107 | 53.8% |
| `name` | 66 | 33.2% |
| `bridge` | 3 | 1.5% |
| `tunnel` | 0 | 0.0% |
| `layer` | 5 | 2.5% |
| `turn:lanes` | 0 | 0.0% |
| `sidewalk` | 18 | 9.0% |
| `lit` | 19 | 9.5% |

## 2. Traffic Signals (`6` nodes)

| Node ID | Lat | Lon | Direction Tag | Nearest Junction | Distance (m) |
| :--- | ---: | ---: | :--- | :--- | ---: |
| `225181943` | 23.7458756 | 90.3947740 | `-` | `N_BM` | 20.9 |
| `2320185600` | 23.7459570 | 90.3947461 | `-` | `N_BM` | 27.4 |
| `1720308864` | 23.7458414 | 90.3946178 | `-` | `N_BM` | 35.9 |
| `2320185607` | 23.7459183 | 90.3945913 | `-` | `N_BM` | 40.1 |
| `3501293480` | 23.7412028 | 90.3959349 | `-` | `N_SB` | 336.1 |
| `2446124135` | 23.7414669 | 90.3960671 | `-` | `N_SB` | 365.9 |

## 3. Crossings, Stops & Transit

- **`highway=crossing` (`10` total):**

| `crossing=*` | Count |
| :--- | ---: |
| `uncontrolled` | 9 |
| `zebra` | 1 |

- **`highway=stop`:** `0` | **`highway=give_way`:** `0`
- **`highway=bus_stop`:** `11` — Farmgate Busstop (East);Tejturi Bazar Bus Stop, Farmgate Bus Stop, বাংলা মোটর বাস স্টপ, বাংলা মোটর বাস স্টপ, Tejgaon College Bus Stop, Shahbag P.G. Hospital Bus stop, Shahbagh Rd, Dhaka, Basnhundhara City South Bus Stop, Panthapath, Dhaka, Mosjid Near Farmgate Bus Stand, Indira Road Bus Stop, Farmgate Bus Stop, Kawran Bazaar Bus stop
- **`public_transport=platform`:** `10` — Farmgate Busstop (East);Tejturi Bazar Bus Stop, Farmgate Bus Stop, বাংলা মোটর বাস স্টপ, বাংলা মোটর বাস স্টপ, Shahbag P.G. Hospital Bus stop, Shahbagh Rd, Dhaka, Basnhundhara City South Bus Stop, Panthapath, Dhaka, Mosjid Near Farmgate Bus Stand, Indira Road Bus Stop, Farmgate Bus Stop, Kawran Bazaar Bus stop
- **`railway=station`:** `2` ([('10294553581', 'শাহবাগ'), ('10294576119', 'কারওয়ান বাজার')]) | **`railway=subway_entrance`:** `1` ([('4892566480', '(unnamed)')])

### Metro / Railway Ways in Zone

| Way ID | `railway` | `bridge` | `layer` | Name |
| :--- | :--- | :--- | :--- | :--- |
| `612562211` | `subway` | `viaduct` | `6` | ঢাকা মেট্রো লাইন ৬ |
| `612619083` | `rail` | `-` | `-` | Kamalapur-Tongi Railway |
| `671984898` | `subway` | `viaduct` | `6` | ঢাকা মেট্রো লাইন ৬ |
| `1125768748` | `station` | `-` | `3` | ফার্মগেট মেট্রো স্টেশন |

### Flyover / Bridge Highway Ways (`bridge=yes`)

| Way ID | `highway` | `layer` | Name |
| :--- | :--- | :--- | :--- |
| `223101282` | `footway` | `1` | Foot over Bridge, Farmgate |
| `235293209` | `pedestrian` | `1` | পরীবাগ ফুট ওভার ব্রিজ |
| `236594190` | `footway` | `1` | - |
| `343023581` | `pedestrian` | `1` | Foot Over Bridge |
| `343249097` | `pedestrian` | `1` | বাংলা মোটর ফুট ওভার ব্রিজ |
| `497737416` | `pedestrian` | `1` | Shahbag Footover Bridge |
| `507171179` | `primary` | `1` | Hatirjheel-Karwanbazar Flyover |
| `1172183211` | `motorway_link` | `1` | - |
| `1205211425` | `construction` | `2` | ঢাকা এলিভেটেড এক্সপ্রেসওয়ে |
| `1249807413` | `construction` | `1` | - |
| `1558255166` | `motorway_link` | `1` | - |
| `1561039834` | `steps` | `1` | - |
| `1561039835` | `steps` | `1` | - |
| `1561039836` | `steps` | `1` | - |
| `1561039837` | `steps` | `1` | - |
| `1561039838` | `pedestrian` | `1` | Farmgate Foot Over-Bridge |
| `1561039840` | `steps` | `1` | - |
| `1561039841` | `steps` | `1` | - |
| `1561039843` | `steps` | `1` | - |
| `1561039844` | `footway` | `1` | - |
| `1568247189` | `construction` | `1` | - |
| `1568247191` | `construction` | `1` | - |
| `1568247194` | `construction` | `1` | - |
| `1570770681` | `footway` | `1` | - |
| `1570770682` | `footway` | `1` | - |
| `1570770687` | `footway` | `1` | - |
| `1570770688` | `footway` | `1` | - |

### Barriers & Islands / Dividers

- **Barrier nodes:** {'gate': 15, 'entrance': 1, 'swing_gate': 3, 'block': 3} | **Barrier ways:** {'wall': 7, 'fence': 3}
- **Island nodes:** {} | **Island/divider/roundabout ways:** [('235284732', 'service', 'roundabout', ''), ('235284951', 'service', 'roundabout', ''), ('565194019', 'trunk', 'roundabout', '')]

## 4. Buildings & Land Polygons in Zone

| Category | Count | Details |
| :--- | ---: | :--- |
| `building=*` ways | 1781 | `136` (7.6%) have `building:levels` or `height` |
| `landuse` polygons | 27 | `grass`:8, `residential`:4, `commercial`:4, `flowerbed`:3, `construction`:2, `religious`:1 |
| `leisure` polygons | 24 | `garden`:9, `playground`:6, `park`:3, `swimming_pool`:3, `pitch`:2, `sports_centre`:1 |
| `natural` polygons | 4 | `water`:4 |
| `amenity` polygons | 52 | `place_of_worship`:8, `parking`:7, `marketplace`:6, `hospital`:6, `college`:4, `library`:2 |
