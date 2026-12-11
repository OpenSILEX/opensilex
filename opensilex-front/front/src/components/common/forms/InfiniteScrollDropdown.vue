<template>
  <FormField
    :required="required"
    :requiredBlue="requiredBlue"
    :label="label"
    :helpMessage="helpMessage"
  >
    <template #field="{ id }">
      <!-- NFormItem handles the asterisk, the red border and the message, through the parent NForm rules -->
      <n-form-item :path="path" :show-label="false">
        <div class="select-button-container">
          <!-- Never `undefined`: n-select would then fall back to its own last value, so a parent resetting
               its filter to `undefined` would still show the old selection -->
          <n-select
            :value="selectedValue ?? null"
            :id="id"
            class="select-main"
            filterable
            clearable
            remote
            :options="displayedOptions"
            :loading="isLoading"
            :placeholder="placeholder"
            :disabled="disabled"
            :consistent-menu-width="false"
            :resetMenuOnOptionsChange="false"
            :multiple="multiple"
            :show-checkmark="false"
            :render-label="renderOptionLabel"
            :render-tag="renderSelectedTag"
            :theme-overrides="selectThemeOverrides"
            @search="onSearch"
            @scroll="onDropdownScroll"
            @update:value="onSelectionChange"
            @update:show="onMenuShowChange"
            @clear="emit('clear')"
            @keydown.enter.prevent="emit('handlingEnterKey')"
          >
            <template #action>
              <div class="infinite-scroll-selector-footer" :class="{ greenThemeColor: hasMoreResults }">
                <span v-if="isLoading">
                  {{ t('component.common.loading') }}
                  <template v-if="totalCount > 0">
                    —
                    {{ displayedCount }} / {{ totalCount }}
                  </template>
                </span>

                <span v-else-if="hasMoreResults && totalCount > 0">
                  {{ displayedCount }} / {{ totalCount }}
                  —
                  {{ t('component.common.scroll-to-load-more') }}
                </span>

                <span v-else-if="totalCount > 0">
                  {{ displayedCount }} / {{ totalCount }}
                  —
                  {{ t('component.common.no-more-results') }}
                </span>

                <span v-else>
                  {{ noResultsText ?? t('component.common.no-results') }}
                </span>
              </div>
            </template>
          </n-select>

          <div v-if="!actionHandler && viewHandler" class="select-side-button">
            <n-button class="greenThemeColor" :title="detailsButtonLabel" @click="viewHandler">
              <OIcon :icon="viewHandlerDetailsVisible ? 'fa#eye-slash' : 'fa#eye'" />
            </n-button>
          </div>

          <div v-else-if="actionHandler" class="select-side-button">
            <n-button class="greenThemeColor" @click="actionHandler">+</n-button>
            <n-button v-if="viewHandler" :title="detailsButtonLabel" @click="viewHandler">
              <OIcon :icon="viewHandlerDetailsVisible ? 'fa#eye-slash' : 'fa#eye'" />
            </n-button>
          </div>
        </div>
      </n-form-item>
    </template>
  </FormField>
</template>

<script setup lang="ts" generic="T extends NamedResourceDTO">
import {computed, h, inject, onBeforeUnmount, onMounted, ref, watch, type VNodeChild} from "vue";
import type {NamedResourceDTO} from "opensilex-core/index";
import HttpResponse, {OpenSilexResponse} from "@/lib/HttpResponse";
import {NButton, NCheckbox, NFormItem, NSelect, NTag, SelectOption, type CheckboxProps, type SelectProps, type SelectRenderTag} from "naive-ui";
import useInfiniteScrollSearch from "@/composables/useInfiniteScrollSearch";
import type OpenSilexVuePlugin from "@/models/OpenSilexVuePlugin";
import {useI18n} from "vue-i18n";
import FormField from "@/components/common/forms/FormField.vue";
import OIcon from "opensilex-vue-library/components/common/OIcon.vue";

//#region PUBLIC
const selectedValue = defineModel<string | string[] | null>('selected');

interface Props{
  /** Method to fetch the next page of elements */
  fetchPage: (query: string, page: number, pageSize: number) => Promise<HttpResponse<OpenSilexResponse<T[]>>>
  conversionMethod?: (dto: T) => SelectOption
  /** The pageSize to use in the fetchPage call */
  resultLimit?: number,
  placeholder?: string,
  multiple?: boolean,
  /** Path of the field in the parent NForm model, used for validation */
  path?: string,
  label?: string,
  helpMessage?: string,
  /** Red asterisk */
  required?: boolean,
  /** Blue star */
  requiredBlue?: boolean,
  disabled?: boolean,
  /** Message shown when the search returns nothing. Falls back to a generic one. */
  noResultsText?: string,
  /**
   * Method to load pre-selected elements, example for some update Form. May return synchronously,
   * some existing loaders do.
   */
  itemLoadingMethod?: (uris: string[]) => Promise<NamedResourceDTO[] | undefined> | NamedResourceDTO[] | undefined
  /** Called by the "+" button, to create a new element (usually opens a creation form) */
  actionHandler?: Function,
  /** Called by the details button, to show or hide the details of the selected element */
  viewHandler?: Function,
  /** Whether the details handled by `viewHandler` are currently visible, drives the button label */
  viewHandlerDetailsVisible?: boolean
}
const props = withDefaults(defineProps<Props>(), {multiple: false});

