<template>
  <div>
    <div>
      <template v-for="[key, property] in propertyMap" :key="key">
        <UriListView
          v-if="property.displayedAsLinks"
          :label="property.detail.name"
          :list="getLinks(property)"
        ></UriListView>
        <div v-else class="static-field">
            <span class="field-view-title" :class="{'multiple-values': property.detail.is_list}">
                {{ property.detail.name }}
            </span>
          <ul v-if="property.detail.is_list">
            <li
              v-for="(relation, index) in property.values"
              :key="index"
            >
              <component
                :is="property.detail.view_component"
                :value="relation.value"
                v-bind="additionalFieldProps"
              ></component>
            </li>
          </ul>
          <component
            v-else
            :is="property.detail.view_component"
            :value="property.values[0].value"
            v-bind="additionalFieldProps"
          ></component>
        </div>
      </template>
    </div>
    <div v-if="showIncoming && incomingPropertyMap.size > 0">
      <div
        class="static-field field-view-title incoming-properties-title"
        @click="incomingPropertiesOpen = !incomingPropertiesOpen"
      >
                <span class="mr-3">
                    {{ t("component.ontology.property.properties-targeting-someName", { name: selected.name}) }}
                </span>
        <OIcon
          :icon="incomingPropertiesOpen ? 'fa#chevron-down' : 'fa#chevron-right'"
        ></OIcon>
      </div>
      <div
        v-show="incomingPropertiesOpen"
        class="static-field"
      >
        <ul>
          <template
            v-for="[key, property] in incomingPropertyMap"
          >
            <li
              v-for="(relation, index) in property.values"
              :key="key + index"
            >
              <UriLink
                v-if="uriLinks.has(relation.value)"
                v-bind="uriLinks.get(relation.value)"
              ></UriLink>
              <span class="inline-property">
                                {{ property.detail.name }}
                            </span>
              <span class="own-object">
                                {{ selected.name }}
                            </span>
            </li>
          </template>
        </ul>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import OIcon from "opensilex-vue-library/components/common/OIcon.vue";

import OpenSilexVuePlugin from "../../models/OpenSilexVuePlugin";
import {VueJsOntologyExtensionService, VueRDFTypeDTO, VueRDFTypePropertyDTO} from "../../lib";
import {NamedResourceDTO, RDFObjectRelationDTO} from "../../../../../opensilex-core/front/src/lib";
import {inject, ref, watch} from "vue";
import {useI18n} from "vue-i18n";
import UriListView, {type UriLinkDescription} from "@/components/common/views/UriListView.vue";
import UriLink from "@/components/common/views/UriLink.vue";
import useUriLinks from "@/composables/useUriLinks";

export interface PropertyDetail {
  detail: VueRDFTypePropertyDTO,
  values: Array<RDFObjectRelationDTO>,
  /** True if the values are objects displayed as links on a single line, instead of with the view_component*/
  displayedAsLinks: boolean
}

//#region Constants & Services
const $opensilex = inject<OpenSilexVuePlugin>('$opensilex')!;
const $vueOntologyService: VueJsOntologyExtensionService = $opensilex.getService<VueJsOntologyExtensionService>("opensilex.VueJsOntologyExtensionService");
const { t } = useI18n();
const { loadUriLinks } = useUriLinks();
//#endregion

//#region Props
interface Props{
  /** The object concerned by the relations*/
  selected: NamedResourceDTO,
  /** The supertype of the object (e.g. "vocabulary:ScientificObject")*/
  parentType: string,
  /** The array of relations. Can be different from selected.relations*/
  relations: RDFObjectRelationDTO[],
  /** Properties to ignore during render*/
  ignoredProperties?: string[],
  /** Additional props to pass to field components*/
  additionalFieldProps?: { [key: string]: string },
  /** Show or hide incoming properties*/
  showIncoming?: boolean
}

const props = withDefaults(
  defineProps<Props>(),
  {
    ignoredProperties: () => [],
    additionalFieldProps: () => {
      return {};
    },
    showIncoming: true
  }
);
//#endregion

//#region Reactive data
const propertyMap = ref<Map<string, PropertyDetail>>(new Map<string, PropertyDetail>());
const incomingPropertyMap = ref<Map<string, PropertyDetail>>(new Map<string, PropertyDetail>());
/** The links of the incoming relations, and of the values of the properties displayed as links, by URI*/
const uriLinks = ref<Map<string, UriLinkDescription>>(new Map<string, UriLinkDescription>());
const incomingPropertiesOpen = ref<boolean>(false);
//#endregion

