<script setup lang="ts">
defineProps<{name:string;size?:number}>()
const paths:Record<string,string>={
 zoom:'M4 9V4h5m6 0h5v5m0 6v5h-5m-6 0H4v-5',
 edit:'M3 21l4-1L21 6l-3-3L4 17zM14 7l3 3',
 trash:'M3 6h18M9 6V3h6v3M5 6l1 14q0 1 1 1h10q1 0 1-1l1-14M10 10v7M14 10v7',
 cards:'M3 3h7v7H3zM14 3h7v7h-7zM3 14h7v7H3zM14 14h7v7h-7z',
 rows:'M4 5h2M10 5h10M4 12h2M10 12h10M4 19h2M10 19h10',
 overview:'M3 3h7v8H3z M14 3h7v5h-7z M3 15h7v6H3z M14 12h7v9h-7z',
 analysis:'M9 3H5a2 2 0 0 0-2 2v4m12-6h4q2 0 2 2v4M3 15v4q0 2 2 2h4M8 11a4 4 0 1 0 8 0 4 4 0 1 0-8 0m7 3 6 6',
 design:'m3 17 13-13a3 3 0 0 1 4 4L7 21H3z M14 6l4 4M3 3h6M3 3v6M15 21h6v-6',
 sampling:'M8 5H5q-2 0-2 2v13q0 1 2 1h14q2 0 2-2V7q0-2-2-2h-3M9 3h6v4H9z M8 14l3 3 5-6',
 listing:'M3 4h18v16H3zM3 9h18M10 9v11',
 handover:'m3 7 9-5 9 5v10l-9 5-9-5zM3 7l9 5 9-5m-9 5v10M7 5l9 5',
 history:'M3 4v6h6M3 10a9 9 0 1 1 2 8m7-11v6l4 2',
 codex:'M10 4c1 6 2 7 8 8-6 1-7 2-8 8-1-6-2-7-8-8 6-1 7-2 8-8ZM19 2v5m-2.5-2.5h5M19 17v5m-2.5-2.5h5',
 issue:'M21 11a9 9 0 0 1-9 9 10 10 0 0 1-4-1l-5 2 1-6a9 9 0 1 1 17-4M9 9a3 3 0 1 1 4 3l-1 1v1m0 2h.01',
 back:'M20 12H4m7 7-7-7 7-7',next:'m9 6 6 6-6 6',link:'M6 18 18 6M6 6h12v12',plus:'M12 5v14M5 12h14',
 send:'M3 10 21 3l-7 18-3-8zM11 13 21 3',layers:'m12 3 10 5-10 5L2 8zM2 12l10 5 10-5M2 16l10 5 10-5',
 ruler:'M2 16 16 2l6 6L8 22zM13 5l3 3m-6 0 2 2m-5 1 3 3m-6 0 2 2'
}
</script>
<template>
  <svg
    :width="size||16"
    :height="size||16"
    viewBox="0 0 24 24"
    fill="none"
    stroke="currentColor"
    stroke-width="1.8"
    stroke-linecap="round"
    stroke-linejoin="round"
    aria-hidden="true"
  ><path :d="paths[name]" /></svg>
</template>