const emit = defineEmits<{
  handlingEnterKey: []
  selectionChange: [selected: SelectOption | SelectOption[] | undefined]
  clear: []
}>();
//#endregion

//#region Constants & non-reactive data
const opensilex = inject<OpenSilexVuePlugin>('$opensilex')!;
const PAGE_SIZE = 20;
const { t } = useI18n();
// Guards against out-of-order resolutions if the selection changes while a load is in flight.
let resolveRequestId = 0;
/** Selected rows look like the former vue-treeselect: light blue background, black text */
const selectThemeOverrides: SelectProps['themeOverrides'] = {
  peers: {
    InternalSelectMenu: {
      optionTextColorActive: '#000',
      optionColorActive: '#e3f2fd',
      optionColorActivePending: '#d0e8fb'
    }
  }
};
/** Blue checkbox in multiple mode, instead of the primary green */
const checkboxThemeOverrides: CheckboxProps['themeOverrides'] = {
  colorChecked: 'var(--color-blue)',
  borderChecked: '1px solid var(--color-blue)',
  borderFocus: '1px solid var(--color-blue)'
};
//#endregion

//#region Reactive Data (Refs)
/**
 * Options of the elements selected at least once, keyed by normalised URI, so that their label
 * survives a reload of the search results. Filled on selection and by `itemLoadingMethod`
 * (typically an update form arriving with URIs but no labels).
 */
const knownOptions = ref(new Map<string, SelectOption>());

//#endregion

//#region Functions
/**
 * Single mapping used by both the search results and the pre-selected items: both paths must
 * produce the exact same option `value` for a given element, or the selection won't match.
 */
function toOption(dto: T): SelectOption {
  return props.conversionMethod
    ? props.conversionMethod(dto)
    : { label: dto.name, value: dto.uri };
}

/**
 * Label of a dropdown row: bold when selected, preceded by a checkbox in multiple mode. The checkbox
 * only reflects the state: a click on it reaches the row, which toggles the selection.
 */
function renderOptionLabel(option: SelectOption, selected: boolean): VNodeChild {
  const label = h('span', { style: { fontWeight: selected ? 'bold' : 'normal' } }, String(option.label ?? ''));
  if (!props.multiple) {
    return label;
  }
  return h('span', { style: { display: 'flex', alignItems: 'center', gap: '8px' } }, [
    h(NCheckbox, { checked: selected, focusable: false, themeOverrides: checkboxThemeOverrides }),
    label
  ]);
}

/**
 * What the field shows for the selected value(s): naive-ui's default rendering (plain label, or a
 * closable tag in multiple mode). Needed because the field would otherwise reuse `renderOptionLabel`,
 * meant for the dropdown rows only.
 */
const renderSelectedTag: SelectRenderTag = ({ option, handleClose }) => {
  const label = String(option.label ?? '');
  if (!props.multiple) {
    return label;
  }
  return h(NTag, { closable: !option.disabled, disabled: props.disabled, onClose: handleClose }, { default: () => label });
};

/**
 * Normalised comparison key
 */
function uriKey(value: unknown): string {
  return opensilex.getShortUri(String(value));
}
//#endregion

const {
  options,
  isLoading,
  hasMoreResults,
  totalCount,
  displayedCount,
  searchText,
  search: onSearch,
  reload,
  onScroll: onDropdownScroll,
  dispose
} = useInfiniteScrollSearch<T, SelectOption, string | number>({
  pageSize: props.resultLimit ?? PAGE_SIZE,
  fetchPage: (query, pageIndex, pageSize) =>
    props.fetchPage(query, pageIndex, pageSize).then(resp => ({
      result: resp.response.result ?? [],
      total: resp.response.metadata?.pagination?.totalCount ?? 0,
      hasNext: resp.response.metadata?.pagination?.hasNextPage
    })),
  mapItem: toOption,
  getOptionKey: (option) => option.value as string | number,
  onError: (error) => opensilex.errorHandler(error)
});

//#region Computed
/** Selected URIs, spelled the way the parent model spells them, keyed by normalised URI. */
const selectedUrisByKey = computed(() => {
  const value = selectedValue.value;
  const uris = (Array.isArray(value) ? value : [value])
    .filter((uri): uri is string => typeof uri === 'string' && uri.length > 0);
  return new Map(uris.map(uri => [uriKey(uri), uri]));
});

