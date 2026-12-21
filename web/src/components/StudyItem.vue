<script setup>
import { computed, ref, watch } from 'vue'
import { http } from '../api/http'
import { say, fail } from '../composables/toast'

const props = defineProps({
  row: { type: Object, required: true },
  /** card | question */
  type: { type: String, required: true }
})
const emit = defineEmits(['revealed'])

const revealed = ref(false)
const flipped = ref(false)
const editing = ref(false)
const draft = ref({})

const rowKey = computed(() => (props.type === 'card' ? props.row.cardId : props.row.questionId))
watch(rowKey, () => {
  revealed.value = false
  flipped.value = false
  editing.value = false
})

const isProjectCard = computed(() => props.type === 'card' && props.row.cardType === 1)
const isScenario = computed(() => props.type === 'question' && props.row.qType === 1)

const SEGMENTS = [
  { key: 'projBackground', label: '背景' },
  { key: 'projDuty', label: '我的职责' },
  { key: 'projSolution', label: '方案' },
  { key: 'projTradeoff', label: '难点与取舍' },
  { key: 'projResult', label: '结果' }
]

const segments = computed(() => SEGMENTS
  .map((s) => ({ label: s.label, text: props.row[s.key] }))
  .filter((s) => s.text))

const tags = computed(() => (props.row.tags || '').split(',').filter(Boolean))

function lines(text) {
  if (!text) return []
  return text.split('\n').map((l) => l.trim()).filter(Boolean)
}

function reveal() {
  revealed.value = true
  flipped.value = true
  emit('revealed')
}

function flip() {
  if (!revealed.value) reveal()
  else flipped.value = !flipped.value
}

function startEdit() {
  if (props.type === 'card') {
    draft.value = isProjectCard.value
      ? Object.fromEntries(SEGMENTS.map((s) => [s.key, props.row[s.key] || '']))
      : { back: props.row.back || '' }
  } else {
    draft.value = { answer: props.row.answer || '' }
  }
  editing.value = true
}

async function saveFix() {
  let payload
  if (props.type === 'card') {
    payload = isProjectCard.value
      ? { cardId: props.row.cardId, ...draft.value }
      : { cardId: props.row.cardId, back: draft.value.back }
    if (!isProjectCard.value && !payload.back.trim()) return say('答案不能为空')
  } else {
    payload = { questionId: props.row.questionId, answer: draft.value.answer }
    if (!payload.answer.trim()) return say('答案不能为空')
  }
  try {
    await http.post('/api/study/answer/fix', payload)
    Object.assign(props.row, payload)
    editing.value = false
    say('答案已更新')
  } catch (e) {
    fail(e)
  }
}
</script>

