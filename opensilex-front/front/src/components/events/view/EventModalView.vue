<template>
  <div class="modal fade" ref="modalRef" tabindex="-1" :class="{ show: isVisible }" style="display: block;" v-if="isVisible">
    <div class="modal-dialog" :class="'modal-' + modalSize">
      <div class="modal-content">

        <div class="modal-header">
          <h5 class="modal-title">{{ t('EventModalView.event') }}</h5>
        </div>

        <div class="modal-body">
          <div class="card-body" v-if="event">
            <UriView :uri="event.uri" />
            <TypeView :type="event.rdf_type" :typeLabel="event.rdf_type_name" />
            <TextView label="component.common.description" :value="event.description" /><br>

            <StringView v-if="event.start" label="EventModalView.start" :value="formatDate(event.start)" />
            <StringView v-if="event.end" :label="t('EventModalView.end')" :value="formatDate(event.end)" />
            <StringView :label="t('EventModalView.publisher')" :value="displayPublisher(event.publisher)" />
            <StringView :label="t('EventModalView.datePublication')" :value="event.publication_date" />
            <StringView :label="t('EventModalView.lastUpdateDate')" :value="event.last_updated_date" />
            <br>
            <StringView class="overflow-auto" style="height: 100px" :label="t('EventModalView.targets')" :uri="event.targets">
              <div v-for="targetURI in event.targets" :key="targetURI">
                <UriLink v-if="uriLinks.has(targetURI)" v-bind="uriLinks.get(targetURI)" />
              </div>
            </StringView>
          </div>

          <div v-if="event && isMove()">
            <MoveView
              :event="event"
              :uriLinks="uriLinks"
            />
          </div>
          <div v-if="hasRelations(event)" class="card-body">
            <br>
            <p><b>{{ t('EventModalView.specific-properties') }} ({{ event.rdf_type_name }})</b></p>
            <hr />
            <template v-for="[property, values] in valuesByProperty" :key="property">
              <UriListView
                v-if="objectPropertyUris.has(property)"
                :label="eventPropertyByUri.get(property).name"
                :list="getLinks(values)"
              />
              <div v-else class="static-field">
                <span class="field-view-title">{{ eventPropertyByUri.get(property)?.name ?? property }}</span>
                <span class="static-field-line">
                  <template v-for="(value, index) in values" :key="index">
                    <component
                      v-if="eventPropertyByUri.get(property)?.view_component"
                      :is="eventPropertyByUri.get(property).view_component"
                      :value="value"
                    />
                    <template v-else>{{ value }}</template>
                    <span v-if="index + 1 < values.length">, </span>
                  </template>
                </span>
              </div>
            </template>
          </div>
          <br>

          <DocumentTabList
            :modificationCredentialId="credentials.CREDENTIAL_DOCUMENT_MODIFICATION_ID"
            :uri="event.uri"
            :search="false"
          />
        </div>

        <div class="modal-footer">
          <button type="button" class="btn greenThemeColor" @click="hide()">
            {{ t('component.common.ok') }}
          </button>
        </div>

      </div>
    </div>
  </div>
</template>

<script lang="ts" setup>
import { ref, reactive, computed, inject } from 'vue';
import { useStore } from 'vuex';
import type { EventDetailsDTO, MoveDetailsDTO } from 'opensilex-core/index';
import type HttpResponse from 'opensilex-core/HttpResponse';
import type { OpenSilexResponse } from 'opensilex-core/HttpResponse';
import type { VueJsOntologyExtensionService, VueRDFTypePropertyDTO } from '../../../lib';
import OpenSilexVuePlugin from '../../../models/OpenSilexVuePlugin';
import { useI18n } from 'vue-i18n'
import UriView from "@/components/common/views/UriView.vue";
import TextView from "@/components/common/views/TextView.vue";
import TypeView from "@/components/common/views/TypeView.vue";
import StringView from "@/components/common/views/StringView.vue";
import UriLink from "@/components/common/views/UriLink.vue";
import UriListView, { type UriLinkDescription } from "@/components/common/views/UriListView.vue";
import useUriLinks from "@/composables/useUriLinks";
import MoveView from "@/components/events/view/MoveView.vue";
import DocumentTabList from "@/components/documents/DocumentTabList.vue";

const props = defineProps({
  modalSize: { type: String, default: 'lg' },
  static: { type: Boolean, default: true }
});

