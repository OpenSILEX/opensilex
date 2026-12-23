<template>
  <div v-if="uri" class="container-fluid">
    <PageHeader
      icon="bi#bi-globe"
      :hasIcon="true"
      :title="name"
      description="component.facility.title"
      class= "detail-element-header"
    ></PageHeader>

    <PageActions
        :returnButton="true"
    >
      <template v-slot>
        <router-link
            v-for="tab in tabs"
            :key="tab.key"
            class="nav-link ml-3 tab"
            :class="{ active: isFacilityTab(tab.key) }"
            :replace="true"
            :to="facilityTabPath(tab.key)"> {{ tab.label }}
          <span v-if="tab.count"
                class="tabWithElements"> {{ $opensilex.$numberFormatter.formateResponse(tab.count) }} </span>
        </router-link>
      </template>
    </PageActions>

    <!-- The key recreates the current tab when the page is reused for another facility -->
    <PageContent v-slot :key="uri">

        <FacilityDetails
          v-if="isFacilityTab(FacilityTab.DETAILS)"
          :uri="uri"
        ></FacilityDetails>

        <FacilityMonitoringView
          v-else-if="isFacilityTab(FacilityTab.OVERVIEW)"
          :uri="uri"
        ></FacilityMonitoringView>

        <LocationList
          v-else-if="isFacilityTab(FacilityTab.POSITIONS)"
          :target="uri"
        ></LocationList>

        <DocumentTabList
          v-else-if="isFacilityTab(FacilityTab.DOCUMENT)"
          :modificationCredentialId="credentials.CREDENTIAL_DOCUMENT_MODIFICATION_ID"
          :uri="uri"
        ></DocumentTabList>

        <AnnotationList
          v-else-if="isFacilityTab(FacilityTab.ANNOTATIONS)"
          ref="annotationList"
          :target="uri"
          :displayTargetColumn="false"
          :enableActions="true"
          :modificationCredentialId="credentials.CREDENTIAL_ANNOTATION_MODIFICATION_ID"
          :deleteCredentialId="credentials.CREDENTIAL_ANNOTATION_DELETE_ID"
        ></AnnotationList>

    </PageContent>
  </div>
</template>

<script setup lang="ts">


  import {ref, computed, inject, onMounted, watch} from "vue";
  import {OrganizationsService, FacilityGetDTO} from "opensilex-core/index";
  import HttpResponse, {OpenSilexResponse} from "opensilex-core/HttpResponse";
  import OpenSilexVuePlugin from "../../models/OpenSilexVuePlugin";
  import {useRoute} from "vue-router";
  import {LocationsService} from "opensilex-core/api/locations.service";
  import type {AnnotationsService} from "opensilex-core/api/annotations.service";
  import type {DocumentsService} from "opensilex-core/api/documents.service";
  import { useI18n } from 'vue-i18n'
  import {useStore} from "vuex";
  import AnnotationList from "@/components/annotations/list/AnnotationList.vue";
  import PageHeader from "@/components/layout/PageHeader.vue";
  import PageActions from "@/components/layout/PageActions.vue";
  import PageContent from "@/components/layout/PageContent.vue";
  import FacilityDetails from "@/components/facilities/views/FacilityDetails.vue";
  import FacilityMonitoringView from "@/components/facilities/views/FacilityMonitoringView.vue";
  import LocationList from "@/components/location/list/LocationList.vue";
  import DocumentTabList from "@/components/documents/DocumentTabList.vue";

  //#region: Constant values & Services
  const $route = useRoute();
  const $store = useStore();
  const $opensilex: OpenSilexVuePlugin = inject<OpenSilexVuePlugin>('$opensilex');
  const { t } = useI18n();
  const service: OrganizationsService = $opensilex.getService<OrganizationsService>('opensilex.OrganizationsService');
  const locationsService: LocationsService = $opensilex.getService<LocationsService>('opensilex.LocationsService');
  const annotationsService: AnnotationsService = $opensilex.getService<AnnotationsService>('opensilex.AnnotationsService');
  const documentsService: DocumentsService = $opensilex.getService<DocumentsService>('opensilex.DocumentsService');

  enum FacilityTab {
    DETAILS = 'details',
    OVERVIEW = 'overview',
    ANNOTATIONS = 'annotations',
    DOCUMENT = 'document',
    POSITIONS = 'positions',
  }
  //#endregion

  //#region: Value refs

  const name = ref("");
  /** Number of elements shown next to a tab label, by tab key. Undefined while loading or for tabs without one */
  const tabCounts = ref<Partial<Record<FacilityTab, number>>>({});
  //#endregion

  //#region: Component Refs
  const annotationList = ref<InstanceType<typeof AnnotationList> | null>(null);
  //#endregion

  //#region: Hooks
  onMounted(() => {
    loadHeader();
  });

  // Vue reuses this page when a link leads from a facility to another
  watch(() => $route.params.uri, () => {
    // The URL also changes when leaving this page, just before it is destroyed
    if ($route.path.startsWith('/facility/')) {
      loadHeader();
    }
  });
  //#endregion

  //#region: Functions
  /**
   * Updates the title of the page and the counts of the tabs, for the facility of the URL.
   */
  function loadHeader() {
    tabCounts.value = {};
    if (uri.value) {
      service
        .getFacility(uri.value)
        .then((http: HttpResponse<OpenSilexResponse<FacilityGetDTO>>) => {
          name.value = http.response.result.name;
        })
        .catch((error) => {
          $opensilex.errorHandler(error);
        });
    }

    loadTabCount(FacilityTab.ANNOTATIONS, annotationsService.countAnnotations(uri.value));
    loadTabCount(FacilityTab.DOCUMENT, documentsService.countDocuments(uri.value));
    loadTabCount(FacilityTab.POSITIONS, locationsService.countLocations(uri.value));
  }

  function isFacilityTab(tab: FacilityTab): boolean {
    return $route.path.startsWith(`/facility/${tab}/`);
  }

  function facilityTabPath(tab: FacilityTab): string {
    return `/facility/${tab}/${encodeURIComponent(uri.value!)}`;
  }

  async function loadTabCount(tabKey: FacilityTab, countRequest: Promise<HttpResponse<OpenSilexResponse<number>>>) {
    try {
      const http = await countRequest;
      tabCounts.value[tabKey] = http.response.result;
    } catch (error) {
      $opensilex.errorHandler(error);
    }
  }
  //#endregion

  //#region: Computed

  const uri = computed(() => {
    return $route.params.uri
      ? decodeURIComponent($route.params.uri as string)
      : null
  });

  const credentials = computed(() => {
    return $store.state.credentials;
  });

  interface TabItem {
    key: FacilityTab;
    label: string;
    count?: number;
  }

  const tabs = computed<TabItem[]>(() => [
    { key: FacilityTab.DETAILS, label: t('FacilityView.details') },
    { key: FacilityTab.OVERVIEW, label: t('FacilityView.overview') },
    { key: FacilityTab.ANNOTATIONS, label: t('component.annotation.list-title'),
      count: tabCounts.value[FacilityTab.ANNOTATIONS] },
    { key: FacilityTab.DOCUMENT, label: t('FacilityView.document'),
      count: tabCounts.value[FacilityTab.DOCUMENT] },
    { key: FacilityTab.POSITIONS, label: t('component.common.geometry.positions'),
      count: tabCounts.value[FacilityTab.POSITIONS] },
  ]);

  //#endregion

</script>

<i18n>
en:
  FacilityView:
    details: Details
    overview: Monitoring
    document: Documents
fr:
  FacilityView:
    details: Détail
    overview: Supervision
    document: Documents
</i18n>
