<script setup>
const isIOS = /iphone|ipad|ipod/i.test(navigator.userAgent)
const standalone = window.matchMedia('(display-mode: standalone)').matches
</script>

<template>
  <div>
    <p v-if="standalone" class="muted">当前已以独立窗口运行，无需重复安装。</p>
    <ol v-else class="steps">
      <li>
        <b>{{ isIOS ? '用 Safari 打开本站' : '浏览器菜单 → 安装应用' }}</b>
        <span v-if="isIOS">iPhone / iPad 需用 Safari，微信内浏览器不支持</span>
      </li>
      <li>
        <b>{{ isIOS ? '点击底部分享按钮 ↑' : '找到「添加到主屏幕」' }}</b>
        <span v-if="isIOS">分享面板打开后向下滑动</span>
      </li>
      <li>
        <b>选择「添加到主屏幕」</b>
        <span>安装后可全屏启动、离线打开首页</span>
      </li>
    </ol>
  </div>
</template>

<style scoped>
.steps {
  margin: 0;
  padding-left: 20px;
  display: grid;
  gap: 12px;
}

.steps li {
  padding: 10px 12px;
  border: 1px solid var(--brand);
  border-radius: 12px;
  background: #fff;
}

.steps b {
  display: block;
  font-size: 14px;
}

.steps span {
  font-size: 12px;
  color: var(--ink3);
}
</style>
