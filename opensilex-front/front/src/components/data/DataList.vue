<template>
    <div>
        <TableAsyncView
            ref="tableRef"
            :searchMethod="searchDataList"
            :showCount="false"
            :fields="fields"
            defaultSortBy="date"
            :defaultSortDesc="true"
        >
            <template #count>
                <div v-if="paginationInfo.hasResults" class="totalCountDisplay">
                    <strong>
                        <span class="ml-1">
                            {{
                                t('component.common.list.pagination.nbEntries', {
                                    limit: paginationInfo.start,
                                    offset: paginationInfo.end,
                                    totalRow: totalCountLoaded ? n(paginationInfo.total) : '...'
                                })
                            }}
                        </span>
                    </strong>

                    <OButton
                        :small="true"
                        @click="loadTotalCount"
                        :label='t("component.common.list.pagination.showTotalCount")'
                        class="totalCountDetailButton"
                    >
                        <template v-slot:icon>
                            <OIcon icon="fa#eye" />
                        </template>
                    </OButton>
                </div>

                <div v-else>
                    <strong>
                        <span class="ml-1">
                            {{ t('component.common.list.pagination.noEntries') }}
                        </span>
                    </strong>
                </div>
            </template>

            <template v-slot:cell(target)="{ data }">
                <UriLink
                    :uri="data.item.target"
                    :value="objects[data.item.target]"
                    :to="{
            path: opensilex.getTargetPath(data.item.target, contextUri, objectsPath[data.item.target])
          }"
                ></UriLink>
            </template>

            <template v-slot:cell(variable)="{ data }">
                <UriLink
                    :uri="data.item.variable"
                    :value="getVariableName(data.item.variable)"
                    :to="{
            path: '/variable/details/' + encodeURIComponent(data.item.variable),
          }"
                ></UriLink>
            </template>

            <template v-slot:cell(value)="{ data }">
                {{ data.item.value?.toString() }}
            </template>

            <template v-slot:cell(provenance)="{ data }">
                <UriLink
                    :uri="data.item.provenance.uri"
                    :value="provenances[data.item.provenance.uri]"
                    :to="{
            path: '/provenances/details/' +
              encodeURIComponent(data.item.provenance.uri),
          }"
                ></UriLink>
            </template>

            <template v-slot:cell(actions)="{data}">
              <n-button-group size="small" class="btn-group btn-group-sm">
                    <DetailButton
                        v-if="user.hasCredential(credentials.CREDENTIAL_DEVICE_MODIFICATION_ID)"
                        @click="showDataDetailsModal(data.item)"
                        label="component.data.view.list.details"
                        :small="true"
                    ></DetailButton>
                </n-button-group>
            </template>

        </TableAsyncView>

        <DataProvenanceModalView
            ref="dataProvenanceModalView"
        ></DataProvenanceModalView>
    </div>
</template>

<script setup lang="ts">
import OpenSilexVuePlugin from "../../models/OpenSilexVuePlugin";
import {DataService} from "opensilex-core/api/data.service";
import {OntologyService} from "opensilex-core/api/ontology.service";
import {VariablesService} from "opensilex-core/api/variables.service";
import {DataGetSearchDTO} from "opensilex-core/model/dataGetSearchDTO";
import DataProvenanceModalView from "./DataProvenanceModalView.vue"
import DetailButton from "@/components/common/buttons/DetailButton.vue";
import UriLink from "@/components/common/views/UriLink.vue";
import TableAsyncView from "@/components/common/views/TableAsyncView.vue";
import OButton from "opensilex-vue-library/components/common/OButton.vue";
import OIcon from "opensilex-vue-library/components/common/OIcon.vue";
import type HttpResponse from "opensilex-core/HttpResponse";
import type {OpenSilexResponse} from "opensilex-core/HttpResponse";
import {computed, inject, ref, useTemplateRef} from "vue";
import {useStore} from "vuex";
import {useRoute} from "vue-router";
import {useI18n} from "vue-i18n";
import {BatchHistoryGetDTO, ProvenanceGetDTO} from "opensilex-core/lib";
import {NButtonGroup, NSpace} from "naive-ui";

const opensilex = inject<OpenSilexVuePlugin>('$opensilex')
const store = useStore()
const route = useRoute()
const {t, n} = useI18n()

const dataService = opensilex.getService<DataService>('opensilex.DataService')
const ontologyService = opensilex.getService<OntologyService>('opensilex.OntologyService')
const variablesService = opensilex.getService<VariablesService>('opensilex.VariablesService')

