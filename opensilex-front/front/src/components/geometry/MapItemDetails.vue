<template>
  <div class="map-item-details">
    <n-spin v-if="!loaded" size="small"/>

    <ScientificObjectDetailProperties
        v-else-if="objectDetails"
        :selected="objectDetails"
        :experiment="experiment"
        :withBasicProperties="false"
    />

    <template v-else-if="areaDetails">
      <MetadataView
          v-if="areaDetails.publisher?.uri"
          :publisher="areaDetails.publisher"
          :publicationDate="areaDetails.publication_date"
          :lastUpdatedDate="areaDetails.last_updated_date"
      />
      <TextView v-if="areaDetails.description" label="component.common.description" :value="areaDetails.description"/>
      <GeometryCopy :value="areaDetails.geometry"/>
    </template>

    <template v-else-if="deviceDetails">
      <DateView v-if="deviceDetails.start_up" label="ExperimentMap.device-start-up" :value="deviceDetails.start_up"/>
      <DateView v-if="deviceDetails.removal" label="ExperimentMap.device-removal" :value="deviceDetails.removal"/>
      <div v-if="move?.location" class="static-field">
        <span class="field-view-title">{{ t('ExperimentMap.device-position') }}</span>
        <ul>
          <li v-if="move.end">
            <DateView :value="move.end" isDatetime/>
          </li>
          <li v-if="move.location.to">
            <UriView :uri="move.location.to" :to="'/facility/details/' + encodeURIComponent(move.location.to)"/>
          </li>
          <li v-if="coordinatesText">{{ coordinatesText }}</li>
          <li v-if="move.location.text">{{ move.location.text }}</li>
          <li v-if="move.location.geojson">
            <GeometryCopy :value="move.location.geojson"/>
          </li>
        </ul>
      </div>
    </template>
  </div>
</template>

<script setup lang="ts">
import {computed, inject, nextTick, ref, shallowRef, watch} from 'vue';
import {useI18n} from 'vue-i18n';
import {NSpin} from 'naive-ui';
import type OpenSilexVuePlugin from '@/models/OpenSilexVuePlugin';
import type HttpResponse from 'opensilex-core/HttpResponse';
import type {OpenSilexResponse} from 'opensilex-core/HttpResponse';
import type {
  AreaGetDTO,
  AreaService,
  DeviceGetDetailsDTO,
  DevicesService,
  EventsService,
  MoveDetailsDTO,
  ScientificObjectDetailDTO,
  ScientificObjectsService
} from 'opensilex-core/index';
import ScientificObjectDetailProperties
  from '@/components/scientificObjects/scientificObjectDetailTabs/ScientificObjectDetailProperties.vue';
import MetadataView from '@/components/common/views/MetadataView.vue';
import TextView from '@/components/common/views/TextView.vue';
import DateView from '@/components/common/views/DateView.vue';
import UriView from '@/components/common/views/UriView.vue';
import GeometryCopy from '@/components/common/views/GeometryCopy.vue';
import {MapItemKind, type MapItemProperties} from '@/components/geometry/experimentMapTypes';

/**
 * Details of an element of the experiment map, shown in the details popup and in the expanded rows of the selection
 * table, without the name and the type (shown by the popup header and the table columns). The details are loaded from
 * the API when the element changes; a spinner is shown meanwhile.
 *
 * - Scientific object: its properties in the context of the experiment.
 * - Area: its author, its description and its geometry.
 * - Device: its start-up and removal dates, and its last position (date, facility, X/Y/Z, text and geometry), read
 *   from the Move event that placed it on the map.
 */

//#region Public
const emit = defineEmits<{
  /** The details are loaded and displayed: the popup uses it to move the map so that the whole popup is visible. */
  loaded: []
}>();

const props = defineProps<{
  /** Element whose details are shown */
  item: MapItemProperties
  /** URI of the experiment, context of the scientific objects */
  experiment: string
}>();
//#endregion

