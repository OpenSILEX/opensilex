<template>
  <div class="experiment-map">

    <!-- The actual map component -->
    <div class="experiment-map-frame">
      <div ref="mapTarget" class="experiment-map-target"></div>

      <div class="experiment-map-toolbar">
        <MapToolButton
            icon="fa#crosshairs"
            label="ExperimentMap.center"
            :disabled="!hasObjects"
            @click="fitObjects"
        />
        <!-- TEMPORARY debug display of the zoom level, to remove before pushing -->
        <div class="experiment-map-loading">Zoom {{ debugZoom }}</div>
        <div v-if="areasAndDevicesLoading" class="experiment-map-loading">
          <n-spin size="small"/>
          {{ t('ExperimentMap.loading-areas-devices') }}
        </div>
      </div>

      <div v-if="hoveredItem" class="experiment-map-hover">
        {{ hoveredItem.name }} ({{ typeLabel(hoveredItem) }})
      </div>

      <!-- Moved inside the map by an OpenLayers overlay, next to the selected element (see onMounted) -->
      <div ref="popup" class="experiment-map-popup">
        <template v-if="popupItem">
          <div class="experiment-map-popup-header">
            <UriLink v-bind="nameLinkProps(popupItem)"/>
            <span class="experiment-map-popup-type">({{ typeLabel(popupItem) }})</span>
            <n-button
                quaternary
                circle
                size="tiny"
                :title="t('component.common.close')"
                @click="onPopupClose"
            >
              <template #icon>
                <OIcon icon="fa#times"/>
              </template>
            </n-button>
          </div>
          <MapItemDetails :item="popupItem" :experiment="uri" @loaded="onPopupDetailsLoaded"/>
        </template>
      </div>
    </div>

    <!-- Selected items table below map component -->
    <n-data-table
        v-if="selectedItems.length > 0"
        class="experiment-map-selection"
        size="small"
        :columns="selectionColumns"
        :data="selectedItems"
        :row-key="(item: MapItemProperties) => item.uri"
        :pagination="{pageSize: SELECTION_PAGE_SIZE}"
        v-model:expanded-row-keys="expandedUris"
    />

    <ScientificObjectForm
        v-if="user.hasCredential(credentials.CREDENTIAL_SCIENTIFIC_OBJECT_MODIFICATION_ID)"
        ref="objectForm"
        :context="uri"
        @onUpdate="onObjectUpdated"
    />

    <DeviceForm
        v-if="user.hasCredential(credentials.CREDENTIAL_DEVICE_MODIFICATION_ID)"
        ref="deviceForm"
        createTitle="component.device.add"
        editTitle="component.device.update"
        @onUpdate="onDeviceUpdated"
    />
  </div>
</template>

<script setup lang="ts">
import {computed, h, inject, onMounted, ref, useTemplateRef, watch} from 'vue';
import {useI18n} from 'vue-i18n';
import {useStore} from 'vuex';
import {type DataTableColumns, NButton, NDataTable, NSpin} from 'naive-ui';
import type Feature from 'ol/Feature';
import type {FeatureLike} from 'ol/Feature';
import type Geometry from 'ol/geom/Geometry';
import Overlay from 'ol/Overlay';
import {type Extent, getTopRight} from 'ol/extent';
import VectorLayer from 'ol/layer/Vector';
import VectorSource from 'ol/source/Vector';
import {Circle as CircleStyle, Fill, Stroke, Style} from 'ol/style';
import OIcon from 'opensilex-vue-library/components/common/OIcon.vue';
import type OpenSilexVuePlugin from '@/models/OpenSilexVuePlugin';
import Oeso from '@/ontologies/Oeso';
import type HttpResponse from 'opensilex-core/HttpResponse';
import type {OpenSilexResponse} from 'opensilex-core/HttpResponse';
import type {
  AreaGetDTO,
  AreaService,
  DeviceCreationDTO,
  DeviceGetDTO,
  DeviceGetDetailsDTO,
  DevicesService,
  ExperimentGetDTO,
  ExperimentsService,
  GeoJsonObject,
  PositionGetDTO,
  PositionsService,
  ScientificObjectNodeDTO,
  ScientificObjectsService
} from 'opensilex-core/index';
import {useOlMap} from '@/composables/useOlMap';
import {useMapSelection} from '@/composables/useMapSelection';
import {useExtentLoading} from '@/composables/useExtentLoading';
import {
  type ClusterColors,
  createClusterLayer,
  extentToGeoJson,
  fitExtent,
  readGeoJsonFeature,
  replaceLayersByType,
  themeColor,
  zoomOnClusterClick
} from '@/components/geometry/olMapUtils';
import {MapItemKind, type MapItemProperties} from '@/components/geometry/experimentMapTypes';
import MapToolButton from '@/components/geometry/MapToolButton.vue';
import MapItemDetails from '@/components/geometry/MapItemDetails.vue';
import UriLink, {type UriLinkDestination} from '@/components/common/views/UriLink.vue';
import DetailButton from '@/components/common/buttons/DetailButton.vue';
import EditButton from '@/components/common/buttons/EditButton.vue';
import DeleteButton from '@/components/common/buttons/DeleteButton.vue';
import ScientificObjectForm from '@/components/scientificObjects/ScientificObjectForm.vue';
import DeviceForm from '@/components/devices/form/DeviceForm.vue';

