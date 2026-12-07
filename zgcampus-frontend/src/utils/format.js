/**
 * 公共格式化工具
 */

// 时间格式化：截取到分钟（2024-03-06 19:00）
export function formatTime(time) {
  return time ? time.replace('T', ' ').substring(0, 16) : ''
}

// 分类名 -> 徽章样式类（校园生活=绿 / 二手交易=橙 / 学习交流=蓝）
const BADGE_CLASS_MAP = {
  校园生活: 'badge--campus',
  二手交易: 'badge--trade',
  学习交流: 'badge--study'
}

export function badgeClassOf(categoryName) {
  return BADGE_CLASS_MAP[categoryName] || 'badge--default'
}
