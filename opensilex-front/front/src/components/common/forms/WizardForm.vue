<template>
  <Modal
    ref="modalRef"
    :modalWidth="modalWidth"
    :maskClosable="false"
    :closeOnEsc="true"
    :destroyOnClose="true"
  >
    <!-- Header interne au contenu -->
    <!-- <div class="wizard-header mb-3">
      <div class="wizard-header-title">
        {{ editMode ? t(editTitle) : t(createTitle) }}
      </div>

      <OButton
        class="greenThemeColorText wizard-help-btn"
        @click="startCurrentStepTutorial"
        :small="true"
        :title="t('component.tutorial.name')"
        :label="t('component.tutorial.name')"
      >
        <template v-slot:icon>
          <OIcon icon="fa#question" class="tutoriel-button-icon" />
        </template>
      </OButton>
    </div> -->
    <!-- ----------------------------------------- -->
    <template #header>
      <div class="flex justify-between items-center">
        <h4>
          <slot name="icon">
            <OIcon :icon="icon" class="icon-title" />
          </slot>
          {{ translatedTitle }}
        </h4>
        <HelpButton
          v-if="showHelpButton"
          label="component.tutorial.name"
          class="wizard-help-btn"
          @click="startCurrentStepTutorial"
          :small="true"
        />
      </div>
    </template>

    <!-- Steps -->
    <div class="wizard-steps">
      <n-steps 
        :current="currentStepIndex + 1" 
        size="small" 
        class="mb-4"
      >
        <n-step
            v-for="(step, i) in steps"
            :key="i"
            :title="currentTitle(i)"
        />
      </n-steps>
    </div>

    <!-- Contenu de l’étape -->
    <component
      :is="steps[currentStepIndex].component"
      :key="currentStepIndex"
      v-bind="steps[currentStepIndex].props"
      :form="form"
      :editMode="editMode"
      ref="stepComponent"
      @fill="fillForm"
      @clear="clearForm"
      @agroportalTermSelected="payload => emit('agroportalTermSelected', payload)"
      @agroportalTermUnselected="() => emit('agroportalTermUnselected')"
      @geometryIsNotSaved="geometryIsNotSaved"
      @positionIsValid="positionIsValid"
    >
      <!-- Quand l’étape active expose un slot createAdditionalFields, passe son scope et renvoie au slot du même nom -->
      <template #createAdditionalFields="slotProps">
        <slot name="createAdditionalFields" v-bind="slotProps" />
      </template>
    </component>

    <template #footer>
      <n-space justify="space-between">
        <n-button @click="close">{{ t('component.common.form-wizard.cancel') }}</n-button>

        <div id="v-step-wizard-buttons">
          <n-space justify="end" :size="10"> 
            <n-button v-if="currentStepIndex > 0" @click="prevStep">
              {{ prevText }}
            </n-button>

            <n-button
              v-if="finishText"
              type="primary"
              class="greenThemeColor"
              @click="submitForm"
            >
              {{ finishText }}
            </n-button>

            <n-button v-if="!isLastStep" type="primary" id="v-step-wizard-next-button" class="greenThemeColor" @click="nextStep">
              {{ nextText }}
            </n-button>

            <n-button v-if="isLastStep" type="primary" class="greenThemeColor" @click="submitForm">
              {{ doneText }}
            </n-button>
          </n-space>
        </div>
      </n-space>
    </template>
  </Modal>
</template>

<script setup lang="ts">
import { ref, computed, nextTick, inject, useTemplateRef } from 'vue'
import OpenSilexVuePlugin from '@/models/OpenSilexVuePlugin'
import { useI18n } from 'vue-i18n'
import { NSteps, NStep, NButton, NSpace } from 'naive-ui'
import Modal from "@/components/common/views/Modal.vue";
import HelpButton from "@/components/common/buttons/HelpButton.vue";
import OButton from "opensilex-vue-library/components/common/OButton.vue";
import OIcon from "opensilex-vue-library/components/common/OIcon.vue";

export type WizardStep = {
  component: any
  title?: string          // clé i18n
  finish?: string | (() => string)
  next?: string | (() => string)
  done?: string | (() => string)
  previous?: string | (() => string)
  props?: Record<string, any>
}

const emit = defineEmits<{
  (e: 'agroportalTermSelected', payload: any): void
  (e: 'agroportalTermUnselected'): void
  (e: 'onCreate', payload: any): void
  (e: 'onUpdate', payload: any): void
}>()

//#region Private
const props = defineProps<{
  steps: WizardStep[]
  editTitle: string
  createTitle: string
  icon?: string
  modalWidth?: string
  isBlockingStep?: boolean
  showHelpButton?: boolean
  initForm: () => any
  createAction?: (form: any) => Promise<any>
  updateAction?: (form: any) => Promise<any>
  convertAction?: (form: any, dto: any) => any
  nextStepAction?: (index: number, form: any, nextStep: any, currentStep: any) => Promise<boolean> | boolean
  validateAction?: (form: any) => boolean
}>()

