<template>
  <Overlay :show="isSearching && !isGlobalLoaderVisible">
    <div class="async-tree-wrapper">
      <div class="async-tree-header">
        <span class="async-tree-header-selection"><slot name="headerSelection"></slot></span>
        <span class="async-tree-header-name">{{ t('component.common.name') }}</span>
        <span class="async-tree-type">{{ t('component.common.type') }}</span>
        <span v-if="!noButtons && slots.buttons" class="async-tree-header-actions">{{ t('component.common.actions') }}</span>
      </div>
      <n-tree
          class="async-tree"
          cascade
          :data="nodeList"
          key-field="key"
          label-field="title"
          block-line
          :expanded-keys="expandedKeys"
          :selected-keys="selectedKeys"
          @update:expanded-keys="(keys) => (expandedKeys = keys)"
          @update:selected-keys="handleSelectedKeys"
          :on-load="onLoad"
          :render-label="renderLabel"
          :render-switcher-icon="renderSwitcherIcon"
      />
    </div>
  </Overlay>
</template>

<script setup lang="ts">
import {
  computed,
  nextTick,
  onBeforeUnmount,
  onMounted,
  onUpdated,
  ref,
  VNodeChild,
  h,
} from "vue";
import {useStore} from "vuex";
import {useI18n} from "vue-i18n";
import {NCheckbox, NTree} from "naive-ui";

import OIcon from "opensilex-vue-library/components/common/OIcon.vue";
import Overlay from "@/components/layout/Overlay.vue";

const store = useStore();
const {t} = useI18n();

const props = withDefaults(
    defineProps<{
      noButtons?: boolean;
      searchMethod?: Function;
      searchMethodRoot?: Function;
      pageSize?: number;
      enableSelection?: boolean;
    }>(),
    {
      noButtons: false,
      pageSize: 10,
      enableSelection: false,
    }
);

const emit = defineEmits(["select"]);

const selection = defineModel<string[]>("selection", {
  default: () => [],
});

const slots = defineSlots<{
  node: (props: { node: any }) => VNodeChild;
  buttons: (props: { node: any }) => VNodeChild;
}>();

const selectedKeys = ref<string[]>([]);

const nodeList = ref<any[]>([]);
const rootTotalCount = ref(0);
const loadedRootCount = computed(() => nodeList.value.filter(node => node.data).length);
const expandedKeys = ref<string[]>([]);
const isSearching = ref(false);
const rootPage = ref(0);
const isLoadingMoreRoots = ref(false);
const rootLoadingSentinelEl = ref<Element | null>(null);
const observer = ref<IntersectionObserver | null>(null);

const isGlobalLoaderVisible = computed(
    () => store.state.loaderVisible
);

const ROOT_LOADING_NODE_KEY = "__root_loading_more__";

const loadingMoreKeys = new Set<string>();

function buildNode(soDTO: any, isRoot: boolean): any {
  const hasChildCount = "child_count" in soDTO;

  return {
    key: soDTO.uri,
    title: soDTO.name,
    isLeaf: hasChildCount
        ? soDTO.child_count === 0
        : false,

    data: soDTO,
    isRoot,
  };
}

function buildRootLoadingNode(): any {
  return {
    key: ROOT_LOADING_NODE_KEY,
    title: t("TreeViewAsync.loading-more"),
    isLeaf: true,
    data: null,
  };
}

function appendRootNodes(
    nodes: any[],
    totalCount: number
) {
  nodeList.value = nodeList.value.concat(nodes);
  rootTotalCount.value = totalCount;

  if (nodeList.value.length < totalCount) {
    nodeList.value.push(
        buildRootLoadingNode()
    );
  }
}

async function refresh() {
  isSearching.value = true;
  rootPage.value = 0;

  selectedKeys.value = [];

  expandedKeys.value = [];

  loadingMoreKeys.clear();

  try {
    const method =
        props.searchMethodRoot ??
        props.searchMethod;

    const http = await method(
        undefined,
        0,
        props.pageSize
    );

    nodeList.value = [];

    appendRootNodes(
        (http.response.result || []).map(
            (dto: any) => buildNode(dto, true)
        ),
        http.response.metadata.pagination.totalCount
    );
  } finally {
    isSearching.value = false;
  }
}

async function loadMoreRoots() {
  if (isLoadingMoreRoots.value) {
    return;
  }

  isLoadingMoreRoots.value = true;

  try {
    rootPage.value += 1;

    const method =
        props.searchMethodRoot ??
        props.searchMethod;

    const http = await method(
        undefined,
        rootPage.value,
        props.pageSize
    );

    if (
        nodeList.value[
        nodeList.value.length - 1
            ]?.key === ROOT_LOADING_NODE_KEY
    ) {
      nodeList.value.pop();
    }

    appendRootNodes(
        (http.response.result || []).map(
            (dto: any) => buildNode(dto, true)
        ),
        http.response.metadata.pagination.totalCount
    );
  } finally {
    isLoadingMoreRoots.value = false;
  }
}

