<template>
  <div class="container-fluid">
    <PageActions class="pageActionsBtns">
      <CreateButton
          v-if="user.hasCredential(credentials.CREDENTIAL_EXPERIMENT_MODIFICATION_ID)"
          @click="createRootScientificObject()"
          label="component.scientificObjects.actions.add"
          class="createButton"
      ></CreateButton>&nbsp;

      <CreateButton
          v-if="user.hasCredential(credentials.CREDENTIAL_SCIENTIFIC_OBJECT_MODIFICATION_ID)"
          @click="importForm.show()"
          label="component.common.import-files.csv-import"
          class="createButton"
      ></CreateButton>

      <OButton
          @click="exportCSV(true)"
          class="createButton greenThemeColor"
          icon="bi-download"
          :disabled="soTree?.nodeList.length === 0"
          :label='t("component.menu.experimentalDesign.btn-exportAll")'
      ></OButton>

      <ScientificObjectCSVImporter
          ref="importForm"
          :experimentURI="uri"
          @csvImported="onCsvImported()"
      ></ScientificObjectCSVImporter>
    </PageActions>

    <PageContent class="pagecontent">
      <n-layout has-sider class="so-layout">
        <SearchFiltersSidebar
            :activeFiltersCount="activeFiltersCount"
            v-model:filtersCollapsed="searchFiltersToggle"
            @refresh="unselectRefresh()"
            @reset="resetSearch()"
        >
          <!-- Name -->
          <n-form-item
              :label="t('component.common.name')" class="compact-form-item">
            <StringFilter
                id="name"
                v-model:filter="filters.name"
                placeholder="component.experiment.label"
                class="searchFilter"
                @handlingEnterKey="unselectRefresh()"
            ></StringFilter>
          </n-form-item>

          <!-- Object type -->
          <n-form-item
              :label="t('component.scientificObjects.objectType')"
              :show-feedback="false"
              class="compact-form-item"
          >
            <ScientificObjectTypeSelector
                id="type"
                v-model:selected="filters.types"
                :key="refreshKey"
                :multiple="true"
                :experimentURI="uri"
                class="searchFilter"
                @handlingEnterKey="unselectRefresh()"
            ></ScientificObjectTypeSelector>
          </n-form-item>

          <!-- Parent -->
          <n-form-item
              :label="t('component.common.parent')"
              :show-feedback="false"
              class="compact-form-item"
          >
            <FormSelector
                id="parentFilter"
                v-model:selected="filters.parent"
                :multiple="false"
                :required="false"
                :searchMethod="searchParents"
                :placeholder="t('component.scientificObjects.parent-placeholder')"
                class="searchFilter"
                @handlingEnterKey="unselectRefresh()"
            ></FormSelector>
          </n-form-item>

          <!-- Germplasm -->
          <n-form-item :show-feedback="false" class="compact-form-item">
            <GermplasmSelector
                :germplasm="filters.germplasm"
                :multiple="false"
                :experiment="uri"
                class="searchFilter"
                @update:germplasm="filters.germplasm = $event"
                @handlingEnterKey="unselectRefresh()"
            ></GermplasmSelector>
          </n-form-item>

          <!-- Factor levels -->
          <n-form-item :show-feedback="false" class="compact-form-item">
            <FactorLevelSelector
                id="factorLevels"
                v-model:factorLevels="filters.factorLevels"
                :multiple="true"
                :required="false"
                :experimentURI="uri"
                class="searchFilter"
                @handlingEnterKey="unselectRefresh()"
            ></FactorLevelSelector>
          </n-form-item>

          <!-- Criteria search -->
          <n-form-item :show-feedback="false" class="compact-form-item">
            <CriteriaSearchModalCreator
                ref="criteriaSearchCreateModal"
                v-model:criteria_dto="filters.criteriaDto"
                :required="false"
                :requiredBlue="false"
                class="searchFilter"
          ></CriteriaSearchModalCreator>
          </n-form-item>
        </SearchFiltersSidebar>

        <n-layout-content class="event-content">
          <div class="so-panels" :class="{ 'so-panels--row': searchFiltersToggle }">
            <n-card class="treePanel">
              <n-space class="listActionButtons" align="center">
                <n-dropdown
                    :options="selectionOptions"
                    trigger="hover"
                    @select="handleSelectionAction"
                >
                  <n-button size="small" class="greenThemeColor">
                    {{ t('component.common.display') }}
                  </n-button>
                </n-dropdown>

                <n-dropdown
                    :options="dropdownOptions"
                    :disabled="selectedObjects.length === 0"
                    trigger="hover"
                    placement="bottom-end"
                    @select="handleDropdownAction"
                >
                  <n-button
                      size="small"
                      :disabled="selectedObjects.length === 0"
                      :class="selectedObjects.length === 0 ? 'btn-disabled' : 'greenThemeColor'"
                  >
                    {{ t('component.common.actions') }}
                  </n-button>
                </n-dropdown>

                <div class="displayAndListSelectionCount">
                  <strong>
                    <span v-if="soTree?.rootTotalCount" class="ml-1">
                      {{ t('component.common.list.pagination.nbEntries', {
                        limit: 1,
                        offset: soTree.loadedRootCount,
                        totalRow: n(soTree.rootTotalCount)
                      }) }}
                    </span>
                    <span v-else class="ml-1">
                      {{ t('component.common.list.pagination.noEntries') }}
                    </span>
                  </strong>
                  <span> | </span>
                  <n-p>
                    {{ t('component.common.list.selected') }} :
                    <span class="badge badge-pill greenThemeColor">{{ selectedObjects.length }}</span>
                  </n-p>
                </div>
              </n-space>

              <TreeViewAsync
                  ref="soTree"
                  v-model:selection="selectedObjects"
                  :searchMethod="loadChildren"
                  :searchMethodRoot="searchRoots"
                  :enableSelection="true"
                  @select="displayScientificObjectDetailsIfNew($event.data.uri)"
              >
                <template v-slot:headerSelection>
                  <n-checkbox
                      :checked="selectAll && selectedObjects.length > 0"
                      :indeterminate="!selectAll && selectedObjects.length > 0"
                      @update:checked="onHeaderSelectionChange"
                  />
                </template>

                <template v-slot:node="{ node }">
                  {{ node.title }}
                </template>

                <template v-slot:buttons="{ node }">

                  <n-button-group class="btn-group btn-group-sm">
                    <EditButton
                        v-if="user.hasCredential(credentials.CREDENTIAL_SCIENTIFIC_OBJECT_MODIFICATION_ID)"
                        :small="true"
                        @click="editScientificObject(node.data.uri)"
                        label="component.scientificObjects.actions.edit"
                    ></EditButton>
                    <OAddChildButton
                        v-if="user.hasCredential(credentials.CREDENTIAL_SCIENTIFIC_OBJECT_MODIFICATION_ID)"
                        :small="true"
                        @click="createChildScientificObject(node.data.uri)"
                        :label="t('component.scientificObjects.actions.add-child')"
                    ></OAddChildButton>
                    <DeleteButton
                        v-if="user.hasCredential(credentials.CREDENTIAL_SCIENTIFIC_OBJECT_DELETE_ID)"
                        :small="true"
                        @click="deleteScientificObject(node)"
                        label="component.scientificObjects.actions.delete"
                    ></DeleteButton>
                  </n-button-group>
                </template>
              </TreeViewAsync>

              <ScientificObjectForm
                  v-if="user.hasCredential(credentials.CREDENTIAL_SCIENTIFIC_OBJECT_MODIFICATION_ID)"
                  ref="soForm"
                  :context="uri"
                  @onUpdate="refreshAfterCreateOrUpdate"
                  @onCreate="refreshAfterCreateOrUpdate"
              ></ScientificObjectForm>
            </n-card>

            <n-card v-if="selected" class="selectedCard">
              <h5>
                <OIcon icon="bi#bi-bullseye" class="title-icon"></OIcon>
                <slot name="name">&nbsp;{{ selected.name }}</slot>
              </h5>

              <nav class="tabs detail-tabs mb-3">
                <router-link
                    class="nav-link ml-3 tab"
                    :class="{ active: isDetailTab(DetailTab.DETAILS) }"
                    :to="detailTabPath(DetailTab.DETAILS)"> {{ t('component.common.details-label') }}
                </router-link>
                <router-link
                    class="nav-link ml-3 tab"
                    :class="{ active: isDetailTab(DetailTab.EVENTS) }"
                    :to="detailTabPath(DetailTab.EVENTS)"> {{ t('component.menu.events') }}
                  <span v-if="eventQuantity > 0"
                        class="tabWithElements"> {{ opensilex.$numberFormatter.formateResponse(eventQuantity) }} </span>
                </router-link>
                <router-link
                    class="nav-link ml-3 tab"
                    :class="{ active: isDetailTab(DetailTab.POSITIONS) }"
                    :to="detailTabPath(DetailTab.POSITIONS)"> {{ t('component.common.geometry.positions') }}
                  <span v-if="positionQuantity > 0"
                        class="tabWithElements"> {{ opensilex.$numberFormatter.formateResponse(positionQuantity) }} </span>
                </router-link>
                <router-link
                    class="nav-link ml-3 tab"
                    :class="{ active: isDetailTab(DetailTab.ANNOTATIONS) }"
                    :to="detailTabPath(DetailTab.ANNOTATIONS)"> {{ t('component.annotation.list-title') }}
                  <span v-if="annotationQuantity > 0"
                        class="tabWithElements"> {{ opensilex.$numberFormatter.formateResponse(annotationQuantity) }} </span>
                </router-link>
                <router-link
                    class="nav-link ml-3 tab"
                    :class="{ active: isDetailTab(DetailTab.DOCUMENTS) }"
                    :to="detailTabPath(DetailTab.DOCUMENTS)"> {{ t('component.common.details.document') }}
                  <span v-if="documentQuantity > 0"
                        class="tabWithElements"> {{ opensilex.$numberFormatter.formateResponse(documentQuantity) }} </span>
                </router-link>
              </nav>

              <!-- Each tab is a child route of the experiment scientific objects route, see opensilex.front.yml -->
              <router-view v-slot="{ Component }">
                <component
                    v-if="Component"
                    :is="Component"
                    :key="selected.uri"
                    v-bind="currentDetailTabProps"
                    v-on="currentDetailTabListeners"
                ></component>
              </router-view>
            </n-card>
          </div>
        </n-layout-content>
      </n-layout>
    </PageContent>

    <DocumentForm
        v-if="user.hasCredential(credentials.CREDENTIAL_DOCUMENT_MODIFICATION_ID)"
        ref="documentForm"
        createTitle="component.common.addDocument"
        editTitle=""
    ></DocumentForm>

    <EventCsvForm
        v-if="user.hasCredential(credentials.CREDENTIAL_EVENT_MODIFICATION_ID)"
        ref="eventCsvForm"
        :targets="selectedObjects"
    ></EventCsvForm>

    <EventCsvForm
        v-if="user.hasCredential(credentials.CREDENTIAL_EVENT_MODIFICATION_ID)"
        ref="moveCsvForm"
        :targets="selectedObjects"
        :isMove="true"
    ></EventCsvForm>>
  </div>
