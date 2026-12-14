<template>
  <div class="page">
    <div class="two-cols">
      <!-- Infos principales -->
      <div>
        <OCard
          :no-footer="true"
          :label="t('component.common.informations')"
          icon="bi-clipboard"
        >
          <!-- Boutons -->
          <template #rightHeader>
            <n-button-group
              size="small"
              class="btn-group btn-group-sm"
            >
              <EditButton
                v-if="
                  user.hasCredential(
                    credentials.CREDENTIAL_VARIABLE_MODIFICATION_ID,
                  ) && displayLocalActions
                "
                label="component.variable.edit"
                variant="outline-primary"
                @click="showEditForm"
                :small="true"
              />

              <VariableForm
                v-if="
                  user.hasCredential(
                    credentials.CREDENTIAL_VARIABLE_MODIFICATION_ID,
                  )
                "
                ref="variableForm"
                :createTitle="'component.variable.add'"
                :editTitle="'component.variable.edit'"
                @onUpdate="emit('onUpdate')"
              />

              <InteroperabilityButton
                v-if="
                  user.hasCredential(
                    credentials.CREDENTIAL_VARIABLE_MODIFICATION_ID,
                  ) && displayLocalActions
                "
                label="component.variable.edit-references"
                @click="skosReferences?.show?.()"
                :small="true"
              />

              <ExternalReferencesModalForm
                v-if="
                  user.hasCredential(
                    credentials.CREDENTIAL_VARIABLE_MODIFICATION_ID,
                  )
                "
                ref="skosReferences"
                v-model:references="mutableVariable"
                @onUpdate="update"
              />

              <DeleteButton
                v-if="
                  user.hasCredential(
                    credentials.CREDENTIAL_VARIABLE_DELETE_ID,
                  ) && displayLocalActions
                "
                @click="deleteVariable"
                label="component.common.list.buttons.delete"
                :small="true"
              />
            </n-button-group>
          </template>

          <template #body>
            <UriView
              v-if="mutableVariable && mutableVariable.uri"
              :uri="mutableVariable.uri"
              :allowCopy="true"
            />
            <StringView
              label="component.common.name"
              :value="mutableVariable?.name"
            />
            <StringView
              label="component.variable.altName"
              :value="mutableVariable?.alternative_name"
            />
            <TextView
              label="component.common.description"
              :value="mutableVariable?.description"
            />

            <div v-if="mutableVariable?.from_shared_resource_instance">
              <UriView
                title="component.sharedResourceInstances.label"
                :uri="mutableVariable.from_shared_resource_instance.apiUrl"
                :value="mutableVariable.from_shared_resource_instance.label"
              />
            </div>

            <MetadataView
              v-if="mutableVariable?.publisher?.uri"
              :publisher="mutableVariable.publisher"
              :publicationDate="mutableVariable.publication_date"
              :lastUpdatedDate="mutableVariable.last_updated_date"
            />
          </template>
        </OCard>
      </div>

      <!-- Structure -->
      <div>
        <OCard
          :no-footer="true"
          :label="t('component.variable.structure')"
          icon="bi-clipboard"
        >
          <template #body>
            <UriView
              title="component.variable.entity.entity"
              v-if="mutableVariable?.entity"
              :value="mutableVariable.entity.name"
              :uri="mutableVariable.entity.uri"
              :to="getEntityPath()"
              :allowCopy="true"
            />
            <UriView
              title="component.variable.entityOfInterest.entityOfInterest"
              :value="
                mutableVariable?.entity_of_interest
                  ? mutableVariable.entity_of_interest.name
                  : undefined
              "
              :uri="
                mutableVariable?.entity_of_interest
                  ? mutableVariable.entity_of_interest.uri
                  : undefined
              "
              :to="
                mutableVariable?.entity_of_interest
                  ? getInterestEntityPath()
                  : undefined
              "
              :allowCopy="true"
            />
            <UriView
              title="component.variable.characteristic.characteristic"
              v-if="mutableVariable?.characteristic"
              :value="mutableVariable.characteristic.name"
              :uri="mutableVariable.characteristic.uri"
              :to="getCharacteristicPath()"
              :allowCopy="true"
            />
            <UriView
              title="component.variable.method.method"
              v-if="mutableVariable?.method"
              :value="mutableVariable.method.name"
              :uri="mutableVariable.method.uri"
              :to="getMethodPath()"
              :allowCopy="true"
            />
            <UriView
              title="component.variable.unit.unit"
              v-if="mutableVariable?.unit"
              :value="mutableVariable.unit.name"
              :uri="mutableVariable.unit.uri"
              :to="getUnitPath()"
              :allowCopy="false"
            />
          </template>
        </OCard>
      </div>
    </div>

    <div class="two-cols mt-3">
      <!-- Références SKOS -->
      <div>
        <OCard
          :label="t('component.skos.ontologies-references-label')"
          icon="fa#globe-americas"
          :no-footer="true"
        >
          <template #body>
            <ExternalReferencesDetails :skosReferences="mutableVariable" />
          </template>
        </OCard>
      </div>

      <!-- Avancé -->
      <div>
        <OCard
          :no-footer="true"
          :label="t('component.variable.advanced')"
          icon="bi-clipboard"
        >
          <template #body>
            <UriListView
              v-if="!isGermplasmMenuExcluded"
              label="component.common.species"
              :list="speciesList"
              :allowCopy="true"
            />
            <StringView
              label="component.variable.dataType.data-type"
              :value="
                mutableVariable?.datatype
                  ? opensilex.getVariableDatatypeLabel(mutableVariable.datatype)
                  : ''
              "
            />
            <!-- :value="mutableVariable?.datatype ? t(`${mutableVariable.datatype}`) : ''" -->

            <StringView
              label="component.variable.timeInterval.time-interval"
              :value="mutableVariable?.time_interval"
            />
            <StringView
              label="component.variable.samplingInterval.sampling-interval"
              :value="mutableVariable?.sampling_interval"
            />
            <UriView
              v-if="mutableVariable?.trait"
              title="component.variable.trait-uri"
              :uri="mutableVariable.trait"
              :url="mutableVariable.trait"
            />
            <StringView
              v-if="mutableVariable?.trait"
              label="component.variable.trait-name"
              :value="mutableVariable.trait_name"
            />
          </template>
        </OCard>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
  import { computed, inject, reactive, ref, watch } from "vue"
  import { useStore } from "vuex"
  import { useRoute, useRouter } from "vue-router"
  import { useI18n } from "vue-i18n"

  import type { OpenSilexVuePlugin } from "@/models/OpenSilexVuePlugin"
  import DTOConverter from "../../models/DTOConverter"
  import VariableForm from "@/components/variables/form/VariableForm.vue"

  import HttpResponse, { OpenSilexResponse } from "opensilex-core/HttpResponse"
  import type {
    VariablesService,
    DataService,
    VariableDetailsDTO,
    VariableUpdateDTO,
  } from "opensilex-core/index"
  import OCard from "opensilex-vue-library/components/common/OCard.vue"
  import EditButton from "@/components/common/buttons/EditButton.vue"
  import InteroperabilityButton from "@/components/common/buttons/InteroperabilityButton.vue"
  import ExternalReferencesModalForm from "@/components/common/external-references/ExternalReferencesModalForm.vue"
  import DeleteButton from "@/components/common/buttons/DeleteButton.vue"
  import UriView from "@/components/common/views/UriView.vue"
  import StringView from "@/components/common/views/StringView.vue"
  import TextView from "@/components/common/views/TextView.vue"
  import MetadataView from "@/components/common/views/MetadataView.vue"
  import ExternalReferencesDetails from "@/components/common/external-references/ExternalReferencesDetails.vue"
  import UriListView from "@/components/common/views/UriListView.vue"
  import { NButtonGroup } from "naive-ui"

  // Props / Emits
  const props = withDefaults(
    defineProps<{
      variable: VariableDetailsDTO | null
      displayLocalActions?: boolean
    }>(),
    {
      variable: null,
      displayLocalActions: true,
    },
  )

  const emit = defineEmits<{
    onUpdate: []
  }>()

  // Services & env
  const opensilex = inject<OpenSilexVuePlugin>("$opensilex")!
  const variablesService = opensilex.getService<VariablesService>(
    "opensilex.VariablesService",
  )
  const dataService = opensilex.getService<DataService>("opensilex.DataService")
  const { t } = useI18n()
  const store = useStore()
  const route = useRoute()
  const router = useRouter()

  // Store
  const user = computed(() => store.state.user)
  const credentials = computed(() => store.state.credentials)

  // Local copy modifiable (car en Vue 3, les props sont readonly)
  const mutableVariable = ref<VariableDetailsDTO | null>(props.variable ?? null)
  watch(
    () => props.variable,
    (v) => {
      mutableVariable.value = v ? JSON.parse(JSON.stringify(v)) : null
    },
    { immediate: true },
  )

  // Refs enfants
  const variableForm = ref<any>(null)
  const skosReferences = ref<any>(null)

  // Listes & flags
  const speciesList = computed(() => {
    const v = mutableVariable.value
    if (!v?.species) return []
    return v.species.map((s: any) => ({
      uri: s.uri,
      value: s.name,
      to: { path: `/germplasm/details/${encodeURIComponent(s.uri)}` },
    }))
  })

  const isGermplasmMenuExcluded = computed(() => {
    try {
      return opensilex.getConfig().menuExclusions.includes("germplasm")
    } catch {
      return false
    }
  })

  // Actions
  function showEditForm() {
    const copy = JSON.parse(JSON.stringify(mutableVariable.value))
    const formCopy = DTOConverter.extractURIFromResourceProperties(copy)
    variableForm.value?.showEditForm?.(formCopy)
  }

  function update(updatedVar: VariableDetailsDTO) {
    const formatted: VariableUpdateDTO =
      DTOConverter.extractURIFromResourceProperties(updatedVar)
    variablesService
      .updateVariable(formatted)
      .then(() => {
        const message = `${t("VariableView.name")} ${formatted.name} ${t("component.common.success.update-success-message")}`
        opensilex.showSuccessToast(message)
        emit("onUpdate")
      })
      .catch(opensilex.errorHandler)
  }

  function deleteVariable() {
    const uri = mutableVariable.value?.uri as string
    if (!uri) return

    getCountDataPromise(uri).then((http) => {
      const count = http?.response?.result ?? 0
      if (count > 0) {
        opensilex.showErrorToast(
          `${count} ${t("VariableView.associated-data-error")}`,
        )
      } else {
        variablesService
          .deleteVariable(uri)
          .then(() => {
            const message = `${t("VariableView.name")} ${mutableVariable.value?.name} ${t("component.common.success.delete-success-message")}`
            opensilex.showSuccessToast(message)
            router.push({ path: "/variables" })
          })
          .catch(opensilex.errorHandler)
      }
    })
  }

  function getCountDataPromise(variableUri: string) {
    // Check if there exist at least one data linked to the variable
    return dataService.countData(
      undefined,
      undefined,
      undefined,
      undefined,
      undefined,
      [variableUri], // variables
      undefined,
      undefined,
      undefined,
      undefined,
      undefined,
      undefined,
      undefined,
      1,
      undefined,
      undefined,
    ) as Promise<HttpResponse<OpenSilexResponse<number>>>
  }

  // Navigation vers VariablesView pré-filtré
  const ELEMENT_TYPES = {
    ENTITY: "Entity",
    INTEREST_ENTITY: "InterestEntity",
    CHARACTERISTIC: "Characteristic",
    METHOD: "Method",
    UNIT: "Unit",
  } as const

  function getPath(elementType: string, uri?: string) {
    // pas de lien si on vient d'une instance partagée ou si pas d'URI
    if (route.query.sharedResourceInstance || !uri) return undefined
    return {
      path: "/variables",
      query: {
        elementType, // <- 'Entity' | 'Method' | ...
        selected: uri, // (pour pré-sélectionner)
      },
    }
  }

  function getEntityPath() {
    return getPath(ELEMENT_TYPES.ENTITY, mutableVariable.value?.entity?.uri)
  }
  function getInterestEntityPath() {
    return getPath(
      ELEMENT_TYPES.INTEREST_ENTITY,
      mutableVariable.value?.entity_of_interest?.uri,
    )
  }
  function getCharacteristicPath() {
    return getPath(
      ELEMENT_TYPES.CHARACTERISTIC,
      mutableVariable.value?.characteristic?.uri,
    )
  }
  function getMethodPath() {
    return getPath(ELEMENT_TYPES.METHOD, mutableVariable.value?.method?.uri)
  }
  function getUnitPath() {
    return getPath(ELEMENT_TYPES.UNIT, mutableVariable.value?.unit?.uri)
  }
</script>

<style scoped lang="scss">
  .page {
    margin-top: 20px;
  }

  /* grille simple 2 colonnes responsive */
  .two-cols {
    display: grid;
    grid-template-columns: 1fr;
    gap: 16px;
  }
  @media (min-width: 992px) {
    .two-cols {
      grid-template-columns: 1fr 1fr;
    }
  }
</style>
