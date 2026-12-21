<script setup>
import { onMounted, ref } from 'vue'
import { http, qs } from '../../api/http'
import { say, fail } from '../../composables/toast'

const rows = ref([])
const kw = ref('')

async function load() {
  try {
    rows.value = await http.get(`/api/admin/users${qs({ kw: kw.value })}`)
  } catch (e) {
    fail(e)
  }
}

onMounted(load)

async function toggleStatus(row) {
  try {
    await http.put(`/api/admin/users/${row.userId}/status`, { status: row.status === 1 ? 0 : 1 })
    await load()
  } catch (e) {
    fail(e)
  }
}

async function resetPassword(row) {
  const password = prompt(`为「${row.username}」设置新密码（至少 6 位）`, '')
  if (password === null) return
  try {
    await http.put(`/api/admin/users/${row.userId}/password`, { password })
    say('密码已重置')
  } catch (e) {
    fail(e)
  }
}

async function remove(row) {
  if (!confirm(`删除用户「${row.username}」及其打卡记录？此操作不可恢复`)) return
  try {
    await http.del(`/api/admin/users/${row.userId}`)
    await load()
    say('已删除')
  } catch (e) {
    fail(e)
  }
}
</script>

<template>
  <div>
    <div class="head">
      <div>
        <h3>用户</h3>
        <p>共 {{ rows.length }} 个账号</p>
      </div>
    </div>

    <div class="card">
      <div class="filters" style="margin-bottom:0">
        <input v-model="kw" placeholder="搜索用户名或昵称" @keyup.enter="load">
        <button class="btn sm" @click="load">查询</button>
      </div>
    </div>

    <div class="table-wrap">
      <table>
        <thead>
          <tr>
            <th>ID</th>
            <th>用户名</th>
            <th>昵称</th>
            <th>角色</th>
            <th>注册日</th>
            <th>累计完整</th>
            <th>连击</th>
            <th>本月率</th>
            <th>已学卡</th>
            <th>状态</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="row in rows" :key="row.userId">
            <td>{{ row.userId }}</td>
            <td>{{ row.username }}</td>
            <td>{{ row.nickname }}</td>
            <td><span class="pill" :class="row.role === 'ADMIN' ? 'o' : 'g'">{{ row.role === 'ADMIN' ? '管理员' : '用户' }}</span></td>
            <td>{{ row.createdAt }}</td>
            <td>{{ row.checkinTotal }}</td>
            <td>{{ row.streak }}</td>
            <td>{{ row.monthRate }}%</td>
            <td>{{ row.learnedCards }}</td>
            <td><span class="pill" :class="row.status === 1 ? '' : 'r'">{{ row.status === 1 ? '正常' : '停用' }}</span></td>
            <td>
              <button class="linkbtn" @click="resetPassword(row)">重置密码</button>
              <template v-if="row.role !== 'ADMIN'">
                <button class="linkbtn" @click="toggleStatus(row)">{{ row.status === 1 ? '停用' : '启用' }}</button>
                <button class="linkbtn del" @click="remove(row)">删除</button>
              </template>
              <span v-else class="muted">内置</span>
            </td>
          </tr>
        </tbody>
      </table>
    </div>
  </div>
</template>