const { t } = useI18n()
const opensilex = inject<OpenSilexVuePlugin>('opensilex')!

const modalRef = useTemplateRef<InstanceType<typeof Modal>>('modalRef')
const editMode = ref(false)
const currentStepIndex = ref(0)
const form = ref<any>(null)
const stepComponent = ref<any>()
const geometryNotSaved = ref(false)

const modalWidth = computed(() => props.modalWidth ?? '900px')
const isLastStep = computed(() => currentStepIndex.value === props.steps.length - 1)

const translatedTitle = computed(() => {
  const key = editMode.value ? props.editTitle : props.createTitle
  return t(key)
})

function currentTitle(i) {
  const title = props.steps[i]?.title
  return title ? t(title) : ''
}


function geometryIsNotSaved() {
  geometryNotSaved.value = true
}

function positionIsValid() {
  geometryNotSaved.value = false
}

function showCreateForm () {
  form.value = props.initForm()
  editMode.value = false
  currentStepIndex.value = 0
  opensilex.disableLoader()
  modalRef.value?.show()
  nextTick(() => stepComponent.value?.reset?.())
}

function showEditForm (inputForm: any) {
  console.log("wizardForm showEditForm fct,  inputForm  : ", inputForm)
  form.value = inputForm
  editMode.value = true
  currentStepIndex.value = 0
  opensilex.disableLoader()
  modalRef.value?.show()
  nextTick(() => stepComponent.value?.reset?.())
}

function close () { modalRef.value?.hide() }

async function validateStep () {
  if (stepComponent.value?.validate) return await stepComponent.value.validate()
  return true
}

async function nextStep () {
  if (!(await validateStep())) return

  if (props.nextStepAction) {
    const ok = await props.nextStepAction(
      currentStepIndex.value,
      form.value,
      props.steps[currentStepIndex.value + 1],
      stepComponent.value
    )
    if (!ok) return
  }

  currentStepIndex.value++
  nextTick(() => stepComponent.value?.reset?.())
}

function prevStep () {
  currentStepIndex.value--
  nextTick(() => stepComponent.value?.reset?.())
}

const finishText = computed(() => {
  const raw = props.steps[currentStepIndex.value].finish

  if (typeof raw === 'function') {
    return raw()
  }

  // si pas de finish défini > chaîne vide
  if (!raw) return ''

  return t(raw) as string
})

function startCurrentStepTutorial () {
  // si le composant de l'étape expose `startTutorial`, on l’appelle
  stepComponent.value?.startTutorial?.()
}

async function submitForm () {
  if (!(await validateStep())) return
  if (props.validateAction && !props.validateAction(form.value)) return

  if (geometryNotSaved.value) return

  const action = editMode.value ? props.updateAction : props.createAction
  if (!action) return

  try {
    opensilex.enableLoader()
    opensilex.showLoader()
    const result = await action(form.value)
    if (result !== false) {
      if (editMode.value) {
        emit('onUpdate', result)
      } else {
        emit('onCreate', result)
      }
          // les événements sont émis par le parent (AgroportalCreateForm) si besoin
      close()
    }
  } catch (e) {
    console.error(e)
  } finally {
    opensilex.hideLoader()
    opensilex.disableLoader()
  }
}

async function getStepRef(index: number): Promise<any> {
  await this.$nextTick();
  const key = "step" + index;
  return this.$refs[key][0];
}

function fillForm (dto: any) {
  if (props.convertAction) form.value = props.convertAction(form.value, dto)
}
function clearForm () { form.value = props.initForm() }

const prevText = computed(() => {
  const raw = props.steps[currentStepIndex.value].previous
  if (typeof raw === 'function') {
    return raw()
  }
  return t(raw ?? 'component.common.form-wizard.previous')
})

const nextText = computed(() => {
  const raw = props.steps[currentStepIndex.value].next
  if (typeof raw === 'function') {
    return raw()
  }
  return t(raw ?? 'component.common.form-wizard.next')
})

const doneText = computed(() => {
  const raw = props.steps[currentStepIndex.value].done
  if (typeof raw === 'function') {
    return raw()
  }
  return t(raw ?? 'component.common.form-wizard.done')
})



defineExpose({ showCreateForm, showEditForm, close, getStepRef })
//#endregion
</script>


<style lang="scss">

.wizard-header-title {
  font-size: 1.2em;
  font-weight: bold;
}
/* Pastille de chaque étape */
.wizard-steps .n-step-indicator {
  background-color: var(--main-color-theme) !important;
}

/* Icone des étapes validées */
.wizard-steps .n-base-icon {
  color: #fff !important;
}

.wizard-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.wizard-help-btn {
  position: absolute;
  top: 22px;
  right: 55px;
}

/* Au survol */
.wizard-help-btn:hover {
  background-color: var(--main-color-theme);
  color: #fff;
}

.wizard-help-btn:hover .tutoriel-button-icon {
  color: #fff;
}

</style>