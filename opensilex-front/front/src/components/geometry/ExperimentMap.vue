<template>
  <div class="experiment-map">
    <div ref="mapTarget" class="experiment-map-target"></div>

    <div class="experiment-map-toolbar">
      <MapToolButton
          icon="fa#crosshairs"
          label="ExperimentMap.center"
          :disabled="!hasObjects"
          @click="fitObjects"
      />
    </div>
  </div>
</template>

<script setup lang="ts">
import {inject, onMounted, ref, useTemplateRef, watch} from 'vue';
import {useI18n} from 'vue-i18n';
import type Feature from 'ol/Feature';
import type Geometry from 'ol/geom/Geometry';
import VectorLayer from 'ol/layer/Vector';
import VectorSource from 'ol/source/Vector';
import type OpenSilexVuePlugin from '@/models/OpenSilexVuePlugin';
import type HttpResponse from 'opensilex-core/HttpResponse';
import type {OpenSilexResponse} from 'opensilex-core/HttpResponse';
import type {ScientificObjectNodeDTO, ScientificObjectsService} from 'opensilex-core/index';
import {useOlMap} from '@/composables/useOlMap';
import {
  type ClusterColors,
  createClusterLayer,
  fitExtent,
  readGeoJsonFeature,
  zoomOnClusterClick
} from '@/components/geometry/olMapUtils';
import {MapItemKind, type MapItemProperties} from '@/components/geometry/experimentMapTypes';
import MapToolButton from '@/components/geometry/MapToolButton.vue';

/**
 * "Map" tab of an experiment: the located scientific objects of the experiment, drawn as clusters when zoomed out
 * and as their real shapes from zoom level {@link SHAPES_MIN_ZOOM}. See the functional specifications
 * `experiment-map.md`.
 */

/** Zoom level from which the real shapes of the scientific objects are drawn instead of clusters. */
const SHAPES_MIN_ZOOM = 15;
const CLUSTER_COLORS: ClusterColors = {fill: '#00a38d', stroke: '#fff'};
/** Space kept around the objects when fitting the map, in pixels (top, right, bottom, left). */
const FIT_PADDING = [50, 50, 50, 50];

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
const $opensilex = inject<OpenSilexVuePlugin>('$opensilex')!;
const scientificObjectsService = $opensilex.getService<ScientificObjectsService>('opensilex.ScientificObjectsService');
//#endregion

//#region Template refs
const mapTarget = useTemplateRef<HTMLDivElement>('mapTarget');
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

const hasObjects = ref(false);
//#endregion

//#region Hooks & watchers
onMounted(() => {
  map.value.addLayer(clusterLayer);
  zoomOnClusterClick(map.value, clusterLayer, () => FIT_PADDING);
  loadObjects();
});

watch(() => props.uri, () => loadObjects());
//#endregion

//#region Methods
/**
 * Loads the located scientific objects of the experiment, draws them grouped by type and fits the map to them.
 */
async function loadObjects() {
  try {
    const http: HttpResponse<OpenSilexResponse<ScientificObjectNodeDTO[]>> =
        await scientificObjectsService.searchScientificObjectsWithGeometryListByUris(props.uri);
    const features = http.response.result
        .map(toFeature)
        .filter((feature): feature is ItemFeature => !!feature);
    setObjects(features);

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
 * Replaces the scientific objects drawn on the map: one layer per type, and the clusters.
 */
function setObjects(features: ItemFeature[]) {
  objectLayersByType.forEach(layer => map.value.removeLayer(layer));
  objectLayersByType.clear();

  const featuresByType = new Map<string, ItemFeature[]>();
  for (const feature of features) {
    const type = (feature.getProperties() as MapItemProperties).rdfType;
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
}

/**
 * Fits the map to all the scientific objects.
 */
function fitObjects() {
  fitExtent(view.value, objectsSource.getExtent(), FIT_PADDING);
}
//#endregion

//#endregion
</script>

<style scoped lang="scss">
.experiment-map {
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
</style>
