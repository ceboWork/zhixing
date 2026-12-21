<script setup>
defineProps({
  title: { type: String, default: '' },
  subtitle: { type: String, default: '' }
})
const emit = defineEmits(['close'])
</script>

<template>
  <div class="sheet-mask" @click.self="emit('close')">
    <div class="sheet">
      <button class="x" @click="emit('close')">✕</button>
      <h4>{{ title }}</h4>
      <p v-if="subtitle" class="muted" style="margin:0 0 12px">{{ subtitle }}</p>
      <div style="margin-top:10px">
        <slot />
      </div>
    </div>
  </div>
</template>