</template>

<script setup lang="ts">
import {computed, inject, onBeforeUnmount, onMounted, ref, useTemplateRef} from "vue";
import {useRoute, useRouter} from "vue-router";
import {useStore} from "vuex";
import {useI18n} from "vue-i18n";
import {NButton, NButtonGroup, NCard, NCheckbox, NFormItem, NLayout, NLayoutContent, NSpace} from "naive-ui";
import {ScientificObjectsService} from "opensilex-core/index";
import {EventsService} from "opensilex-core/api/events.service";
import {AnnotationsService} from "opensilex-core/api/annotations.service";
import {DocumentsService} from "opensilex-core/api/documents.service";
import {PositionsService} from "opensilex-core/api/positions.service";
import OpenSilexVuePlugin from "@/models/OpenSilexVuePlugin";
import PageActions from "@/components/layout/PageActions.vue";
import PageContent from "@/components/layout/PageContent.vue";
import OIcon from "opensilex-vue-library/components/common/OIcon.vue";
import TreeViewAsync from "@/components/common/views/TreeViewAsync.vue";
import OButton from "opensilex-vue-library/components/common/OButton.vue";
import CreateButton from "@/components/common/buttons/CreateButton.vue";
import EditButton from "@/components/common/buttons/EditButton.vue";
import OAddChildButton from "opensilex-vue-library/components/common/OAddChildButton.vue";
import DeleteButton from "@/components/common/buttons/DeleteButton.vue";
import FormSelector from "@/components/common/forms/FormSelector.vue";
import StringFilter from "@/components/common/filters/StringFilter.vue";
import SearchFiltersSidebar from "@/components/common/filters/SearchFiltersSidebar.vue";
import ScientificObjectForm from "@/components/scientificObjects/ScientificObjectForm.vue";
import ScientificObjectCSVImporter from "@/components/scientificObjects/ScientificObjectCSVImporter.vue";
import ScientificObjectTypeSelector from "@/components/scientificObjects/ScientificObjectTypeSelector.vue";
import CriteriaSearchModalCreator, {CriteriaDTO} from "@/components/scientificObjects/CriteriaSearchModalCreator.vue";
import FactorLevelSelector from "@/components/experiments/factors/FactorLevelSelector.vue";
import GermplasmSelector from "@/components/germplasm/GermplasmSelector.vue";
import DocumentForm, {DocumentFormModel} from "@/components/documents/DocumentForm.vue";
import EventCsvForm from "@/components/events/form/csv/EventCsvForm.vue";

