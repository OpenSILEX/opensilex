<template>
  <Modal
    ref="modalRef"
    modalWidth="1400px"
    :closeOnEsc="true"
    :destroyOnClose="true"
    :headerDivider="false"
    :footerDivider="false"
    @after-enter="onModalShown"
  >
    <template #header>
      <div class="modal-title">
        <OIcon icon="bi#bi-bullseye" />
        {{ t('component.scientificObjects.modal-title') }}
      </div>
    </template>

    <div class="modal-body">
      <n-layout has-sider class="so-layout">
        <SearchFiltersSidebar
          :activeFiltersCount="activeFiltersCount"
          v-model:filtersCollapsed="searchFiltersToggle"
          @refresh="refresh"
          @reset="reset"
        >
          <!-- Name -->
          <n-form-item :label="t('component.common.name')" class="compact-form-item">
            <StringFilter
              :filter="filter.name"
              :placeholder="t('component.common.forms-generic-placeholders.name-placeholder')"
              class="searchFilter"
              @update:filter="filter.name = $event"
              @handlingEnterKey="refresh"
            />
          </n-form-item>

          <!-- Experiment -->
          <n-form-item :show-feedback="false" class="compact-form-item">
            <ExperimentSelector
              :multiple="false"
              :experiments="filter.experiment"
              :label="t('component.experiment.view.experiment-experiments')"
              :placeholder="t('component.experiment.experiment-placeholder')"
              class="searchFilter"
              @update:experiments="filter.experiment = $event"
              @handlingEnterKey="refresh"
            />
          </n-form-item>

          <!-- Type -->
          <n-form-item
            :label="$t('component.common.type')"
            :show-feedback="false"
            class="compact-form-item"
          >
            <ScientificObjectTypeSelector
              :types="filter.types"
              :multiple="true"
              class="searchFilter"
              @update:types="filter.types = $event"
              @handlingEnterKey="refresh"
            />
          </n-form-item>

          <!-- Advanced -->
          <n-collapse
            v-model:expanded-names="expandedNames"
            :accordion="false"
            class="advancedFiltersSearch"
          >
            <n-collapse-item :title="$t('component.common.advanced-search-title')" name="adv">
              <!-- Germplasm -->
              <n-form-item :show-feedback="false" class="compact-form-item">
                <GermplasmSelector
                  :multiple="false"
                  :germplasm="filter.germplasm"
                  :experiment="filter.experiment"
                  class="searchFilter"
                  @update:germplasm="filter.germplasm = $event"
                  @handlingEnterKey="refresh"
                />
              </n-form-item>

              <!-- Factor levels -->
              <n-form-item :show-feedback="false" class="compact-form-item">
                <FactorLevelSelector
                  :factorLevels="filter.factorLevels"
                  :multiple="true"
                  :required="false"
                  class="searchFilter"
                  @update:factorLevels="filter.factorLevels = $event"
                  @handlingEnterKey="refresh"
                />
              </n-form-item>

              <!-- Existence date -->
              <n-form-item
                :label="t('component.scientificObjects.filters.existenceDate')"
                :show-feedback="false"
              >
                <DateForm
                  :value="filter.existenceDate"
                  class="searchFilter"
                  @update:value="filter.existenceDate = $event"
                />
              </n-form-item>

              <br />

              <!-- Creation date -->
              <n-form-item
                :label="t('component.common.date-time.creationDate')"
                :show-feedback="false"
              >
                <DateForm
                  :value="filter.creationDate"
                  class="searchFilter"
                  @update:value="filter.creationDate = $event"
                />
              </n-form-item>

              <!-- Criteria search -->
              <n-form-item :show-feedback="false">
                <CriteriaSearchModalCreator
                  ref="criteriaSearchCreateModal"
                  class="searchFilter"
                  :criteria_dto="filter.criteriaDto"
                  :required="false"
                  :requiredBlue="false"
                  @update:criteria_dto="filter.criteriaDto = $event"
                />
              </n-form-item>
            </n-collapse-item>
          </n-collapse>
        </SearchFiltersSidebar>

        <!-- CONTENU -->
        <n-layout-content class="so-content">
          <ScientificObjectList
            ref="soList"
            :isSelectable="true"
            :noActions="true"
            :pageSize="10"
            :searchFilter="filter"
            :noUpdateURL="true"
            :maximumSelectedRows="maximumSelectedRows"
            :variables="variables"
            :devices="devices"
            @select="onSelect"
            @unselect="onUnselect"
            @selectall="onSelectAll"
          />
        </n-layout-content>
      </n-layout>
    </div>

    <template #footer>
      <n-space justify="end">
        <n-button tertiary @click="hide(false)">
          {{ $t('component.common.close') }}
        </n-button>
        <n-button type="primary" class="greenThemeColor" @click="hide(true)">
          {{ $t('component.common.validateSelection') }}
        </n-button>
      </n-space>
    </template>
  </Modal>
