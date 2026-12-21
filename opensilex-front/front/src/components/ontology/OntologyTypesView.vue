<template>
  <div class="container-fluid">
    <PageHeader v-if="isPropertiesType" :icon="icon" :hasIcon="true" :title="propertiesTitle"
                          :description="propertiesDescription" class="detail-element-header"></PageHeader>

    <PageActions
        :tabs="true"
        :returnButton="false"
    >
      <template v-slot>
        <router-link
            v-for="tab in tabs"
            :key="tab.key"
            class="nav-link ml-3 tab"
            :class="{ active: tab.active }"
            :to="tab.to"> {{ tab.label }}
        </router-link>
      </template>
    </PageActions>

    <PageContent>
      <template v-slot>
        <OntologyClassView
            v-if="isTypeTab"
            :rdfType="rdfType"
            :icon="icon"
            :title="typeTitle"
        ></OntologyClassView>
        <OntologyPropertyView
            v-else-if="withProperties"
            :rdfType="rdfType"
            :icon="icon"
            :title="propertiesTitle"
        />
      </template>
    </PageContent>
  </div>
</template>

<script setup lang="ts">
import {computed} from "vue";
import {useRoute} from "vue-router";
import {useI18n} from "vue-i18n";
import PageHeader from "@/components/layout/PageHeader.vue";
import PageActions from "@/components/layout/PageActions.vue";
import PageContent from "@/components/layout/PageContent.vue";
import OntologyClassView from "@/components/ontology/class/OntologyClassView.vue";
import OntologyPropertyView from "@/components/ontology/property/OntologyPropertyView.vue";

const props = withDefaults(defineProps<{
  rdfType: string,
  icon: string,
  typeTitle: string,
  typeDescription: string,
  typeURI: string,
  propertiesTitle?: string,
  propertiesDescription?: string,
  propertiesURI?: string,
  withProperties?: boolean,
}>(), {
  withProperties: true
});

const route = useRoute();
const {t} = useI18n();

const isPropertiesType = computed(() => route.path.startsWith(props.propertiesURI));
const isTypeTab = computed(() => route.path.startsWith(props.typeURI) && !isPropertiesType.value);

interface TabItem {
  key: string;
  label: string;
  to: string;
  active: boolean;
  visible?: boolean;
}

const tabs = computed<TabItem[]>(() => [
  { key: 'type', label: t("OntologyTypesView.typeTitle"), to: props.typeURI, active: isTypeTab.value },
  { key: 'properties', label: t("OntologyTypesView.propertiesTitle"), to: props.propertiesURI ?? "",
    active: isPropertiesType.value, visible: props.withProperties },
].filter(tab => tab.visible !== false));
</script>


<i18n>
en:
  OntologyTypesView:
    typeTitle: Types
    propertiesTitle: Properties

fr:
  OntologyTypesView:
    typeTitle: Types
    propertiesTitle: Propriétés
</i18n>
