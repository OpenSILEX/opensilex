<template>
  <div v-html="renderedMarkdown" class="markdown-content" />
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useStore } from 'vuex'
import { marked } from 'marked'
import GroupVariablesHelpFR from './doc/GroupVariablesHelpFR.md?raw'
import GroupVariablesHelpEN from './doc/GroupVariablesHelpEN.md?raw'

const store = useStore()
const lang = computed(() => store.state.lang)

const renderedMarkdown = computed(() =>
  marked.parse(lang.value === 'fr' ? GroupVariablesHelpFR : GroupVariablesHelpEN)
)
</script>

<style scoped lang="scss">
.markdown-content :deep(*) {
  max-width: 100%;
}
</style>