async function onLoad(node: any) {
  const http = await props.searchMethod(
      node.data.uri,
      0,
      props.pageSize
  );

  const children =
      (http.response.result || []).map(
          (dto: any) => buildNode(dto, false)
      );

  node.data.child_count =
      http.response.metadata.pagination.totalCount;

  node.children = children;

  node.isLeaf =
      children.length === 0;
}

function findNode(
    key: string,
    nodes: any[] = nodeList.value
): any | undefined {
  for (const node of nodes) {
    if (node.key === key) {
      return node;
    }

    if (Array.isArray(node.children)) {
      const found = findNode(
          key,
          node.children
      );

      if (found) {
        return found;
      }
    }
  }

  return undefined;
}

async function reloadNodeChildren(
    key: string
) {
  const node = findNode(key);

  if (!node) {
    await refresh();
    return;
  }

  const http = await props.searchMethod(
      node.data.uri,
      0,
      props.pageSize
  );

  const children =
      (http.response.result || []).map(
          (dto: any) => buildNode(dto, false)
      );

  node.data.child_count =
      http.response.metadata.pagination.totalCount;

  node.children = children;

  node.isLeaf =
      children.length === 0;

  if (
      !node.isLeaf &&
      !expandedKeys.value.includes(key)
  ) {
    expandedKeys.value = [
      ...expandedKeys.value,
      key,
    ];
  }
}

async function loadMoreChildren(
    node: any
) {
  if (loadingMoreKeys.has(node.key)) {
    return;
  }

  loadingMoreKeys.add(node.key);

  try {
    const page = Math.floor(
        (node.children?.length || 0) /
        props.pageSize
    );

    const http = await props.searchMethod(
        node.data.uri,
        page,
        props.pageSize
    );

    const newChildren =
        (http.response.result || []).map(
            (dto: any) => buildNode(dto, false)
        );

    node.children = [
      ...(node.children || []),
      ...newChildren,
    ];
  } finally {
    loadingMoreKeys.delete(node.key);
  }
}

function getSelection(
    uri: string
): boolean {
  return (
      selection.value.indexOf(uri) >= 0
  );
}

function onSelectionChange(
    uri: string
) {
  const current = selection.value;

  const index =
      current.indexOf(uri);

  if (index >= 0) {
    selection.value = [
      ...current.slice(0, index),
      ...current.slice(index + 1),
    ];
  } else {
    selection.value = [...current, uri];
  }
}

function handleSelectedKeys(
    keys: string[]
) {
  selectedKeys.value = keys;

  const key = keys[0];

  if (
      !key ||
      key === ROOT_LOADING_NODE_KEY
  ) {
    return;
  }

  const node = findNode(key);

  if (node) {
    emit("select", node);
  }
}

function renderSwitcherIcon(
    info: { expanded: boolean }
): VNodeChild {
  return h(OIcon, {
    icon: info.expanded
        ? "fa#chevron-down"
        : "fa#chevron-right",
  });
}

onMounted(() => {
  observer.value =
      new IntersectionObserver(
          ([entry]) => {
            if (entry.isIntersecting) {
              loadMoreRoots();
            }
          }
      );

  refresh();
});

onUpdated(() => {
  nextTick(() => {
    observer.value?.disconnect();

    if (rootLoadingSentinelEl.value) {
      observer.value?.observe(
          rootLoadingSentinelEl.value
      );
    }
  });
});

onBeforeUnmount(() => {
  observer.value?.disconnect();
});

function renderLabel(
    info: { option: any }
): VNodeChild {
  const node = info.option;

  if (node.data == null) {
    return h(
        "span",
        {
          ref: (
              el: Element | null
          ) => {
            rootLoadingSentinelEl.value = el;
          },
        },
        t(
            "TreeViewAsync.loading-more"
        )
    );
  }

  const childCount =
      node.data?.child_count;

  const childrenLoaded =
      Array.isArray(node.children);

  const loadedCount =
      childrenLoaded
          ? node.children.length
          : 0;

  const hasMoreChildren =
      childrenLoaded &&
      typeof childCount === "number" &&
      childCount > loadedCount;

  return h(
      "span",
      {
        class: "async-tree-node",
      },
      [
        props.enableSelection
            ? h(
                "span",
                {
                  class:
                      "async-tree-checkbox",
                  onClick: (
                      e: Event
                  ) =>
                      e.stopPropagation(),
                },
                [
                  h(NCheckbox, {
                    class:
                        "selection-box",

                    checked:
                        getSelection(
                            node.data.uri
                        ),

                    "onUpdate:checked":
                        () =>
                            onSelectionChange(
                                node.data.uri
                            ),
                  }),
                ]
            )
            : null,

        /**
         * Titre.
         */
        h(
            "span",
            {
              class:
                  "async-tree-title",
            },
            [
              slots.node
                  ? slots.node({node})
                  : node.title,
            ]
        ),

        /**
         * Informations complémentaires.
         */
        h(
            "span",
            {
              class:
                  "async-tree-action",
            },
            hasMoreChildren
                ? [
                  ` (${loadedCount}/${childCount} - `,

                  h(
                      "a",
                      {
                        href: "#",

                        onClick: (
                            e: Event
                        ) => {
                          e.preventDefault();
                          e.stopPropagation();

                          loadMoreChildren(
                              node
                          );
                        },
                      },

                      t(
                          "TreeViewAsync.load-more"
                      )
                  ),

                  ")",
                ]
                : null
        ),

        /**
         * Type.
         */
        h(
            "span",
            {
              class:
                  "async-tree-type",
            },
            node.data.rdf_type_name
        ),

        /**
         * Boutons d'action.
         */
        !props.noButtons &&
        slots.buttons
            ? h(
                "span",
                {
                  class:
                      "tree-button-group",

                  onClick: (
                      e: Event
                  ) =>
                      e.stopPropagation(),
                },
                [
                  slots.buttons({
                    node,
                  }),
                ]
            )
            : null,
      ]
  );
}

