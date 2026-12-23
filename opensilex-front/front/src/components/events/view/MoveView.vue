<template>
  <div v-if="event" class="card-body">
    <br>

    <p class="h5">
      {{ t('component.experiment.moveView.location') }}
    </p>
    <hr>

    <UriListView
      label="component.experiment.moveView.from"
      :list="getLinks([event.location?.from])"
    />

    <UriListView
      label="component.experiment.moveView.to"
      :list="getLinks([event.location?.to])"
    />

    <div v-if="hasPosition">
      <br>

      <p class="h5">
        {{ t('component.experiment.moveView.positionTitle') }}
      </p>
      <hr>

      <PositionView
        :positionObject="positionObjectFromLocation"
        :targets="getLinks(event.targets)"
      />
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useI18n } from 'vue-i18n'

import type { MoveDetailsDTO } from 'opensilex-core/index'
import type { PositionFormObject } from '../../positions/view/PositionView.vue'
import UriListView, { type UriLinkDescription } from "@/components/common/views/UriListView.vue";
import PositionView from "@/components/positions/list/view/PositionView.vue";

const props = withDefaults(defineProps<{
  event?: MoveDetailsDTO
  /** Links of the targets and of the locations of the move, by URI. See useUriLinks */
  uriLinks?: Map<string, UriLinkDescription>
}>(), {
  event: undefined,
  uriLinks: () => new Map()
})

const { t } = useI18n()

/**
 * Returns the links of the given URIs, without the ones that are not loaded yet.
 */
function getLinks(uris: string[] = []): UriLinkDescription[] {
  return uris.map((uri) => props.uriLinks.get(uri)).filter((link) => link !== undefined)
}

const hasPosition = computed(() => {
  const location = props.event?.location

  if (!location) {
    return false
  }
  //   n'affiche le bloc Position que si location est vide
  return Boolean(
    location.geojson ||
    location.x ||
    location.y ||
    location.z ||
    location.text
  )
})

const positionObjectFromLocation = computed<PositionFormObject>(() => {
  const location = props.event?.location ?? {}

  return {
    point: location.geojson,
    x: location.x,
    y: location.y,
    z: location.z,
    text: location.text
  }
})
</script>