/**
 * What the select actually renders: the search results, plus the selected elements they don't
 * cover. Deduplicated on the normalised URI. A selected option always carries the URI exactly as
 * the model spells it, since the select only shows a label for a strictly equal `value`.
 */
const displayedOptions = computed<SelectOption[]>(() => {
  const selectedByKey = selectedUrisByKey.value;
  const merged: SelectOption[] = [];
  const usedKeys = new Set<string>();

  // Search results keep their server order.
  for (const option of options.value) {
    const key = uriKey(option.value);
    if (usedKeys.has(key)) {
      continue;
    }
    usedKeys.add(key);
    const selectedUri = selectedByKey.get(key);
    merged.push(selectedUri !== undefined ? { ...option, value: selectedUri } : option);
  }

  for (const [key, selectedUri] of selectedByKey) {
    const known = knownOptions.value.get(key);
    if (!usedKeys.has(key) && known) {
      usedKeys.add(key);
      merged.push({ ...known, value: selectedUri });
    }
  }

  return merged;
});
//#endregion

//#region Computed
/** Tooltip of the details button, which toggles with the details it controls. */
const detailsButtonLabel = computed(() => props.viewHandlerDetailsVisible
  ? t('component.common.hide-details')
  : t('component.common.show-details'));
//#endregion

//#region Event handlers
/**
 * When the menu closes, n-select empties its search input without emitting `search`: the options
 * would stay filtered by the old text the next time the menu opens. Reloads them unfiltered.
 */
function onMenuShowChange(show: boolean) {
  if (!show && searchText.value !== '') {
    onSearch('');
  }
}

/**
 * Emits the selected option(s) rather than the bare value: callers generally need the label, as the
 * treeselect's `select` event used to provide.
 */
function onSelectionChange(value: string | string[] | null) {
  // `undefined` rather than `null` when cleared: callers treat `undefined` as "no filter", and count any
  // other value as an active one
  selectedValue.value = value ?? undefined;
  const optionFor = (uri: string | number) =>
    displayedOptions.value.find(option => uriKey(option.value) === uriKey(uri));

  // Remember the label now: the search results it comes from will be replaced by the next search.
  const values = Array.isArray(value) ? value : value !== null && value !== undefined ? [value] : [];
  for (const uri of values) {
    const option = optionFor(uri);
    if (option) {
      knownOptions.value.set(uriKey(uri), option);
    }
  }

  if (Array.isArray(value)) {
    emit('selectionChange', value.map(optionFor).filter(option => option !== undefined));
    return;
  }

  emit('selectionChange', value !== null && value !== undefined ? optionFor(value) : undefined);
}
//#endregion

//#region Watchers
/**
 * Resolves labels for values that are selected but missing from the loaded options. Watched rather
 * than done once on mount, because an update form often receives its value *after* this component
 * has mounted.
 */
watch(
  selectedUrisByKey,
  async (selectedByKey) => {
    if (!props.itemLoadingMethod) {
      return;
    }

    const urisToLoad: string[] = [];
    for (const [key, uri] of selectedByKey) {
      if (knownOptions.value.has(key)) {
        continue;
      }
      // Already in the search results: remember it, those results will be replaced by the next search.
      const searchOption = options.value.find(option => uriKey(option.value) === key);
      if (searchOption) {
        knownOptions.value.set(key, searchOption);
      } else {
        urisToLoad.push(uri);
      }
    }

    // Nothing missing: no request at all. Without this the selector would call the API on every
    // selection change.
    if (urisToLoad.length === 0) {
      return;
    }

    const currentRequestId = ++resolveRequestId;

    try {
      const loadedDtos = await props.itemLoadingMethod(urisToLoad) ?? [];

      if (currentRequestId !== resolveRequestId) {
        return;
      }

      for (const dto of loadedDtos) {
        knownOptions.value.set(uriKey(dto.uri), toOption(dto as unknown as T));
      }
    } catch (error) {
      opensilex.errorHandler(error);
    }
  },
  { immediate: true }
);
//#endregion

//#region Hooks
onMounted(() => {
  reload()
})

onBeforeUnmount(() => {
  dispose()
})
//#endregion

/** `refresh` re-runs the search from page 0, for callers that must reload on an external change. */
defineExpose({ refresh: reload });
</script>

<style scoped lang="scss">
.infinite-scroll-selector-footer {
  text-align: center;
}

.select-button-container {
  display: flex;
  align-items: center;
  width: 100%;
  gap: 0;
  flex-wrap: nowrap;
}

.select-main {
  flex: 1 1 auto;
  min-width: 0;
}

.select-side-button {
  flex: 0 0 auto;
  display: flex;
  align-items: center;
  margin-left: 8px;
}

.select-side-button > * + * {
  margin-left: 4px;
}

.greenThemeColor {
  color: #fff;
}

/* The selection component takes all the available width */
:deep(.n-base-selection) {
  width: 100%;
}
</style>
