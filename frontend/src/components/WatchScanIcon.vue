<script setup lang="ts">
const shapes = {
  ai: 'M10 4Q11 13 19 13Q11 14 10 22Q9 14 1 13Q9 12 10 4ZM19 1v6M16 4h6M20 17v4M18 19h4',
  back:'M20 12H4m7-7-7 7 7 7', next:'m9 5 7 7-7 7', prev:'m15 5-7 7 7 7',
  search:'M17 10a7 7 0 1 1-14 0 7 7 0 1 1 14 0Zm-2 5 6 6',
  filter:'M3 6h5m4 0h9M3 18h10m4 0h4M8 3v6h4V3ZM13 15v6h4v-6Z',
  stack:'m2 7 10-5 10 5-10 5zM2 12l10 5 10-5M2 17l10 5 10-5',
  shop:'M4 11v10h16V11M2 9l3-6h14l3 6q-2 5-5 1-3 4-5 0-3 4-5 0-3 4-5-1ZM9 21v-6h6v6',
  watch:'M12 3a9 9 0 1 0 9 9M12 7a5 5 0 1 0 5 5m-5 0 9-9m-3 0h3v3',
  plus:'M4 12h16M12 4v16', close:'m5 5 14 14M5 19 19 5', check:'m4 12 5 5L20 6',
  star:'m12 2 3 6 7 1-5 5 1.2 7L12 18l-6.2 3L7 14 2 9l7-1Z',
  scan:'M6 4h12v16H6zM2 6v12M22 6v12',down:'m5 9 7 7 7-7',up:'m5 15 7-7 7 7',
  expand:'M14 3h7v7m0-7-7 7M3 14v7h7m-7 0 7-7',
  refresh:'M3 4v6h6m12 10v-6h-6M3 10a9 9 0 0 1 17-2M21 14a9 9 0 0 1-17 2',
  hide:'M3 3l18 18M3 9l-2 3q4 7 11 7l3-1M8 6q9-3 15 6l-3 4',
  clock:'M12 3a9 9 0 1 1 0 18 9 9 0 1 1 0-18ZM12 7v5l3 2',
}
defineProps<{name:keyof typeof shapes}>()
</script>
<template>
  <svg
    viewBox="0 0 24 24"
    width="16"
    height="16"
    fill="none"
    stroke="currentColor"
    stroke-width="1.8"
    stroke-linecap="round"
    stroke-linejoin="round"
    aria-hidden="true"
  >
    <path :d="shapes[name]" />
  </svg>
</template>