/**
 * "Map" tab of an experiment. It draws:
 * - the located scientific objects of the experiment, as clusters when zoomed out and as their real shapes from zoom
 *   level {@link SHAPES_MIN_ZOOM};
 * - from zoom level {@link AREAS_MIN_ZOOM}, the areas and the devices located around the visible part of the map,
 *   whatever their experiment.
 *
 * The elements can be hovered and selected; a popup next to the selected element shows its details, and a table under
 * the map lists the selection with the details, edit and delete actions. See the functional specifications
 * `experiment-map.md`.
 */

/** Zoom level from which the real shapes of the scientific objects are drawn instead of clusters. */
const SHAPES_MIN_ZOOM = 15;
/** Zoom level from which the areas and the devices are loaded and drawn. */
const AREAS_MIN_ZOOM = 5;
/** Maximum number of device positions loaded for the visible extent: the others are missing (decision D2). */
const DEVICES_MAX_POSITIONS = 500;
const CLUSTER_COLORS: ClusterColors = {fill: '#00a38d', stroke: '#fff'};
/** Space kept around the objects when fitting the map, in pixels (top, right, bottom, left). */
const FIT_PADDING = [50, 50, 50, 50];
/**
 * Maximum zoom level when fitting the map to all the objects (arrival on the map, "Center" button). Higher than the
 * default of the other fits (17), at which a typical field of about 100 m is only a hundred pixels wide. 19 is the last
 * zoom level of the OpenStreetMap tiles: beyond it, the base map would be blurry.
 */
const OBJECTS_FIT_MAX_ZOOM = 19;
/** Number of rows per page of the selection table (a box selection can select thousands of objects). */
const SELECTION_PAGE_SIZE = 20;
/** Space kept between the popup and the edges of the map when the map moves to show the whole popup, in pixels. */
const POPUP_MARGIN = 20;
/*
 * Drawing order of the layers, from bottom to top: the areas, which can be large, then the scientific objects, then the
 * devices, which are small dots, then the clusters, which take the clicks (see blockingLayers below). The base map has
 * z-index 0 and the selection layer 100.
 */
const AREAS_Z_INDEX = 1;
const OBJECTS_Z_INDEX = 2;
const DEVICES_Z_INDEX = 3;
const CLUSTERS_Z_INDEX = 4;
/**
 * Style of the selected elements, in the colours of the OpenSILEX theme: a thick dark green outline and a light green
 * tint, drawn over their normal style so that they stand out. Selected points are green dots with a white outline.
 */
const SELECTION_STYLE = new Style({
  stroke: new Stroke({color: themeColor('--main-color-theme-hover', '#018371'), width: 4}),
  fill: new Fill({color: themeColor('--main-color-theme', '#00a38d', 0.35)}),
  image: new CircleStyle({
    radius: 7,
    stroke: new Stroke({color: '#fff', width: 2}),
    fill: new Fill({color: themeColor('--main-color-theme-hover', '#018371')})
  })
});
/** Structural areas: green outline and light green fill. */
const STRUCTURAL_AREA_STYLE = new Style({
  stroke: new Stroke({color: 'green', width: 1.25}),
  fill: new Fill({color: 'rgba(200, 255, 200, 0.4)'})
});
/** Temporal areas (linked to an event): red outline and grey fill. */
const TEMPORAL_AREA_STYLE = new Style({
  stroke: new Stroke({color: 'red', width: 1.25}),
  fill: new Fill({color: 'rgba(128, 139, 150, 0.4)'})
});
/** Devices: orange dots with a yellow outline. */
const DEVICE_STYLE = new Style({
  image: new CircleStyle({
    radius: 5,
    stroke: new Stroke({color: 'yellow', width: 1.25}),
    fill: new Fill({color: 'orange'})
  })
});