//#region Plugins and services
const opensilex = inject<OpenSilexVuePlugin>('$opensilex')
const route = useRoute()
const router = useRouter()
const store = useStore()
const {t, n} = useI18n()
const soService = opensilex.getService<ScientificObjectsService>('opensilex.ScientificObjectsService')
const eventsService = opensilex.getService<EventsService>('opensilex.EventsService')
const annotationsService = opensilex.getService<AnnotationsService>('opensilex.AnnotationsService')
const documentsService = opensilex.getService<DocumentsService>('opensilex.DocumentsService')
const positionsService = opensilex.getService<PositionsService>('opensilex.PositionsService')
//#endregion

//#region Emits
const emit = defineEmits<{
  scientificObjectsUpdated: []
}>()
//#endregion

//#region Template refs
const soForm = useTemplateRef<InstanceType<typeof ScientificObjectForm>>('soForm')
const soTree = useTemplateRef<InstanceType<typeof TreeViewAsync>>('soTree')
const importForm = useTemplateRef<InstanceType<typeof ScientificObjectCSVImporter>>('importForm')
const documentForm = useTemplateRef<InstanceType<typeof DocumentForm>>('documentForm')
const eventCsvForm = useTemplateRef<InstanceType<typeof EventCsvForm>>('eventCsvForm')
const moveCsvForm = useTemplateRef<InstanceType<typeof EventCsvForm>>('moveCsvForm')
const criteriaSearchCreateModal = useTemplateRef<InstanceType<typeof CriteriaSearchModalCreator>>('criteriaSearchCreateModal')
//#endregion