const modalRef = ref<HTMLDivElement | null>(null);
const isVisible = ref(false);
const store = useStore();

const { t } = useI18n()
const $opensilex = inject<OpenSilexVuePlugin>("$opensilex")!;
const $vueJsOntologyService = $opensilex.getService("opensilex.VueJsOntologyExtensionService") as VueJsOntologyExtensionService;
/** uriLinks contains the links of the targets, of the relations and of the locations of the event */
const { uriLinks, loadUriLinks } = useUriLinks();

const event = ref<EventDetailsDTO | null>(null);
/** Properties specific to the type of the event, by short URI */
const eventPropertyByUri = reactive<Map<string, VueRDFTypePropertyDTO>>(new Map());
/** Short URIs of the properties of `eventPropertyByUri` whose values are objects */
const objectPropertyUris = reactive<Set<string>>(new Set());

const credentials = computed(() => store.state.credentials);

/** Values of the relations of the event, by short URI of their property, to display them on a single line */
const valuesByProperty = computed(() => {
  const map = new Map<string, string[]>();
  event.value?.relations?.forEach(relation => {
    const property = $opensilex.getShortUri(relation.property);
    map.set(property, [...(map.get(property) ?? []), relation.value]);
  });
  return map;
});

function formatDate(date: string) {
  return new Date(date).toLocaleString();
}

function isMove(evt = event.value): boolean {
  return evt?.rdf_type ? $opensilex.Oeev.checkURIs(evt.rdf_type, $opensilex.Oeev.MOVE_TYPE_URI) : false;
}

function hasRelations(evt: EventDetailsDTO | null): boolean {
  return !!(evt && evt.relations && evt.relations.length > 0);
}

function displayPublisher(publisher: any) {
  if (!publisher?.uri) return undefined;
  return publisher.first_name && publisher.last_name
    ? `${publisher.first_name} ${publisher.last_name}`
    : publisher.uri;
}

async function show(getEventPromiseHttpResult: HttpResponse<OpenSilexResponse<EventDetailsDTO>>) {
  const ev = getEventPromiseHttpResult.response.result;
  event.value = ev;
  isVisible.value = true;

  await loadEventProperties(ev.rdf_type);

  // Another event may have been opened while the properties were loading: it loads its own links
  if (event.value.uri === ev.uri) {
    const location = (ev as MoveDetailsDTO).location;
    loadUriLinks([
      ...(ev.targets ?? []),
      ...[...objectPropertyUris].flatMap(property => valuesByProperty.value.get(property) ?? []),
      ...[location?.from, location?.to].filter(Boolean)
    ]);
  }
}

/**
 * Fills `eventPropertyByUri` and `objectPropertyUris` with the properties specific to a type of event.
 */
async function loadEventProperties(type: string) {
  eventPropertyByUri.clear();
  objectPropertyUris.clear();
  if (!type || $opensilex.Oeev.checkURIs(type, $opensilex.Oeev.EVENT_TYPE_URI)) return;
  try {
    const http = await $vueJsOntologyService.getRDFTypeProperties(type, $opensilex.Oeev.EVENT_TYPE_URI);
    const {data_properties, object_properties} = http.response.result;
    [...data_properties, ...object_properties].forEach(p => eventPropertyByUri.set($opensilex.getShortUri(p.uri), p));
    object_properties.forEach(p => objectPropertyUris.add($opensilex.getShortUri(p.uri)));
  } catch (error) {
    $opensilex.errorHandler(error);
  }
}

/**
 * Returns the links of the given URIs, without the ones that are not loaded yet.
 */
function getLinks(uris: string[]): UriLinkDescription[] {
  return uris.map(uri => uriLinks.value.get(uri)).filter(link => link !== undefined);
}

function hide() {
  isVisible.value = false;
}

defineExpose({
  show,
  hide
})
</script>

<style scoped lang="scss">
.modal.show {
  display: block;
}
.overflow-auto {
  overflow: auto;
}
</style>

<i18n>
en:
  EventModalView:
    start: Begin
    targets: Targets
    end: End
    event: Event
    publisher: Publisher
    datePublication: Issued
    lastUpdateDate: Modified
    specific-properties: Specific properties

fr:
  EventModalView:
    start: Début
    targets: Concerne
    end: Fin
    event: Évenement
    publisher: Publieur
    datePublication: Publié
    lastUpdateDate: Modifié
    specific-properties: Propriétés spécifiques
</i18n>