//#region Watch Towers
watch(
  // A getter, not the array itself: Vue would read an array source as a list of sources, and it is
  // empty on mount, so the callback would never run again when the parent replaces the relations.
  () => props.relations,
  async (relations) => {
    const http = await $vueOntologyService.getRDFTypeProperties(props.selected.rdf_type, props.parentType)
      .catch($opensilex.errorHandler);

    if (!http) {
      return;
    }

    const typeModel = http.response.result;

    // Build from the relations this run was triggered with: props.relations may already have been
    // replaced while the type model was loading.
    propertyMap.value = buildPropertyMap(typeModel, relations, false, props.ignoredProperties);
    incomingPropertyMap.value = buildPropertyMap(typeModel, relations, true, props.ignoredProperties);

    // The value of an incoming relation is always an object, whatever the property
    const linkedUris = [
      ...[...propertyMap.value.values()].filter(property => property.displayedAsLinks),
      ...(props.showIncoming ? incomingPropertyMap.value.values() : [])
    ].flatMap(property => property.values.map(relation => relation.value));
    const links = await loadUriLinks(linkedUris, props.additionalFieldProps.experiment);

    // The relations may have been replaced while the links were loading: the newer run sets its own links.
    if (relations === props.relations) {
      uriLinks.value = links;
    }
  },
  {immediate: true}
);
//#endregion

//#region Functions
/**
 *
 * @param typeModel passed to work out what properties apply to our type
 * @param relations The relations we are using/filtering to build the returned Map
 * @param incoming If true build a Map with only reverse relations, else build Map with only standard relations
 * @param ignore The property Uris to ignore and not place in the returned Map
 *
 * @return A Map detailing properties, in function of the passed params.
 */
function buildPropertyMap(typeModel: VueRDFTypeDTO, relations: Array<RDFObjectRelationDTO>, incoming: boolean, ignore: Array<string> = []): Map<string, PropertyDetail> {
  const propertyDefinitions = [...typeModel.object_properties, ...typeModel.data_properties];
  let map = new Map<string, PropertyDetail>();
  relations
    .filter(relation => relation.inverse === incoming)
    .filter(relation => !ignore.some(excludedUri => $opensilex.compareUris(excludedUri, relation.property)))
    //For now filter out unknown properties (can only happen on incoming properties)
    //@todo make the service getRDFTypeProperties also return the incoming properties
    .filter(relation => propertyDefinitions.some(definition => $opensilex.compareUris(definition.uri, relation.property)))
    .forEach(relation => {
      if (!map.has(relation.property)) {
        map.set(relation.property, {
          detail: propertyDefinitions.find(definition => $opensilex.compareUris(definition.uri, relation.property)),
          values: [],
          displayedAsLinks: isDisplayedAsLinks(typeModel, relation.property)
        });
      }
      map.get(relation.property).values.push(relation);
    });
  return map;
}

/**
 * Tells if the values of a property are displayed as links: it must be an object property, as the values of data
 * properties are texts, numbers, dates... Factor levels keep their own view component, because their label and
 * their path both come from their parent factor.
 *
 * @param typeModel the type model declaring the property
 * @param propertyUri the property to check
 */
function isDisplayedAsLinks(typeModel: VueRDFTypeDTO, propertyUri: string): boolean {
  const objectProperty = typeModel.object_properties.find(definition => $opensilex.compareUris(definition.uri, propertyUri));
  return !!objectProperty?.target_property
    && !$opensilex.compareUris(objectProperty.target_property, $opensilex.Oeso.FACTOR_LEVEL_URI);
}

/**
 * Returns the links of the values of a property. The values whose link is not loaded yet are left out.
 */
function getLinks(property: PropertyDetail): UriLinkDescription[] {
  return property.values
    .map(relation => uriLinks.value.get(relation.value))
    .filter(link => link !== undefined);
}
//#endregion

</script>

<style scoped lang="scss">

.incoming-properties-title {
  width: 100%;
}

.incoming-properties-title:hover {
  cursor: pointer;
  background-color: #eeeeee;
}

.inline-property {
  font-weight: bold;
  margin-right: 20px;
}

.own-object {
  font-style: italic;
}
</style>
