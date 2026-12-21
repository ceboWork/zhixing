<script setup>
import { onMounted, ref } from 'vue'
import { http, qs } from '../../api/http'
import { say, fail } from '../../composables/toast'
import Sheet from '../../components/Sheet.vue'

const groups = ref([])
const cards = ref([])
const groupId = ref('')
const filters = ref({ status: '', kw: '' })

const groupForm = ref(null)
const cardForm = ref(null)
const importing = ref(false)
const importText = ref('')
const importDryRun = ref(true)
const importResult = ref(null)

const BLANK_CARD = { id: null, kind: 'card', groupId: null, front: '', back: '', tags: '' }
const BLANK_GROUP = { id: null, direction: 'Java', name: '', description: '' }

const KIND_OPTIONS = [
  { value: 'question', label: '题库（面试题）' },
  { value: 'scenario', label: '场景题' },
  { value: 'card', label: '知识库（记忆卡）' },
  { value: 'projectCard', label: '项目卡' }
]
const KIND_LABEL = { question: '题库', scenario: '场景题', card: '知识库', projectCard: '项目卡' }
const isQuestionKind = (k) => k === 'question' || k === 'scenario'

async function loadGroups() {
  groups.value = await http.get('/api/admin/groups?type=0')
  if (!groupId.value && groups.value.length) groupId.value = groups.value[0].id
}

async function loadCards() {
  cards.value = await http.get(`/api/admin/cards${qs({
    groupId: groupId.value || undefined,
    status: filters.value.status,
    kw: filters.value.kw,
    type: 0
  })}`)
}

async function load() {
  try {
    await loadGroups()
    await loadCards()
  } catch (e) {
    fail(e)
  }
}

onMounted(load)

function saveGroup() {
  const form = groupForm.value
  const payload = { direction: form.direction, name: form.name, description: form.description }
  http[form.id ? 'put' : 'post'](form.id ? `/api/admin/groups/${form.id}` : '/api/admin/groups', payload)
    .then(async () => {
      groupForm.value = null
      await load()
      say('卡组已保存')
    })
    .catch(fail)
}

async function toggleGroup(group) {
  try {
    await http.put(`/api/admin/groups/${group.id}/status`, { status: group.status === 1 ? 0 : 1 })
    await load()
  } catch (e) {
    fail(e)
  }
}

async function removeGroup(group) {
  if (!confirm(`删除卡组「${group.name}」？`)) return
  try {
    await http.del(`/api/admin/groups/${group.id}`)
    if (groupId.value === group.id) groupId.value = ''
    await load()
  } catch (e) {
    fail(e)
  }
}

async function saveCard() {
  const form = cardForm.value
  const payload = {
    groupId: form.groupId || groupId.value,
    cardType: form.kind === 'projectCard' ? 1 : 0,
    front: form.front,
    back: form.back,
    projBackground: form.projBackground || '',
    projDuty: form.projDuty || '',
    projSolution: form.projSolution || '',
    projTradeoff: form.projTradeoff || '',
    projResult: form.projResult || '',
    tags: form.tags
  }
  try {
    if (isQuestionKind(form.kind)) {
      await http.post('/api/admin/content/convert', {
        sourceKind: 'card', sourceId: form.id, targetKind: form.kind, card: payload
      })
      cardForm.value = null
      await load()
      say(`已转为${KIND_LABEL[form.kind]}，可到对应页面继续编辑`)
      return
    }
    if (form.id) await http.put(`/api/admin/cards/${form.id}`, payload)
    else await http.post('/api/admin/cards', payload)
    cardForm.value = null
    await load()
    say(form.kind === 'projectCard' ? '已保存，已移至「项目卡」页' : '卡片已保存')
  } catch (e) {
    fail(e)
  }
}

async function toggleCard(card) {
  try {
    await http.put(`/api/admin/cards/${card.id}/status`, { status: card.status === 1 ? 0 : 1 })
    await load()
  } catch (e) {
    fail(e)
  }
}

async function removeCard(card) {
  if (!confirm('删除这张知识卡？')) return
  try {
    await http.del(`/api/admin/cards/${card.id}`)
    await load()
  } catch (e) {
    fail(e)
  }
}

async function runImport() {
  let items
  try {
    const parsed = JSON.parse(importText.value)
    items = Array.isArray(parsed) ? parsed : parsed.items
  } catch (e) {
    return say('JSON 解析失败，请检查格式')
  }
  try {
    importResult.value = await http.post('/api/admin/cards/import', {
      groupId: groupId.value,
      cardType: 0,
      dryRun: importDryRun.value,
      items
    })
    if (!importDryRun.value) await load()
  } catch (e) {
    fail(e)
  }
}

const currentGroup = () => groups.value.find((g) => g.id === Number(groupId.value))
</script>

