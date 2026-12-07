# Specifications : [Spatial] Global map

**Document history (please add a line when you edit the document)**

| Date       | Editor(s)       | OpenSILEX version   | Comment           |
|------------|-----------------|---------------------|-------------------|
| 07/12/2026 | Maximilian Hart | Vue 3 migration     | Document creation |

> ⚠️ _WARNING_ : This document is incomplete ! You can help by expanding it. ⚠️
>
> Currently covered topics :
>
> - the global map (route `/global-map`) with the sites and facilities of the instance
> - its side panel (list and filters)
> - the open decisions of the Vue 3 migration and the test data
>
> Missing topics :
>
> - the scientific objects layer described in the [previous global map specifications](global-map.md): it doesn't
>   exist in the code of the previous version (see [D4](#open-decisions))
> - the backend problem with the date of the facility locations, handled separately
> - the experiment map, see the [experiment map specifications](experiment-map.md)

## Table of contents

<!-- TOC -->
* [Specifications : [Spatial] Global map](#specifications--spatial-global-map)
  * [Table of contents](#table-of-contents)
  * [Definitions](#definitions)
  * [functional requirements](#functional-requirements)
  * [Business logic](#business-logic)
    * [Access](#access)
    * [Base map](#base-map)
    * [Sites and facilities](#sites-and-facilities)
    * [Zoom levels and clusters](#zoom-levels-and-clusters)
    * [Tool buttons](#tool-buttons)
    * [Selection](#selection)
    * [Side panel: list](#side-panel-list)
    * [Side panel: filters](#side-panel-filters)
    * [Performance](#performance)
    * [Changes from the previous version](#changes-from-the-previous-version)
  * [Open decisions](#open-decisions)
  * [Test data](#test-data)
  * [Documentation](#documentation)
<!-- TOC -->

## Definitions

- **Layer** : the sites, or the facilities, drawn on the map with their own colour.
- **Selected layer** : the layer whose list is shown in the side panel, chosen with the Site / Facility buttons.
- **Cluster** : a dot standing for several sites (or facilities) close to each other, with their number written
  inside.
- **Resolution** : the number of metres represented by one pixel of the map (18 m ≈ zoom level 13, 3 m ≈ zoom
  level 16).

## functional requirements

Users need to locate the sites and facilities of the instance, even when the map is zoomed out, see their details, and
find those hosting some experiments.

- Use case #1: As a user, I want to see all the sites and facilities of the instance that have a location.
- Use case #2: As a user, I want to see them grouped when they are too close to be told apart.
- Use case #3: As a user, I want to find a site or a facility in a list and see it on the map, and the other way round.
- Use case #4: As a user, I want to see the address (or the geometry) of a site or facility, and the facilities of a
  site.
- Use case #5: As a user, I want to keep only the sites or facilities hosting experiments of some projects, species
  or year.
- Use case #6: As a user, I want to change the colour of a layer, hide it, and change the map background.

## Business logic

### Access

- The global map is in the main menu ("Map", with the earth icon), route `/global-map`.
- It needs the **spatial access** right (`spatial-access`). Without it, the menu entry isn't displayed.
- Everything on the map is read only.

### Base map

- The map is 800 px high and fills the width of the page. Zoom is between levels 2 and 22. The map can't be rotated.
- A scale bar and a collapsible attribution of the base map are displayed.
- The base map is OpenStreetMap. The background button switches to aerial imagery and back. The previous version used
  Bing Maps "aerial with labels", with a key written in the code; Bing Maps for Enterprise is being shut down, so the
  aerial imagery must be replaced. See [D1](#open-decisions).

### Sites and facilities

- When the page opens, the sites (`GET /core/sites/with_location`) and the facilities
  (`GET /core/facilities/with_location`) are loaded. Only those with a location are returned: the location of a site
  comes from its address; the location of a facility is its last location.
- Sites are drawn as purple (`#d10bdb`) dots with a white outline.
- Facilities are drawn as orange (`#FF7300`) dots with a white outline, or as their shape (line, polygon) with a thin
  white outline and the colour at 50 % opacity.
- Once the sites are loaded, the map fits them and the side panel opens on the Sites list.
- With no site, the list says "No site found".
- A loading error shows the error toast; the other layer is still displayed.

### Zoom levels and clusters

| Layer       | Individual items                            | Clusters                     |
|-------------|---------------------------------------------|------------------------------|
| Sites       | resolution below 18 m (≈ zoom 13 and above) | resolution of 18 m and above |
| Facilities  | resolution below 3 m (≈ zoom 16 and above)  | resolution of 3 m and above  |

- A cluster is a dot of the colour of its layer, with a white outline and the number of items in white.
- **Clicking a cluster** zooms on the items it contains (each item counts by a point: the point itself, the inner
  point of a polygon, the middle of a line), without going beyond zoom level 17.
- A cluster can't be selected.

### Tool buttons

Above the map:

- **Site** and **Facility** buttons: choose the selected layer. The pressed one shows its list in the side panel (and
  opens the panel if it was closed).
- **Focus** button: fits the map to the items of the selected layer (only the items kept by the filters).
- **Background** button: switches between OpenStreetMap and the aerial imagery.
- The previous version wanted the Facility button disabled until the facilities are drawn individually, but this
  didn't work (it was enabled after the first zoom change, i.e. at once). See [D2](#open-decisions).

### Selection

- **Click** a site or facility on the map: it is selected (red outline, white inside), the selected layer becomes its
  layer, and it moves to the top of the list, highlighted.
- **Click** an item in the list: it is selected on the map and the map zooms on it (max zoom 17, so it is drawn
  individually, not in a cluster). **Click** it again: it is deselected. Clicking its details button doesn't select it.
- Only one item is selected at a time. Clicking an empty part of the map deselects it.

### Side panel: list

- The side panel ("Data management") opens on the left, with a close button, and two tabs: **List** and **Filters**.
- The List tab shows, for the selected layer:
    - its icon and name (Sites / Facilities);
    - a **switch** to show or hide the layer (items and clusters);
    - a **colour picker** for the layer: it recolours its items and its clusters;
    - the list of its items (kept by the filters), by name.
- Each item has a details button that expands:
    - its address (street, city, postal code, country...), or its geometry with a copy button when it has no address;
    - for a site, the links to its facilities (facility details page, in a new tab).
- The site details (address, facilities) are loaded when the details are opened for the first time
  (`GET /core/sites/{uri}`); the facility address too, when it is incomplete (`GET /core/facilities/{uri}`).
- Colour, visibility and filters are not saved: they are lost when leaving the page. See [D3](#open-decisions).

### Side panel: filters

- The Filters tab has three filters, linked to the **experiments** hosted by the sites and facilities (help tooltip:
  "Site filters are linked to the experiments they host"):
    - **projects** (several);
    - **species** (several);
    - **year**.
- **Search** searches the experiments matching the filters and hosted by the facilities of the selected layer
  (`GET /core/experiments` with the filters and the facilities), then keeps:
    - for facilities: the facilities of the experiments found;
    - for sites: the sites hosting at least one facility of the experiments found.
- **All** the experiments found are used (the previous version only used the first 20). See
  [Changes](#changes-from-the-previous-version).
- The map then fits the kept items. Without any filter, the search shows all the items.
- **Reset** clears the filters and shows all the items again.
- The filters apply to the selected layer only. See [D5](#open-decisions).
- A site without facility, or whose facilities host no experiment, is never kept by a search.
- When the language changes, the search is launched again.
- About the suspected bug "the site filter relies on facility lists that only exist once the site details are opened":
  the code says otherwise, `sites/with_location` returns the facilities of each site. To confirm with the
  [test data](#test-data), as the comparison between the facility URIs of the sites and of the experiments (long and
  short URIs) is also to check.

### Performance

The user tests of the previous version show that **zooming out can leave the map loading forever** (seen on the
experiment map). On the global map:

- All the sites and facilities are loaded once; moving the map never loads anything.
- Loading must never block the page; an error shows a toast and keeps the map usable.
- The list must stay fluid with many items (e.g. 1 000 facilities): see [D6](#open-decisions).

### Changes from the previous version

Compared to the Vue 2 version of OpenSILEX:

- The global map is enabled again (it was disabled in the last release).
- Bing Maps is replaced (see [D1](#open-decisions)).
- The filters use all the experiments found (only the first 20 were used, sorted by name).
- Clusters can't be selected (clicking one could select it as an empty item).

## Open decisions

To be decided before the implementation. The current behaviour is the one of the previous version.

| #  | Question | Current behaviour | Options |
|----|----------|-------------------|---------|
| D1 | Aerial imagery | Bing Maps "aerial with labels", key in the code; service being shut down. | a) IGN Géoplateforme orthophotos (France only, free, no key); b) Esri World Imagery (worldwide, terms of use to check, attribution required); c) both, chosen by the location; d) no aerial imagery. Also: should the key-less choice be configurable in `opensilex.yml`? |
| D2 | Facility button and zoom | Meant to be disabled until zoom ≈ 16, but always enabled. | a) always enabled (current real behaviour); b) disabled until the facilities are drawn individually, with a tooltip. |
| D3 | Save colour, visibility, filters? | Lost when leaving the page. | a) keep unsaved; b) keep them for the session. |
| D4 | Scientific objects layer | Described in the previous specifications, not in the code. | a) out of scope of the migration; b) add it (loaded by visible extent from a zoom level). |
| D5 | Filters and layer switch | The filter values stay, but only the layer searched is filtered. | a) keep; b) apply the filters to both layers; c) one set of filters per layer. |
| D6 | Long lists | All items in one list. | a) keep; b) virtual list (Naive UI); c) add a name search in the list. |
| D7 | Hidden layer and selection | A hidden layer's items stay in the list and can be clicked. | a) keep; b) disable the list when the layer is hidden. |

## Test data

To be created on a test instance (e.g. with `opensilex dev install`). Addresses are geocoded by the server to locate
the sites.

**Users**

| Login             | Rights                       | Used to check |
|-------------------|------------------------------|---------------|
| `admin`           | administrator                | everything |
| `map.reader`      | with spatial access          | the whole page |
| `map.nospatial`   | without spatial access       | no menu entry, no access to `/global-map` |

**Sites**

| Name              | Address                                              | Facilities                         | Used to check |
|-------------------|------------------------------------------------------|------------------------------------|---------------|
| `Site-Lavalette`  | 2 place Pierre Viala, 34060 Montpellier, France      | `Greenhouse-1`, `Field-Mauguio`    | site details, facility links, filters |
| `Site-Montpellier-2` | 2 place Viala, 34000 Montpellier, France (≈ 1 km away) | none                            | cluster with `Site-Lavalette`, never kept by a filter |
| `Site-Bordeaux`   | 71 avenue Edouard Bourlaux, 33140 Villenave-d'Ornon, France | `Vineyard-B`                 | second cluster, focus |
| `Site-NoAddress`  | none                                                 | none                               | not displayed |

**Facilities**

| Name             | Location                                                                                  | Hosts         |
|------------------|-------------------------------------------------------------------------------------------|---------------|
| `Greenhouse-1`   | `POINT(3.85450 43.61720)`                                                                 | `MAP-FIELD`   |
| `Field-Mauguio`  | `POLYGON((3.96000 43.61000, 3.97000 43.61000, 3.97000 43.61600, 3.96000 43.61600, 3.96000 43.61000))` | `MAP-LONG` |
| `Vineyard-B`     | address in Villenave-d'Ornon                                                              | `MAP-ONGOING` |
| `Storage-Empty`  | `POINT(3.85460 43.61730)` (≈ 10 m from `Greenhouse-1`)                                    | nothing       |
| `Facility-NoLoc` | no address, no location                                                                   | nothing       |

**Experiments** (same as the [experiment map test data](experiment-map.md#test-data))

| Name          | Project    | Species | Year | Facilities      |
|---------------|------------|---------|------|-----------------|
| `MAP-FIELD`   | `PRJ-A`    | maize   | 2025 | `Greenhouse-1`  |
| `MAP-LONG`    | `PRJ-B`    | wheat   | 2023 | `Field-Mauguio` |
| `MAP-ONGOING` | `PRJ-A`    | grape   | 2026 | `Vineyard-B`    |
| `AAA-01` to `AAA-25` | `PRJ-MANY` | maize | 2025 | `Vineyard-B` |

Expected filter results: project `PRJ-A` → sites `Site-Lavalette` and `Site-Bordeaux`, facilities `Greenhouse-1` and
`Vineyard-B`; species wheat → `Site-Lavalette` / `Field-Mauguio`; year 2026 → `Site-Bordeaux` / `Vineyard-B`; species maize → both
`Site-Lavalette` and `Site-Bordeaux` (`MAP-FIELD` comes after the 25 `AAA-…` experiments by name: the previous
version, limited to 20 experiments, misses `Site-Lavalette`).

## Documentation

- see the [previous global map specifications](global-map.md)
- see the [experiment map specifications](experiment-map.md)
