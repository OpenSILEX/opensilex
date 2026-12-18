<template>
  <div class="container-fluid">
    <div class="topActions">
      <h5 class="helpIcon">
        <n-tooltip trigger="hover" placement="top">
          <template #trigger>
            <OIcon icon="fa#question-circle" class="organizationsHelp" />
          </template>
          {{ t('component.organization.help') }}
        </n-tooltip>
      </h5>

      <CreateButton
        id="createOrgaButton"
        @click="onCreateClick"
        :label="t('component.organization.add')"
        class="createButton"
      />
    </div>

    <PageContent>
      <OrganizationListComponent
        ref="organizationList"
        @onEdit="onOrganizationListEdit"
      />
    </PageContent>

    <OrganizationFormComponent
      v-if="user?.hasCredential(credentials?.CREDENTIAL_ORGANIZATION_MODIFICATION_ID)"
      ref="organizationForm"
      :createTitle="t('component.organization.add')"
      :editTitle="t('component.organization.update')"
      @onSuccess="refreshList"
    />
  </div>
</template>

<script setup lang="ts">
import { computed, useTemplateRef } from "vue";
import type OrganizationList from "@/components/organizations/OrganizationList.vue";
import type OrganizationForm from "@/components/organizations/OrganizationForm.vue";
import { useStore } from 'vuex';
import { useI18n } from 'vue-i18n'
import { NTooltip } from 'naive-ui'
import CreateButton from "@/components/common/buttons/CreateButton.vue";
import OIcon from "opensilex-vue-library/components/common/OIcon.vue";
import PageContent from "@/components/layout/PageContent.vue";
import OrganizationListComponent from "@/components/organizations/OrganizationList.vue";
import OrganizationFormComponent from "@/components/organizations/OrganizationForm.vue";

const store = useStore();
const { t } = useI18n()

const organizationForm = useTemplateRef<InstanceType<typeof OrganizationFormComponent>>('organizationForm');
const organizationList = useTemplateRef<InstanceType<typeof OrganizationListComponent>>('organizationList');

const user = computed(() => store.state.user);
const credentials = computed(() => store.state.credentials);

function onOrganizationListEdit(dto: any) {
  organizationForm.value?.showEditForm(dto);
}

function onCreateClick() {
  organizationForm.value?.showCreateForm();
}

function refreshList() {
  organizationList.value?.refresh();
}
</script>

<style scoped lang="scss">
.topActions {
  display: flex;
  align-items: center;
}

.helpIcon {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 40px;
  margin: -15px 10px 10px 0;
}

.organizationsHelp {
  display: inline-flex;
  font-size: 1.3em;
  background: #f1f1f1;
  color: var(--main-color-theme);
  border-radius: 50%;
}

#createOrgaButton {
  margin-bottom: 10px;
  margin-top: -15px;
}
</style>