</template>

<script setup lang="ts">
import { computed, nextTick, reactive, ref, useTemplateRef, watch } from 'vue'
import {
  NButton,
  NSpace,
  NLayout,
  NLayoutContent,
  NFormItem,
  NCollapse,
  NCollapseItem
} from 'naive-ui'
import CriteriaSearchModalCreator from './CriteriaSearchModalCreator.vue'
import { useI18n } from 'vue-i18n'
import Modal from "@/components/common/views/Modal.vue";
import SearchFiltersSidebar from "@/components/common/filters/SearchFiltersSidebar.vue";
import StringFilter from "@/components/common/filters/StringFilter.vue";
import ExperimentSelector from "@/components/experiments/ExperimentSelector.vue";
import ScientificObjectList from "@/components/scientificObjects/ScientificObjectList.vue";
import DateForm from "@/components/common/forms/DateForm.vue";
import FactorLevelSelector from "@/components/experiments/factors/FactorLevelSelector.vue";
import GermplasmSelector from "@/components/germplasm/GermplasmSelector.vue";
import ScientificObjectTypeSelector from "@/components/scientificObjects/ScientificObjectTypeSelector.vue";
import OIcon from "opensilex-vue-library/components/common/OIcon.vue";

type ScientificObjectFilter = {
  name: string
  experiment: any
  germplasm: any
  factorLevels: any[]
  types: any[]
  existenceDate: any
  creationDate: any
  criteriaDto: { criteria_list: any[] }
}

type SelectableItem = {
  id: string
  label: string
  isDisabled?: boolean
  [key: string]: any
}

const props = defineProps<{
  searchFilter?: ScientificObjectFilter
  selected?: any[]
  /** Maximum number of scientific objects that can be selected, no limit if undefined */
  maximumSelectedRows?: number
  /** Only list the scientific objects having data on these variables / measured by these devices */
  variables?: string[]
  devices?: string[]
}>()

const emit = defineEmits<{
  (e: 'update:searchFilter', value: ScientificObjectFilter): void
  (e: 'onValidate', value: any[]): void
  (e: 'onClose'): void
  (e: 'shown'): void
  (e: 'select', value: any): void
  (e: 'unselect', value: any): void
  (e: 'selectall', value: any): void
}>()

const { t } = useI18n()

const soList = ref<any>(null)
const criteriaSearchCreateModal = ref<InstanceType<typeof CriteriaSearchModalCreator> | null>(null)

const modalRef = useTemplateRef<InstanceType<typeof Modal>>('modalRef')
const searchFiltersToggle = ref(true)
const expandedNames = ref<string[]>([])

const filter = reactive<ScientificObjectFilter>(defaultFilter())
const selectedItems = ref<SelectableItem[]>([])

function defaultFilter(): ScientificObjectFilter {
  return {
    name: '',
    experiment: undefined,
    germplasm: undefined,
    factorLevels: [],
    types: [],
    existenceDate: undefined,
    creationDate: undefined,
    criteriaDto: { criteria_list: [] }
  }
}

const activeFiltersCount = computed(() => {

  const staticFilters = [
    filter.name,
    filter.experiment,
    filter.germplasm,
    filter.factorLevels,
    filter.types,
    filter.existenceDate,
    filter.creationDate,
    filter.criteriaDto.criteria_list
  ]

  return staticFilters.filter(v => {
    if (Array.isArray(v)) return v.length > 0
    return v !== undefined && v !== null && String(v).trim() !== ''
  }).length
})

watch(
  () => props.searchFilter,
  newValue => {
    Object.assign(filter, defaultFilter(), newValue || {})
  },
  { immediate: true, deep: true }
)

watch(
  () => props.selected,
  newSelected => {
    selectedItems.value = normalizeItems(newSelected || [])
  },
  { immediate: true, deep: true }
)

function normalizeItem(item: any): SelectableItem | null {
  if (!item) {
    return null
  }

  if (item.id && item.label) {
    return {
      ...item,
      id: item.id,
      label: item.label,
      uri: item.uri ?? item.id,
      name: item.name ?? item.label
    }
  }

  if (item.uri && item.name) {
    return {
      ...item,
      id: item.uri,
      label: item.name,
      uri: item.uri,
      name: item.name
    }
  }

  if (typeof item === 'string') {
    return {
      id: item,
      label: item,
      uri: item,
      name: item
    }
  }

  return null
}