<template>
  <!-- 记忆卡：翻面 -->
  <template v-if="type === 'card' && !isProjectCard">
    <div v-if="!editing" class="flip" @click="flip">
      <div class="flip-inner" :class="{ on: flipped }">
        <div class="flip-face front">
          <h5>正面 · 问题</h5>
          <p>{{ row.front }}</p>
          <span class="muted">{{ flipped ? '' : '点击卡片看答案' }}</span>
        </div>
        <div class="flip-face back">
          <h5>背面 · 答案</h5>
          <p>{{ row.back }}</p>
        </div>
      </div>
    </div>
    <template v-else>
      <div class="card inner">
        <div class="card-t">正面 · 问题</div>
        <p class="stem">{{ row.front }}</p>
      </div>
      <div class="field">
        <label>背面（答案）</label>
        <textarea v-model="draft.back" style="min-height:160px"></textarea>
      </div>
    </template>
    <div v-if="tags.length && !editing" style="margin-bottom:10px">
      <span v-for="tag in tags" :key="tag" class="pill g" style="margin-right:6px">{{ tag }}</span>
    </div>
  </template>

  <!-- 项目卡：场景钩子 → 五段结构 -->
  <template v-else-if="type === 'card'">
    <div class="card inner">
      <div class="card-t">场景钩子</div>
      <p class="stem">{{ row.front }}</p>
    </div>
    <button v-if="!revealed && !editing" class="btn ghost" @click="reveal">显示答案</button>
    <div v-else-if="!editing" class="seg-list">
      <div v-for="seg in segments" :key="seg.label" class="seg">
        <span class="seg-lab">{{ seg.label }}</span>
        <p>{{ seg.text }}</p>
      </div>
    </div>
    <template v-else>
      <div v-for="s in SEGMENTS" :key="s.key" class="field">
        <label>{{ s.label }}</label>
        <textarea v-model="draft[s.key]" style="min-height:64px"></textarea>
      </div>
    </template>
    <div v-if="tags.length && !editing" style="margin:10px 0">
      <span v-for="tag in tags" :key="tag" class="pill g" style="margin-right:6px">{{ tag }}</span>
    </div>
  </template>

  <!-- 面试题 / 场景题：先题干，回忆后展开答案 -->
  <template v-else>
    <div class="card inner">
      <div class="card-t">
        题干
        <span class="pill" :class="row.direction === 'Java' ? '' : 'o'">{{ row.direction }} · {{ row.difficulty }}</span>
      </div>
      <p class="stem">{{ row.title }}</p>
    </div>
    <button v-if="!revealed && !editing" class="btn ghost" @click="reveal">显示答案</button>
    <template v-else-if="!editing">
      <div class="card answer">
        <div class="card-t">{{ isScenario ? '要点清单' : '参考答案' }}</div>
        <p>{{ row.answer }}</p>
      </div>
      <template v-if="isScenario">
        <div v-if="lines(row.followups).length" class="card inner">
          <div class="card-t">常见追问</div>
          <ul class="blist"><li v-for="l in lines(row.followups)" :key="l">{{ l }}</li></ul>
        </div>
        <div v-if="lines(row.pitfalls).length" class="card inner">
          <div class="card-t">踩坑点</div>
          <ul class="blist"><li v-for="l in lines(row.pitfalls)" :key="l">{{ l }}</li></ul>
        </div>
      </template>
    </template>
    <div v-else class="field">
      <label>{{ isScenario ? '要点清单（每行一条）' : '参考答案' }}</label>
      <textarea v-model="draft.answer" style="min-height:180px"></textarea>
    </div>
  </template>

  <!-- 修改答案：看过答案后可纠正，直接覆盖保存 -->
  <div v-if="editing" class="btn-row" style="margin-top:10px">
    <button class="btn ghost" @click="editing = false">取消</button>
    <button class="btn" @click="saveFix">保存修改</button>
  </div>
  <div v-else-if="revealed" class="fix-bar">
    <button class="linkbtn" @click="startEdit">答案有误？点我修改</button>
  </div>
</template>

<style scoped>
.card.inner {
  box-shadow: none;
  border: 1px solid var(--line);
}

.stem {
  font-size: 16px;
  margin: 0;
  white-space: pre-wrap;
}

.card.answer {
  background: var(--brand-l);
  box-shadow: none;
}

.card.answer p {
  font-size: 14px;
  margin: 0;
  color: var(--brand-d);
  white-space: pre-wrap;
}

.seg-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
  margin-bottom: 12px;
}

.seg {
  border: 1px solid var(--line);
  border-radius: 12px;
  padding: 10px 12px;
  background: #fff;
}

.seg-lab {
  display: inline-block;
  font-size: 12px;
  font-weight: 600;
  color: var(--brand-d);
  background: var(--brand-l);
  border-radius: 6px;
  padding: 2px 8px;
  margin-bottom: 6px;
}

.seg p {
  margin: 0;
  font-size: 14px;
  line-height: 1.6;
  white-space: pre-wrap;
}

.blist {
  margin: 0;
  padding-left: 18px;
  font-size: 14px;
  line-height: 1.7;
  color: var(--ink1);
}

.fix-bar {
  text-align: right;
  margin-top: 6px;
}
</style>
