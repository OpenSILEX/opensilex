<template>
  <Modal
    ref="modalRef"
    modalWidth="700px"
    :maskClosable="true"
    :closeOnEsc="true"
    :destroyOnClose="true"
    :headerDivider="false"
    :footerDivider="false"
  >
      <template #header>
        <div class="d-flex align-items-center gap-2">
          <OIcon icon="bi#bi-download" />
          <h4 class="mb-0">{{ t('component.datafile.export.export') }}</h4>
        </div>
      </template>

      <div class="container-fluid px-0">
        <div class="row">
          <div class="col-md-4">
            <n-form-item :label="t('component.datafile.export.format')">
              <n-radio-group v-model:value="format">
                <n-space vertical>
                  <n-radio value="dx">DX</n-radio>
                  <n-radio value="tsv">TSV</n-radio>
                  <n-radio value="csv">CSV</n-radio>
                  <n-radio value="img">Image</n-radio>
                </n-space>
              </n-radio-group>
            </n-form-item>
          </div>

          <div class="col-md-4">
            <opensilex-CheckboxForm
              v-if="format === 'tsv'"
              :value="includeAverage"
              :helpMessage="t('component.datafile.export.includeAverage-help')"
              :label="t('component.datafile.export.includeAverage')"
              :title="t('component.datafile.export.includeAverage-title')"
              @update:value="includeAverage = $event"
            />
          </div>

          <div class="col-md-4">
            <opensilex-CheckboxForm
              v-if="format === 'tsv'"
              :value="includeSampleDatetime"
              :helpMessage="t('component.datafile.export.includeSampleDatetime-help')"
              :label="t('component.datafile.export.includeSampleDatetime')"
              :title="t('component.datafile.export.includeSampleDatetime-title')"
              @update:value="includeSampleDatetime = $event"
            />
          </div>
        </div>
      </div>

      <template #footer>
        <div class="d-flex justify-content-end">
          <button
            type="button"
            class="btn btn-secondary"
            @click="hide"
          >
            {{ t('component.common.cancel') }}
          </button>
          <n-button type="info" ghost @click="handleExport">
            Exporter
          </n-button>
        </div>
      </template>
  </Modal>
</template>

<script setup lang="ts">
import OIcon from "opensilex-vue-library/components/common/OIcon.vue";
import Modal from "@/components/common/views/Modal.vue";
import { ref, useTemplateRef } from 'vue'
import { useI18n } from 'vue-i18n'
import {
  NButton,
  NFormItem,
  NRadioGroup,
  NRadio,
  NSpace
} from 'naive-ui'

const emit = defineEmits<{
  (e: 'onCreate', format: string, includeAverage: boolean, includeSampleDatetime: boolean): void
}>()

const { t } = useI18n()

const modalRef = useTemplateRef<InstanceType<typeof Modal>>('modalRef')
const format = ref('tsv')
const includeAverage = ref(false)
const includeSampleDatetime = ref(false)

function show() {
  modalRef.value?.show()
}

function hide() {
  modalRef.value?.hide()
}

function handleExport() {
  emit('onCreate', format.value, includeAverage.value, includeSampleDatetime.value)
  hide()
}

defineExpose({
  show,
  hide
})
</script>

<style scoped>
.validation-confirm-container {
  color: rgb(40, 167, 69);
  font-weight: bold;
}
</style>

