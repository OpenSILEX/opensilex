<template>
  <div class="card-vertical-group">
      <div class="card">
        <div v-if="showTitle" class="card-header">
          <h3 class="mr-3">
            <OVLIcon class="search-icon" icon="ik#ik-search"/>
            {{ $t(label) }}
          </h3>
        </div>
        <div class="card-body">
          <div class="container-full">
            <div class="row">
              <slot name="filters"></slot>
            </div>
          </div>
        </div>
        <div class="card" v-if="showAdvancedSearch">
          <div
            class="card-header sub-header advanceSearchBlock"
            v-on:click="toggleAdvancedSearch($event)"
          >
            <!-- <i v-if="!advancedSearchOpen" class="ik minimize-card ik-plus"></i>
          <i v-if="advancedSearchOpen" class="ik minimize-card ik-minus"></i>
          <span>&nbsp;</span> -->
            <h3 class="mr-3">
              {{ $t(advancedSearchLabel) }}
            </h3>
            <div class="card-header-right">
              <div class="card-option">
                <li>
                  <i
                    v-if="!advancedSearchOpen"
                    class="ik minimize-card ik-plus"
                  ></i>
                  <i
                    v-if="advancedSearchOpen"
                    class="ik minimize-card ik-minus"
                  ></i>
                </li>
              </div>
            </div>
          </div>
          <div
            class="card-body advancedSearch row"
            style="background-color: transparent"
            v-bind:class="{ open: advancedSearchOpen }"
          >
            <slot name="advancedSearch"></slot>
          </div>
        </div>
      </div>
      <div
        class="container-fluid button-group"
        v-if="withButton"
        v-bind:class="{ withAdvancedSearch: showAdvancedSearch }"
      >
        <div class="row">
          <div class="col-md-12 text-right">
            <slot name="clear">
              <OVLButton
                :label="$t('component.common.search.clear-button')"
                icon="ik#ik-x"
                @click="emit('clear', $event)"
                variant="light"
                class="mr-3"
                :small="false"
              ></OVLButton>
            </slot>
            <slot name="search">
              <OVLButton
                :label="$t(searchButtonLabel)"
                @click="validateAndSearch($event)"
                icon="ik#ik-search"
                class="greenThemeColor createButton"
                :small="false"
              ></OVLButton>
            </slot>
          </div>
        </div>
      </div>
  </div>
</template>

<script setup lang="ts">

import {ref} from "vue";
import OVLButton from "opensilex-vue-library/components/common/OVLButton.vue";
import OVLIcon from "opensilex-vue-library/components/common/OVLIcon.vue";

const props = withDefaults(defineProps<{
  label: string;
  searchButtonLabel: string;
  withButton: boolean;
  withIcon: boolean;
  showTitle: boolean;
  showAdvancedSearch: boolean;
  advancedSearchLabel: string;
  }>(),{
  label: "component.common.search.label",
  searchButtonLabel: "component.common.advanced-search-title",
  withButton: true,
  withIcon: false,
  showTitle: true,
});

const advancedSearchOpen = ref(false)

const emit = defineEmits<{
  toggleAdvancedSearch: [event: Event];
  search: [event: Event];
}>()

  function toggleAdvancedSearch($event) {
    advancedSearchOpen.value = !advancedSearchOpen.value
    emit("toggleAdvancedSearch",$event);
  }

  function validateAndSearch($event) {
    validatorRef.validate().then((isValid) => {
      if (isValid) {
        this.emit("search", $event);
      }
    });
  }

</script>


<style scoped lang="scss">
.button-group {
  padding-bottom: 15px;
}

.card-body {
  padding-bottom: 0 !important;
}

.advancedSearch {
  padding-top: 15px;
}

.sub-header:hover {
  cursor: pointer;
  background-color: #eeeeee;
}

.button-group.withAdvancedSearch {
  padding-top: 0;
}

.advanceSearchBlock {
  padding-top: 5px !important;
  padding-bottom: 5px !important;
}
</style>


