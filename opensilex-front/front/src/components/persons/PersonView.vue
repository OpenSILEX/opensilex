<template>
  <div>
    <div class="container-fluid topActions">
      <h5 class="helpIcon">
        <n-tooltip trigger="hover" placement="top">
          <template #trigger>
            <OIcon icon="fa#question-circle" class="personsHelp" />
          </template>
          {{ t('component.person.help') }}
        </n-tooltip>
      </h5>

      <CreateButton
        @click="onCreateButtonClick"
        :label="t('component.person.add')"
        class="createButton">
      </CreateButton>
    </div>

    <PageContent>
      <template v-slot>
        <PersonList
          ref="personList"
          @onEdit="onPersonListEdit($event)"
        ></PersonList>
      </template>
    </PageContent>

    <PersonForm
      v-if="user.hasCredential(credentials.CREDENTIAL_PERSON_MODIFICATION_ID)"
      ref="personForm"
      :createTitle="t('component.person.add')"
      :editTitle="t('component.person.update')"
      @onSuccess="personList.refresh()"
    />
  </div>
</template>

<script setup lang="ts">
import {useStore} from "vuex";
import {computed, useTemplateRef} from "vue";
import {OpenSilexStore} from "@/models/Store";
import CreateButton from "@/components/common/buttons/CreateButton.vue";
import OIcon from "opensilex-vue-library/components/common/OIcon.vue";
import PageContent from "@/components/layout/PageContent.vue";
import PersonList from "@/components/persons/PersonList.vue";
import PersonForm from "@/components/persons/PersonForm.vue";
import {useI18n} from "vue-i18n";
import {NTooltip} from "naive-ui";

const store = useStore() as OpenSilexStore;
const { t } = useI18n();

const personForm = useTemplateRef<InstanceType<typeof PersonForm>>('personForm');
const personList = useTemplateRef<InstanceType<typeof PersonList>>('personList');

const user = computed(() => store.state.user)
const credentials = computed(() => store.state.credentials)

//#region Event handlers and watchers
function onCreateButtonClick(){
  personForm.value.showCreateForm()
}

function onPersonListEdit(dto){
  let copydto = JSON.parse(JSON.stringify(dto));
  personForm.value.showEditForm(copydto);
}

//#endregion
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

.personsHelp {
  display: inline-flex;
  font-size: 1.3em;
  background: #f1f1f1;
  color: var(--main-color-theme);
  border-radius: 50%;
}

.createButton{
  margin-bottom: 10px;
  margin-top: -15px
}
</style>