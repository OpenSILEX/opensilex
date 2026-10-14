<template>
  <div class="flex justify-between items-center">
    <h4>
      <slot name="icon">
        <OVLIcon :icon="icon" class="icon-title" v-if="icon" />
      </slot>
      {{ title }}
    </h4>
    <HelpButton
      v-if="tutorial"
      label="component.tutorial.name"
      class="modalFormTutorial"
      @click="onHelp"
      :small="true"
    />
  </div>
</template>

<script setup lang="ts">
import HelpButton from "@/components/common/buttons/HelpButton.vue";
import OVLIcon from "opensilex-vue-library/components/common/OVLIcon.vue";


const props = withDefaults(
    defineProps<{
      title: string,
      icon?: string,
      tutorial?: boolean,
      startTutorial?: Function
    }>(),
    {
      tutorial: false
    }
)



function onHelp() {
  props.startTutorial?.()
}
</script>

<style scoped lang="scss">
.modalFormTutorial {
  position: absolute;
  top: 19px;
  right: 50px;
}
</style>
