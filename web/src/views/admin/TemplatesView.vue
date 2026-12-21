<script setup>
import { onMounted, ref } from 'vue'
import { http } from '../../api/http'
import { say, fail } from '../../composables/toast'
import Sheet from '../../components/Sheet.vue'

const rows = ref([])
const form = ref(null)

async function load() {
  try {
    rows.value = await http.get('/api/admin/templates')
  } catch (e) {
    fail(e)
  }
}

onMounted(load)

function create() {
  form.value = {
    id: null,
    name: '',
    items: [{ name: '起床', icon: '⏰', time: '07:00', required: 1 }],
    dailyQuestionCount: 2,
    dailyCardCount: 10,
    dailyProjectCardCount: 4,
    dailyProjectQuestionCount: 1,
    dayResetHour: 4,
    status: 1
  }
}

function edit(row) {
  form.value = {
    id: row.id,
    name: row.name,
    items: (row.items || []).map((i) => ({ ...i })),
    dailyQuestionCount: row.dailyQuestionCount,
    dailyCardCount: row.dailyCardCount,
    dailyProjectCardCount: row.dailyProjectCardCount ?? 4,
    dailyProjectQuestionCount: row.dailyProjectQuestionCount ?? 1,
    dayResetHour: row.dayResetHour,
    status: row.status
  }
}

function addItem() {
  form.value.items.push({ name: '', icon: '⭐', time: '', required: 1 })
}

function removeItem(index) {
  form.value.items.splice(index, 1)
}

async function save() {
  const payload = { ...form.value, items: form.value.items.filter((i) => i.name && i.name.trim()) }
  try {
    if (payload.id) await http.put(`/api/admin/templates/${payload.id}`, payload)
    else await http.post('/api/admin/templates', payload)
    form.value = null
    await load()
    say('模版已保存')
  } catch (e) {
    fail(e)
  }
}

async function setDefault(row) {
  try {
    await http.put(`/api/admin/templates/${row.id}/default`)
    await load()
    say(`「${row.name}」已设为默认`)
  } catch (e) {
    fail(e)
  }
}

async function toggleStatus(row) {
  try {
    await http.put(`/api/admin/templates/${row.id}`, {
      name: row.name,
      items: row.items,
      dailyQuestionCount: row.dailyQuestionCount,
      dailyCardCount: row.dailyCardCount,
      dailyProjectCardCount: row.dailyProjectCardCount ?? 4,
      dailyProjectQuestionCount: row.dailyProjectQuestionCount ?? 1,
      dayResetHour: row.dayResetHour,
      status: row.status === 1 ? 0 : 1
    })
    await load()
  } catch (e) {
    fail(e)
  }
}

async function remove(row) {
  if (!confirm(`删除模版「${row.name}」？`)) return
  try {
    await http.del(`/api/admin/templates/${row.id}`)
    await load()
  } catch (e) {
    fail(e)
  }
}
</script>

<template>
  <div>
    <div class="head">
      <div>
        <h3>默认时间安排模版</h3>
        <p>新注册用户自动套用默认模版</p>
      </div>
      <button class="btn sm" @click="create">新建模版</button>
    </div>

    <div class="table-wrap">
      <table>
        <thead>
          <tr>
            <th>ID</th>
            <th>名称</th>
            <th>习惯项</th>
            <th>每日题量</th>
            <th>每日卡量</th>
            <th>项目卡量</th>
            <th>场景题量</th>
            <th>重置时刻</th>
            <th>默认</th>
            <th>状态</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="row in rows" :key="row.id">
            <td>{{ row.id }}</td>
            <td>{{ row.name }}</td>
            <td class="wrap">
              <span v-for="item in row.items" :key="item.name" class="pill g" style="margin:0 4px 4px 0;display:inline-block">
                {{ item.icon }} {{ item.name }}<template v-if="item.time"> · {{ item.time }}</template>
              </span>
            </td>
            <td>{{ row.dailyQuestionCount }}</td>
            <td>{{ row.dailyCardCount }}</td>
            <td>{{ row.dailyProjectCardCount }}</td>
            <td>{{ row.dailyProjectQuestionCount }}</td>
            <td>{{ row.dayResetHour }}:00</td>
            <td><span v-if="row.isDefault === 1" class="pill">默认</span></td>
            <td><span class="pill" :class="row.status === 1 ? '' : 'g'">{{ row.status === 1 ? '启用' : '停用' }}</span></td>
            <td>
              <button class="linkbtn" @click="edit(row)">编辑</button>
              <button v-if="row.isDefault !== 1" class="linkbtn" @click="setDefault(row)">设为默认</button>
              <button class="linkbtn" @click="toggleStatus(row)">{{ row.status === 1 ? '停用' : '启用' }}</button>
              <button v-if="row.isDefault !== 1" class="linkbtn del" @click="remove(row)">删除</button>
            </td>
          </tr>
        </tbody>
      </table>
      <div v-if="!rows.length" class="empty">还没有模版</div>
    </div>

    <Sheet v-if="form" :title="form.id ? '编辑模版' : '新建模版'" subtitle="新用户注册或手动套用时使用" @close="form = null">
      <div class="field">
        <label>模版名称</label>
        <input v-model="form.name" placeholder="如：标准工作日">
      </div>
      <div class="grid3">
        <div class="field">
          <label>每日题量</label>
          <input v-model.number="form.dailyQuestionCount" type="number" min="0" max="40">
        </div>
        <div class="field">
          <label>每日卡量</label>
          <input v-model.number="form.dailyCardCount" type="number" min="0" max="50">
        </div>
        <div class="field">
          <label>重置时刻</label>
          <input v-model.number="form.dayResetHour" type="number" min="0" max="5">
        </div>
      </div>
      <div class="grid3">
        <div class="field">
          <label>每日项目卡量</label>
          <input v-model.number="form.dailyProjectCardCount" type="number" min="0" max="20">
        </div>
        <div class="field">
          <label>每日场景题量</label>
          <input v-model.number="form.dailyProjectQuestionCount" type="number" min="0" max="30">
        </div>
        <div class="field"></div>
      </div>
      <p class="muted" style="margin:0 0 6px">
        题量为下限：抽题按分类全覆盖，实际题量取该值与有效分类数（题量 ≥ 6 的分类）的较大值。
      </p>

      <div class="card-t" style="margin:14px 0 6px">
        习惯条目
        <button class="btn sm line" @click="addItem">添加一项</button>
      </div>
      <div v-for="(item, i) in form.items" :key="i" class="item">
        <input v-model="item.icon" class="icon" maxlength="4" placeholder="⭐">
        <input v-model="item.name" class="name" placeholder="习惯名称">
        <input v-model="item.time" type="time" class="time">
        <select v-model.number="item.required" class="req">
          <option :value="1">必做</option>
          <option :value="0">选做</option>
        </select>
        <button class="linkbtn del" @click="removeItem(i)">删</button>
      </div>

      <div class="field" style="margin-top:12px">
        <label>状态</label>
        <select v-model.number="form.status">
          <option :value="1">启用</option>
          <option :value="0">停用</option>
        </select>
      </div>
      <button class="btn" @click="save">保存模版</button>
    </Sheet>
  </div>
</template>

<style scoped>
.item {
  display: grid;
  grid-template-columns: 54px 1fr 96px 78px 30px;
  gap: 6px;
  align-items: center;
  margin-bottom: 8px;
}

.item input,
.item select {
  padding: 8px 9px;
  font-size: 13px;
}
</style>