//#region Data and computed
interface ScientificObjectFilters {
  name: string,
  types: Array<string>,
  parent: string,
  germplasm: string,
  factorLevels: Array<string>,
  criteriaDto: CriteriaDTO
}

function defaultFilters(): ScientificObjectFilters {
  return {
    name: "",
    types: [],
    parent: undefined,
    germplasm: undefined,
    factorLevels: [],
    criteriaDto: {criteria_list: []}
  }
}

const uri = ref<string>('')
const searchFiltersToggle = ref<boolean>(true)
const refreshKey = ref<number>(0)
const filters = ref<ScientificObjectFilters>(defaultFilters())

const selected = ref(null)
// URI of the node a child is being created under, so that only that branch is reloaded afterwards.
const pendingParentUri = ref<string | undefined>(undefined)
const selectedObjects = ref<Array<string>>([])
const selectAll = ref<boolean>(false)
const selectAllLimit = ref<number>(10000)

const user = computed(() => {
  return store.state.user;
})

const credentials = computed(() => {
  return store.state.credentials;
})

const lang = computed(() => {
  return store.state.lang;
})

const activeFiltersCount = computed(() => {
  const staticFilters = [
    filters.value.name,
    filters.value.types,
    filters.value.parent,
    filters.value.germplasm,
    filters.value.factorLevels,
    filters.value.criteriaDto.criteria_list
  ]

  return staticFilters.filter(v => {
    if (Array.isArray(v)) return v.length > 0
    return v !== undefined && v !== null && String(v).trim() !== ''
  }).length
})

