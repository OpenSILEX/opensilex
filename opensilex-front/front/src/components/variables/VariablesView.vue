<template>
  <div class="container-fluid py-3">
    <!-- Header -->
    <PageHeader
      icon="fa#vials"
      :hasIcon="true"
      :title="t('VariableView.title')"
      :description="t('VariableView.description')"
      class="detail-element-header"
    />

    <!-- Actions principales -->
    <PageActions :actions="actions" />

    <!-- Onglets -->
    <PageActions :tabs="true">
      <template v-slot>
        <router-link
            class="nav-link ml-3 tab"
            :class="{ active: isVariablesTab(VariablesTab.VARIABLES) }"
            :to="variablesTabPath(VariablesTab.VARIABLES)"> {{ t('component.menu.variables') }}
        </router-link>
        <router-link
            class="nav-link ml-3 tab"
            :class="{ active: isVariablesTab(VariablesTab.ENTITIES) }"
            :to="variablesTabPath(VariablesTab.ENTITIES)"> {{ t('VariableView.entity') }}
        </router-link>
        <router-link
            class="nav-link ml-3 tab"
            :class="{ active: isVariablesTab(VariablesTab.INTEREST_ENTITY) }"
            :to="variablesTabPath(VariablesTab.INTEREST_ENTITY)"> {{ t('VariableView.entityOfInterest') }}
        </router-link>
        <router-link
            class="nav-link ml-3 tab"
            :class="{ active: isVariablesTab(VariablesTab.CHARACTERISTICS) }"
            :to="variablesTabPath(VariablesTab.CHARACTERISTICS)"> {{ t('VariableView.characteristic') }}
        </router-link>
        <router-link
            class="nav-link ml-3 tab"
            :class="{ active: isVariablesTab(VariablesTab.METHODS) }"
            :to="variablesTabPath(VariablesTab.METHODS)"> {{ t('VariableView.method') }}
        </router-link>
        <router-link
            class="nav-link ml-3 tab"
            :class="{ active: isVariablesTab(VariablesTab.UNITS) }"
            :to="variablesTabPath(VariablesTab.UNITS)"> {{ t('VariableView.unit') }}
        </router-link>
        <router-link
            class="nav-link ml-3 tab"
            :class="{ active: isVariablesTab(VariablesTab.GROUPS) }"
            :to="variablesTabPath(VariablesTab.GROUPS)"> {{ t('VariableView.groupVariable') }}
        </router-link>
      </template>
    </PageActions>

    <!-- Actions secondaires -->
    <PageActions class="pageActionsBtns">
      <HelpButton
        @click="openHelpModal"
        label="component.common.help-button"
        :small="true"
        class="helpButton"
      />

      <CreateButton
        v-show="user.hasCredential(credentials.CREDENTIAL_VARIABLE_MODIFICATION_ID)"
        @click="showCreateForm"
        :label="buttonTitle"
        class="createButton"
      />
    </PageActions>

    <!-- Composant dynamique selon l'onglet -->
    <component
      v-if="currentTabComponent"
      :is="currentTabComponent"
      v-on="isVariablesTab(VariablesTab.VARIABLES) ? variableListeners : {}"
      :ref="currentTabRef"
      :elementType="elementType"
    />

    <!-- Composant de crea/edit variable (invisible) -->
    <VariableForm
      ref="variableForm"
      v-if="user.hasCredential(credentials.CREDENTIAL_VARIABLE_MODIFICATION_ID)"
      :createTitle="'component.variable.add'"
      :editTitle="'component.variable.edit'"
      @onCreate="afterVariableSaved"
      @onUpdate="afterVariableSaved"
    />

    <ExternalReferencesModalForm
      ref="skosReferences"
      v-model:references="selected"
      :includeAgroportalSearch="true"
      @onUpdate="updateReferences"
    />

    <!-- Modale de création/édition d’une entité -->
    <AgroportalEntityForm
      ref="entityForm"
      v-if="user.hasCredential(credentials.CREDENTIAL_VARIABLE_MODIFICATION_ID)"
      @onCreate="form => onExternalResourceCreatedOrUpdated('entities', form)"
      @onUpdate="form => onExternalResourceCreatedOrUpdated('entities', form)"
    />

    <!-- Modale d'édition d’une entité d'intérêt -->
    <AgroportalEntityOfInterestForm
      ref="interestEntityForm"
      v-if="user.hasCredential(credentials.CREDENTIAL_VARIABLE_MODIFICATION_ID)"
      @onCreate="form => onExternalResourceCreatedOrUpdated('interestEntity', form)"
      @onUpdate="form => onExternalResourceCreatedOrUpdated('interestEntity', form)"
    />

    <!-- Modale d'édition d’une caractéristique -->
    <AgroportalCharacteristicForm
      ref="characteristicForm"
      v-if="user.hasCredential(credentials.CREDENTIAL_VARIABLE_MODIFICATION_ID)"
      @onCreate="form => onExternalResourceCreatedOrUpdated('characteristics', form)"
      @onUpdate="form => onExternalResourceCreatedOrUpdated('characteristics', form)"
    />

    <!-- Modale d'édition d’une méthode -->
    <AgroportalMethodForm
      ref="methodForm"
      v-if="user.hasCredential(credentials.CREDENTIAL_VARIABLE_MODIFICATION_ID)"
      @onCreate="form => onExternalResourceCreatedOrUpdated('methods', form)"
      @onUpdate="form => onExternalResourceCreatedOrUpdated('methods', form)"
    />

    <!-- Modale d'édition d’une unité -->
    <AgroportalUnitForm
      ref="unitForm"
      v-if="user.hasCredential(credentials.CREDENTIAL_VARIABLE_MODIFICATION_ID)"
      @onCreate="form => onExternalResourceCreatedOrUpdated('units', form)"
      @onUpdate="form => onExternalResourceCreatedOrUpdated('units', form)"
    />

    <!-- Modale de création/édition d’un groupe de variables -->
    <GroupVariablesForm
      ref="variableGroupForm"
      v-if="user.hasCredential(credentials.CREDENTIAL_VARIABLE_MODIFICATION_ID)"
      :createTitle="t('component.variable.groupVariable.add-groupVariable')"
      :editTitle="t('component.variable.groupVariable.edit')"
      @onCreate="form => onExternalResourceCreatedOrUpdated('groups', form)"
      @onUpdate="form => onExternalResourceCreatedOrUpdated('groups', form)"
    />

    <!-- Modale d'aide -->
    <teleport to="body">
      <div v-if="showHelpModal" class="modal-backdrop">
        <div class="modal-content">
          <component
            :is="isVariablesTab(VariablesTab.GROUPS) ? 'opensilex-GroupVariablesHelp' : 'opensilex-VariableHelp'"
            @close="closeHelpModal"
          />
        </div>
      </div>
    </teleport>
  </div>