type ItemFeature = Feature<Geometry>;
type ItemLayer = VectorLayer<VectorSource<ItemFeature>>;

/** Areas and devices loaded for an extent, drawn together by {@link setAreasAndDevices}. */
interface AreasAndDevices {
  structuralAreas: ItemFeature[];
  temporalAreas: ItemFeature[];
  devices: ItemFeature[];
}

/** Part of an error answer of the API read to recognize a device that can't be deleted. */
interface ErrorAnswer {
  response?: { result?: { title?: string, message?: string } };
}

//#region Public
const props = defineProps<{
  /** URI of the experiment */
  uri: string
}>();
//#endregion

//#region Private

//#region Plugins & services
const {t} = useI18n();
const store = useStore();
const $opensilex = inject<OpenSilexVuePlugin>('$opensilex')!;
const scientificObjectsService = $opensilex.getService<ScientificObjectsService>('opensilex.ScientificObjectsService');
const experimentsService = $opensilex.getService<ExperimentsService>('opensilex.ExperimentsService');
const areaService = $opensilex.getService<AreaService>('opensilex.AreaService');
const positionsService = $opensilex.getService<PositionsService>('opensilex.PositionsService');
const devicesService = $opensilex.getService<DevicesService>('opensilex.DevicesService');
//#endregion

//#region Template refs
const mapTarget = useTemplateRef<HTMLDivElement>('mapTarget');
const popup = useTemplateRef<HTMLDivElement>('popup');
const objectForm = useTemplateRef<InstanceType<typeof ScientificObjectForm>>('objectForm');
const deviceForm = useTemplateRef<InstanceType<typeof DeviceForm>>('deviceForm');
//#endregion

//#region Data & Computed
const {map, view} = useOlMap(mapTarget);

/*
 * OpenLayers objects: plain constants, never reactive.
 */
/**
 * Every located scientific object of the experiment, whatever its type. The cluster layer groups these features, and
 * the "Center" button fits the map to their extent.
 */
const objectsSource = new VectorSource<ItemFeature>();
/** One layer per scientific object type, displayed from SHAPES_MIN_ZOOM. */
const objectLayersByType = new Map<string, ItemLayer>();
/** Clusters of the scientific objects, displayed below SHAPES_MIN_ZOOM. */
const clusterLayer = createClusterLayer(objectsSource, CLUSTER_COLORS, {maxZoom: SHAPES_MIN_ZOOM});
clusterLayer.setZIndex(CLUSTERS_Z_INDEX);
const structuralAreasLayer: ItemLayer = new VectorLayer({
  source: new VectorSource<ItemFeature>(),
  style: STRUCTURAL_AREA_STYLE,
  zIndex: AREAS_Z_INDEX
});
const temporalAreasLayer: ItemLayer = new VectorLayer({
  source: new VectorSource<ItemFeature>(),
  style: TEMPORAL_AREA_STYLE,
  zIndex: AREAS_Z_INDEX
});
/** One layer per device type. */
const deviceLayersByType = new Map<string, ItemLayer>();
/** Popup showing the details of the selected element, created once the map is mounted. */
let popupOverlay: Overlay | undefined;
/**
 * The experiment, whose dates limit the positions of the devices. Requested when the map opens; the devices wait for
 * it. Undefined when the request failed.
 */
let experimentRequest: Promise<ExperimentGetDTO | undefined> = Promise.resolve(undefined);

/**
 * Hover and selection of the elements. The clusters hide the areas and devices under them from the mouse, so that a
 * click on a cluster only zooms in. The box selection searches the sources of all the visible layers, so it also selects the
 * objects shown as clusters (decision D11 of the specifications).
 */
const selection = useMapSelection(map, {
  selectableLayers: itemLayers,
  blockingLayers: () => [clusterLayer],
  boxSources: () => itemLayers()
      .filter(layer => layer.getVisible())
      .map(layer => layer.getSource())
      .filter((source): source is VectorSource<ItemFeature> => !!source),
  style: selectionStyle,
  multiple: true
});

const {loading: areasAndDevicesLoading, reload: reloadAreasAndDevices} = useExtentLoading(map, view, {
  minZoom: AREAS_MIN_ZOOM,
  load: loadAreasAndDevices,
  apply: setAreasAndDevices,
  clear: () => setAreasAndDevices({structuralAreas: [], temporalAreas: [], devices: []})
});