const dropdownOptions = computed(() => {
  const options: Array<{ label: string, key: string }> = [];
  if (user.value.hasCredential(credentials.value.CREDENTIAL_DOCUMENT_MODIFICATION_ID)) {
    options.push({label: t('component.common.addDocument'), key: 'createDocument'});
  }
  options.push({label: 'Export CSV', key: 'exportCSVSelected'});
  if (user.value.hasCredential(credentials.value.CREDENTIAL_EVENT_MODIFICATION_ID)) {
    options.push({label: t('Event.add-multiple'), key: 'createEvents'});
    options.push({label: t('Move.add'), key: 'createMoves'});
  }
  return options;
})

/**
 * Tabs of the inline detail panel, mirroring the Vue 2 behaviour: each tab is a child route of the experiment
 * scientific objects route (see opensilex.front.yml), so selecting a tab never leaves the experiment page and the tree
 * stays visible. The routed tabs of ScientificObjectDetail cannot be reused here, as they would navigate to the global
 * scientific object detail page.
 */
enum DetailTab {
  DETAILS = 'ExperimentScientificObjectDetails',
  EVENTS = 'ExperimentScientificObjectEvents',
  POSITIONS = 'ExperimentScientificObjectPositions',
  ANNOTATIONS = 'ExperimentScientificObjectAnnotations',
  DOCUMENTS = 'ExperimentScientificObjectDocuments',
}

function isDetailTab(tab: DetailTab): boolean {
  return route.name === tab
}

function detailTabPath(tab: DetailTab) {
  return {name: tab, params: {uri: route.params.uri}}
}

const currentDetailTab = computed<DetailTab>(() =>
    Object.values(DetailTab).find(isDetailTab) ?? DetailTab.DETAILS
)

const eventQuantity = ref<number>(0)
const positionQuantity = ref<number>(0)
const annotationQuantity = ref<number>(0)
const documentQuantity = ref<number>(0)

const currentDetailTabProps = computed(() => {
  const objectUri = selected.value?.uri;
  if (!objectUri) {
    return {};
  }

  switch (currentDetailTab.value) {
    case DetailTab.DETAILS:
      return {
        selected: selected.value,
        experiment: uri.value,
        globalView: false
      };
    case DetailTab.EVENTS:
      return {
        target: objectUri,
        context: uri.value,
        columnsToDisplay: new Set(['type', 'start', 'end', 'description']),
        displayTargetFilter: false,
        maximizeFilterSize: true,
        enableActions: true,
        modificationCredentialId: credentials.value.CREDENTIAL_EVENT_MODIFICATION_ID,
        deleteCredentialId: credentials.value.CREDENTIAL_EVENT_DELETE_ID
      };
    case DetailTab.POSITIONS:
      return {
        target: objectUri,
        columnsToDisplay: new Set(['end']),
        enableActions: true,
        modificationCredentialId: credentials.value.CREDENTIAL_EVENT_MODIFICATION_ID,
        deleteCredentialId: credentials.value.CREDENTIAL_EVENT_DELETE_ID
      };
    case DetailTab.ANNOTATIONS:
      return {
        target: objectUri,
        displayTargetColumn: false,
        enableActions: true,
        modificationCredentialId: credentials.value.CREDENTIAL_ANNOTATION_MODIFICATION_ID,
        deleteCredentialId: credentials.value.CREDENTIAL_ANNOTATION_DELETE_ID
      };
    case DetailTab.DOCUMENTS:
      return {
        uri: objectUri,
        modificationCredentialId: credentials.value.CREDENTIAL_DOCUMENT_MODIFICATION_ID
      };
    default:
      return {};
  }
})

const currentDetailTabListeners = computed(() => {
  switch (currentDetailTab.value) {
    case DetailTab.EVENTS:
      // EventList only emits onDelete for now, so the badge is refreshed on deletion.
      return {onDelete: countEvents};
    case DetailTab.POSITIONS:
      return {changed: countPositions, onDelete: countPositions};
    case DetailTab.ANNOTATIONS:
      return {changed: countAnnotations, onDelete: countAnnotations};
    case DetailTab.DOCUMENTS:
      return {changed: countDocuments};
    default:
      return {};
  }
})
//#endregion

