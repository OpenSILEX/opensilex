<template>
  <div>
    <div v-if="!experiments || experiments.length === 0" id="no-experiment">
      {{ t("ExperimentsModalList.no_experiments") }}
    </div>

    <button
      v-else
      id="number"
      type="button"
      class="btn btn-link p-0 "
      @click="showPopup"
    >
      {{ experiments.length }}
    </button>

    <Modal
      ref="modalRef"
      modalSize="md"
      :hideFooter="true"
      :maskClosable="true"
      :closeOnEsc="true"
      :destroyOnClose="true"
    >
      <template #header>
        {{ t("ExperimentsModalList.title", [currentFacility?.name]) }}
      </template>

      <opensilex-ExperimentSimpleList :experimentList="experiments" />
    </Modal>
  </div>
</template>

<script setup lang="ts">
import { useTemplateRef } from "vue";
import Modal from "@/components/common/views/Modal.vue";
import { useI18n } from "vue-i18n";
import type { NamedResourceDTO } from "opensilex-core/model/namedResourceDTO";
import type { ExperimentGetListDTO } from "opensilex-core/model/experimentGetListDTO";

const { t } = useI18n();

const props = defineProps<{
  experiments: ExperimentGetListDTO[];
  currentFacility?: NamedResourceDTO | null;
}>();

const modalRef = useTemplateRef<InstanceType<typeof Modal>>("modalRef");

function showPopup(): void {
  modalRef.value?.show();
}
</script>

<style scoped lang="scss"></style>