function normalizeItems(items: any[]): SelectableItem[] {
  const byId = new Map<string, SelectableItem>()

  items.forEach(item => {
    const normalized = normalizeItem(item)

    if (normalized?.id) {
      byId.set(normalized.id, normalized)
    }
  })

  return Array.from(byId.values())
}

function getItemUri(item: any) {
  if (!item) {
    return undefined
  }

  if (typeof item === 'string') {
    return item
  }

  return item.uri ?? item.id
}

function emitFilterUpdate() {
  emit('update:searchFilter', { ...filter })
}

function show() {
  modalRef.value?.show()
}

function hide(validate: boolean) {
  modalRef.value?.hide()

  if (validate) {
    emit('onValidate', selectedItems.value)
  } else {
    emit('onClose')
  }
}

async function refresh() {
  emitFilterUpdate()

  await nextTick()

  if (soList.value?.refreshWithKeepingSelection) {
    await soList.value.refreshWithKeepingSelection()
  } else {
    await soList.value?.refresh?.()
  }

  await applySelectionToPage()
}

async function refreshWithKeepingSelection() {
  await refresh()
}

async function reset() {
  Object.assign(filter, defaultFilter())
  selectedItems.value = []

  criteriaSearchCreateModal.value?.resetCriteriaListAndSave?.()

  emitFilterUpdate()

  await nextTick()
  await soList.value?.resetSelection?.()
  await soList.value?.refresh?.()
}

function searchFiltersPanel() {
  return t('searchfilter.label')
}

function upsertSelectedItem(item: any) {
  const normalized = normalizeItem(item)

  if (!normalized?.id) {
    return
  }

  const index = selectedItems.value.findIndex(selected => selected.id === normalized.id)

  if (index === -1) {
    selectedItems.value.push(normalized)
  } else {
    selectedItems.value[index] = {
      ...selectedItems.value[index],
      ...normalized
    }
  }
}

function removeSelectedItem(item: any) {
  const uri = getItemUri(item)

  if (!uri) {
    return
  }

  selectedItems.value = selectedItems.value.filter(selected => selected.id !== uri)
}

function onSelect(value: any) {
  upsertSelectedItem(value)
  emit('select', normalizeItem(value) ?? value)
}

function onUnselect(value: any) {
  removeSelectedItem(value)
  emit('unselect', normalizeItem(value) ?? value)
}

function onSelectAll(value: any) {
  const values = Array.isArray(value) ? value : [value]

  values.forEach(item => {
    upsertSelectedItem(item)
  })

  emit('selectall', selectedItems.value)
}

function selectItem(row: any) {
  const normalized = normalizeItem(row)

  if (!normalized) {
    return
  }

  upsertSelectedItem(normalized)
  soList.value?.onItemSelected?.(normalized)
}

function unSelect(row: any) {
  const normalized = normalizeItem(row)

  if (!normalized) {
    return
  }

  removeSelectedItem(normalized)
  soList.value?.onItemUnselected?.(normalized)
}

function setInitiallySelectedItems(items: any[]) {
  selectedItems.value = normalizeItems(items)
}

async function applySelectionToPage() {
  await nextTick()

  selectedItems.value.forEach(item => {
    soList.value?.onItemSelected?.(item)
  })
}

async function onModalShown() {
  emit('shown')

  await nextTick()
  await applySelectionToPage()
}

/**
 * Méthodes dédiées au mode "éléments sélectionnés seulement".
 * Si ScientificObjectList / TableAsyncView appelle ces méthodes,
 * elles permettent de récupérer la sélection complète multi-pages.
 */
function getSelected() {
  return selectedItems.value
}

function getSelectedItems() {
  return selectedItems.value
}

defineExpose({
  show,
  hide,
  refresh,
  reset,
  refreshWithKeepingSelection,
  selectItem,
  unSelect,
  setInitiallySelectedItems,
  applySelectionToPage,
  getSelected,
  getSelectedItems
})
</script>

<style scoped>
.modal-title {
  display: flex;
  align-items: center;
  gap: 0.5rem;
}

.modal-body {
  padding: 8px 0;
}

.so-layout {
  background: transparent;
}

.globalFiltersSearchButton span {
  display: block !important;
}

.advancedFiltersSearch {
  margin-top: 10px;
}

/* neutralisation des classes injectées par naive dans les <n-form-item> qui créent des espaces indésirés entre les champs */
:deep(.compact-form-item) {
  --n-label-height: 0px !important;
  --n-label-padding: 0 !important;
}
</style>