//#region Hooks
let langUnwatcher: (() => void) | undefined

onMounted(() => {
  uri.value = decodeURIComponent(route.params.uri as string);
  refresh();

  langUnwatcher = store.watch(
      () => store.getters.language,
      () => {
        refresh();

        if (selected.value) {
          displayScientificObjectDetails(selected.value.uri);
        }
      }
  )
})

onBeforeUnmount(() => {
  langUnwatcher?.()
})
//#endregion

//#region Methods
/**
 * Forces the type selector to reload its options, as the available types depend on the objects of the experiment.
 */
function refreshTypeSelectorComponent() {
  refreshKey.value += 1;
}

function refresh() {
  if (soTree.value) {
    soTree.value.refresh();
    selectAll.value = false;
    onSelectAll();
    selected.value = null;
  }
}

/**
 * Refreshes the tree and drops the current selection, which would otherwise keep objects filtered out of the results.
 */
function unselectRefresh() {
  selected.value = null;
  selectedObjects.value = [];
  refresh();
}

function onCsvImported() {
  refresh();
  emit('scientificObjectsUpdated');
}

function resetSearch() {
  resetFilters();
  refresh();
}

function resetFilters() {
  filters.value = defaultFilters();
  criteriaSearchCreateModal.value.resetCriteriaListAndSave();
}

/**
 * Opens the creation form for a root object: the whole tree is refreshed afterwards.
 */
function createRootScientificObject() {
  pendingParentUri.value = undefined;
  soForm.value.createScientificObject();
}

/**
 * Opens the creation form for a child of the given node. The parent URI is kept so that only that
 * branch is reloaded afterwards, instead of collapsing the whole tree.
 */
function createChildScientificObject(parentUri: string) {
  pendingParentUri.value = parentUri;
  soForm.value.createScientificObject(parentUri);
}

function editScientificObject(objectUri: string) {
  pendingParentUri.value = undefined;
  soForm.value.editScientificObject(objectUri);
}

function refreshAfterCreateOrUpdate(result) {
  const parentUri = pendingParentUri.value;
  pendingParentUri.value = undefined;

  if (parentUri && soTree.value) {
    // Reload only the parent branch, so the newly created child stays visible in place.
    soTree.value.reloadNodeChildren(parentUri);
  } else {
    refresh();
  }
  refreshTypeSelectorComponent();
  emit('scientificObjectsUpdated');
  if (!result || !result.response.result) {
    return;
  }
  displayScientificObjectDetailsIfNew(result.response.result);
}

/**
 * Loads the direct children of a node, whatever its depth. The children endpoint is the only one
 * returning `child_count`, which the tree needs to know whether a node can be expanded, and it
 * returns direct children only - unlike the filtered search, which flattens the whole subtree.
 * Children are deliberately never filtered: the filters select the roots that are displayed.
 */
function loadChildren(nodeURI: string, page: number, pageSize: number) {
  return soService.getScientificObjectsChildren(
      nodeURI,
      uri.value,
      undefined,
      undefined,
      undefined,
      undefined,
      ["name=asc"],
      page,
      pageSize
  );
}

/**
 * Loads the root nodes of the tree, applying the current filters.
 */
function searchRoots(_nodeURI: string, page: number, pageSize: number) {
  const orderBy = ["name=asc"];
  const hasAnyCriterion = filters.value.criteriaDto.criteria_list.length > 0;
  const hasAnyFilter = filters.value.parent
      || filters.value.germplasm
      || filters.value.name.length !== 0
      || filters.value.types.length !== 0
      || filters.value.factorLevels.length !== 0
      || hasAnyCriterion;

  if (!hasAnyFilter) {
    return loadChildren(undefined, page, pageSize);
  }

  return soService.searchScientificObjects(
      uri.value, // experiment?: string,
      filters.value.types, // rdfTypes?: Array<string>,
      filters.value.name, // pattern?: string,
      filters.value.parent, // parentURI?: string,
      filters.value.germplasm ? [filters.value.germplasm] : [], // germplasm?: Array<string>,
      filters.value.factorLevels, // factorLevels?: Array<string>,
      undefined, // facility?: string,
      undefined,
      undefined,
      undefined,
      undefined,
      JSON.stringify(filters.value.criteriaDto),
      orderBy,
      page,
      pageSize
  );
}