const hasObjects = ref(false);
/** TEMPORARY debug: current zoom level, to remove before pushing */
const debugZoom = ref('');
/** URIs of the rows of the selection table whose details are expanded. */
const expandedUris = ref<string[]>([]);

const user = computed(() => store.state.user);
const credentials = computed(() => store.state.credentials);

const hoveredItem = computed<MapItemProperties | undefined>(() =>
    selection.hovered.value ? itemOf(selection.hovered.value) : undefined);

const selectedItems = computed<MapItemProperties[]>(() => selection.selected.value.map(itemOf));

/** Element shown in the popup: the selected element when exactly one is selected. */
const popupItem = computed<MapItemProperties | undefined>(() =>
    selectedItems.value.length === 1 ? selectedItems.value[0] : undefined);

/*
 * The return type is on the getter, not on computed<…>: with computed<DataTableColumns<…>>, TypeScript doesn't match
 * each column to its kind (expand column or normal column) and reports the array as not assignable.
 */
const selectionColumns = computed((): DataTableColumns<MapItemProperties> => [
  {
    type: 'expand',
    expandable: () => true,
    renderExpand: (item) => h(MapItemDetails, {item, experiment: props.uri})
  },
  {
    title: t('component.common.name'),
    key: 'name',
    render: (item) => h(UriLink, nameLinkProps(item))
  },
  {
    title: t('component.common.type'),
    key: 'rdfTypeName',
    render: (item) => typeLabel(item)
  },
  {
    title: t('component.common.actions'),
    key: 'actions',
    render: (item) => h('div', {class: 'btn-group btn-group-sm', role: 'group'}, [
      h(DetailButton, {
        label: 'component.common.details-label',
        detailVisible: expandedUris.value.includes(item.uri),
        small: true,
        onClick: () => toggleDetails(item)
      }),
      canEdit(item)
          ? h(EditButton, {
            label: item.kind === MapItemKind.DEVICE ? 'component.device.update' : 'component.scientificObjects.actions.edit',
            small: true,
            onClick: () => editItem(item)
          })
          : null,
      canDelete(item)
          ? h(DeleteButton, {
            label: item.kind === MapItemKind.SCIENTIFIC_OBJECT
                ? 'component.scientificObjects.actions.delete'
                : 'component.common.delete',
            small: true,
            onClick: () => deleteItem(item)
          })
          : null
    ])
  }
]);
//#endregion

//#region Hooks & watchers
onMounted(() => {
  map.value.addLayer(structuralAreasLayer);
  map.value.addLayer(temporalAreasLayer);
  map.value.addLayer(clusterLayer);
  zoomOnClusterClick(map.value, clusterLayer, () => FIT_PADDING);
  popupOverlay = new Overlay({
    element: popup.value ?? undefined,
    positioning: 'bottom-left',
    offset: [8, -8],
    autoPan: {margin: POPUP_MARGIN, animation: {duration: 250}}
  });
  map.value.addOverlay(popupOverlay);
  // TEMPORARY debug: shows the zoom level, to remove before pushing
  view.value.on('change:resolution', () => debugZoom.value = (view.value.getZoom() ?? 0).toFixed(2));
  debugZoom.value = (view.value.getZoom() ?? 0).toFixed(2);
  loadExperiment();
  loadObjects(true);
});

watch(() => props.uri, () => {
  loadExperiment();
  loadObjects(true);
  reloadAreasAndDevices();
});

/** Places the popup next to the selected element, or hides it when zero or several elements are selected. */
watch(selection.selected, (features) => {
  const geometry = features.length === 1 ? features[0].getGeometry() : undefined;
  popupOverlay?.setPosition(geometry ? getTopRight(geometry.getExtent()) : undefined);

  const selectedUris = new Set(features.map(feature => itemOf(feature).uri));
  expandedUris.value = expandedUris.value.filter(uri => selectedUris.has(uri));
});
//#endregion

//#region Event handlers
/**
 * Clears the selection (`selection.selected`), which closes the popup.
 */
function onPopupClose() {
  selection.setSelected([]);
}

/**
 * The details make the popup taller once loaded: moves the map so that the whole popup is visible.
 */
function onPopupDetailsLoaded() {
  popupOverlay?.panIntoView({margin: POPUP_MARGIN, animation: {duration: 250}});
}