</template>

<script setup lang="ts">
import {computed, defineAsyncComponent, inject, nextTick, ref, type Ref} from 'vue'
import {useI18n} from 'vue-i18n'
import type OpenSilexVuePlugin from '@/models/OpenSilexVuePlugin'
import {useRoute} from 'vue-router'
import {DataService, VariablesService} from 'opensilex-core/index'
import HttpResponse, {OpenSilexResponse} from 'opensilex-core/HttpResponse'
import {useStore} from 'vuex'

// imports de composants de formulaires
import VariableForm from './form/VariableForm.vue'
import DTOConverter from '../../models/DTOConverter'
import GroupVariablesForm from '../groupVariable/GroupVariablesForm.vue'
import PageHeader from "@/components/layout/PageHeader.vue";
import PageActions from "@/components/layout/PageActions.vue";
import HelpButton from "@/components/common/buttons/HelpButton.vue";
import CreateButton from "@/components/common/buttons/CreateButton.vue";
import ExternalReferencesModalForm from "@/components/common/external-references/ExternalReferencesModalForm.vue";
import AgroportalEntityForm from "@/components/variables/agroportal/AgroportalEntityForm.vue";
import AgroportalEntityOfInterestForm from "@/components/variables/agroportal/AgroportalEntityOfInterestForm.vue";
import AgroportalCharacteristicForm from "@/components/variables/agroportal/AgroportalCharacteristicForm.vue";
import AgroportalMethodForm from "@/components/variables/agroportal/AgroportalMethodForm.vue";
import AgroportalUnitForm from "@/components/variables/agroportal/AgroportalUnitForm.vue";

const opensilex = inject<OpenSilexVuePlugin>('$opensilex')!
const variablesService = opensilex.getService<VariablesService>('opensilex.VariablesService')
const datasService = opensilex.getService<DataService>('opensilex.DataService')
const { t } = useI18n()
const store = useStore()
const user = computed(() => store.state.user)
const credentials = computed(() => store.state.credentials)
const route = useRoute()

// ----------------------
// Onglets
// ----------------------
enum VariablesTab {
  VARIABLES = 'variables',
  ENTITIES = 'entities',
  INTEREST_ENTITY = 'interestEntity',
  CHARACTERISTICS = 'characteristics',
  METHODS = 'methods',
  UNITS = 'units',
  GROUPS = 'groups',
}

