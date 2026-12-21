<script setup>
import { onMounted, ref } from 'vue'
import { http, qs } from '../../api/http'
import { say, fail } from '../../composables/toast'
import Sheet from '../../components/Sheet.vue'

const groups = ref([])
const rows = ref([])
const groupId = ref('')
const filters = ref({ status: '', kw: '' })

const groupForm = ref(null)
const cardForm = ref(null)
const importing = ref(false)
const importText = ref('')
const importDryRun = ref(true)
const importResult = ref(null)

const BLANK = {
  id: null,
  kind: 'projectCard',
  groupId: null,
  front: '',
  projBackground: '',
  projDuty: '',
  projSolution: '',
  projTradeoff: '',
  projResult: '',
  tags: ''
}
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
  const all = await http.get(`/api/admin/groups${qs({ type: 1 })}`)
  groups.value = all.filter((g) => g.cardCount > 0 || String(g.id) === String(groupId.value))
  if (!groupId.value && groups.value.length) groupId.value = groups.value[0].id
}

async function loadCards() {
  rows.value = await http.get(`/api/admin/cards${qs({
    groupId: groupId.value || undefined,
    status: filters.value.status,
    kw: filters.value.kw,
    type: 1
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

async function saveGroup() {
  const form = groupForm.value
  const payload = { direction: form.direction, name: form.name, description: form.description }
  try {
    const saved = form.id
      ? await http.put(`/api/admin/groups/${form.id}`, payload)
      : await http.post('/api/admin/groups', payload)
    groupForm.value = null
    if (!form.id) groupId.value = saved.id
    await load()
    say('项目已保存')
  } catch (e) {
    fail(e)
  }
}

async function removeGroup(group) {
  if (!confirm(`删除项目「${group.name}」？`)) return
  try {
    await http.del(`/api/admin/groups/${group.id}`)
    if (groupId.value === group.id) groupId.value = ''
    await load()
  } catch (e) {
    fail(e)
  }
}

async function save() {
  const form = cardForm.value
  const payload = {
    groupId: form.groupId || groupId.value,
    cardType: form.kind === 'card' ? 0 : 1,
    front: form.front,
    back: form.back || '',
    projBackground: form.projBackground,
    projDuty: form.projDuty,
    projSolution: form.projSolution,
    projTradeoff: form.projTradeoff,
    projResult: form.projResult,
    tags: form.tags
  }
  if (!payload.groupId) return say('请先选择所属项目')
  try {
    if (isQuestionKind(form.kind)) {
      await http.post('/api/admin/content/convert', {
        sourceKind: 'projectCard', sourceId: form.id, targetKind: form.kind, card: payload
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
    say(form.kind === 'card' ? '已保存，已移至「知识库」页' : '项目卡已保存')
  } catch (e) {
    fail(e)
  }
}

async function toggle(row) {
  try {
    await http.put(`/api/admin/cards/${row.id}/status`, { status: row.status === 1 ? 0 : 1 })
    await load()
  } catch (e) {
    fail(e)
  }
}

async function remove(row) {
  if (!confirm('删除这张项目卡？')) return
  try {
    await http.del(`/api/admin/cards/${row.id}`)
    await load()
  } catch (e) {
    fail(e)
  }
}

function openImport() {
  importResult.value = null
  importing.value = true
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
      cardType: 1,
      dryRun: importDryRun.value,
      items
    })
    if (!importDryRun.value) await load()
  } catch (e) {
    fail(e)
  }
}

const currentGroup = () => groups.value.find((g) => String(g.id) === String(groupId.value))
</script>

<template>
  <div>
    <div class="head">
      <div>
        <h3>项目卡</h3>
        <p>场景钩子 + 背景 / 职责 / 方案 / 难点与取舍 / 结果，用户端独立抽卡池</p>
      </div>
      <div class="btn-row">
        <button class="btn sm line" @click="groupForm = { ...BLANK_GROUP }">新建项目</button>
        <button class="btn sm line" @click="openImport">批量导入</button>
        <button class="btn sm" @click="cardForm = { ...BLANK, groupId: Number(groupId) }">新建项目卡</button>
      </div>
    </div>

    <div class="card">
      <div class="card-t">
        项目
        <small>项目卡按项目分组抽取</small>
      </div>
      <div v-for="group in groups" :key="group.id" class="row" :class="{ picked: String(group.id) === String(groupId) }">
        <button class="linkbtn" @click="groupId = group.id; loadCards()">●</button>
        <span class="grow" @click="groupId = group.id; loadCards()">
          {{ group.name }}
          <span class="pill" :class="group.status === 1 ? '' : 'g'" style="margin-left:6px">{{ group.status === 1 ? '启用' : '停用' }}</span>
        </span>
        <span class="muted">{{ group.direction }} · {{ group.cardCount }} 张</span>
        <button class="linkbtn" @click="groupForm = { ...group }">编辑</button>
        <button class="linkbtn del" @click="removeGroup(group)">删除</button>
      </div>
      <div v-if="!groups.length" class="empty">还没有项目，先「新建项目」</div>
    </div>

    <div class="card">
      <div class="filters" style="margin-bottom:0">
        <select v-model="filters.status" @change="loadCards">
          <option value="">全部状态</option>
          <option value="1">启用</option>
          <option value="0">停用</option>
        </select>
        <input v-model="filters.kw" placeholder="搜索场景钩子或标签" @keyup.enter="loadCards">
        <button class="btn sm" @click="loadCards">查询</button>
        <span class="muted">当前项目：{{ currentGroup()?.name || '全部' }} · {{ rows.length }} 张</span>
      </div>
    </div>

    <div class="table-wrap">
      <table>
        <thead>
          <tr>
            <th>ID</th>
            <th>场景钩子</th>
            <th>我的职责</th>
            <th>结果</th>
            <th>标签</th>
            <th>状态</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="row in rows" :key="row.id">
            <td>{{ row.id }}</td>
            <td class="wrap">{{ row.front }}</td>
            <td class="wrap">{{ row.projDuty }}</td>
            <td class="wrap">{{ row.projResult }}</td>
            <td>{{ row.tags }}</td>
            <td><span class="pill" :class="row.status === 1 ? '' : 'g'">{{ row.status === 1 ? '启用' : '停用' }}</span></td>
            <td>
              <button class="linkbtn" @click="cardForm = { ...row, kind: 'projectCard' }">编辑</button>
              <button class="linkbtn" @click="toggle(row)">{{ row.status === 1 ? '停用' : '启用' }}</button>
              <button class="linkbtn del" @click="remove(row)">删除</button>
            </td>
          </tr>
        </tbody>
      </table>
      <div v-if="!rows.length" class="empty">该项目下暂无项目卡</div>
    </div>

    <Sheet v-if="groupForm" :title="groupForm.id ? '编辑项目' : '新建项目'" subtitle="项目即卡组，决定用户端抽卡范围" @close="groupForm = null">
      <div class="grid2">
        <div class="field">
          <label>方向</label>
          <select v-model="groupForm.direction">
            <option value="Java">Java</option>
            <option value="AI产品">AI 产品</option>
          </select>
        </div>
        <div class="field">
          <label>项目名称</label>
          <input v-model="groupForm.name" placeholder="如：VPP 虚拟电厂平台">
        </div>
      </div>
      <div class="field">
        <label>一句话说明</label>
        <input v-model="groupForm.description">
      </div>
      <button class="btn" @click="saveGroup">保存</button>
    </Sheet>

    <Sheet v-if="cardForm" :title="cardForm.id ? '编辑项目卡' : '新建项目卡'" @close="cardForm = null">
      <div v-if="cardForm.id" class="field">
        <label>大类</label>
        <select v-model="cardForm.kind">
          <option v-for="k in KIND_OPTIONS" :key="k.value" :value="k.value">{{ k.label }}</option>
        </select>
        <p v-if="isQuestionKind(cardForm.kind)" class="muted" style="margin:6px 0 0">
          保存后转为题目：场景钩子→题干，五段结构→答案，项目名→分类
        </p>
      </div>
      <div class="field">
        <label>所属项目</label>
        <select v-model="cardForm.groupId">
          <option v-for="group in groups" :key="group.id" :value="group.id">{{ group.name }}</option>
        </select>
      </div>
      <div class="field">
        <label>场景钩子（正面）</label>
        <textarea v-model="cardForm.front" style="min-height:64px" placeholder="用一句话把面试官带进这个场景"></textarea>
      </div>
      <div class="field">
        <label>背景</label>
        <textarea v-model="cardForm.projBackground" style="min-height:56px"></textarea>
      </div>
      <div class="field">
        <label>我的职责</label>
        <textarea v-model="cardForm.projDuty" style="min-height:56px"></textarea>
      </div>
      <div class="field">
        <label>方案</label>
        <textarea v-model="cardForm.projSolution" style="min-height:72px"></textarea>
      </div>
      <div class="field">
        <label>难点与取舍</label>
        <textarea v-model="cardForm.projTradeoff" style="min-height:72px"></textarea>
      </div>
      <div class="field">
        <label>结果</label>
        <textarea v-model="cardForm.projResult" style="min-height:56px" placeholder="尽量带上可量化指标"></textarea>
      </div>
      <div class="field">
        <label>标签（逗号分隔）</label>
        <input v-model="cardForm.tags" placeholder="高并发, 落地">
      </div>
      <button class="btn" @click="save">保存</button>
    </Sheet>

    <Sheet
      v-if="importing"
      title="批量导入项目卡"
      :subtitle="`导入到当前项目：${currentGroup()?.name || '请先在上方选择项目'}`"
      @close="importing = false"
    >
      <div class="field">
        <textarea v-model="importText" style="min-height:190px" placeholder='[{"front":"…","projBackground":"…","projDuty":"…","projSolution":"…","projTradeoff":"…","projResult":"…","tags":"高频"}]'></textarea>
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