/**
 * After an update with the form, loads the objects again (the name, the type or the geometry may have changed)
 * without moving the map. The selection is kept.
 */
function onObjectUpdated() {
  loadObjects(false);
}

/**
 * After an update with the form, loads the areas and the devices again (the name or the type of the device may have
 * changed). The selection is kept.
 */
function onDeviceUpdated() {
  reloadAreasAndDevices();
}
//#endregion

//#region Methods
/**
 * Requests the experiment into `experimentRequest`, for the dates of the device positions.
 */
function loadExperiment() {
  experimentRequest = experimentsService.getExperiment(props.uri)
      .then((http: HttpResponse<OpenSilexResponse<ExperimentGetDTO>>) => http.response.result)
      .catch((error) => {
        $opensilex.errorHandler(error);
        return undefined;
      });
}

/**
 * Loads the located scientific objects of the experiment and draws them grouped by type, through {@link setObjects}
 * (which updates `hasObjects` and `selection.selected`). The selected objects that are still there stay selected.
 *
 * @param fitAfterLoad fits the map to the objects once loaded (first load), or keeps the map where it is (reload
 * after an update)
 */
async function loadObjects(fitAfterLoad: boolean) {
  try {
    const http: HttpResponse<OpenSilexResponse<ScientificObjectNodeDTO[]>> =
        await scientificObjectsService.searchScientificObjectsWithGeometryListByUris(props.uri);
    const features = http.response.result
        .map(objectFeature)
        .filter((feature): feature is ItemFeature => !!feature);
    setObjects(features);

    if (!fitAfterLoad) {
      return;
    }
    if (features.length === 0) {
      $opensilex.showInfoToast(t('ExperimentMap.no-located-objects'));
    } else {
      fitObjects();
    }
  } catch (error) {
    $opensilex.errorHandler(error);
  }
}

/**
 * @returns the feature of a scientific object, or undefined when it has no location
 */
function objectFeature(object: ScientificObjectNodeDTO): ItemFeature | undefined {
  if (!object.location?.geojson) {
    return undefined;
  }
  const properties: MapItemProperties = {
    uri: object.uri,
    name: object.name,
    rdfType: object.rdf_type,
    rdfTypeName: object.rdf_type_name,
    kind: MapItemKind.SCIENTIFIC_OBJECT
  };
  return readGeoJsonFeature(object.location.geojson, {...properties});
}

/**
 * Replaces the scientific objects drawn on the map: one layer per type, and the clusters. Updates `hasObjects`, and
 * `selection.selected`, where the new features of the objects that were selected replace the old ones.
 */
function setObjects(features: ItemFeature[]) {
  replaceLayersByType(map.value, objectLayersByType, features, feature => itemOf(feature).rdfType, {
    minZoom: SHAPES_MIN_ZOOM,
    zIndex: OBJECTS_Z_INDEX
  });
  objectsSource.clear();
  objectsSource.addFeatures(features);
  hasObjects.value = features.length > 0;
  replaceSelected(features, MapItemKind.SCIENTIFIC_OBJECT, false);
}

/**
 * Requests the areas and the devices located in an extent, without the page loader (the map shows its own indicator).
 * An error is shown in a toast, then thrown again so that the extent isn't marked as loaded.
 *
 * @param extent extent in longitude and latitude
 */
async function loadAreasAndDevices(extent: Extent): Promise<AreasAndDevices> {
  const geometry = extentToGeoJson(extent);
  try {
    const [areas, devices] = await Promise.all([requestAreas(geometry), requestDevices(geometry)]);
    return {...areas, devices};
  } catch (error) {
    $opensilex.errorHandler(error);
    throw error;
  }
}

/**
 * Requests the areas that intersect a polygon, whatever their experiment (decision D1).
 *
 * @returns the features of the structural and of the temporal areas
 */
async function requestAreas(geometry: GeoJsonObject): Promise<Omit<AreasAndDevices, 'devices'>> {
  const http: HttpResponse<OpenSilexResponse<AreaGetDTO[]>> =
      await withoutPageLoader(() => areaService.searchIntersects(geometry));
  const structuralAreas: ItemFeature[] = [];
  const temporalAreas: ItemFeature[] = [];
  for (const area of http.response.result) {
    // The API doesn't fill is_structural_area: the type tells the temporal areas apart
    const temporal = Oeso.checkURIs(area.rdf_type, Oeso.TEMPORAL_AREA_TYPE_URI);
    const properties: MapItemProperties = {
      uri: area.uri ?? '',
      name: area.name ?? '',
      rdfType: area.rdf_type ?? '',
      rdfTypeName: t(temporal ? 'ExperimentMap.temporal-area' : 'ExperimentMap.structural-area'),
      kind: MapItemKind.AREA
    };
    const feature = area.geometry ? readGeoJsonFeature(area.geometry, {...properties}) : undefined;
    if (feature) {
      (temporal ? temporalAreas : structuralAreas).push(feature);
    }
  }
  return {structuralAreas, temporalAreas};
}

