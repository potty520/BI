import * as echarts from 'echarts'
import geo from './china.json'

const FULL_NAME = {
  北京: '北京市',
  天津: '天津市',
  河北: '河北省',
  山西: '山西省',
  内蒙古: '内蒙古自治区',
  辽宁: '辽宁省',
  吉林: '吉林省',
  黑龙江: '黑龙江省',
  上海: '上海市',
  江苏: '江苏省',
  浙江: '浙江省',
  安徽: '安徽省',
  福建: '福建省',
  江西: '江西省',
  山东: '山东省',
  河南: '河南省',
  湖北: '湖北省',
  湖南: '湖南省',
  广东: '广东省',
  广西: '广西壮族自治区',
  海南: '海南省',
  重庆: '重庆市',
  四川: '四川省',
  贵州: '贵州省',
  云南: '云南省',
  西藏: '西藏自治区',
  陕西: '陕西省',
  甘肃: '甘肃省',
  青海: '青海省',
  宁夏: '宁夏回族自治区',
  新疆: '新疆维吾尔自治区',
  台湾: '台湾省',
  香港: '香港特别行政区',
  澳门: '澳门特别行政区'
}

const SHORT_NAME = Object.fromEntries(Object.entries(FULL_NAME).map(([short, full]) => [full, short]))

const ADCODE = {
  北京: 110000, 天津: 120000, 河北: 130000, 山西: 140000, 内蒙古: 150000,
  辽宁: 210000, 吉林: 220000, 黑龙江: 230000, 上海: 310000, 江苏: 320000,
  浙江: 330000, 安徽: 340000, 福建: 350000, 江西: 360000, 山东: 370000,
  河南: 410000, 湖北: 420000, 湖南: 430000, 广东: 440000, 广西: 450000,
  海南: 460000, 重庆: 500000, 四川: 510000, 贵州: 520000, 云南: 530000,
  西藏: 540000, 陕西: 610000, 甘肃: 620000, 青海: 630000, 宁夏: 640000,
  新疆: 650000
}

const provinceLoaders = import.meta.glob('./provinces/*.json')
const provinceCache = new Map()

let registered = false

export function toMapName(name) {
  return FULL_NAME[name] || name
}

export function fromMapName(name) {
  return SHORT_NAME[name] || name
}

export function provinceAdcode(name) {
  return ADCODE[name] || null
}

export function toCityMapName(name) {
  if (!name) return ''
  if (/(市|盟|地区|自治州|自治区)$/.test(name)) return name
  if (name.length > 2 && /(县|区|旗)$/.test(name)) return name
  return name + '市'
}

export function fromCityMapName(name) {
  if (!name) return ''
  return /市$/.test(name) ? name.slice(0, -1) : name
}

/** 注册省图，返回地图名和城市全称。没有对应文件时返回 null。 */
export async function ensureProvinceMap(shortName) {
  const adcode = ADCODE[shortName]
  if (!adcode) return null
  if (provinceCache.has(adcode)) return provinceCache.get(adcode)
  const loader = provinceLoaders[`./provinces/${adcode}.json`]
  if (!loader) return null
  const mod = await loader()
  const geojson = mod.default || mod
  const key = 'prov-' + adcode
  echarts.registerMap(key, geojson)
  const names = new Set((geojson.features || []).map(f => f.properties && f.properties.name).filter(Boolean))
  const info = { key, names }
  provinceCache.set(adcode, info)
  return info
}

export function ensureChinaMap() {
  if (!registered) {
    echarts.registerMap('china', geo)
    registered = true
  }
  return Promise.resolve()
}

export function chinaMapOption(rows, selected) {
  const picked = selected ? toMapName(selected) : ''
  const data = (rows || []).map(row => {
    const name = toMapName(row.name)
    return {
      name,
      value: Number(row.value || 0),
      ...(name === picked ? { selected: true } : {})
    }
  })
  const max = data.reduce((m, row) => Math.max(m, row.value), 1)
  return {
    backgroundColor: 'transparent',
    tooltip: {
      trigger: 'item',
      formatter: params => `${params.name}<br/>${params.value || 0}`
    },
    visualMap: {
      min: 0,
      max,
      left: 8,
      bottom: 8,
      text: ['高', '低'],
      calculable: false,
      textStyle: { color: '#cbd5e1', fontSize: 10 },
      inRange: { color: ['#dbeafe', '#60a5fa', '#1d4ed8'] }
    },
    series: [{
      type: 'map',
      map: 'china',
      roam: true,
      nameProperty: 'name',
      data,
      selectedMode: picked ? 'single' : false,
      itemStyle: { areaColor: '#1e293b', borderColor: '#94a3b8', borderWidth: 0.6 },
      emphasis: {
        label: { color: '#fff', fontSize: 11 },
        itemStyle: { areaColor: '#f59e0b' }
      },
      label: { show: false }
    }]
  }
}

export function provinceMapOption(mapKey, rows, selected) {
  const picked = selected ? toCityMapName(selected) : ''
  const data = (rows || []).map(row => {
    const name = toCityMapName(row.name)
    return {
      name,
      value: Number(row.value || 0),
      ...(name === picked ? { selected: true } : {})
    }
  })
  const max = data.reduce((m, row) => Math.max(m, row.value), 1)
  return {
    backgroundColor: 'transparent',
    tooltip: {
      trigger: 'item',
      formatter: params => `${fromCityMapName(params.name)}<br/>${params.value || 0}`
    },
    visualMap: {
      min: 0,
      max,
      left: 8,
      bottom: 8,
      text: ['高', '低'],
      calculable: false,
      textStyle: { color: '#cbd5e1', fontSize: 10 },
      inRange: { color: ['#dbeafe', '#60a5fa', '#1d4ed8'] }
    },
    series: [{
      type: 'map',
      map: mapKey,
      roam: true,
      nameProperty: 'name',
      data,
      selectedMode: picked ? 'single' : false,
      itemStyle: { areaColor: '#1e293b', borderColor: '#94a3b8', borderWidth: 0.6 },
      emphasis: {
        label: { color: '#fff', fontSize: 11 },
        itemStyle: { areaColor: '#f59e0b' }
      },
      label: { show: true, fontSize: 10, color: '#e2e8f0' }
    }]
  }
}
