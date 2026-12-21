# Specifications : [Spatial] Experiment map

**Document history (please add a line when you edit the document)**

| Date       | Editor(s)       | OpenSILEX version   | Comment           |
|------------|-----------------|---------------------|-------------------|
| 07/12/2026 | Maximilian Hart | Vue 3 migration     | Document creation |

> ⚠️ _WARNING_ : This document is incomplete ! You can help by expanding it. ⚠️
>
> Currently covered topics :
>
> - the "Map" tab of the experiment details (route `/experiment/map/:uri`)
> - the scientific objects, areas, devices and filters drawn on it
> - the selection, details, edition, deletion, area creation, print, export, events panel, date range and graphic
> - the open decisions of the Vue 3 migration and the test data
>
> Missing topics :
>
> - the backend problems with the dates of the locations (scientific objects, areas, devices), handled separately
> - the global map, see the [global map specifications](global-map-vue3.md)
> - the export itself (files, properties), see the [export specifications](map-Export-shapefiles-geoJson.md)

## Table of contents

<!-- TOC -->
* [Specifications : [Spatial] Experiment map](#specifications--spatial-experiment-map)
  * [Table of contents](#table-of-contents)
  * [Definitions](#definitions)
  * [functional requirements](#functional-requirements)
  * [Business logic](#business-logic)
    * [Access](#access)
    * [Base map and zoom levels](#base-map-and-zoom-levels)
    * [Scientific objects](#scientific-objects)
    * [Areas](#areas)
    * [Devices](#devices)
    * [Hover and selection](#hover-and-selection)
    * [Details popup](#details-popup)
    * [Selection table](#selection-table)
    * [Map panel](#map-panel)
    * [Filters](#filters)
    * [Area creation](#area-creation)
    * [Print](#print)
    * [Export](#export)
    * [Events panel](#events-panel)
    * [Date range](#date-range)
    * [Graphic](#graphic)
    * [Help and legend](#help-and-legend)
    * [Performance](#performance)
    * [Changes from the previous version](#changes-from-the-previous-version)
  * [Open decisions](#open-decisions)
  * [Test data](#test-data)
  * [Documentation](#documentation)
<!-- TOC -->

## Definitions

- **Feature** : one element drawn on the map: a scientific object, an area or a device, with its geometry (point,
  line or polygon).
- **Cluster** : a dot standing for several scientific objects close to each other, with their number written inside
  (see the [cluster specifications](scientific-object/map-Clusters-SO.md)).
- **Structural area** : an area that describes a part of the field (e.g. a zone of the field), with a type.
- **Temporal area** : an area linked to an event (e.g. a hail on a part of the field), instant or with a duration.
- **Filter** : a coloured layer that highlights the scientific objects of a germplasm and/or a factor level.
- **Visible extent** : the part of the world displayed in the map at a given moment.
- **Map panel** : the side panel listing what is drawn on the map (objects, areas, devices, filters) and allowing to
  show or hide it.
- **Events panel** : the side panel listing the events of the temporal areas of the visible extent.

## functional requirements

Users need to see where the scientific objects of an experiment are, what happened on parts of the field (areas,
events), where the devices are, and to act on these elements (see, edit, delete, export, draw a graphic) from the map.

- Use case #1: As a user, I want to see the scientific objects of an experiment that have a location, grouped by type.
- Use case #2: As a user, I want to see the areas and the devices located around them.
- Use case #3: As a user, I want to see the name and the type of an element by hovering it.
- Use case #4: As a user, I want to select one or several elements and see their details.
- Use case #5: As a user with the right, I want to edit or delete the selected elements.
- Use case #6: As a user, I want to show or hide each kind and each type of element.
- Use case #7: As a user, I want to highlight the objects of a germplasm or a factor level with a colour.
- Use case #8: As a user with the right, I want to draw an area and describe it.
- Use case #9: As a user, I want to print the map as a PDF or PNG file.
- Use case #10: As a user, I want to export the selected (or visible) elements as shapefiles or GeoJSON.
- Use case #11: As a user, I want to see the events of the temporal areas and find their area on the map.
- Use case #12: As a user, I want to see the objects and areas of a period of the experiment.
- Use case #13: As a user, I want to draw the data of the selected objects on a graphic.

## Business logic

### Access

- The map is the "Map" tab of the experiment details, route `/experiment/map/:uri`. Any user who can see the
  experiment can see its map.
- The rights only change the actions offered:

| Action                                  | Right needed                                                              |
|-----------------------------------------|---------------------------------------------------------------------------|
| Add an area                             | area modification                                                         |
| Edit a scientific object / area / device| scientific object / area / device modification                           |
| Delete a scientific object / area / device | scientific object / area / device **deletion** (see [D7](#open-decisions)) |
| Everything else                         | none                                                                      |

### Base map and zoom levels

- The map is 700 px high and fills the width of the tab. The base map is OpenStreetMap. A scale bar is displayed.
- The map can't be zoomed out below level 2. It opens at level 3, then fits the scientific objects once they are
  loaded (see below).
- The coordinates of the data are longitude/latitude (WGS 84, EPSG:4326). The map is displayed in Web Mercator
  (EPSG:3857), as OpenStreetMap; the conversions are done by the map, the user never sees them.
- What is drawn depends on the zoom level:

| Zoom level | Scientific objects                 | Areas and devices                                         |
|------------|------------------------------------|-----------------------------------------------------------|
| below 5    | clusters                           | not loaded, cleared from the map; "not visible" in the map panel |
| 5 to 14    | clusters                           | loaded for the visible extent and drawn                   |
| 15 and above | their real shapes                | loaded for the visible extent and drawn                   |

- The thresholds 5 and 15 are the ones of the previous version and are kept ([D3](#open-decisions)).

### Scientific objects

- The objects of the experiment that have a location are loaded once when the tab opens
  (`GET /core/scientific_objects/geometry`, with the experiment), and again when the date range changes.
- Objects without location are ignored. When there is no located object, an information toast says
  "No geolocated scientific objects in this experiment." and the map stays on the world view.
- The objects are grouped by type (e.g. Plot, Plant): one group per type, used by the map panel and the export.
- Once loaded, the map fits all the objects: the highest zoom level at which they are all visible, up to zoom 19 (the
  last level of the OpenStreetMap tiles). The fit only uses the scientific objects, never the areas or devices. The
  **Center** button fits them again.
- Objects keep the default blue style (blue outline, light fill). With clusters, a cluster is a green
  (`#00a38d`) dot with a white outline and the number of objects in white.
- Clusters only contain the objects of the types shown in the map panel. Hiding or showing a type updates them.
- **Clicking a cluster** zooms on the objects it contains (each object counts by a point: the point itself, the
  inner point of a polygon, the middle of a line), without going beyond zoom level 17.
- A cluster can't be selected. Clusters are drawn above the areas and devices and take the mouse: hovering or
  clicking a cluster never hovers or selects the area or device under it.

### Areas

- At zoom 5 and above, every time the map stops moving (pan, zoom, resize), the areas intersecting the visible extent
  are loaded again (`POST /core/area/intersects`, with the visible extent as polygon and the dates of the date range).
  The previous areas are replaced.
- **Areas are not limited to the experiment**: every area of the visible extent is drawn, whatever its context. See
  [D1](#open-decisions).
- Structural areas are drawn with a green outline and a light green fill (40 % opacity); temporal areas with a red
  outline and a grey fill (40 % opacity).
- The date filter sent with the request is ignored by the backend (the filter is commented out with a "to
  upgrade" TODO in `AreaAPI`): all areas are returned. Kept as is, no backend change in this migration.

### Devices

- At zoom 5 and above, every time the map stops moving, the devices located in the visible extent are loaded again
  (`POST /core/positions/geospatializedPosition`, with the visible extent, the device type, and the **experiment**
  start and end dates).
- Devices don't follow the date range, which only applies to the scientific objects (and the areas): its button
  says "Handle scientific objects with date range".
- A device is placed at its last Move event between those dates, as an orange dot with a yellow outline. A device
  appears once, even if it has several Move events.
- At most **500** positions are loaded. Above, the others are silently missing. See [D2](#open-decisions).
- Their names and types are then loaded (`POST /core/devices/by_uris`).
- **Devices are not limited to the experiment**: every device located in the visible extent is drawn. See
  [D1](#open-decisions).

### Hover and selection

- **Hover** an element: its name and type (e.g. "Plot 12 (Plot)") are written in a box at the top-left corner of the
  map. The box is empty when nothing is hovered.
- **Click** an element: it becomes the selection, drawn with the selection style.
- **Shift + click** an element: adds it to or removes it from the selection.
- **Ctrl + drag** (Cmd + drag on macOS): draws a box; the elements of the visible layers that intersect it become the
  selection. Starting a new box clears the selection first.
- **Click** on an empty part of the map: clears the selection.
- **Shift + drag** draws a box to zoom in. **Alt + Shift + drag** rotates the map (the selection box doesn't follow
  the rotation).
- The selection can mix objects, areas and devices. Objects hidden in the map panel can't be selected. See
  [D11](#open-decisions) about the shapes hidden under clusters.
- The selection is kept when the areas and devices are reloaded. See [D12](#open-decisions).

### Details popup

- When **exactly one** element is selected, a popup shows its details, **next to the selected element** (an overlay
  of the map, anchored to the element, which follows it when the map moves) ([D8](#open-decisions)).
- **Scientific object**: its name and type as a link to its details page (new tab), and its properties (as in the
  object details, without the "hosted by" relation), with the geometry and its copy buttons. The details are loaded
  at the selection (`GET /core/scientific_objects/{uri}` in the context of the experiment); the popup shows a spinner
  meanwhile, then the map moves if needed so that the whole popup is visible. The details component shared with the
  object pages always shows the geometry. There is no "View all information" toggle, for any kind of element: the
  popup shows all the details at once.
- **Area**: its name and its type ("Structural area" or "Temporal area"), its author, its description and its geometry.
  Its name isn't a link yet: the area details page isn't migrated (link added with it).
- **Device**: its name and type as a link to the device details page (new tab), its start-up and removal dates and its
  last position: date, facility (as a link to the facility), X/Y/Z, text and geometry (loaded from its Move event).
- The popup closes when the selection changes to zero or several elements.

### Selection table

- When the selection isn't empty, a table under the map lists it, with one row per element:
    - **name**: a link to its details page, in a new tab (object in the context of the experiment, device; areas
      have no link until the area details page is migrated);
    - **type**: the label of its type in the language of the user;
    - **actions**: details, edit, delete.
- **Details** expands the row with the details of the element (same content as the popup, without the name).
- **Edit** (with the modification right of the element) opens:
    - the scientific object form, in the context of the experiment. After the update, the object is loaded again,
      redrawn and kept in the selection;
    - the area form (see [Area creation](#area-creation)), with the area type and the kind of area not editable. After
      the update, the areas are loaded again;
    - the device form. After the update, the areas and devices are loaded again.
- **Delete** (with the deletion right of the element) asks for a confirmation, then deletes the element:
    - a scientific object is deleted **from the experiment** (in the experiment context);
    - after the deletion, a toast confirms it, and the element leaves the map and the selection;
    - a device linked to other data can't be deleted: the error toast says that the device is associated with other
      elements, followed by the message of the server (`LINKED_DEVICE_ERROR`);
    - on any other error, the element stays in the selection and on the map.

### Map panel

- In the previous version, the map panel opened on the left **over the application menu**, and the events panel on
  the right over the page. In Vue 3 there is one panel over the right part of the map, with the tabs "Layers" (this
  section) and "Events" (see [Events panel](#events-panel)). See [D15](#open-decisions).
- The map panel opens when the tab opens. The "Map panel" button opens or closes it.
- It shows a tree with four sections, each with a checkbox and a count:
    - **Scientific objects** (number of located objects), then one line per type with its count;
    - **Areas**, then "Structural area" and "Temporal area" with their counts;
    - **Devices**, then one line per device type with its count;
    - **Filters** (number of filters), then one line per filter (see [Filters](#filters)).
- Below zoom 5, the Areas and Devices sections are greyed out, their count replaced by "not visible", and their
  checkboxes are disabled.
- Unchecking a section hides all its elements; the checkboxes of its types are then disabled. Unchecking a type hides
  the elements of that type. The counts don't change.
- The checkboxes are kept when the areas and devices are reloaded: a hidden type stays hidden.
- Hidden elements can't be selected or exported (unless already in the selection).

### Filters

- "Create filter" (at the bottom of the map panel) opens a form with:
    - a **germplasm** of the experiment (one at most);
    - a **factor level** of the experiment (one at most);
    - a **colour**, random by default;
    - a switch **fill** / **outline**, fill by default.
- At least a germplasm or a factor level is needed; otherwise an error toast says the filter is empty.
- The objects of the experiment matching the germplasm **and** the factor level are searched; the located ones are
  drawn again on top of the map with the colour: as a fill at 50 % opacity, or as an outline.
- The filter is named after the germplasm and the factor level, separated by " - ". Creating a filter with the same
  germplasm and factor level replaces the existing one.
- In the map panel, each filter has a checkbox (show / hide), a colour picker (fill or outline colour, depending on
  its kind) and a delete button. The checkbox of the Filters section shows or hides all the filters at once; it is
  disabled when there is no filter.
- Filters ignore the date range and the zoom level: their shapes are drawn even when the objects are clusters.
- Filters are **not saved**: they are lost when leaving the tab. See [D5](#open-decisions).

### Area creation

- "Add area" (with the area modification right) enters the creation mode: the map gets a grey frame, the other tool
  buttons are hidden, and an "Exit creation mode" button is displayed. Selection is disabled.
- The user draws a polygon by clicking its points and double-clicking the last one. The area form then opens.
- A polygon whose sides cross each other is turned into a MultiPolygon (one polygon per loop).
- If a point is outside the valid coordinates (longitude between -180 and 180, latitude between -90 and 90), an error
  message says which one, and the form doesn't open. **All** the points are checked (see
  [Changes](#changes-from-the-previous-version)).
- The area form contains:
    - the **URI**, generated by default or typed;
    - the **name** (required);
    - the **kind of area**: structural (default) or temporal. Not editable in edition;
    - for a structural area, its **type**: "Structural area" or one of its sub-types (default "Structural area"). Not
      editable in edition;
    - for a temporal area, the **event**: its type (default "Event"), instant or with a duration, start and end dates;
    - a **description**.
- After the creation, a toast confirms it, the creation mode stays active, and the areas are loaded again.
- The drawn polygon disappears when the form is cancelled. See [D9](#open-decisions) about the creation mode after
  a creation.

### Print

- "Print the map" opens a dialog: "Do you want to export the map as PNG image or PDF?", with two buttons.
- **PNG**: the map as displayed (base map and elements, without the panels, legend or popups).
- **PDF**: the same map in a landscape PDF page of the size of the map.
- The file is named after the end of the experiment URI followed by `-map` (e.g. `xp_2025_maptest-map.pdf`).
- The dialog closes when the file is downloaded.

### Export

- "Export items" exports the selection or, without selection, every element shown on the map (objects of the shown
  types, areas and devices of the visible extent and shown types). Filters are not exported twice. See
  [D11](#open-decisions).
- When more than **10 000** elements of one kind (objects, devices or areas) are exported, an error toast says the
  limit is exceeded and the dialog doesn't open.
- The dialog has a help text and, for each kind (scientific objects, devices, areas), the properties to export, all
  selected by default. A kind without elements to export is disabled. Its buttons are "Close", "Shapefile" and
  "GeoJSON".
- On validation, an information toast says the export can take some time (about 1 minute for 7 000 objects), then one
  zip is downloaded per kind having elements:
    - objects: `POST /core/scientific_objects/export_geospatial` (with the experiment);
    - devices: `POST /core/devices/export_geospatial`;
    - areas: `POST /core/area/export_geospatial`.
- The zips are named `export_<kind>_<format>_<YYYY-MM-DD>_<HH>H<mm>` (e.g.
  `export_areas_geojson_2026-12-07_14H05.zip`).
- With nothing to export, an error toast says "No items to export.".
- The content of the files is described in the [export specifications](map-Export-shapefiles-geoJson.md).

### Events panel

- The events button opens a panel on the right (400 px), titled "Events", with a help tooltip.
- It lists the events of the **temporal areas of the visible extent**, from the most recent to the oldest (by start
  date, or end date for an instant event). Without temporal area, it says "No temporal areas are displayed on the map."
- Each event shows an icon depending on its type (e.g. a drop for an irrigation, a warning sign for a trouble), its
  type, its start and end dates (date and time in the format of the user's language), and its description.
- Clicking an event selects its temporal area on the map (the details popup opens). Clicking it again clears the
  selection. The event of a selected area is highlighted.
- The list follows the reloads of the areas.

### Date range

- The "date range" button shows or hides a range under the map, between the experiment start date and its end date
  (today when it has no end date).
- The two handles show their date ("From: …", "To: …") in the format of the user's language.
- Graduations depend on the length of the experiment:

| Length          | Major ticks | Minor ticks | Labels  |
|-----------------|-------------|-------------|---------|
| over 600 days   | years       | months      | year    |
| over 40 days    | months      | days        | month   |
| up to 40 days   | days        | (hours)     | day     |

- The date range applies to the scientific objects and the areas only; devices stay at their last position within
  the experiment dates.
- Releasing a handle loads the objects again for the chosen period, then the areas. Filters, selection and map position are kept. See [D6](#open-decisions) about the component and the ticks.
- Hiding the range keeps the chosen period.
- The period currently has no effect: see the backend problems listed at the top of the document.

### Graphic

- The graphic button is enabled only when **1 to 15 scientific objects** are selected (areas and devices don't count).
  Its tooltip says so.
- It opens a large dialog with the experiment Visualization (see the [graphics specifications](graphics.md)), with
  the selected objects already chosen. The map panel closes.

### Help and legend

- The help button shows the instructions of the map: Shift + click, Ctrl/Cmd + drag, Shift + drag, Alt + Shift + drag,
  and how to display a graphic.
- A legend under the map gives the colours: scientific object (blue), structural area (green), temporal area (red),
  device (orange). See [Changes](#changes-from-the-previous-version).

### Performance

The user tests of the previous version show that **zooming out can leave the map loading forever**, and that the map
**seems to reload everything at every move**, even a tiny one. In the previous version, at each end of move:

- the areas and devices were requested again, even when the new view was inside the one already loaded;
- the areas and devices layers were emptied, then rebuilt, and the map panel tree reset;
- the clusters of the scientific objects were emptied and rebuilt (the objects were not requested again, but they
  were redrawn);
- the full-page loader was shown, and it could stay forever (when building clusters, it is only hidden when all the
  layers are ready).

The thresholds stay the ones of the previous version ([D3](#open-decisions)). The Vue 3 version only reloads when
needed:

- The areas and devices are loaded for an extent **larger than the visible one** (e.g. the visible extent plus half
  of it on each side). Moving or zooming in inside that extent **loads nothing**. A reload only happens when the view
  goes out of it (which zooming out usually does), or after a creation or an update.
- A reload starts only once the map has stopped moving (e.g. 300 ms without move). Its result replaces the previous
  areas and devices **at once**: they are not removed while loading, so nothing blinks. A reload made outdated by a
  new one is ignored.
- The scientific objects and their clusters are loaded and built once (and on date range change or object
  update), never on map moves. Showing or hiding a type only updates the clusters.
- Loading never blocks the page: a small indicator on the map, not the full-page loader. An error shows a toast and
  keeps the map usable.
- Other performance work (e.g. load times on `MAP-BIG`) is done at the end of the migration.

### Changes from the previous version

Compared to the Vue 2 version of OpenSILEX:

- Deleting from the map needs the **deletion** right of the element (it needed the modification right, so the server
  refused the deletion for users without the deletion right).
- When a deletion fails, the element stays in the selection (it was removed before the request).
- All the points of a drawn area are checked (only the first ring was checked, and not after the conversion to
  MultiPolygon); the error is a message in the page, not a browser alert.
- Export: the shapes hidden under clusters and the filters are no longer exported twice; the file name gives hours
  and minutes (it gave the hour twice).
- The events panel is sorted from the most recent to the oldest, as its help says (it was in the order of the server).
- The legend includes devices.
- The date range is a Naive UI component (it was a jqWidgets range selector).
- Loading of areas and devices delayed, cancelled when outdated, and never blocking (see [Performance](#performance)).
- The area creation conflict (URI already used) says so (it said that the user already exists).

## Open decisions

To be decided before the implementation. The current behaviour is the one of the previous version.

| #   | Question | Current behaviour | Options |
|-----|----------|-------------------|---------|
| D1  | Limit areas and devices to the experiment? | Every area and every located device of the visible extent is drawn. | **Decided: keep** (no backend change in this migration). |
| D2  | 500 devices limit | The others are silently missing. | a) keep and say "500 of N devices displayed"; b) raise it (max 1000 per page on the API); c) load all pages. |
| D3  | Performance thresholds | Areas and devices from zoom 5, shapes from zoom 15. | **Decided: keep**, with the reload rules of [Performance](#performance); other performance work at the end. |
| D4  | Base map | OpenStreetMap only. | a) keep; b) add the aerial imagery chosen for the global map ([global map D1](global-map-vue3.md#open-decisions)). |
| D5  | Save filters? | Lost when leaving the tab. | a) keep unsaved; b) keep them for the session (per experiment); c) save them in the user's preferences. |
| D6  | Date range component | jqWidgets range with ticks and labels. | a) Naive UI slider with two handles and marks per year/month/day; b) Naive UI date range picker (no ticks, simpler). |
| D7  | Delete right | Modification right (server refuses without deletion right). | **Decided: deletion right.** |
| D8  | Position of the details popup | Centre of the visible map. | **Decided: next to the selected element.** |
| D9  | Creation mode after an area creation | Stays active. | a) keep (several areas in a row); b) exit after each creation. |
| D10 | Hover box position | Top-left corner of the map. | **Decided: keep** (under the zoom buttons). |
| D11 | Shapes hidden under clusters (zoom 5–14) | Drawn invisible: Ctrl + drag selects them and the export includes them. | **Decided: keep** (selectable and exported). |
| D12 | Selection on reload | Kept even when its areas or devices leave the visible extent. | a) keep; b) remove the elements that are no longer drawn. |
| D13 | Link of a scientific object in the table and popup | Object details without the experiment. | **Decided: in the context of the experiment.** |
| D14 | Map height | 700 px. | a) keep; b) fill the height of the window. |
| D15 | Layout of the panels | Map panel fixed on the left of the window, over the application menu; events panel fixed on the right. | **Decided**: one closable panel over the right part of the map (the map keeps its size), with two tabs "Layers" and "Events"; fitting the map leaves room for it when open; the tool buttons are icon buttons with tooltips over the top of the map. Built so that the panel can easily go back to the left of the window, over the application menu. |

Dependency: the Vue 3 experiment Visualization doesn't accept pre-selected objects yet (`selected` prop of the
previous version). It must be added for the [Graphic](#graphic).

## Test data

The minimal data covering every use case, with the exact coordinates and the steps to create it, is in the
[experiment map test data](experiment-map-test-data.md): one main experiment (`MAP-FIELD`), one experiment without
located objects (`MAP-EMPTY`), one big experiment for performance and the export limit (`MAP-BIG`), 8 areas and
devices around them, and three users with different rights.

## Documentation

- see the help of the map, opened by its help button
- see the [cluster specifications](scientific-object/map-Clusters-SO.md)
- see the [export specifications](map-Export-shapefiles-geoJson.md)
- see the [graphics specifications](graphics.md)