/**
 * Requests the devices located in a polygon between the start and the end of the experiment, whatever their
 * experiment (decision D1), then their names and types. Each device is placed at its last position.
 *
 * @returns the features of the devices
 */
async function requestDevices(geometry: GeoJsonObject): Promise<ItemFeature[]> {
  const experiment = await experimentRequest;
  const positionsHttp: HttpResponse<OpenSilexResponse<PositionGetDTO[]>> = await withoutPageLoader(() =>
      positionsService.searchGeospatializedPosition(
          geometry,
          Oeso.DEVICE_TYPE_URI,
          experiment ? new Date(experiment.start_date).toISOString() : undefined,
          experiment?.end_date ? new Date(experiment.end_date).toISOString() : undefined,
          0,
          DEVICES_MAX_POSITIONS
      ));

  // A device may have several positions: the first one is its last position
  const positionsByDevice = new Map<string, PositionGetDTO>();
  for (const position of positionsHttp.response.result) {
    const device = position.location?.featureOfInterest;
    if (device && position.location?.geojson && !positionsByDevice.has(device)) {
      positionsByDevice.set(device, position);
    }
  }
  if (positionsByDevice.size === 0) {
    return [];
  }

  const devicesHttp: HttpResponse<OpenSilexResponse<DeviceGetDTO[]>> =
      await withoutPageLoader(() => devicesService.searchDevicesByURIs([...positionsByDevice.keys()]));
  return devicesHttp.response.result
      .map(device => {
        const position = positionsByDevice.get(device.uri);
        if (!position?.location?.geojson) {
          return undefined;
        }
        const properties: MapItemProperties = {
          uri: device.uri,
          name: device.name,
          rdfType: device.rdf_type,
          rdfTypeName: device.rdf_type_name,
          kind: MapItemKind.DEVICE,
          moveEvent: position.event
        };
        return readGeoJsonFeature(position.location.geojson, {...properties});
      })
      .filter((feature): feature is ItemFeature => !!feature);
}

/**
 * Replaces the areas and the devices drawn on the map, all at once. Updates `selection.selected`: the new features of
 * the selected areas and devices replace the old ones, and the selected ones that are no longer loaded stay selected
 * (decision D12).
 */
function setAreasAndDevices({structuralAreas, temporalAreas, devices}: AreasAndDevices) {
  for (const [layer, features] of [[structuralAreasLayer, structuralAreas], [temporalAreasLayer, temporalAreas]] as const) {
    const source = layer.getSource();
    source?.clear();
    source?.addFeatures(features);
  }
  replaceLayersByType(map.value, deviceLayersByType, devices, feature => itemOf(feature).rdfType, {
    style: DEVICE_STYLE,
    zIndex: DEVICES_Z_INDEX
  });
  replaceSelected([...structuralAreas, ...temporalAreas], MapItemKind.AREA, true);
  replaceSelected(devices, MapItemKind.DEVICE, true);
}

/**
 * Updates `selection.selected` after the elements of one kind were drawn again: each selected element of this kind is
 * replaced by its new feature (same URI).
 *
 * @param features new features of the elements of this kind
 * @param kind kind of the elements drawn again
 * @param keepMissing keeps the selected elements that have no new feature (areas and devices out of the loaded
 * extent), or removes them (scientific objects deleted or no longer located)
 */
function replaceSelected(features: ItemFeature[], kind: MapItemKind, keepMissing: boolean) {
  const newFeatures = new Map(features.map(feature => [itemOf(feature).uri, feature]));
  selection.setSelected(selection.selected.value.flatMap(feature => {
    const item = itemOf(feature);
    if (item.kind !== kind) {
      return [feature];
    }
    const newFeature = newFeatures.get(item.uri);
    if (newFeature) {
      return [newFeature];
    }
    return keepMissing ? [feature] : [];
  }));
}

/**
 * Starts a request without showing the page loader: the loader is shown when a request starts, so it is only
 * disabled while the request is started.
 *
 * @param start function that starts the request
 */
