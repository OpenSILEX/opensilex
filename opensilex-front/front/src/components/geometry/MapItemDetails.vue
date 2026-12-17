<template>
  <div class="map-item-details">
    <n-spin v-if="!objectDetails" size="small"/>
    <ScientificObjectDetailProperties
        v-else
        :selected="objectDetails"
        :experiment="experiment"
        :withBasicProperties="false"
    />
  </div>
</template>

<script setup lang="ts">
import {inject, nextTick, ref, watch} from 'vue';
import {NSpin} from 'naive-ui';
import type OpenSilexVuePlugin from '@/models/OpenSilexVuePlugin';
import type HttpResponse from 'opensilex-core/HttpResponse';
import type {OpenSilexResponse} from 'opensilex-core/HttpResponse';
import type {ScientificObjectDetailDTO, ScientificObjectsService} from 'opensilex-core/index';
import ScientificObjectDetailProperties
  from '@/components/scientificObjects/scientificObjectDetailTabs/ScientificObjectDetailProperties.vue';
import type {MapItemProperties} from '@/components/geometry/experimentMapTypes';

/**
 * Details of an element of the experiment map, shown in the details popup and in the expanded rows of the selection
 * table. The details are loaded from the API when the element changes; a spinner is shown meanwhile.
 *
 * Only scientific objects for now: their properties in the context of the experiment, without the name and the type
 * (shown by the popup header and the table columns). Areas and devices are added with their layers.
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
const $opensilex = inject<OpenSilexVuePlugin>('$opensilex')!;
const scientificObjectsService = $opensilex.getService<ScientificObjectsService>('opensilex.ScientificObjectsService');
//#endregion

//#region Data & Computed
const objectDetails = ref<ScientificObjectDetailDTO>();
//#endregion

//#region Hooks & watchers
watch(() => props.item.uri, () => loadDetails(), {immediate: true});
//#endregion

//#region Methods
/**
 * Loads the details of the scientific object in the context of the experiment into `objectDetails`, without the
 * global loader: `objectDetails` is emptied first, so only the spinner of this component shows the loading.
 */
async function loadDetails() {
  objectDetails.value = undefined;
  const uri = props.item.uri;
  $opensilex.disableLoader();
  try {
    const http: HttpResponse<OpenSilexResponse<ScientificObjectDetailDTO>> =
        await scientificObjectsService.getScientificObjectDetail(uri, props.experiment);
    // Ignores the answer if another element was chosen while it was loading
    if (uri === props.item.uri) {
      objectDetails.value = http.response.result;
      await nextTick();
      emit('loaded');
    }
  } catch (error) {
    $opensilex.errorHandler(error);
  } finally {
    $opensilex.enableLoader();
  }
}
//#endregion

//#endregion
</script>

<style scoped lang="scss">
.map-item-details {
  min-width: 250px;
}
</style>