const tabDefinitions = [
  { key: VariablesTab.VARIABLES,       component: () => import('./VariableList.vue'),         refKey: 'variableList' },
  { key: VariablesTab.ENTITIES,        component: () => import('./views/EntitiesView.vue'),   refKey: 'entitiesView' },
  { key: VariablesTab.INTEREST_ENTITY, component: () => import('./views/EntityOfInterestView.vue'), refKey: 'entityOfInterestView' },
  { key: VariablesTab.CHARACTERISTICS, component: () => import('./views/CharacteristicsView.vue'), refKey: 'characteristicsView' },
  { key: VariablesTab.METHODS,         component: () => import('./views/MethodView.vue'),    refKey: 'methodView' },
  { key: VariablesTab.UNITS,           component: () => import('./views/UnitsView.vue'),     refKey: 'unitView' },
  { key: VariablesTab.GROUPS,          component: () => import('./../groupVariable/GroupVariablesView.vue'), refKey: 'groupVariablesView' }
] as const

const tabToElementType: Record<VariablesTab, string> = {
  [VariablesTab.VARIABLES]: 'Variable',
  [VariablesTab.ENTITIES]: 'Entity',
  [VariablesTab.INTEREST_ENTITY]: 'InterestEntity',
  [VariablesTab.CHARACTERISTICS]: 'Characteristic',
  [VariablesTab.METHODS]: 'Method',
  [VariablesTab.UNITS]: 'Unit',
  [VariablesTab.GROUPS]: 'VariableGroup'
}

const elementTypeToTab = Object.fromEntries(
  Object.entries(tabToElementType).map(([key, value]) => [value, key])
) as Record<string, VariablesTab>

// L'onglet courant est déterminé par le paramètre elementType de l'URL
const currentTab = computed<VariablesTab>(() => {
  const elementType = route.query.elementType
  return (typeof elementType === 'string' && elementTypeToTab[elementType]) || VariablesTab.VARIABLES
})

function isVariablesTab(tab: VariablesTab): boolean {
  return currentTab.value === tab
}

function variablesTabPath(tab: VariablesTab) {
  return { path: '/variables', query: { elementType: tabToElementType[tab] } }
}

const readyTabs = new Set<string>()

// Composants asynchrones
const tabComponents = Object.fromEntries(
  tabDefinitions.map(tab => [tab.key, defineAsyncComponent(tab.component)])
) as Record<VariablesTab, any>

// ----------------------
// Refs centralisées
// ----------------------
const formRefs: Record<string, Ref<any>> = {
  // modales
  variableForm: ref(null),
  entityForm: ref(null),
  characteristicForm: ref(null),
  methodForm: ref(null),
  unitForm: ref(null),
  interestEntityForm: ref(null),
  variableGroupForm: ref(null),
}

// on ajoute les refs des vues d’onglets
tabDefinitions.forEach(tab => {
  formRefs[tab.refKey] = ref(null)
})

const variableForm = formRefs['variableForm']
const variableGroupForm = formRefs['variableGroupForm']
const entityForm = formRefs['entityForm']
const interestEntityForm = formRefs['interestEntityForm']
const characteristicForm = formRefs['characteristicForm']
const methodForm = formRefs['methodForm']
const unitForm = formRefs['unitForm']

const currentTabComponent = computed(() => tabComponents[currentTab.value])

const currentTabRef = computed(() => {
  const def = tabDefinitions.find(t => t.key === currentTab.value)
  return def ? formRefs[def.refKey] : undefined
})

// ----------------------
// Actions / titres
// ----------------------
const actions = ref([
  {
    label: t('actions.create'),
    icon: 'bi bi-plus-circle',
    onClick: () => showCreateForm()
  }
])

const tabToLabelKey = new Map<string, string>([
  ['variables', 'VariableView.add-variable'],
  ['entities', 'VariableView.add-entity'],
  ['interestEntity', 'VariableView.add-entityOfInterest'],
  ['characteristics', 'VariableView.add-characteristic'],
  ['methods', 'VariableView.add-method'],
  ['units', 'VariableView.add-unit'],
  ['groups', 'VariableView.add-groupVariable']
])

const buttonTitle = computed(() => {
  const key = tabToLabelKey.get(currentTab.value)
  return key ? t(key) : t('actions.create')
})

// ----------------------
// Gestion modale d'aide
// ----------------------
const showHelpModal = ref(false)
function openHelpModal() {
  showHelpModal.value = true
}
function closeHelpModal() {
  showHelpModal.value = false
}

// ----------------------
// Gestion des formulaires de création
// ----------------------
const loadGroupForm = ref(false)

const tabRefMap: Record<string, Ref<any>> = {
  variables: formRefs['variableForm'],
  entities: formRefs['entityForm'],
  interestEntity: formRefs['interestEntityForm'],
  characteristics: formRefs['characteristicForm'],
  methods: formRefs['methodForm'],
  units: formRefs['unitForm'],
  groups: formRefs['variableGroupForm']
}