function withoutPageLoader<T>(start: () => Promise<T>): Promise<T> {
  $opensilex.disableLoader();
  try {
    return start();
  } finally {
    $opensilex.enableLoader();
  }
}

/**
 * @returns every layer drawing hoverable and selectable elements: scientific objects, areas and devices
 */
function itemLayers(): ItemLayer[] {
  return [...objectLayersByType.values(), structuralAreasLayer, temporalAreasLayer, ...deviceLayersByType.values()];
}

/**
 * Style function of the selection layer. A selected scientific object is drawn with {@link SELECTION_STYLE} only when
 * its real shape is displayed (above {@link SHAPES_MIN_ZOOM}). When the objects are shown as clusters, it isn't drawn
 * at all: it stays selected (table, popup), but a highlighted shape on top of the clusters was confusing. Selected
 * areas and devices are always drawn.
 *
 * @param feature selected feature
 * @param resolution current resolution of the map, converted to a zoom level
 * @returns the selection style, or undefined to draw nothing
 */
function selectionStyle(feature: FeatureLike, resolution: number): Style | undefined {
  // Same limit as the shape layers: their minZoom is exclusive, so the shapes are displayed strictly above it
  const shapesDisplayed = (view.value.getZoomForResolution(resolution) ?? 0) > SHAPES_MIN_ZOOM;
  if (!shapesDisplayed && feature.get('kind') === MapItemKind.SCIENTIFIC_OBJECT) {
    return undefined;
  }
  return SELECTION_STYLE;
}

/**
 * Fits the map to all the scientific objects.
 */
function fitObjects() {
  fitExtent(view.value, objectsSource.getExtent(), FIT_PADDING, OBJECTS_FIT_MAX_ZOOM);
}

/**
 * Shows or hides the details of an element in the selection table, by adding its URI to `expandedUris` or removing it.
 */
function toggleDetails(item: MapItemProperties) {
  expandedUris.value = expandedUris.value.includes(item.uri)
      ? expandedUris.value.filter(uri => uri !== item.uri)
      : [...expandedUris.value, item.uri];
}

/**
 * @returns whether the user can edit the element. Areas can't be edited yet: their form comes with the area creation.
 */
function canEdit(item: MapItemProperties): boolean {
  switch (item.kind) {
    case MapItemKind.SCIENTIFIC_OBJECT:
      return user.value.hasCredential(credentials.value.CREDENTIAL_SCIENTIFIC_OBJECT_MODIFICATION_ID);
    case MapItemKind.DEVICE:
      return user.value.hasCredential(credentials.value.CREDENTIAL_DEVICE_MODIFICATION_ID);
    default:
      return false;
  }
}

/**
 * @returns whether the user has the deletion right of the element, not the modification one: the server refuses the
 * deletion without it (decision D7)
 */
function canDelete(item: MapItemProperties): boolean {
  switch (item.kind) {
    case MapItemKind.AREA:
      return user.value.hasCredential(credentials.value.CREDENTIAL_AREA_DELETE_ID);
    case MapItemKind.DEVICE:
      return user.value.hasCredential(credentials.value.CREDENTIAL_DEVICE_DELETE_ID);
    default:
      return user.value.hasCredential(credentials.value.CREDENTIAL_SCIENTIFIC_OBJECT_DELETE_ID);
  }
}

/**
 * Opens the form of a scientific object or of a device. The device is requested first: the form needs all its fields.
 */
async function editItem(item: MapItemProperties) {
  if (item.kind === MapItemKind.SCIENTIFIC_OBJECT) {
    objectForm.value?.editScientificObject(item.uri);
    return;
  }
  try {
    const http: HttpResponse<OpenSilexResponse<DeviceGetDetailsDTO>> = await devicesService.getDevice(item.uri);
    // The form needs the type, which the API always gives but declares optional: the type of the map element is used
    // when it is missing
    const device: DeviceCreationDTO = {...http.response.result, rdf_type: http.response.result.rdf_type ?? item.rdfType};
    deviceForm.value?.showEditForm(device);
  } catch (error) {
    $opensilex.errorHandler(error);
  }
}

/**
 * Deletes an element (after the confirmation of the delete button), a scientific object only from the experiment,
 * then removes it from the map and from the selection (`selection.selected`), and updates `hasObjects`. On error, the
 * element stays on the map and in the selection.
 */