//#region Private

//#region Plugins & services
const {t} = useI18n();
const $opensilex = inject<OpenSilexVuePlugin>('$opensilex')!;
const scientificObjectsService = $opensilex.getService<ScientificObjectsService>('opensilex.ScientificObjectsService');
const areaService = $opensilex.getService<AreaService>('opensilex.AreaService');
const devicesService = $opensilex.getService<DevicesService>('opensilex.DevicesService');
const eventsService = $opensilex.getService<EventsService>('opensilex.EventsService');
//#endregion

//#region Data & Computed
const loaded = ref(false);
const objectDetails = shallowRef<ScientificObjectDetailDTO>();
const areaDetails = shallowRef<AreaGetDTO>();
const deviceDetails = shallowRef<DeviceGetDetailsDTO>();
/** Move event that gives the last position of the device */
const move = shallowRef<MoveDetailsDTO>();

/** X, Y and Z of the device in its facility, e.g. "X:2, Y:5", or undefined when none is given. */
const coordinatesText = computed<string | undefined>(() => {
  const location = move.value?.location;
  if (!location) {
    return undefined;
  }
  const coordinates = [['X', location.x], ['Y', location.y], ['Z', location.z]]
      .filter(([, value]) => value)
      .map(([axis, value]) => axis + ':' + value);
  return coordinates.length > 0 ? coordinates.join(', ') : undefined;
});
//#endregion

//#region Hooks & watchers
watch(() => props.item.uri, () => loadDetails(), {immediate: true});
//#endregion

//#region Methods
/**
 * Loads the details of the element into `objectDetails`, `areaDetails` or `deviceDetails` (and `move`), without the
 * global loader: `loaded` is set to false first, so only the spinner of this component shows the loading.
 */
async function loadDetails() {
  loaded.value = false;
  objectDetails.value = undefined;
  areaDetails.value = undefined;
  deviceDetails.value = undefined;
  move.value = undefined;

  const item = props.item;
  $opensilex.disableLoader();
  try {
    const setDetails = await requestDetails(item);
    // Ignores the answer if another element was chosen while it was loading
    if (item.uri !== props.item.uri) {
      return;
    }
    setDetails();
    loaded.value = true;
    await nextTick();
    emit('loaded');
  } catch (error) {
    $opensilex.errorHandler(error);
  } finally {
    $opensilex.enableLoader();
  }
}

/**
 * Requests the details of an element from the API.
 *
 * @returns a function that stores the received details, called only if the element is still the displayed one
 */
async function requestDetails(item: MapItemProperties): Promise<() => void> {
  switch (item.kind) {
    case MapItemKind.AREA: {
      const http: HttpResponse<OpenSilexResponse<AreaGetDTO>> = await areaService.getByURI(item.uri);
      return () => areaDetails.value = http.response.result;
    }
    case MapItemKind.DEVICE: {
      const [deviceHttp, moveHttp]: [
        HttpResponse<OpenSilexResponse<DeviceGetDetailsDTO>>,
        HttpResponse<OpenSilexResponse<MoveDetailsDTO>> | undefined
      ] = await Promise.all([
        devicesService.getDevice(item.uri),
        item.moveEvent ? eventsService.getMoveEvent(item.moveEvent) : undefined
      ]);
      return () => {
        deviceDetails.value = deviceHttp.response.result;
        move.value = moveHttp?.response.result;
      };
    }
    default: {
      const http: HttpResponse<OpenSilexResponse<ScientificObjectDetailDTO>> =
          await scientificObjectsService.getScientificObjectDetail(item.uri, props.experiment);
      return () => objectDetails.value = http.response.result;
    }
  }
}
//#endregion

//#endregion
</script>

<style scoped lang="scss">
.map-item-details {
  min-width: 250px;
}

ul {
  margin-bottom: 0;
  padding-left: 1.2em;
}
</style>