function showCreateForm() {
  if (isVariablesTab(VariablesTab.GROUPS)) {
    loadGroupForm.value = true
    nextTick(() => {
      tabRefMap[currentTab.value]?.value?.showCreateForm?.()
    })
  } else {
    tabRefMap[currentTab.value]?.value?.showCreateForm?.()
  }
}

// ----------------------
// Mapping des vues externes (entité d’intérêt, caractéristique, méthode, unité)
// ----------------------
const externalViewRefs = {
  entities: formRefs['entitiesView'],
  interestEntity: formRefs['entityOfInterestView'],
  characteristics: formRefs['characteristicsView'],
  methods: formRefs['methodView'],
  units: formRefs['unitView'],
  groups: formRefs['groupVariablesView']
} as const

function onExternalResourceCreatedOrUpdated(type: keyof typeof externalViewRefs, form: any) {
  console.log('[VariablesView] onExternalResourceCreatedOrUpdated', type, form)
  const viewRef = externalViewRefs[type]
  const view = viewRef?.value
  // Chaque vue doit exposer onFormSuccess via defineExpose({ onFormSuccess })
  view?.onFormSuccess?.(form)
}

const elementType = computed(() => tabToElementType[currentTab.value])

// ----------------------
// Variables : édition / suppression
// ----------------------
let currentEditRequest: Promise<any> | null = null

async function onEditVariable(uri: string) {
  if (currentEditRequest) {
    console.warn('Édition déjà en cours, annulation de la nouvelle demande.')
    return
  }

  try {
    currentEditRequest = variablesService.getVariable(uri)
    const getResult = await currentEditRequest
    currentEditRequest = null

    if (getResult?.response) {
      const editForm = DTOConverter.extractURIFromResourceProperties(getResult.response.result)
      formRefs['variableForm'].value?.showEditForm(editForm)
    }
  } catch (e) {
    console.error(e)
    currentEditRequest = null
  }
}

async function onDeleteVariable(item: any) {
  const uri: string | undefined = typeof item === 'string' ? item : item?.uri
  if (!uri) {
    console.warn('onDeleteVariable: aucune URI fournie')
    return
  }

  try {
    const http: HttpResponse<OpenSilexResponse<number>> = await datasService.countData(
      undefined,
      undefined,
      undefined,
      undefined,
      undefined,
      [uri],
      undefined,
      undefined,
      undefined,
      undefined,
      undefined,
      undefined,
      undefined,
      1,
      undefined,
      undefined
    )
    const count = http?.response?.result ?? 0

    if (count > 0) {
      opensilex.showErrorToast(`${count} ${t('VariableView.associated-data-error')}`)
      return
    }

    const deletVarResponse: HttpResponse<OpenSilexResponse<string>> = await variablesService.deleteVariable(uri)

    formRefs['variableList'].value?.refresh?.()
    const message = `${t('VariableView.name')} ${uri} ${t('component.common.success.delete-success-message')}`
    opensilex.showSuccessToast(message)

    return deletVarResponse
  } catch (error: any) {
    const status = error?.httpStatus || error?.response?.code || error?.status
    if (status === 409) {
      opensilex.showErrorToast(t('VariableView.associated-data-error') as string)
      return
    }
    opensilex.errorHandler(error)
  }
}

function afterVariableSaved() {
  formRefs['variableList'].value?.refresh?.()
}

// ----------------------
// Références / interop
// ----------------------
const selected = ref<any | null>(null)
const skosReferences = ref<any | null>(null)

const showVariableReferences = async (uri: string) => {
  try {
    const http = await variablesService.getVariable(uri)
    selected.value = http.response.result
    skosReferences.value?.show?.()
  } catch (error) {
    opensilex.errorHandler(error)
  }
}

function updateReferences() {
  // TODO ? logique de mise à jour des références SKOS
}

// Events pour la liste de variables
const variableListeners = {
  edit: onEditVariable,
  onInteroperability: (variable: any) => {
    showVariableReferences(variable)
  },
  delete: onDeleteVariable,
  reset: () => console.log('Reset')
}
</script>


<style scoped>
.pageActionsBtns {
  margin-left: 10px;
  margin-bottom: 10px;
}

.createButton {
  margin: 5px 15px 5px -10px;
}

.helpButton {
  min-width: 40px;
  margin: 5px 15px 5px 0;
}

.modal-backdrop {
  position: fixed;
  top: 0;
  left: 0;
  width: 100%;
  height: 100%;
  background: rgba(0,0,0,0.5);
  display: flex;
  align-items: center;
  justify-content: center;
}
.modal-content {
  background: white;
  padding: 2rem;
  border-radius: 10px;
  max-width: 800px;
  width: 100%;
}
</style>