async function deleteItem(item: MapItemProperties) {
  try {
    switch (item.kind) {
      case MapItemKind.AREA:
        await areaService.deleteArea(item.uri);
        break;
      case MapItemKind.DEVICE:
        await devicesService.deleteDevice(item.uri);
        break;
      default:
        await scientificObjectsService.deleteScientificObject(item.uri, props.uri);
    }
  } catch (error) {
    const result = (error as ErrorAnswer).response?.result;
    if (result?.title === 'LINKED_DEVICE_ERROR') {
      $opensilex.showErrorToast(t('ExperimentMap.linked-device-error') + ' ' + result.message);
    } else {
      $opensilex.errorHandler(error);
    }
    return;
  }

  const isDeleted = (feature: ItemFeature) => itemOf(feature).uri === item.uri;
  for (const source of [objectsSource, ...itemLayers().map(layer => layer.getSource())]) {
    source?.getFeatures().filter(isDeleted).forEach(feature => source.removeFeature(feature));
  }
  selection.setSelected(selection.selected.value.filter(feature => !isDeleted(feature)));
  hasObjects.value = objectsSource.getFeatures().length > 0;
  $opensilex.showSuccessToast(item.name + ' ' + t('component.common.success.delete-success-message').trim());
}

/**
 * @returns the properties set on a feature of the map by {@link objectFeature}, {@link requestAreas} or
 * {@link requestDevices}
 */
function itemOf(feature: ItemFeature): MapItemProperties {
  return {
    uri: feature.get('uri'),
    name: feature.get('name'),
    rdfType: feature.get('rdfType'),
    rdfTypeName: feature.get('rdfTypeName'),
    kind: feature.get('kind'),
    moveEvent: feature.get('moveEvent')
  };
}

/**
 * @returns the label of the type of an element, or its URI when the API gave no label
 */
function typeLabel(item: MapItemProperties): string {
  return item.rdfTypeName ?? item.rdfType;
}

/**
 * @returns the properties of the link showing the name of an element, which opens its details page in a new tab. An
 * area has no details page yet: its name is shown without a link.
 */
function nameLinkProps(item: MapItemProperties): InstanceType<typeof UriLink>['$props'] {
  return {uri: item.uri, value: item.name, to: detailsLink(item), target: '_blank', noExternalLink: true};
}

/**
 * @returns the link to the details page of an element: a scientific object in the context of the experiment (decision
 * D13), a device, or undefined for an area
 */
function detailsLink(item: MapItemProperties): UriLinkDestination | undefined {
  switch (item.kind) {
    case MapItemKind.SCIENTIFIC_OBJECT:
      return {path: '/scientific-objects/details/' + encodeURIComponent(item.uri) + '/' + encodeURIComponent(props.uri)};
    case MapItemKind.DEVICE:
      return {path: '/device/details/' + encodeURIComponent(item.uri)};
    default:
      return undefined;
  }
}

//#endregion

//#endregion
</script>

<style scoped lang="scss">
.experiment-map-frame {
  position: relative;
}

.experiment-map-target {
  height: 700px;
}

/* Next to the zoom buttons of OpenLayers, at the top left */
.experiment-map-toolbar {
  position: absolute;
  top: 0.5em;
  left: 3em;
  display: flex;
  align-items: center;
  gap: 0.5em;
}

.experiment-map-loading {
  display: flex;
  align-items: center;
  gap: 0.4em;
  padding: 0.2em 0.6em;
  border-radius: 4px;
  background: rgba(255, 255, 255, 0.9);
  box-shadow: 0 1px 4px rgba(0, 0, 0, 0.3);
}

/* Under the zoom buttons of OpenLayers (decision D10) */
.experiment-map-hover {
  position: absolute;
  top: 4.5em;
  left: 0.5em;
  padding: 0.2em 0.6em;
  border-radius: 4px;
  background: rgba(255, 255, 255, 0.9);
  box-shadow: 0 1px 4px rgba(0, 0, 0, 0.3);
  pointer-events: none;
}

.experiment-map-popup {
  max-width: 450px;
  max-height: 400px;
  overflow: auto;
  padding: 0.5em 0.8em;
  border-radius: 4px;
  background: #fff;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.3);
}

.experiment-map-popup-header {
  display: flex;
  align-items: center;
  gap: 0.4em;
  margin-bottom: 0.4em;
  font-weight: bold;
}

.experiment-map-popup-type {
  flex: 1;
  font-weight: normal;
}

.experiment-map-selection {
  margin-top: 1em;
}
</style>
