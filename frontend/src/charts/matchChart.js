import { chartStyles } from './chartOption'

/**
 * 按维度和聚合结果的形状选图形。
 * 省份用地图，时间用折线，分类少用饼图，分类多用条形图，只有一个值用指标。
 */
export function matchChartType(dim, rows) {
  const list = (rows || []).filter(row => row && row.name != null && String(row.name) !== '' && String(row.name) !== 'null')
  const n = list.length
  const d = String(dim || '').toLowerCase()
  if (n <= 1) return 'kpi'
  if (d === 'province') return 'map'
  if (/date|ym|month|year|time/.test(d) || list.every(row => /^\d{4}(-\d{2}){0,2}/.test(String(row.name)))) return 'line'
  if (n <= 6) return 'pie'
  if (n >= 8) return 'barH'
  return 'bar'
}

export function chartStyleLabel(type) {
  return chartStyles.find(item => item.v === type)?.l || type
}
