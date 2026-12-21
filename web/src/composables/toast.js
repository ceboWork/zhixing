import { reactive } from 'vue'

export const toast = reactive({ text: '' })

let timer = null

export function say(text, ms = 1800) {
  toast.text = String(text || '')
  clearTimeout(timer)
  timer = setTimeout(() => {
    toast.text = ''
  }, ms)
}

export function fail(e) {
  say(e?.message || '操作失败')
}
