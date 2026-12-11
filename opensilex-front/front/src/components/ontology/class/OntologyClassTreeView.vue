<template>
  <TreeView
      :nodes="nodes"
      defaultExpandAll
      @select="displayClassDetail($event[0]?.data?.uri)">
    <template #node="{ node, selected }">
      <span v-if="classParametersByURI[node.data.uri] && classParametersByURI[node.data.uri].icon" class="item-icon">
        <OIcon :icon="classParametersByURI[node.data.uri].icon"/>&nbsp;
      </span>
      <strong v-if="selected">{{ node.title }}</strong>
      <span v-else>{{ node.title }}</span>
    </template>

    <template #buttons="{ node }">
      <n-button-group size="small" class="btn-group btn-group-sm">
        <EditButton
            v-if="isManagedClass(node.data.uri) && user.isAdmin()"
            @click="$emit('editClass' ,node.data)"
            :label="t('OntologyClassTreeView.edit')"
            :small="true"
        ></EditButton>
        <OAddChildButton
            v-if="user.isAdmin()"
            @click="emit('createChildClass' ,node.data.uri)"
            :label="t('OntologyClassTreeView.add-child')"
            :small="true"
        ></OAddChildButton>
        <DeleteButton
            v-if="isManagedClass(node.data.uri) && user.isAdmin()"
            @click="emit('deleteRDFType', node.data)"
            :label="t('OntologyClassTreeView.delete')"
            :small="true"
        ></DeleteButton>
      </n-button-group>
    </template>
  </TreeView>
</template>

<script setup lang="ts">

import {computed, h, inject, onBeforeUnmount, onMounted, ref, watchEffect} from "vue";
import OpenSilexVuePlugin from "@/models/OpenSilexVuePlugin";
import {useStore} from "vuex";
import {OntologyService} from "opensilex-core/api/ontology.service";
import {useRoute} from "vue-router";
import {ResourceTreeDTO} from "opensilex-core/model/resourceTreeDTO";
import {VueJsOntologyExtensionService, VueRDFTypeDTO} from "@/lib";
import {FontAwesomeIcon} from "@fortawesome/vue-fontawesome";
import {useI18n} from "vue-i18n";
import TreeView, {TreeViewOption} from "@/components/common/views/TreeView.vue";
import OIcon from "opensilex-vue-library/components/common/OIcon.vue";
import OAddChildButton from "opensilex-vue-library/components/common/OAddChildButton.vue";
import DeleteButton from "@/components/common/buttons/DeleteButton.vue";
import EditButton from "@/components/common/buttons/EditButton.vue";

//#region Public
const props = defineProps<{
  rdfType: string
}>();

const emit = defineEmits<{
  editClass: [nodeData: TreeViewOption],
  selectionChange: [selected: VueRDFTypeDTO],
  createChildClass: [uri: string],
  deleteRDFType: [nodeData: TreeViewOption]
}>()

defineExpose({
  getTree,
  refresh
})
//#endregion

//#region Private
interface ClassTreeViewOption extends TreeViewOption {
  data: ResourceTreeDTO;
}

const opensilex = inject<OpenSilexVuePlugin>("$opensilex");
const store = useStore();
const route = useRoute();
const user = computed(() => store.state.user);
const {t} = useI18n();

const nodes = ref<Array<ClassTreeViewOption>>([]);
const selected = ref<VueRDFTypeDTO | undefined>();
const resourceTree = ref<Array<ResourceTreeDTO>>();
const classParametersByURI = ref({});

const ontologyService = opensilex.getService<OntologyService>("opensilex-core.OntologyService");
const vueJsOntologyService = opensilex.getService<VueJsOntologyExtensionService>("opensilex-front.VueJsOntologyExtensionService");


onMounted(() => {
  let preselected = route.query.selected;
  if (typeof preselected === "string") {
    displayClassDetail(preselected);
  }
  onRootClassChange();
});

const unwatchLang = store.watch(
    () => store.getters.language,
    () => {
      if (selected.value) {
        displayClassDetail(selected.value.uri);
      }
    }
);

onBeforeUnmount(() => {
  unwatchLang();
})

function displayClassDetail(uri: string) {
  vueJsOntologyService
      .getRDFTypeProperties(uri, props.rdfType)
      .then(http => {
        selected.value = http.response.result;
        //This updates or adds a url parameter, permitting refresh and navigation to specific elements
        opensilex.updateURLParameter("selected", selected.value.uri);
        emit('selectionChange', selected.value);
      }).catch(opensilex.errorHandler);
}

const onRootClassChange = watchEffect(() => {
  if (props.rdfType) {
    refresh(undefined, undefined);
  }
});

function refresh(selection: VueRDFTypeDTO, nameFilter?: string) {
  Promise.all([
    ontologyService.searchSubClassesOf(props.rdfType, nameFilter, false),
    vueJsOntologyService.getRDFTypesParameters()
  ]).then(results => {
    let classesParameters = results[1].response.result;
    let classParamByURI = {};
    for (let i in classesParameters) {
      classParamByURI[classesParameters[i].extendedClass] = classesParameters[i];
    }
    classParametersByURI.value = classParamByURI;

    if (results[0].response.result.length > 0) {
      resourceTree.value = results[0].response.result;

      // push the root class on the first tree level, and recursively build nodes for descendant
      nodes.value = [dtoToNode(resourceTree.value[0], selection)];

    } else {
      nodes.value = [];
    }

    if (selection) {
      displayClassDetail(selection.uri);
    }
  }).catch(opensilex.errorHandler);
}

function getTree(): Array<ResourceTreeDTO> {
  return resourceTree.value;
}

function dtoToNode(dto: ResourceTreeDTO, selection): ClassTreeViewOption {
  let isLeaf = dto.children.length == 0;

  let childrenDTOs = [];
  if (!isLeaf) {
    for (let i in dto.children) {
      childrenDTOs.push(dtoToNode(dto.children[i], selection));
    }
  }

  if (selection && selection.uri == dto.uri) {
    selected.value = selection;
  }

  let isSelected = selected.value && selected.value.uri == dto.uri;

  const icon = classParametersByURI.value[dto.uri]?.icon?.split('#')[1];
  return {
    key: dto.uri,
    title: dto.name,
    data: dto,
    isLeaf: isLeaf,
    children: childrenDTOs,
    isExpanded: true,
    isSelected: isSelected,
    isDraggable: false,
    isSelectable: !dto.disabled,
  };
}

function isManagedClass(rdfClassURI) {
  return !!classParametersByURI.value[rdfClassURI];
}
//#endregion
</script>

<style scoped lang="scss">
</style>

<i18n>
en:
  OntologyClassTreeView:
    edit: Edit object type
    add-child: Add sub-object type
    delete: Delete object type

fr:
  OntologyClassTreeView:
    edit: Editer le type d'objet
    add-child: Ajouter un sous-type d'objet
    delete: Supprimer le type d'objet


</i18n>