const visibleDetails = ref<boolean>(false)
const selectedProvenance = ref<any>(null)
const objects = ref<{ [key: string]: string }>({})
const objectsPath = ref<{ [key: string]: string }>({})
const variableNames = ref<{ [key: string]: string }>({})
const provenances = ref<{ [key: string]: string }>({})
const currentPage = ref<number>(1)
const currentPageSize = ref<number>(20)
const currentPageItemCount = ref<number>(0)
const totalCount = ref<number>()
const totalCountLoaded = ref<boolean>(false)


const tableRef = useTemplateRef<InstanceType<typeof TableAsyncView>>('tableRef')
const dataProvenanceModalView = useTemplateRef<InstanceType<typeof DataProvenanceModalView>>('dataProvenanceModalView')

const props = withDefaults(defineProps<{
  contextUri?: string
}>(), {
  contextUri: ""
})

const filter = defineModel<any>("listFilter",
        {
            default: () => {
                return {
                    start_date: null,
                    end_date: null,
                    variables: [],
                    provenance: null,
                    experiments: [],
                    scientificObjects: [],
                    targets: [],
                    devices: [],
                    facilities: [],
                    operators: [],
                    batch_uri: null
                };
            },
        })

const user = computed(() => {
  return store.state.user;
})

const credentials = computed(() => {
  return store.state.credentials;
})


const fields = computed(() =>
{
  let tableFields: any = [
    {
      key: "target",
      label: "component.data.view.list.object",
    },
    {
      key: "date",
      label: "component.data.view.list.date",
      sortable: true,
    },
    {
      key: "variable",
      label: "component.data.view.list.variable",
      sortable: true,
    },
    {
      key: "value",
      label: "component.data.view.list.value",
      sortable: false,
    },
    {
      key: "provenance",
      label: "component.data.view.list.provenance",
      sortable: false
    },
    {
      key: "actions",
      label: "component.common.actions"
    }
  ];
  return tableFields;
})

const paginationInfo = computed(() => {
  const hasResults = currentPageItemCount.value > 0
  const start = hasResults ? (currentPage.value - 1) * currentPageSize.value + 1 : 0
  const end = hasResults ? start + currentPageItemCount.value - 1 : 0

  return {
    start,
    end,
    total: totalCount.value ?? 0,
    hasResults
  }
})

   function getVariableName(variableUri: string): string {
        return variableNames.value[opensilex.getLongUri(variableUri)];
    }

  function resetCountState() {
    totalCount.value = undefined;
    totalCountLoaded.value = false;
  }

  function refresh() {
    resetCountState();
    opensilex.updateURLParameters(filter.value);
    tableRef.value?.setPage(1);
    tableRef.value?.refresh();
  }

opensilex.updateFiltersFromURL(route.query, filter.value);

function getProvenance(uri: string): Promise<ProvenanceGetDTO> {
  if (uri != undefined) {
    return dataService
        .getProvenance(uri)
        .then((http: HttpResponse<OpenSilexResponse<ProvenanceGetDTO>>) => {
          return http.response.result;
        });
  }
}

/**
 * Gets the batch history dto, containing a link to csv document
 */
