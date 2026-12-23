<template>
  <div class="container-fluid">

    <PageHeader
      icon="bi#bi-bullseye"
      :hasIcon="true"
      description="component.menu.scientificObjects"
      :title="selected ? selected.name : ''"
      class="detail-element-header"
    ></PageHeader>

    <ScientificObjectDetail
      v-if="selected"
      :selected="selected"
      :objectByContext="objectByContext"
      :globalView="true"
      :withReturnButton="true"
      :scientificObjectURI="uri"
      :experiment="experiment"
      icon="bi#bi-bullseye"
      @onUpdate="refresh"
      @forceTabChange="onForcedTabChange"
    ></ScientificObjectDetail>
  </div>
</template>

<script setup lang="ts">
import {ScientificObjectsService} from "opensilex-core/api/scientificObjects.service";
import ScientificObjectDetail from "./ScientificObjectDetail.vue"
import OpenSilexVuePlugin from "../../models/OpenSilexVuePlugin";
import { ScientificObjectDetailByExperimentsDTO } from 'opensilex-core/index';
import {ExperimentsService} from "opensilex-core/api/experiments.service";
import {ScientificObjectDetailDTO} from "opensilex-core/model/scientificObjectDetailDTO";
import {ExperimentGetDTO} from "opensilex-core/model/experimentGetDTO";
import {computed, inject, onMounted, ref, watch} from "vue";
import {useRoute, useRouter} from "vue-router";
import PageHeader from "@/components/layout/PageHeader.vue";

//#region Constant values
const $opensilex = inject<OpenSilexVuePlugin>('$opensilex')!;
const service : ScientificObjectsService = $opensilex.getService("opensilex.ScientificObjectsService");
const xpService : ExperimentsService = $opensilex.getService("opensilex.ExperimentsService");
const $route = useRoute();
const $router = useRouter();
//#endregion

//#region Reactive data
const selected = ref<ScientificObjectDetailByExperimentsDTO>(null);
const objectByContext = ref<ScientificObjectDetailByExperimentsDTO[]>([]);
const uri = ref<string>(null);
const experiment = ref<string>(null);
//#endregion

//#region Hooks
onMounted(() => {
  refresh();
})

/**
 * Empties the displayed object, then loads the one of the new URL. Vue reuses this page when a link leads from a
 * scientific object to another. Emptying `selected` destroys the tabs, so that they start again with the new object.
 */
watch(
  // One getter per value: a single getter returning an array would also react to a change of tab
  [() => $route.params.uri, () => $route.params.experiment || null],
  () => {
    // The URL also changes when leaving this page, just before it is destroyed
    if (!$route.path.startsWith('/scientific-objects/details/')) {
      return;
    }
    selected.value = null;
    objectByContext.value = [];
    experiment.value = null;
    refresh();
  }
)
//#endregion

//#region Event handlers
/**
 * Handles a tab change event. Does this by receiving the route name and using that to call router.replace
 */
function onForcedTabChange(correspondingRouteName: string) {

  if(!correspondingRouteName){
    return;
  }

  $router.replace({
    name: 'ScientificObjectDetails',
    params: {
      uri: uri.value,
      experiment: experiment.value
    }
  });

}
//#endregion

//#region Functions
function refresh() {
  if(! $route.params.uri){
    return;
  }
  uri.value = decodeURIComponent($route.params.uri as string);

  // handle the experiment in which object is viewed
  if($route.params.experiment){

    // check that params.experiment is defined and not empty, before calling decodeURIComponent
    // since decodeURIComponent(undefined) return "undefined"
    experiment.value = decodeURIComponent($route.params.experiment as string);
    getObjectFromExperiment(uri.value, experiment.value);
  }else{
    getObjectFromAllExperiments(uri.value);
  }
}

/**
 * Fills the selected and objectByContext ref values from an OS URI and an XP URI
 * Does this by calling the getScientificObjectDetail and getExperiment webservices and by placing the result in the badly named
 * ScientificObjectDetailByExperimentsDTO , which is basically an OS DTO but with a singular experiment URI and experiment name.
 *
 * A relation can lead to an object that is not in the experiment: the page is then redirected to the global view of the object.
 */
function getObjectFromExperiment(objectUri: string, experimentUri: string){

  // #TODO see if it can easily be done: fetch OS and experiment in one API call (less HTTP I/O)

  // Perform two network call for OS and experiment
  Promise.all([
    service.getScientificObjectDetail(objectUri, experimentUri),
    xpService.getExperiment(experimentUri)
  ]).then((result => {

    // get OS and XP detail
    let objectDto: ScientificObjectDetailDTO = result[0].response.result;
    let xpDto: ExperimentGetDTO = result[1].response.result;

    // merge the OS part inside a new dto
    let objectByXpDto: ScientificObjectDetailByExperimentsDTO = Object.assign({}, objectDto);
    objectByXpDto.experiment = xpDto.uri;
    objectByXpDto.experiment_name = xpDto.name;

    selected.value = objectByXpDto;
    objectByContext.value.push(objectByXpDto);

  })).catch((error) => {
    // The second condition avoids redirecting a user who has already left this page
    if (error.status === 404 && decodeURIComponent($route.params.experiment as string) === experimentUri) {
      // A path and not a route name: with a name, vue-router would keep the experiment of the current URL
      $router.replace('/scientific-objects/details/' + encodeURIComponent(objectUri));
    } else {
      $opensilex.errorHandler(error);
    }
  });
}

/**
 * Fills the selected and objectByContext ref values from an OS URI
 * Does this by calling the getScientificObjectDetailByExperiments webservice and by placing the results in a list of the badly named
 * ScientificObjectDetailByExperimentsDTO , which is basically an OS DTO but with a singular experiment URI and experiment name.
 */
function getObjectFromAllExperiments(objectUri: string){
  service.getScientificObjectDetailByExperiments(objectUri).then((http) => {
    objectByContext.value = [];
    if (http.response.result.length == 1) {
      selected.value = http.response.result[0];
    } else {
      http.response.result.forEach((scientificObject) => {
        if (scientificObject.experiment !== null) {
          if (scientificObject.experiment.includes("set/scientific-object")) {
            scientificObject.relations = [];
            selected.value = scientificObject;
          } else {
            objectByContext.value.push(scientificObject);
          }
        }
      });
    }
  }).catch($opensilex.errorHandler);
}
//#endregion

</script>

<style scoped lang="scss">
</style>

