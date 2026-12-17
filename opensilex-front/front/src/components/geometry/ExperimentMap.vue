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
      </div>

      <div v-if="hoveredItem" class="experiment-map-hover">
        {{ hoveredItem.name }} ({{ typeLabel(hoveredItem) }})
      </div>

      <!-- Moved inside the map by an OpenLayers overlay, next to the selected element (see onMounted) -->
      <div ref="popup" class="experiment-map-popup">
        <template v-if="popupItem">
          <div class="experiment-map-popup-header">
            <UriLink
                :uri="popupItem.uri"
                :value="popupItem.name"
                :to="detailsLink(popupItem)"
                target="_blank"
            />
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
  </div>
</template>

<script setup lang="ts">
import {computed, h, inject, onMounted, ref, useTemplateRef, watch} from 'vue';
import {useI18n} from 'vue-i18n';
import {useStore} from 'vuex';
import type {RouteLocationRaw} from 'vue-router';
import {type DataTableColumns, NButton, NDataTable} from 'naive-ui';
import type Feature from 'ol/Feature';
import type {FeatureLike} from 'ol/Feature';
import type Geometry from 'ol/geom/Geometry';
import Overlay from 'ol/Overlay';
import {getTopRight} from 'ol/extent';
import VectorLayer from 'ol/layer/Vector';
import VectorSource from 'ol/source/Vector';
import {Circle as CircleStyle, Fill, Stroke, Style} from 'ol/style';
import OIcon from 'opensilex-vue-library/components/common/OIcon.vue';
import type OpenSilexVuePlugin from '@/models/OpenSilexVuePlugin';
import type HttpResponse from 'opensilex-core/HttpResponse';
import type {OpenSilexResponse} from 'opensilex-core/HttpResponse';
import type {ScientificObjectNodeDTO, ScientificObjectsService} from 'opensilex-core/index';
import {useOlMap} from '@/composables/useOlMap';
import {useMapSelection} from '@/composables/useMapSelection';
import {
  type ClusterColors,
  createClusterLayer,
  fitExtent,
  readGeoJsonFeature,
  themeColor,
  zoomOnClusterClick
} from '@/components/geometry/olMapUtils';
import {MapItemKind, type MapItemProperties} from '@/components/geometry/experimentMapTypes';
import MapToolButton from '@/components/geometry/MapToolButton.vue';
import MapItemDetails from '@/components/geometry/MapItemDetails.vue';
import UriLink from '@/components/common/views/UriLink.vue';
import DetailButton from '@/components/common/buttons/DetailButton.vue';
import EditButton from '@/components/common/buttons/EditButton.vue';
import DeleteButton from '@/components/common/buttons/DeleteButton.vue';
import ScientificObjectForm from '@/components/scientificObjects/ScientificObjectForm.vue';

/**
 * "Map" tab of an experiment: the located scientific objects of the experiment, drawn as clusters when zoomed out
 * and as their real shapes from zoom level {@link SHAPES_MIN_ZOOM}. The objects can be hovered and selected; a popup
 * next to the selected object shows its details, and a table under the map lists the selection with the details,
 * edit and delete actions. See the functional specifications `experiment-map.md`.
 */

/** Zoom level from which the real shapes of the scientific objects are drawn instead of clusters. */
const SHAPES_MIN_ZOOM = 15;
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
/**
 * Style of the selected elements, in the colours of the OpenSILEX theme: a thick dark green outline and a light green
 * tint, drawn over their normal blue style so that they stand out. Selected points are green dots with a white outline.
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

type ItemFeature = Feature<Geometry>;
type ItemLayer = VectorLayer<VectorSource<ItemFeature>>;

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
//#endregion

//#region Template refs
const mapTarget = useTemplateRef<HTMLDivElement>('mapTarget');
const popup = useTemplateRef<HTMLDivElement>('popup');
const objectForm = useTemplateRef<InstanceType<typeof ScientificObjectForm>>('objectForm');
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
/** Popup showing the details of the selected element, created once the map is mounted. */
let popupOverlay: Overlay | undefined;

/**
 * Hover and selection of the objects. The box selection searches the sources of all the type layers, so it also
 * selects the objects shown as clusters (decision D11 of the specifications).
 */
const selection = useMapSelection(map, {
  selectableLayers: () => [...objectLayersByType.values()],
  boxSources: () => [...objectLayersByType.values()]
      .filter(layer => layer.getVisible())
      .map(layer => layer.getSource())
      .filter((source): source is VectorSource<ItemFeature> => !!source),
  style: selectionStyle,
  multiple: true
});

