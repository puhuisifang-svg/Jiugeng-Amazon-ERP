<script setup lang="ts">
defineProps<{name:string}>()
const paths:Record<string,string>={
 campaign:'M3 9v6h4l12 5V4L7 9H3zM7 9v6l2 6h4l-2-5M22 10v4',
 gallery:'M4 3h16a1 1 0 0 1 1 1v16a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1Zm-1 14 5-5 4 4 3-3 6 6M15 7a2 2 0 1 0 .01 4A2 2 0 0 0 15 7Z',
 docs:'M4 21 12 3l8 18M3 13q9 6 18 0M12 2v4',
 log:'M3 12a9 9 0 1 0 2-6L3 9m0-5v5h5m4-2v5l3 2',
 amz:'M3 7h18l-1 14H4ZM8 10V7a4 4 0 1 1 8 0v3',
 plus:'M5 12h14M12 5v14',
 order:'M7 19V4l-4 4m4-4 4 4m6-3v15l-4-4m4 4 4-4',
 expand:'M8 3H3v5m13-5h5v5M3 16v5h5m8 0h5v-5',
 layers:'m2 7 10-5 10 5-10 5zM2 12l10 5 10-5M2 17l10 5 10-5',
 download:'M12 3v12m-5-5 5 5 5-5M4 15v6h16v-6',
 file:'M5 3h10l4 4v14H5ZM14 3v6h5M9 13h6M9 17h4',
 folder:'M3 5h7l2 2h9v13H3ZM3 11h18',
 list:'M8 5h13M8 12h13M8 19h13M3 5h.5M3 12h.5M3 19h.5',
 title:'M4 8V4h16v4M12 4v16m-4 0h8',
 keywords:'M10 3a7 7 0 1 0 .01 14A7 7 0 0 0 10 3Zm5 12 6 6',
 video:'M3 5h12v14H3zM15 10l6-4v12l-6-4',
 aplus:'M4 6h16v13H4zM4 11h16M11 11v8',
 check:'m4 12 5 5L20 6',
}
</script>
<template>
  <svg
    width="16"
    height="16"
    viewBox="0 0 24 24"
    fill="none"
    stroke="currentColor"
    stroke-width="1.75"
    stroke-linecap="round"
    stroke-linejoin="round"
    aria-hidden="true"
  ><path :d="paths[name]||paths.file" /></svg>
</template>
