<script setup>
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import { useAuthStore } from './stores/auth'
import { toast } from './composables/toast'

const route = useRoute()
const auth = useAuthStore()

const showTabbar = computed(
  () => route.name !== 'login' && route.name !== 'session' && !auth.isAdmin && !String(route.path).startsWith('/admin')
)

const tabs = [
  { name: 'today', path: '/today', icon: '☀️', label: '今日' },
  { name: 'study', path: '/study', icon: '📚', label: '学习' },
  { name: 'calendar', path: '/calendar', icon: '📅', label: '日历' },
  { name: 'me', path: '/me', icon: '🙂', label: '我的' }
]
</script>

<template>
  <router-view />

  <nav v-if="showTabbar" class="tabbar">
    <RouterLink v-for="tab in tabs" :key="tab.name" :to="tab.path" :class="{ on: route.name === tab.name }">
      <i>{{ tab.icon }}</i>
      <span>{{ tab.label }}</span>
    </RouterLink>
  </nav>

  <div v-if="toast.text" class="toast">{{ toast.text }}</div>
</template>