function searchParents(query: string, page: number, pageSize: number) {
  return soService
      .searchScientificObjects(
          uri.value, // experiment?: string,
          undefined, // rdfTypes?: Array<string>,
          query, // pattern?: string,
          undefined, // parentURI?: string,
          [], // germplasm?: Array<string>,
          undefined, // factorLevels?: Array<string>,
          undefined, // facility?: string,
          undefined,
          undefined,
          undefined,
          undefined,
          undefined,
          [],
          page,
          pageSize
      )
      .then(http => {
        const nodeList = [];
        for (const so of http.response.result) {
          nodeList.push({
            id: so.uri,
            label: so.name + " (" + so.rdf_type_name + ")"
          });
        }
        http.response.result = nodeList;
        return http;
      });
}

function displayScientificObjectDetailsIfNew(nodeUri: string) {
  if (!selected.value || selected.value.uri != nodeUri) {
    displayScientificObjectDetails(nodeUri);
  }
}

function displayScientificObjectDetails(nodeUri: string) {
  // Switching to another object restarts the detail panel on its first tab, as the Vue 2 version did by remounting it.
  // The first selection keeps the tab of the URL, so that a shared link opens on the right tab.
  if (selected.value && selected.value.uri !== nodeUri && route.name !== DetailTab.DETAILS) {
    router.replace({name: DetailTab.DETAILS, params: {uri: route.params.uri}});
  }

  opensilex.disableLoader();
  soService.getScientificObjectDetail(nodeUri, uri.value)
      .then(http => {
        router.replace({name: DetailTab.DETAILS, params: {uri: route.params.uri}});
        selected.value = http.response.result;
        refreshDetailCounts();
      })
      .catch(opensilex.errorHandler)
      .finally(() => opensilex.enableLoader());
}

/**
 * Reloads the badge counts of the detail panel tabs for the currently selected object.
 */
function refreshDetailCounts() {
  eventQuantity.value = 0;
  positionQuantity.value = 0;
  annotationQuantity.value = 0;
  documentQuantity.value = 0;

  countEvents();
  countPositions();
  countAnnotations();
  countDocuments();
}

function countEvents() {
  const objectUri = selected.value?.uri;
  if (!objectUri) {
    return;
  }
  return eventsService.countEvents([objectUri], undefined, undefined)
      .then(http => {
        eventQuantity.value = http.response.result as number;
      })
      .catch(opensilex.errorHandler);
}

function countPositions() {
  const objectUri = selected.value?.uri;
  if (!objectUri) {
    return;
  }
  return positionsService.countMoves(objectUri, undefined, undefined)
      .then(http => {
        positionQuantity.value = http.response.result as number;
      })
      .catch(opensilex.errorHandler);
}

function countAnnotations() {
  const objectUri = selected.value?.uri;
  if (!objectUri) {
    return;
  }
  return annotationsService.countAnnotations(objectUri, undefined, undefined)
      .then(http => {
        annotationQuantity.value = http.response.result as number;
      })
      .catch(opensilex.errorHandler);
}

function countDocuments() {
  const objectUri = selected.value?.uri;
  if (!objectUri) {
    return;
  }
  return documentsService.countDocuments(objectUri, undefined, undefined)
      .then(http => {
        documentQuantity.value = http.response.result as number;
      })
      .catch(opensilex.errorHandler);
}

function deleteScientificObject(node) {
  const deletedUri = node.data.uri;

  soService.deleteScientificObject(deletedUri, uri.value)
      .then(() => {
        // The detail panel only closes when it was showing the deleted object.
        if (selected.value?.uri === deletedUri) {
          selected.value = null;
        }
        selectedObjects.value = selectedObjects.value.filter(soUri => soUri !== deletedUri);
        soTree.value?.refresh();
        refreshTypeSelectorComponent();
        emit('scientificObjectsUpdated');
      })
      .catch(opensilex.errorHandler);
}

function handleDropdownAction(key: string) {
  switch (key) {
    case 'createDocument':
      createDocument();
      break;
    case 'exportCSVSelected':
      exportCSV(false);
      break;
    case 'createEvents':
      createEvents();
      break;
    case 'createMoves':
      createMoves();
      break;
  }
}