function getBatch(uri: string): Promise<BatchHistoryGetDTO> {
  if (uri != undefined) {
    return dataService
        .getBatchHistory(uri)
        .then((http: HttpResponse<OpenSilexResponse<BatchHistoryGetDTO>>) => {
          return http.response.result;
        });
  }
}

    async function showDataDetailsModal(item: DataGetSearchDTO) {
        opensilex.enableLoader();
        try {
            const provenanceSearchResult = await getProvenance(item.provenance.uri);
            const batchSearchResult = await getBatch(item.batchUri);
            const value = {
                provenance: provenanceSearchResult,
                data: item,
                batch: batchSearchResult
            };
            dataProvenanceModalView.value?.setProvenanceAndBatch(value);
            dataProvenanceModalView.value?.show();
        } catch (error) {
            console.error("Failed to fetch provenance or Batch:", error);
        }
    }

  async function loadTotalCount() {
    try {
      const http = await countDataList();
      totalCount.value = http.response.result;
      totalCountLoaded.value = true;
    } catch (error) {
      opensilex.errorHandler(error);
    }
  }

  function countDataList() {
       let provUris = opensilex.prepareGetParameter(filter.value.provenance);
       if (provUris != undefined) {
           provUris = [provUris];
       }

       return dataService.countData(
           // Count data, set limit to  since here we want the exact/total data count according the current filter
           opensilex.prepareGetParameter(filter.value.start_date),
           opensilex.prepareGetParameter(filter.value.end_date),
           undefined,
           filter.value.experiments,
           opensilex.prepareGetParameter(filter.value.variables),
           opensilex.prepareGetParameter(filter.value.devices),
           undefined,
           undefined,
           provUris,
           undefined,
           opensilex.prepareGetParameter(filter.value.operators),
           filter.value.germplasm_group,
           filter.value.germplasm,
           0,
         filter.value.batch_uri,
           [].concat(
               filter.value.scientificObjects,
               filter.value.facilities,
               filter.value.targets) // targets & os & facilities

       )
    }


  function  searchDataList(options) {
        let provUris = opensilex.prepareGetParameter(filter.value.provenance);
        if (provUris != undefined) {
            provUris = [provUris];
        }

        currentPage.value = options.currentPage + 1;
        currentPageSize.value = options.pageSize;

        return new Promise((resolve, reject) => {
            dataService.searchDataListByTargets(
                opensilex.prepareGetParameter(filter.value.start_date),
                opensilex.prepareGetParameter(filter.value.end_date),
                undefined,
                filter.value.experiments,
                opensilex.prepareGetParameter(filter.value.variables),
                opensilex.prepareGetParameter(filter.value.devices),
                undefined,
                undefined,
                provUris,
                undefined,
                filter.value.germplasm_group,
                opensilex.prepareGetParameter(filter.value.operators),
                filter.value.germplasm,
                filter.value.batch_uri,
                options.orderBy,
                options.currentPage,
                options.pageSize,
                [].concat(filter.value.scientificObjects, filter.value.facilities, filter.value.targets) // targets & os & facilities
            )
                .then((http) => {
                    currentPageItemCount.value = http.response.result.length;
                    let promiseArray = [];
                    let objectsToLoad = [];
                    let variablesToLoad = [];
                    let provenancesToLoad = [];

                    if (http.response.result.length > 0) {
                        for (let i in http.response.result) {

                            let objectURI = http.response.result[i].target;
                            if (objectURI != null && !objectsToLoad.includes(objectURI)) {
                                objectsToLoad.push(objectURI);
                            }

                            let variableURI = http.response.result[i].variable;
                            if (!variablesToLoad.includes(variableURI)) {
                                variablesToLoad.push(variableURI);
                            }

                            let provenanceURI = http.response.result[i].provenance.uri;
                            if (!provenancesToLoad.includes(provenanceURI)) {
                                provenancesToLoad.push(provenanceURI);
                            }
                        }

                        if (objectsToLoad.length > 0) {
                            promiseArray.push(opensilex.loadOntologyLabelsWithType(objectsToLoad, props.contextUri, objects.value, ontologyService));
                        }

                        if (variablesToLoad.length > 0) {
                            let promiseVariable = variablesService
                                .searchVariablesByURIs(variablesToLoad)
                                .then((httpObj) => {
                                    for (let j in httpObj.response.result) {
                                        let variable = httpObj.response.result[j];
                                        variableNames.value[opensilex.getLongUri(variable.uri)] = variable.name;
                                    }
                                })
                                .catch(reject);
                            promiseArray.push(promiseVariable);
                        }

                        if (provenancesToLoad.length > 0) {
                            let promiseProvenance = dataService
                                .searchProvenancesByURIs(provenancesToLoad)
                                .then((httpObj) => {
                                    for (let j in httpObj.response.result) {
                                        let prov = httpObj.response.result[j];
                                        provenances.value[prov.uri] = prov.name;
                                    }
                                })
                                .catch(reject);
                            promiseArray.push(promiseProvenance);
                        }

                        Promise.all(promiseArray).then((values) => {
                            Promise.all([loadObjectsPath()]).then((value) => {
                                resolve(http);
                            })
                        });

                    } else {
                        resolve(http);
                    }
                })
                .catch(reject);
        });
    }

/**
 * Construct paths for each target's UriLink components according to their type.
 */
function loadObjectsPath(): Promise<unknown> {
  // Ensure that at least one object has been loaded
  const objectURIs = Object.keys(objects.value)

  if (objectURIs.length === 0) {
    return Promise.resolve()
  }

  return ontologyService
      .getURITypes(objectURIs)
      .then((httpObj) => {
        for (const j in httpObj.response.result) {
          const obj = httpObj.response.result[j]

          objectsPath.value[obj.uri] =
              opensilex.getPathFromUriTypes(obj.rdf_types)
        }
      })
}

defineExpose({
  refresh
})
</script>

<style scoped lang="scss">
.exportButton {
    margin-left: 15px;
}

.totalCountDisplay {
    display: flex;
    align-items: center;
}

.totalCountDetailButton {
    background: none;
    border: none;
    color: var(--main-color-theme);
    padding: 0 4px;
    line-height: 1;
}

.totalCountDetailButton:focus {
    color: #02c5ab;
    background: none
}
</style>
