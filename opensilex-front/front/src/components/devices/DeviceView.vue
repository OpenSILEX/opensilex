<template>
  <div class="container-fluid">
    <PageActions
      class="pageActions"
      v-if="user.hasCredential(credentials.CREDENTIAL_DEVICE_MODIFICATION_ID)"
    >
      <h5 class="helpIcon">
        <n-tooltip trigger="hover" placement="top">
        <template #trigger>
            <font-awesome-icon icon="question-circle" class="devicesHelp" />
        </template>
        {{ t('Device.devices-help') }}
        </n-tooltip>
      </h5>

      <CreateButton
        :label="t('Device.add')"
        @click="deviceFormRef?.showCreateForm?.()"
        class="createButton"
      />

      <CreateButton
        :label="t('Device.import')"
        @click="showCsvForm"
        class="createButton"></CreateButton>

      <DeviceForm
        v-if="user.hasCredential(credentials.CREDENTIAL_DEVICE_MODIFICATION_ID)"
        ref="deviceFormRef"
        @onCreate="displayAfterCreation"
        :createTitle="t('component.device.add')"
        :editTitle="t('component.device.update')"
      />

      <DeviceCsvForm
        v-if="renderCsvForm"
        ref="csvFormRef"
        @csvImported="deviceListRef?.refresh?.()"
      />
    </PageActions>

    <PageContent>
      <DeviceList
          ref="deviceListRef"
          @onUpdate="onDeviceListUpdate"
      />
    </PageContent>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, ref } from 'vue'
import { useStore } from 'vuex'
import { useI18n } from 'vue-i18n'
import { useRouter } from 'vue-router'
import { NTooltip } from 'naive-ui'
// @ts-ignore
import type { DeviceCreationDTO } from 'opensilex-core/index'
import DeviceForm from "@/components/devices/form/DeviceForm.vue";
import DeviceCsvForm from "@/components/devices/csv/DeviceCsvForm.vue";
import DeviceList from "@/components/devices/DeviceList.vue";
import HttpResponse, {OpenSilexResponse} from "@/lib/HttpResponse";
import PageActions from "@/components/layout/PageActions.vue";
import CreateButton from "@/components/common/buttons/CreateButton.vue";
import PageContent from "@/components/layout/PageContent.vue";

const store = useStore()
const router = useRouter()
const { t } = useI18n();

const renderCsvForm = ref(false)

const deviceFormRef = ref<any>(null)
const csvFormRef = ref<any>(null)
const deviceListRef = ref<any>(null)

const user = computed(() => store.state.user)
const credentials = computed(() => store.state.credentials)

function showCsvForm() {
  renderCsvForm.value = true
  nextTick(() => {
    csvFormRef.value?.show?.()
  })
}

function displayAfterCreation(response: HttpResponse<OpenSilexResponse<string>>) {
  const uri = response?.response?.result
  if (!uri) return

  router.push({
    path: '/device/details/' + encodeURIComponent(uri)
  })
}

function onDeviceListUpdate(dto: any): void {
  const copydto = JSON.parse(JSON.stringify(dto));
  deviceFormRef.value.showEditForm(copydto);
}
</script>

<style scoped lang="scss">
.createButton {
  margin-bottom: 10px;
  margin-top: -15px;
  margin-left: 0;
  margin-right: 5px;
}

.helpIcon {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 40px;
  margin: -15px 10px 10px 0;
}

.devicesHelp {
  font-size: 1.3em;
  background: #f1f1f1;
  color: var(--main-color-theme);
  border-radius: 50%;
}

</style>

<i18n>
en:
  Device:
    title: Devices
    description: Manage Devices
    add: Add device
    delete: Delete device
    devices-help: Devices include objects, machines, electrical, electronic or mechanical devices, etc.
    import: CSV Import
    
fr:
  Device:
    title: Appareils
    description: Gestion des appareils
    add: Ajouter un appareil
    delete: Supprimer un appareil
    devices-help: Les appareils sont des objets, machines, dispositifs électriques, électroniques, mécaniques, etc.
    import: Import CSV
</i18n>