const hasObjects = ref(false);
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
    render: (item) => h(UriLink, {uri: item.uri, value: item.name, to: detailsLink(item), target: '_blank'})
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
      user.value.hasCredential(credentials.value.CREDENTIAL_SCIENTIFIC_OBJECT_MODIFICATION_ID)
          ? h(EditButton, {
            label: 'component.scientificObjects.actions.edit',
            small: true,
            onClick: () => objectForm.value?.editScientificObject(item.uri)
          })
          : null,
      // The deletion right, not the modification one: the server refuses the deletion without it (decision D7)
      user.value.hasCredential(credentials.value.CREDENTIAL_SCIENTIFIC_OBJECT_DELETE_ID)
          ? h(DeleteButton, {
            label: 'component.scientificObjects.actions.delete',
            small: true,
            onClick: () => deleteObject(item)
          })
          : null
    ])
  }
]);
//#endregion

//#region Hooks & watchers
onMounted(() => {
  map.value.addLayer(clusterLayer);
  zoomOnClusterClick(map.value, clusterLayer, () => FIT_PADDING);
  popupOverlay = new Overlay({
    element: popup.value ?? undefined,
    positioning: 'bottom-left',
    offset: [8, -8],
    autoPan: {margin: POPUP_MARGIN, animation: {duration: 250}}
  });
  map.value.addOverlay(popupOverlay);
  loadObjects(true);
});

watch(() => props.uri, () => loadObjects(true));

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
//#endregion

//#region Methods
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
        .map(toFeature)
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
function toFeature(object: ScientificObjectNodeDTO): ItemFeature | undefined {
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
  objectLayersByType.forEach(layer => map.value.removeLayer(layer));
  objectLayersByType.clear();

  const featuresByType = new Map<string, ItemFeature[]>();
  for (const feature of features) {
    const type = itemOf(feature).rdfType;
    featuresByType.set(type, [...(featuresByType.get(type) ?? []), feature]);
  }
  featuresByType.forEach((typeFeatures, type) => {
    const layer: ItemLayer = new VectorLayer({
      source: new VectorSource({features: typeFeatures}),
      minZoom: SHAPES_MIN_ZOOM
    });
    objectLayersByType.set(type, layer);
    map.value.addLayer(layer);
  });

  objectsSource.clear();
  objectsSource.addFeatures(features);
  hasObjects.value = features.length > 0;

  const selectedUris = new Set(selectedItems.value.map(item => item.uri));
  selection.setSelected(features.filter(feature => selectedUris.has(itemOf(feature).uri)));
}

/**
 * Style function of the selection layer. A selected scientific object is drawn with {@link SELECTION_STYLE} only when
 * its real shape is displayed (above {@link SHAPES_MIN_ZOOM}). When the objects are shown as clusters, it isn't drawn
 * at all: it stays selected (table, popup), but a highlighted shape on top of the clusters was confusing.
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
 * Deletes a scientific object from the experiment (after the confirmation of the delete button), then removes it from
 * the map and from the selection (`selection.selected`), and updates `hasObjects`. On error, the object stays on the
 * map and in the selection.
 */
async function deleteObject(item: MapItemProperties) {
  try {
    await scientificObjectsService.deleteScientificObject(item.uri, props.uri);
  } catch (error) {
    $opensilex.errorHandler(error);
    return;
  }
  const features = objectsSource.getFeatures().filter(feature => itemOf(feature).uri === item.uri);
  for (const feature of features) {
    objectsSource.removeFeature(feature);
    objectLayersByType.get(item.rdfType)?.getSource()?.removeFeature(feature);
  }
  selection.setSelected(selection.selected.value.filter(feature => !features.includes(feature)));
  hasObjects.value = objectsSource.getFeatures().length > 0;
  $opensilex.showSuccessToast(item.name + ' ' + t('component.common.success.delete-success-message').trim());
}

/**
 * @returns the properties set on a feature of the map by {@link toFeature}
 */
function itemOf(feature: ItemFeature): MapItemProperties {
  return {
    uri: feature.get('uri'),
    name: feature.get('name'),
    rdfType: feature.get('rdfType'),
    rdfTypeName: feature.get('rdfTypeName'),
    kind: feature.get('kind')
  };
}

/**
 * @returns the label of the type of an element, or its URI when the API gave no label
 */
function typeLabel(item: MapItemProperties): string {
  return item.rdfTypeName ?? item.rdfType;
}

/**
 * @returns the link to the details page of a scientific object, in the context of the experiment (decision D13)
 */
function detailsLink(item: MapItemProperties): RouteLocationRaw {
  return {path: '/scientific-objects/details/' + encodeURIComponent(item.uri) + '/' + encodeURIComponent(props.uri)};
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
  gap: 0.5em;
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