function createDocument() {
  documentForm.value.showCreateForm(initForm());
}

function createEvents() {
  eventCsvForm.value.show();
}

function createMoves() {
  moveCsvForm.value.show();
}

function initForm(): DocumentFormModel {
  return {
    description: {
      uri: undefined,
      identifier: undefined,
      rdf_type: undefined,
      title: undefined,
      date: undefined,
      description: undefined,
      targets: selectedObjects.value,
      authors: undefined,
      language: undefined,
      deprecated: undefined,
      keywords: undefined
    },
    file: undefined
  };
}

/**
 * Exports either every object matching the current filters, or only the selected ones.
 */
function exportCSV(exportAll: boolean) {
  const path = "/core/scientific_objects/export";
  const today = new Date();
  const filename =
      "export_scientific_objects_global_" +
      today.getFullYear() + ""
      + (today.getMonth()) + ""
      + today.getDate() + "_"
      + today.getHours() + ""
      + today.getMinutes()
      + "" + today.getSeconds();

  const exportDto = {
    experiment: uri.value,
    rdf_types: filters.value.types,
    name: filters.value.name,
    factor_levels: filters.value.factorLevels,
    parent: filters.value.parent
  };

  if (!exportAll) {
    Object.assign(exportDto, {
      uris: selectedObjects.value,
    });
  }

  opensilex.downloadFilefromPostService(
      path,
      filename,
      "csv",
      exportDto,
      lang.value
  );
}

const selectionOptions = computed(() => [
  {label: t('component.common.resetSelected'), key: 'resetSelected'},
  {type: 'divider'},
  {label: t('component.common.select-all'), key: 'selectAll'}
])

function handleSelectionAction(key: string) {
  selectAll.value = key === 'selectAll';
  onSelectAll();
}

function onHeaderSelectionChange(checked: boolean) {
  handleSelectionAction(checked ? 'selectAll' : 'resetSelected');
}

function onSelectAll() {
  selectedObjects.value = [];

  if (!selectAll.value) {
    return;
  }

  soService.searchScientificObjects(
      uri.value,
      filters.value.types,
      filters.value.name,
      filters.value.parent,
      [],
      filters.value.factorLevels,
      undefined,
      undefined,
      undefined,
      undefined,
      undefined,
      JSON.stringify(filters.value.criteriaDto),
      undefined,
      0,
      selectAllLimit.value
  ).then(http => {
    const count = http.response.metadata.pagination.totalCount;
    if (count > selectAllLimit.value) {
      alert(t('component.scientificObjects.alertSelectAllLimitSize') + selectAllLimit.value);
      selectAll.value = false;
      return;
    }
    selectedObjects.value = http.response.result.map(soDTO => soDTO.uri);
  });
}
//#endregion
</script>

<style scoped lang="scss">

.pageActionsBtns {
  margin-left: 0;
}

.createButton {
  margin-top: 10px;
}
.pagecontent {
  margin-top: 10px;
  width: 100%;
}

.so-layout {
  height: 100%;
  background: transparent;
}

.so-content {
  height: 100%;
  overflow: auto;
  padding-left: 12px;
}

.listActionButtons {
  position: relative;
  display: flex;
  gap: 0 !important;
  min-height: 28px;
  margin: 0 0 8px;
}

.displayAndListSelectionCount {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-left: auto;
  font-size: 0.8rem;
}

.btn-disabled {
  background-color: #e0e0e0 !important;
  color: #2e2e2e !important;
  border: none !important;
  cursor: not-allowed;
}

/* Detail placed under the tree when the filters sidebar is open,
   and on its right when the sidebar is collapsed */
.so-panels {
  display: flex;
  flex-direction: column;
  gap: 15px;
}

.so-panels--row {
  flex-direction: row;
  align-items: flex-start;
}

.so-panels--row > .treePanel,
.so-panels--row > .selectedCard {
  flex: 1 1 0;
  min-width: 0;
}

/* Tabs wrap onto several lines instead of overflowing the card when their badges make them too wide */
.detail-tabs {
  flex-wrap: wrap;
  row-gap: 0;
}

.detail-tabs > .tab {
  white-space: nowrap;
}
</style>