<template>
  <div>
    <div class="head">
      <div>
        <h3>知识库</h3>
        <p>卡组与记忆卡，用户端按此抽取每日背诵任务；项目卡在「项目卡」页维护</p>
      </div>
      <div class="btn-row">
        <button class="btn sm line" @click="groupForm = { ...BLANK_GROUP }">新建卡组</button>
        <button class="btn sm line" @click="importing = true; importResult = null">批量导入</button>
        <button class="btn sm" @click="cardForm = { ...BLANK_CARD, groupId: Number(groupId) }">新建卡片</button>
      </div>
    </div>

    <div class="card">
      <div class="card-t">卡组</div>
      <div v-for="group in groups" :key="group.id" class="row" :class="{ picked: String(group.id) === String(groupId) }">
        <button class="linkbtn" @click="groupId = group.id; loadCards()">●</button>
        <span class="grow" @click="groupId = group.id; loadCards()">
          {{ group.name }}
          <span class="pill" :class="group.status === 1 ? '' : 'g'" style="margin-left:6px">{{ group.status === 1 ? '启用' : '停用' }}</span>
        </span>
        <span class="muted">{{ group.direction }} · {{ group.cardCount }} 张</span>
        <button class="linkbtn" @click="groupForm = { ...group }">编辑</button>
        <button class="linkbtn" @click="toggleGroup(group)">{{ group.status === 1 ? '停用' : '启用' }}</button>
        <button class="linkbtn del" @click="removeGroup(group)">删除</button>
      </div>
      <div v-if="!groups.length" class="empty">还没有卡组</div>
    </div>

    <div class="card">
      <div class="filters" style="margin-bottom:0">
        <select v-model="filters.status" @change="loadCards">
          <option value="">全部状态</option>
          <option value="1">启用</option>
          <option value="0">停用</option>
        </select>
        <input v-model="filters.kw" placeholder="搜索卡片正面或标签" @keyup.enter="loadCards">
        <button class="btn sm" @click="loadCards">查询</button>
        <span class="muted">当前卡组：{{ currentGroup()?.name || '全部' }} · {{ cards.length }} 张</span>
      </div>
    </div>

    <div class="table-wrap">
      <table>
        <thead>
          <tr>
            <th>ID</th>
            <th>正面</th>
            <th>背面</th>
            <th>标签</th>
            <th>状态</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="card in cards" :key="card.id">
            <td>{{ card.id }}</td>
            <td class="wrap">{{ card.front }}</td>
            <td class="wrap">{{ card.back }}</td>
            <td>{{ card.tags }}</td>
            <td><span class="pill" :class="card.status === 1 ? '' : 'g'">{{ card.status === 1 ? '启用' : '停用' }}</span></td>
            <td>
              <button class="linkbtn" @click="cardForm = { ...card, kind: 'card' }">编辑</button>
              <button class="linkbtn" @click="toggleCard(card)">{{ card.status === 1 ? '停用' : '启用' }}</button>
              <button class="linkbtn del" @click="removeCard(card)">删除</button>
            </td>
          </tr>
        </tbody>
      </table>
      <div v-if="!cards.length" class="empty">该卡组暂无卡片</div>
    </div>

    <Sheet v-if="groupForm" :title="groupForm.id ? '编辑卡组' : '新建卡组'" @close="groupForm = null">
      <div class="grid2">
        <div class="field">
          <label>方向</label>
          <select v-model="groupForm.direction">
            <option value="Java">Java</option>
            <option value="AI产品">AI 产品</option>
          </select>
        </div>
        <div class="field">
          <label>名称</label>
          <input v-model="groupForm.name" placeholder="如：Java · 并发">
        </div>
      </div>
      <div class="field">
        <label>说明</label>
        <input v-model="groupForm.description">
      </div>
      <button class="btn" @click="saveGroup">保存</button>
    </Sheet>

    <Sheet v-if="cardForm" :title="cardForm.id ? '编辑知识卡' : '新建知识卡'" @close="cardForm = null">
      <div v-if="cardForm.id" class="field">
        <label>大类</label>
        <select v-model="cardForm.kind">
          <option v-for="k in KIND_OPTIONS" :key="k.value" :value="k.value">{{ k.label }}</option>
        </select>
        <p v-if="isQuestionKind(cardForm.kind)" class="muted" style="margin:6px 0 0">
          保存后转为题目：正面→题干，背面→答案，卡组名→分类
        </p>
      </div>
      <div class="field">
        <label>所属卡组</label>
        <select v-model="cardForm.groupId">
          <option v-for="group in groups" :key="group.id" :value="group.id">{{ group.name }}</option>
        </select>
      </div>
      <div class="field">
        <label>正面（问题）</label>
        <textarea v-model="cardForm.front" style="min-height:64px"></textarea>
      </div>
      <div class="field">
        <label>背面（答案）</label>
        <textarea v-model="cardForm.back" style="min-height:120px"></textarea>
      </div>
      <div class="field">
        <label>标签（逗号分隔）</label>
        <input v-model="cardForm.tags" placeholder="高频, 原理">
      </div>
      <button class="btn" @click="saveCard">保存</button>
    </Sheet>

    <Sheet
      v-if="importing"
      title="批量导入知识卡"
      :subtitle="`导入到当前卡组：${currentGroup()?.name || '请先在上方选择卡组'}`"
      @close="importing = false"
    >
      <div class="field">
        <textarea v-model="importText" style="min-height:170px" placeholder='[{"front":"…","back":"…","tags":"高频"}]'></textarea>
      </div>
      <label class="row" style="border:0">
        <input v-model="importDryRun" type="checkbox" style="width:auto">
        <span>仅预检（不写入数据库）</span>
      </label>
      <button class="btn" @click="runImport">{{ importDryRun ? '开始预检' : '确认导入' }}</button>
      <div v-if="importResult" class="card" style="margin-top:14px;box-shadow:none;border:1px solid var(--line)">
        <div class="card-t">
          结果
          <small>共 {{ importResult.total }} 条 · 成功 {{ importResult.success }} · 失败 {{ importResult.fail }}</small>
        </div>
        <div v-for="item in importResult.fails" :key="item.row" class="muted">第 {{ item.row }} 行：{{ item.reason }}</div>
      </div>
    </Sheet>
  </div>
</template>

<style scoped>
.grow {
  flex: 1;
}

.picked {
  background: var(--brand-l);
  border-radius: 10px;
}
</style>