defineExpose({
  nodeList,
  rootTotalCount,
  loadedRootCount,
  isSearching,
  refresh,
  reloadNodeChildren,
});
</script>

<style scoped lang="scss">

.async-tree-wrapper {
  --tree-type-width: 200px;
  --tree-actions-width: 140px;
  border: 1px solid #efeff5;
  border-radius: 3px;
  background-color: white;
  max-height: 500px;
  overflow-y: auto;
}

.async-tree-header {
  position: sticky;
  top: 0;
  z-index: 1;
  display: flex;
  align-items: center;
  min-height: 47px;
  padding-right: 0.3rem;
  background-color: #fafafc;
  border-bottom: 1px solid #efeff5;
  color: black;
  font-weight: 500;
}

.async-tree-header-selection {
  display: flex;
  align-items: center;
  flex: 0 0 51px;
  padding-left: 29px;
}

.async-tree-header-name {
  flex: 1 1 auto;
}

.async-tree-header-actions {
  flex: 0 0 auto;
  width: var(--tree-actions-width);
}

/*
 * Séparateurs de colonnes de l'en-tête, comme ceux des n-data-table.
 */
.async-tree-header > .async-tree-type,
.async-tree-header-actions {
  position: relative;
}

.async-tree-header > .async-tree-type::before,
.async-tree-header-actions::before {
  content: '';
  position: absolute;
  top: 50%;
  left: -8px;
  width: 2px;
  height: 50%;
  background-color: #efeff5;
  transform: translateY(-50%);
}

:deep(.async-tree) {
  color: black;
}

:deep(.n-tree-node-wrapper) {
  padding: 0;
}

:deep(.n-tree-node) {
  min-height: 56px;
  box-sizing: border-box;
  align-items: center;
  border-bottom: 1px solid #efeff5;
}

:deep(.n-tree-node-wrapper:nth-child(even) .n-tree-node) {
  background-color: rgba(0, 0, 100, 0.02);
}

/*
 * NTree doit occuper toute la largeur.
 */
:deep(.n-tree-node-content) {
  width: 100%;
  min-height: 55px;
  padding-right: 0.3rem;
  padding-left: 0.3rem;
  color: black;
}

/*
 * Le contenu du label prend tout l'espace
 * disponible dans la ligne.
 */
:deep(.n-tree-node-content__text) {
  flex: 1 1 auto;
  min-width: 0;
  width: 100%;
}

/*
 * Notre contenu de label prend toute la largeur
 * qui lui est donnée par NTree.
 */
:deep(.async-tree-node) {
  display: flex;
  align-items: center;
  width: 100%;
  min-width: 0;
  cursor: pointer;
}

:deep(.async-tree-title) {
  min-width: 0;
}

:deep(.async-tree-action) {
  flex: 0 1 auto;
  margin-left: 4px;
  font-size: 0.8rem;
  font-style: italic;
}

:deep(.async-tree-type) {
  flex: 0 0 auto;
  margin-left: auto;
  width: var(--tree-type-width);
}

/*
 * Checkbox.
 */
:deep(.async-tree-checkbox) {
  flex: 0 0 auto;
}

:deep(.selection-box) {
  display: inline-block;
  margin-right: 6px;
}

/*
 * Boutons à droite.
 */
:deep(.tree-button-group) {
  flex: 0 0 auto;
  width: var(--tree-actions-width);
}

/*
 * Hover de toute la ligne.
 */
:deep(.n-tree-node-content:hover) {
  color: black;
  cursor: pointer;
  background-color: #fafafc;
}

/*
 * Ligne sélectionnée.
 */
:deep(.n-tree-node--selected .n-tree-node-content) {
  color: black;
  background-color: #f3f3f7;
}

/*
 * Lien "Load more".
 */
:deep(.async-tree-action a:hover) {
  text-decoration: underline;
  cursor: pointer;
}
</style>

```
