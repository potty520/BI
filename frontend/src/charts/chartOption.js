const palette = ['#2563eb', '#0891b2', '#16a34a', '#ea580c', '#7c3aed', '#db2777', '#ca8a04', '#059669']

export const chartStyles = [
  { v: 'kpi', l: '指标' },
  { v: 'bar', l: '柱状图' },
  { v: 'barH', l: '条形图' },
  { v: 'line', l: '折线图' },
  { v: 'area', l: '面积图' },
  { v: 'pie', l: '饼图' },
  { v: 'rose', l: '玫瑰图' },
  { v: 'funnel', l: '漏斗图' },
  { v: 'gauge', l: '仪表盘' },
  { v: 'radar', l: '雷达图' },
  { v: 'scatter', l: '散点图' },
  { v: 'map', l: '中国地图' }
]

export function chartOption(type, data, tone = 'light', selected = '') {
  const rows = data || []
  const names = rows.map(d => d.name)
  const values = rows.map(d => d.value)
  const dark = tone === 'dark'
  const label = { fontSize: 10, color: dark ? '#94a3b8' : '#64748b' }
  const base = {
    color: palette,
    backgroundColor: 'transparent',
    tooltip: { trigger: 'axis' },
    grid: { left: 48, right: 16, bottom: 36, top: 16 },
    legend: { show: false }
  }
  if (type === 'pie' || type === 'rose' || type === 'funnel') {
    return {
      ...base,
      tooltip: { trigger: 'item' },
      series: [{
        type: type === 'rose' ? 'pie' : type,
        data: rows.map(row => selected && row.name === selected
          ? { ...row, itemStyle: { borderColor: '#f59e0b', borderWidth: 2 } }
          : row),
        radius: type === 'rose' ? ['18%', '68%'] : '62%',
        ...(type === 'rose' ? { roseType: 'area' } : {}),
        label: { fontSize: 10, color: dark ? '#e2e8f0' : '#334155' }
      }]
    }
  }
  if (type === 'gauge') {
    const v = values[0] || 0
    return {
      ...base,
      series: [{
        type: 'gauge',
        detail: { formatter: '{value}', color: dark ? '#f8fafc' : '#0f172a', fontSize: 16 },
        data: [{ value: v, name: names[0] || '' }],
        max: Math.max(v * 1.5, 100)
      }]
    }
  }
  if (type === 'radar') {
    const max = Math.max(...values, 1) * 1.2
    return {
      ...base,
      radar: { indicator: names.map(n => ({ name: n, max })), axisName: label },
      series: [{ type: 'radar', data: [{ value: values, name: '数值' }] }]
    }
  }
  if (type === 'barH') {
    return {
      ...base,
      xAxis: { type: 'value', axisLabel: label },
      yAxis: { type: 'category', data: names, axisLabel: label },
      series: [{ type: 'bar', data: values, itemStyle: { borderRadius: [0, 3, 3, 0] } }]
    }
  }
  if (type === 'scatter') {
    return {
      ...base,
      xAxis: { type: 'category', data: names, axisLabel: { ...label, rotate: 20 } },
      yAxis: { type: 'value', axisLabel: label },
      series: [{ type: 'scatter', data: values, symbolSize: 12 }]
    }
  }
  const seriesType = type === 'line' || type === 'area' ? 'line' : 'bar'
  const main = {
    type: seriesType,
      data: names.map((name, index) => ({
        value: values[index],
        itemStyle: {
          borderRadius: seriesType === 'bar' ? [3, 3, 0, 0] : 0,
          ...(selected && name === selected ? { borderColor: '#f59e0b', borderWidth: 2 } : {})
        }
      })),
    smooth: seriesType === 'line',
    ...(type === 'area' ? { areaStyle: { opacity: 0.25 } } : {}),
    ...(type === 'stack' ? { stack: 'total' } : {}),
  }
  const series = type === 'comb'
    ? [main, { type: 'line', data: values, smooth: true }]
    : [main]
  return {
    ...base,
    xAxis: { type: 'category', data: names, axisLabel: { ...label, rotate: names.length > 6 ? 20 : 0 } },
    yAxis: { type: 'value', axisLabel: label },
    series
  }
}
