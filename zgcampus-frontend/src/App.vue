<template>
  <!-- 顶部导航栏 + 页面内容 -->
  <Navbar />
  <router-view />
</template>

<script setup>
import Navbar from './components/Navbar.vue'
</script>
