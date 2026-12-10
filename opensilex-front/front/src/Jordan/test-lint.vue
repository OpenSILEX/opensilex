<template>
  <div class="container-fluid row btn col-6">
    <button class="form-control">Test</button>
  </div>
  <n-button
    :ghost="true"
  >
    Bouton
  </n-button>
</template>

<script setup lang="ts">
  import { ref } from "vue"
  import Foo from "../autre/Foo.vue"
  import { NButton } from "naive-ui"

  const number = 1
  const element = ref(null)
  const value: any = ref()
  const user = "Jordan"
  console.log("debug")
  console.error(user)
</script>
