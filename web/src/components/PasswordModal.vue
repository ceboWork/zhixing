<script setup>
import { ref } from 'vue'
import { useAuthStore } from '../stores/auth'
import { say, fail } from '../composables/toast'

defineProps({
  title: { type: String, default: '修改密码' }
})
const emit = defineEmits(['close'])

const auth = useAuthStore()
const oldPassword = ref('')
const newPassword = ref('')
const confirm = ref('')
const busy = ref(false)

async function submit() {
  if (newPassword.value.length < 6) return say('新密码至少 6 位')
  if (newPassword.value !== confirm.value) return say('两次输入的新密码不一致')
  busy.value = true
  try {
    await auth.changePassword(oldPassword.value, newPassword.value)
    say('密码已更新')
    emit('close')
  } catch (e) {
    fail(e)
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <div class="sheet-mask" @click.self="emit('close')">
    <div class="sheet">
      <button class="x" @click="emit('close')">✕</button>
      <h4>{{ title }}</h4>
      <p class="muted" style="margin:0 0 14px">原密码用于验证身份；新密码至少 6 位。</p>
      <div class="field">
        <label>原密码</label>
        <input v-model="oldPassword" type="password" autocomplete="current-password">
      </div>
      <div class="field">
        <label>新密码</label>
        <input v-model="newPassword" type="password" autocomplete="new-password">
      </div>
      <div class="field">
        <label>确认新密码</label>
        <input v-model="confirm" type="password" autocomplete="new-password">
      </div>
      <button class="btn" :disabled="busy" @click="submit">保存</button>
    </div>
  </div>
</template>
