<template>
  <div>
    <div class="page-card">
      <div class="page-header">
        <div><h3 class="page-title">仪表板大屏</h3>
          <div class="page-desc">可按动态时间看同比环比，按配置的层级下钻，并把当前条件带到报表</div></div>
        <div class="toolbar" style="flex-wrap:wrap">
          <el-select v-model="timePreset" style="width:118px" @change="onPreset">
            <el-option label="自定义" value="custom"/>
            <el-option label="近7天" value="d7"/>
            <el-option label="近30天" value="d30"/>
            <el-option label="本月" value="month"/>
            <el-option label="上月" value="lastMonth"/>
            <el-option label="本季" value="quarter"/>
            <el-option label="年初至今" value="ytd"/>
          </el-select>
          <el-date-picker v-model="dateRange" type="daterange" value-format="YYYY-MM-DD" range-separator="至" start-placeholder="开始日期" end-placeholder="结束日期" style="width:260px" @change="onDate" />
          <el-select v-model="region" clearable placeholder="联动筛选：大区" style="width:160px" @change="renderAll">
            <el-option v-for="r in ['华北','华东','华南','西北','西南']" :key="r" :label="r" :value="r"/>
          </el-select>
          <el-input v-model="drillPathText" placeholder="钻取层级 province,city" style="width:210px" @change="stampDrill" />
          <el-tag v-for="(step,i) in drillStack" :key="step.dim+i" closable effect="plain" @close="popDrill(i)">{{ step.dim }}：{{ step.value }}</el-tag>
          <el-tag v-if="drillProvince && !drillStack.some(s=>s.dim==='province')" closable effect="plain" @close="backNation">省份：{{ drillProvince }}</el-tag>
          <el-tag v-if="link && link.dim==='city'" closable effect="plain" @close="clearCity">城市：{{ link.value }}</el-tag>
          <el-tag v-else-if="link && link.dim!=='province'" closable effect="plain" @close="clearLink">联动：{{ link.value }}</el-tag>
          <el-radio-group v-model="tab" @change="renderAll">
            <el-radio-button value="经营">经营</el-radio-button>
            <el-radio-button value="结构">结构</el-radio-button>
          </el-radio-group>
          <el-button @click="openJump">跳转报表</el-button>
          <el-select v-model="currentId" style="width:180px" @change="loadLayout"><el-option v-for="d in dashboards" :key="d.id" :label="d.name" :value="d.id"/></el-select>
          <el-button @click="gridSnap=!gridSnap"><el-icon><Grid /></el-icon>网格吸附 {{ gridSnap?'开':'关' }}</el-button>
          <el-button @click="openAdd"><el-icon><Plus /></el-icon>添加卡片</el-button>
          <el-button :loading="matching" @click="autoMatch">按数据匹配</el-button>
          <el-button type="primary" @click="saveLayout" :loading="saving"><el-icon><DocumentChecked /></el-icon>保存布局</el-button>
        </div>
      </div>
      <el-alert type="info" :closable="false" style="margin-bottom:12px">
        选动态时间后，指标卡显示同比和环比。钻取层级用逗号分隔字段名，点到和当前层级同名字段的图会下钻。跳转报表会带上日期、大区和已钻取的值。改样式、添加或移除后要点「保存布局」。
      </el-alert>
    </div>

    <div class="dashboard" ref="board" @mouseup="onUp">
      <div v-for="item in layout" :key="item.id" class="dash-item" v-show="!item.tab || item.tab===tab"
           :style="{left:item.x+'%',top:item.y+'%',width:item.w+'%',height:item.h+'%',zIndex:item.z||1}">
        <div class="dash-head" @mousedown="startDrag($event,item)">
          <span class="dash-title">{{ item.title }}<template v-if="item.chartType==='map' && drillProvince"> · {{ drillProvince }}</template></span>
          <el-button v-if="item.chartType==='map' && drillProvince" size="small" text class="del-btn" @mousedown.stop @click.stop="backNation">全国</el-button>
          <el-select v-model="item.chartType" size="small" class="style-select" @mousedown.stop @change="onStyle(item)">
            <el-option v-for="s in chartStyles" :key="s.v" :label="s.l" :value="s.v"/>
          </el-select>
          <el-button class="del-btn" text @mousedown.stop @click.stop="removeCard(item)" title="移除卡片"><el-icon><Close /></el-icon></el-button>
        </div>
        <div v-if="item.chartType==='kpi'" class="kpi-wrap">
          <div class="kpi">{{ kpiOf(item) }}</div>
          <div v-if="kpiCompare[item.id]" class="kpi-sub">同比 {{ fmtPct(kpiCompare[item.id].yoy) }} · 环比 {{ fmtPct(kpiCompare[item.id].mom) }}</div>
        </div>
        <div v-else :ref="el=>setChartRef(el,item.id)" class="dash-chart"></div>
        <div class="resize-r" title="调整宽度" @mousedown="startResize($event,item,'x')"></div>
        <div class="resize-b" title="调整高度" @mousedown="startResize($event,item,'y')"></div>
        <div class="resize-handle" title="同时调整宽高" @mousedown="startResize($event,item,'both')"></div>
      </div>
    </div>

    <el-dialog v-model="addOpen" title="添加卡片" width="420px">
      <el-form label-width="72px">
        <el-form-item label="图表">
          <el-select v-model="addForm.chartId" style="width:100%" @change="onPickChart">
            <el-option v-for="c in charts" :key="c.id" :label="c.name" :value="c.id"/>
          </el-select>
        </el-form-item>
        <el-form-item label="标题"><el-input v-model="addForm.title"/></el-form-item>
        <el-form-item label="样式">
          <el-select v-model="addForm.chartType" style="width:100%">
            <el-option v-for="s in chartStyles" :key="s.v" :label="s.l" :value="s.v"/>
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="addOpen=false">取消</el-button>
        <el-button type="primary" @click="confirmAdd">放入当前页</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="jumpOpen" title="带着当前条件打开报表" width="460px">
      <el-form label-width="88px">
        <el-form-item label="报表">
          <el-select v-model="jumpReportId" style="width:100%">
            <el-option v-for="r in reportList" :key="r.id" :label="r.name" :value="r.id"/>
          </el-select>
        </el-form-item>
        <el-form-item label="将带上">
          <div class="hint">{{ jumpHint }}</div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="jumpOpen=false">取消</el-button>
        <el-button type="primary" @click="confirmJump">打开</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, computed, onMounted, nextTick, onBeforeUnmount } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Grid, DocumentChecked, Plus, Close } from '@element-plus/icons-vue'
import * as echarts from 'echarts'
import { useRouter } from 'vue-router'
import { api } from '../api'
import { chinaMapOption, ensureChinaMap, ensureProvinceMap, fromCityMapName, fromMapName, provinceAdcode, provinceMapOption, toCityMapName } from '../geo/chinaMap'
import { chartOption, chartStyles } from '../charts/chartOption'
import { chartStyleLabel, matchChartType } from '../charts/matchChart'

const router = useRouter()
const dashboards=ref([]), currentId=ref(1), layout=ref([])
const gridSnap=ref(true), saving=ref(false), matching=ref(false), board=ref(null)
const chartEls={}, chartInstances={}, chartROs={}
const chartTypes=ref({})
const drag=ref(null)
const region=ref('')
const dateRange=ref([])
const timePreset=ref('custom')
const drillPathText=ref('province,city')
const drillStack=ref([])
const kpiCompare=ref({})
const jumpOpen=ref(false)
const jumpReportId=ref(null)
const reportList=ref([])
const drillProvince=ref('')
const drillSourceId=ref('')
const tab=ref('经营')
const kpiMap=ref({})
const link=ref(null)
const charts=ref([])
const addOpen=ref(false)
const addForm=ref({chartId:null,title:'',chartType:'bar'})
function setChartRef(el,id){ if(el) chartEls[id]=el }
function pad(n){ return String(n).padStart(2,'0') }
function ymd(d){ return d.getFullYear()+'-'+pad(d.getMonth()+1)+'-'+pad(d.getDate()) }
function parseYmd(s){ const [y,m,d]=s.split('-').map(Number); return new Date(y, m-1, d) }
function addDays(s, n){ const d=parseYmd(s); d.setDate(d.getDate()+n); return ymd(d) }
function addYears(s, n){ const d=parseYmd(s); d.setFullYear(d.getFullYear()+n); return ymd(d) }
function rangeOf(preset){
  const now=new Date()
  const today=ymd(now)
  if(preset==='d7') return [addDays(today,-6), today]
  if(preset==='d30') return [addDays(today,-29), today]
  if(preset==='month') return [ymd(new Date(now.getFullYear(), now.getMonth(), 1)), today]
  if(preset==='lastMonth'){
    const start=new Date(now.getFullYear(), now.getMonth()-1, 1)
    const end=new Date(now.getFullYear(), now.getMonth(), 0)
    return [ymd(start), ymd(end)]
  }
  if(preset==='quarter'){
    const q=Math.floor(now.getMonth()/3)*3
    return [ymd(new Date(now.getFullYear(), q, 1)), today]
  }
  if(preset==='ytd') return [now.getFullYear()+'-01-01', today]
  return []
}
function shiftYear(range){ return [addYears(range[0], -1), addYears(range[1], -1)] }
function shiftPrev(range){
  const days=Math.round((parseYmd(range[1])-parseYmd(range[0]))/86400000)+1
  const end=addDays(range[0], -1)
  return [addDays(end, -(days-1)), end]
}
function pct(cur, prev){
  const p=Number(prev)
  if(!p) return null
  return Math.round((Number(cur)-p)/p*1000)/10
}
function fmtPct(v){ if(v==null || Number.isNaN(Number(v))) return '—'; const n=Number(v); return (n>0?'+':'')+n.toFixed(1)+'%' }
function drillPath(){
  return String(drillPathText.value||'').split(/[,，>\s]+/).map(s=>s.trim()).filter(s=>/^[A-Za-z_][A-Za-z0-9_]{0,63}$/.test(s))
}
function stampDrill(){ const text=drillPathText.value.trim(); for(const item of layout.value) item.drillPath=text }
function onPreset(key){
  timePreset.value = key
  dateRange.value = key==='custom' ? [] : rangeOf(key)
  renderAll()
}
function onDate(val){
  dateRange.value = val || []
  const expected = timePreset.value==='custom' ? null : rangeOf(timePreset.value)
  if(!expected || !val || val[0]!==expected[0] || val[1]!==expected[1]) timePreset.value='custom'
  renderAll()
}
function popDrill(index){
  drillStack.value=drillStack.value.slice(0, index)
  const province=drillStack.value.find(s=>s.dim==='province')
  drillProvince.value=province?province.value:''
  if(!drillProvince.value) drillSourceId.value=''
  renderAll()
}
function jumpParams(){
  const q={}
  if(dateRange.value && dateRange.value.length===2){ q.startDate=dateRange.value[0]; q.endDate=dateRange.value[1] }
  if(region.value) q.region=region.value
  if(drillProvince.value) q.province=drillProvince.value
  for(const step of drillStack.value) q[step.dim]=step.value
  if(link.value && link.value.dim==='city') q.city=link.value.value
  return q
}
const jumpHint=computed(()=>{
  const q=jumpParams()
  const text=Object.entries(q).map(([k,v])=>k+'='+v).join('，')
  return text || '当前没有筛选条件'
})
async function openJump(){
  reportList.value=(await api.reports()).data||[]
  jumpReportId.value=reportList.value[0]?.id||null
  jumpOpen.value=true
}
function confirmJump(){
  if(!jumpReportId.value){ ElMessage.warning('先选择一张报表'); return }
  jumpOpen.value=false
  router.push({ path:'/reports', query:{ id:jumpReportId.value, ...jumpParams() } })
}
function onChartClick(item, name){
  if(!name) return
  const path=drillPath()
  const depth=drillStack.value.length
  const expect=path[depth]
  const dimNow=item.chartType==='map'
    ? (drillProvince.value?'city':'province')
    : (depth && drillStack.value[depth-1].sourceId===item.id && expect ? expect : chartDim(item.chartId))
  if(expect && dimNow===expect && depth<path.length){
    drillStack.value=[...drillStack.value, {dim:expect, value:String(name), sourceId:item.id}]
    if(expect==='province'){ drillProvince.value=String(name); drillSourceId.value=item.id }
    renderAll()
    return
  }
  setLink(item, dimNow, name)
}
function chartDim(chartId){
  const chart=charts.value.find(c=>c.id===chartId)
  try{ return JSON.parse(chart?.configJson||'{}').dim || 'region' }catch(e){ return 'region' }
}
function setLink(item, dim, value){
  if(!value) return
  if(link.value && link.value.sourceId===item.id && link.value.dim===dim && link.value.value===value) link.value=null
  else link.value={sourceId:item.id, dim, value}
  renderAll()
}
function clearLink(){ link.value=null; renderAll() }
function backNation(){
  drillProvince.value=''
  drillSourceId.value=''
  drillStack.value=drillStack.value.filter(s=>s.dim!=='province' && s.dim!=='city')
  if(link.value && (link.value.dim==='province' || link.value.dim==='city')) link.value=null
  renderAll()
}
function clearCity(){
  if(drillProvince.value) link.value={sourceId:drillSourceId.value, dim:'province', value:drillProvince.value}
  else link.value=null
  renderAll()
}
function onMapClick(item, p){
  if(!p || !p.name) return
  if(!drillProvince.value){
    const province=fromMapName(p.name)
    if(!provinceAdcode(province)) return
    drillProvince.value=province
    drillSourceId.value=item.id
    drillStack.value=[{dim:'province', value:province, sourceId:item.id}]
    link.value={sourceId:item.id, dim:'province', value:province}
  }else{
    const city=fromCityMapName(p.name)
    if(!city) return
    const base=drillStack.value.filter(s=>s.dim!=='city')
    if(link.value && link.value.dim==='city' && link.value.value===city){
      drillStack.value=base
      link.value={sourceId:item.id, dim:'province', value:drillProvince.value}
    }else{
      drillStack.value=[...base, {dim:'city', value:city, sourceId:item.id}]
      link.value={sourceId:item.id, dim:'city', value:city}
    }
  }
  renderAll()
}

function defaultLayout(){
  return [
    {id:'kpi',title:'销售总额',kind:'kpi',chartType:'kpi',chartId:1,tab:'经营',x:1,y:2,w:22,h:16},
    {id:'map',title:'全国销售地图',kind:'map',chartType:'map',chartId:1,tab:'经营',x:24,y:2,w:40,h:50},
    {id:'c1',title:'各大区销售额',kind:'chart',chartType:'bar',chartId:1,tab:'经营',x:65,y:2,w:34,h:50},
    {id:'c2',title:'产品类别占比',kind:'chart',chartType:'pie',chartId:2,tab:'结构',x:1,y:2,w:48,h:45},
    {id:'c3',title:'月度销售趋势',kind:'chart',chartType:'line',chartId:3,tab:'经营',x:1,y:46,w:98,h:48}
  ]
}
async function loadDashboards(){
  dashboards.value=(await api.dashboards()).data
  try{
    const list=(await api.charts()).data||[]
    const m={}; list.forEach(c=>m[c.id]=c.type); chartTypes.value=m
  }catch(e){ chartTypes.value={} }
  if(dashboards.value.length) currentId.value=dashboards.value[0].id
}
async function loadLayout(){
  const d=dashboards.value.find(x=>x.id===currentId.value)
  let arr=defaultLayout()
  try{ const parsed=JSON.parse(d?.layoutJson||'null'); if(Array.isArray(parsed)&&parsed.length) arr=parsed }catch(e){}
  for (const item of arr) ensureChartType(item)
  const savedPath=arr.find(i=>i.drillPath)
  if(savedPath) drillPathText.value=savedPath.drillPath
  drillProvince.value=''
  drillSourceId.value=''
  drillStack.value=[]
  link.value=null
  layout.value=arr
  await nextTick()
  await nextTick()
  renderAll()
}
function queryBody(item){
  const body={filters:{}}
  if(dateRange.value && dateRange.value.length===2){
    body.startDate=dateRange.value[0]
    body.endDate=dateRange.value[1]
  }
  if(region.value) body.filters.region=region.value
  if(drillProvince.value && item.chartType!=='map') body.filters.province=drillProvince.value
  const path=drillPath()
  const depth=drillStack.value.length
  for(const step of drillStack.value){
    const last=step===drillStack.value[depth-1]
    if(last && step.sourceId===item.id) continue
    if(item.chartType==='map' && (step.dim==='province' || step.dim==='city')) continue
    body.filters[step.dim]=step.value
  }
  if(path.length && depth<path.length){
    const last=depth?drillStack.value[depth-1]:null
    if(last && last.sourceId===item.id && item.chartType!=='map'){
      body.drillDim=path[depth]
      body.parentDim=last.dim
      body.parentValue=last.value
    }
  }
  const linked=link.value && link.value.sourceId!==item.id
  if(linked) body.filters[link.value.dim]=link.value.value
  if(item.chartType==='map'){
    if(drillProvince.value){
      body.drillDim='city'
      body.parentDim='province'
      body.parentValue=drillProvince.value
    }else body.drillDim='province'
  }
  return body
}
async function suggestType(chartId){
  const data=(await api.chartData(chartId, {filters:{}})).data || []
  return matchChartType(chartDim(chartId), data)
}
async function autoMatch(){
  matching.value=true
  const changed=[]
  try{
    for(const item of layout.value){
      if(item.tab && item.tab!==tab.value) continue
      if(item.chartType==='kpi') continue
      const body=queryBody(item)
      const data=(await api.chartData(item.chartId, body)).data || []
      const next=matchChartType(body.drillDim || chartDim(item.chartId), data)
      if(next===item.chartType) continue
      item.chartType=next
      item.kind=next==='map'?'map':'chart'
      const inst=chartInstances[item.id]
      if(inst){ inst.dispose(); delete chartInstances[item.id] }
      chartROs[item.id]?.disconnect(); delete chartROs[item.id]
      changed.push(`${item.title}→${chartStyleLabel(next)}`)
    }
    await nextTick()
    await renderAll()
    ElMessage.success(changed.length ? '已按数据调整：'+changed.join('，') : '当前图形已经匹配')
  }finally{ matching.value=false }
}
async function renderAll(){
  const visible=layout.value.filter(item=>!item.tab || item.tab===tab.value)
  for(const item of layout.value){
    if(item.tab && item.tab!==tab.value) continue
    const body=queryBody(item)
    const data=(await api.chartData(item.chartId, body)).data || []
    const selected=link.value && link.value.sourceId===item.id ? link.value.value : ''
    if(item.chartType==='kpi'){
      const cur=data.reduce((s,d)=>s+Number(d.value||0),0)
      kpiMap.value={...kpiMap.value, [item.id]:cur.toFixed(0)}
      if(dateRange.value && dateRange.value.length===2){
        const yoy=await sumRange(item, shiftYear(dateRange.value))
        const mom=await sumRange(item, shiftPrev(dateRange.value))
        kpiCompare.value={...kpiCompare.value, [item.id]:{yoy:pct(cur,yoy), mom:pct(cur,mom)}}
      }else{
        const next={...kpiCompare.value}; delete next[item.id]; kpiCompare.value=next
      }
      continue
    }
    if(item.chartType==='map'){
      await ensureChinaMap()
      const el=chartEls[item.id]; if(!el) continue
      let inst=chartInstances[item.id]
      if(!inst){
        inst=echarts.init(el); chartInstances[item.id]=inst
        inst.on('click', p => onMapClick(item, p))
      }
      if(drillProvince.value){
        const info=await ensureProvinceMap(drillProvince.value)
        const citySelected=link.value && link.value.dim==='city' ? link.value.value : ''
        const canMap=info && data.some(r => info.names.has(toCityMapName(r.name)))
        inst.setOption(canMap ? provinceMapOption(info.key, data, citySelected) : chartOption('barH', data, 'dark', citySelected), true)
      }else{
        inst.setOption(chinaMapOption(data, selected), true)
      }
      continue
    }
    const el=chartEls[item.id]; if(!el) continue
    let inst=chartInstances[item.id]
    if(inst && inst.getDom()!==el){ inst.dispose(); chartROs[item.id]?.disconnect(); inst=null }
    if(!inst){
      inst=echarts.init(el); chartInstances[item.id]=inst
      inst.on('click', p => { if(p && p.name) onChartClick(item, p.name) })
      chartROs[item.id]?.disconnect()
      chartROs[item.id]=new ResizeObserver(()=>inst.resize())
      chartROs[item.id].observe(el)
    }
    const ctype=item.chartType || chartTypes.value[item.chartId] || 'bar'
    if(['funnel','gauge','radar','scatter'].includes(ctype)){
      inst.setOption(chartOption(ctype, data, 'dark', selected), true)
      continue
    }
    const isPie=['pie','rose'].includes(ctype)
    const isLine=['line','area'].includes(ctype)
    const isH=ctype==='barH'
    const names=data.map(d=>d.name)
    const values=data.map(d=>d.value)
    const axisLabel={fontSize:9,color:'#94a3b8'}
    let opt
    const palette=['#38bdf8','#22c55e','#f59e0b','#ef4444','#a855f7','#14b8a6','#eab308','#3b82f6','#ec4899']
    if(isPie){
      opt={ color:palette,
        tooltip:{trigger:'item',backgroundColor:'rgba(9,18,38,.92)',borderColor:'rgba(56,189,248,.35)',textStyle:{color:'#dbeafe',fontSize:11}},
        series:[{type:'pie',data,radius:['10%','75%'],center:['50%','50%'],
          roseType:ctype==='rose'?'radius':undefined,
          minShowLabelAngle:.5,
          itemStyle:{borderColor:'rgba(9,18,38,.9)',borderWidth:2},
          label:{fontSize:9,color:'#94a3b8',formatter:p=>{const s=String(p.name);return s.length>6?s.slice(0,5)+'…':s}},
          labelLine:{length:5,length2:4,lineStyle:{color:'rgba(148,163,184,.4)'}},
          labelLayout:{hideOverlap:true}}] }
    } else {
      const truncX=v=>{const s=String(v);return s.length>6?s.slice(0,5)+'…':s}
      const truncY=v=>{const s=String(v);return s.length>12?s.slice(0,11)+'…':s}
      const fmtNum=v=>{const n=Number(v);if(!isFinite(n))return v;const a=Math.abs(n);
        if(a>=1e8)return (n/1e8).toFixed(1)+'亿';if(a>=1e4)return (n/1e4).toFixed(a%1e4?1:0)+'万';return n}
      const dense=names.length>15
      const truncD=v=>{const s=String(v);return s.length>7?s.slice(0,7)+'…':s}
      const rotX=!isLine&&!dense&&names.length>4
      opt={ color:['#38bdf8'],
        tooltip:{trigger:'axis',backgroundColor:'rgba(9,18,38,.92)',borderColor:'rgba(56,189,248,.35)',textStyle:{color:'#dbeafe',fontSize:11}},
        grid:{left:6,right:isH?22:16,top:16,bottom:4,containLabel:true},
        xAxis:isH?{type:'value',axisLabel:{...axisLabel,formatter:fmtNum},splitLine:{lineStyle:{color:'rgba(148,163,184,.12)'}}}
          :{type:'category',data:names,axisLabel:{...axisLabel,hideOverlap:dense,rotate:rotX?40:0,interval:dense?'auto':0,formatter:dense?truncD:truncX},axisLine:{lineStyle:{color:'rgba(148,163,184,.3)'}}},
        yAxis:isH?{type:'category',data:names,axisLabel:{...axisLabel,hideOverlap:true,formatter:truncY},axisLine:{lineStyle:{color:'rgba(148,163,184,.3)'}}}
          :{type:'value',axisLabel:{...axisLabel,formatter:fmtNum},splitLine:{lineStyle:{color:'rgba(148,163,184,.12)'}}},
        series:[isLine
          ?{type:'line',smooth:true,data:values,symbolSize:5,
            areaStyle:{color:'rgba(56,189,248,.16)'},
            lineStyle:{color:'#38bdf8',width:2,shadowColor:'rgba(56,189,248,.55)',shadowBlur:9},
            itemStyle:{color:'#7dd3fc',borderColor:'#38bdf8',borderWidth:1}}
          :{type:'bar',barMaxWidth:26,
            data:values.map((v,i)=>({value:v,itemStyle:{
              color:{type:'linear',x:0,y:isH?0:1,x2:0,y2:isH?1:0,colorStops:[{offset:0,color:palette[i%palette.length]},{offset:1,color:'rgba(56,189,248,.35)'}]},
              borderRadius:isH?[0,3,3,0]:[3,3,0,0]}}))}]
      }
    }
    inst.setOption(opt,true)
  }
  void visible
}
function ensureChartType(item){
  if(item.chartType) return
  if(item.kind==='map') item.chartType='map'
  else if(item.kind==='kpi') item.chartType='kpi'
  else if(item.chartId===2) item.chartType='pie'
  else if(item.chartId===3) item.chartType='line'
  else item.chartType='bar'
}
async function onStyle(item){
  const inst = chartInstances[item.id]
  if (inst) { inst.dispose(); delete chartInstances[item.id] }
  item.kind = item.chartType==='map' ? 'map' : item.chartType==='kpi' ? 'kpi' : 'chart'
  await nextTick()
  renderAll()
}
function kpiOf(item){ return kpiMap.value[item.id] ?? '-' }
async function openAdd(){
  const first=charts.value[0]
  addForm.value={chartId:first?.id||null, title:first?.name||'', chartType:'bar'}
  addOpen.value=true
  if(first?.id) addForm.value.chartType=await suggestType(first.id)
}
async function onPickChart(id){
  const chart=charts.value.find(c=>c.id===id)
  if(!chart) return
  addForm.value.title=chart.name
  addForm.value.chartType=await suggestType(id)
}
function overlapsBox(a,b){
  return bandOverlap(a.x,a.x+a.w,b.x,b.x+b.w)>1 && bandOverlap(a.y,a.y+a.h,b.y,b.y+b.h)>1
}
function findSlot(){
  const vis=layout.value.filter(visibleNow)
  for(const size of [{w:30,h:32},{w:22,h:26}]){
    for(let y=2;y<=100-size.h;y+=4){
      for(let x=1;x<=100-size.w;x+=4){
        const box={x,y,w:size.w,h:size.h}
        if(!vis.some(o=>overlapsBox(box,o))) return box
      }
    }
  }
  const host=[...vis].sort((a,b)=>(b.y+b.h)-(a.y+a.h)||(b.w*b.h)-(a.w*a.h))[0]
  if(host && host.h>MIN_SIZE+14){
    const take=Math.min(30, host.h-MIN_SIZE)
    host.h=snap(host.h-take)
    return {x:host.x, y:snap(host.y+host.h), w:host.w, h:snap(take)}
  }
  return {x:2,y:2,w:32,h:28,z:6}
}
async function confirmAdd(){
  if(!addForm.value.chartId){ ElMessage.warning('先选择一张图表'); return }
  const slot=findSlot()
  const type=addForm.value.chartType||'bar'
  layout.value=[...layout.value,{
    id:'card-'+Date.now(),
    title:addForm.value.title||'新卡片',
    chartId:addForm.value.chartId,
    chartType:type,
    kind:type==='map'?'map':type==='kpi'?'kpi':'chart',
    tab:tab.value,
    x:slot.x,y:slot.y,w:slot.w,h:slot.h,z:slot.z||3
  }]
  addOpen.value=false
  await nextTick(); await nextTick()
  renderAll()
  ElMessage.success('已放到当前页，拖动可调整位置')
}
async function removeCard(item){
  try{ await ElMessageBox.confirm(`从大屏移除「${item.title}」？`,'提示',{type:'warning'}) }catch(e){ return }
  const inst=chartInstances[item.id]
  if(inst){ inst.dispose(); delete chartInstances[item.id] }
  chartROs[item.id]?.disconnect(); delete chartROs[item.id]
  delete chartEls[item.id]
  layout.value=layout.value.filter(x=>x.id!==item.id)
  if(link.value && link.value.sourceId===item.id) link.value=null
  await nextTick()
  renderAll()
}
function snap(v){ return gridSnap.value?Math.round(v*2)/2:Math.round(v*10)/10 }
const MIN_SIZE = 12
const NEAR = 10
function bandOverlap(a0, a1, b0, b1){ return Math.min(a1, b1) - Math.max(a0, b0) }
function visibleNow(item){ return !item.tab || item.tab===tab.value }
function beginPointer(){ window.addEventListener('mousemove', onMove) }
function startDrag(e,item){
  e.preventDefault()
  const rect=board.value.getBoundingClientRect()
  drag.value={type:'move',item,sx:e.clientX,sy:e.clientY,ox:item.x,oy:item.y,rect}
  beginPointer()
}
function startResize(e,item,axis){
  e.preventDefault(); e.stopPropagation()
  const rect=board.value.getBoundingClientRect()
  const peers=layout.value.filter(o=>o!==item && visibleNow(o))
  const right=peers.filter(o=>Math.abs(o.x-(item.x+item.w))<=NEAR && bandOverlap(item.y,item.y+item.h,o.y,o.y+o.h)>4)
    .map(o=>({item:o,x:o.x,w:o.w,overlap:Math.max(0,(item.x+item.w)-o.x)}))
  const rowmates=peers.filter(o=>Math.abs((o.y+o.h)-(item.y+item.h))<=NEAR && bandOverlap(item.y,item.y+item.h,o.y,o.y+o.h)>4 && bandOverlap(item.x,item.x+item.w,o.x,o.x+o.w)<4)
    .map(o=>({item:o,h:o.h}))
  const anchors=[item, ...rowmates.map(o=>o.item)]
  const below=peers.filter(o=>!rowmates.some(r=>r.item===o) && anchors.some(a=>Math.abs(o.y-(a.y+a.h))<=NEAR && bandOverlap(a.x,a.x+a.w,o.x,o.x+o.w)>4))
    .map(o=>({item:o,y:o.y,h:o.h,overlap:Math.max(0,(item.y+item.h)-o.y)}))
  drag.value={type:'resize',axis:axis||'both',item,sx:e.clientX,sy:e.clientY,ow:item.w,oh:item.h,rect,right,rowmates,below}
  beginPointer()
}
let resizeQueued=false
function scheduleResize(){
  if(resizeQueued) return
  resizeQueued=true
  nextTick(()=>{
    resizeQueued=false
    for(const k in chartInstances) chartInstances[k].resize()
  })
}
function onMove(e){
  if(!drag.value) return
  const d=drag.value, rect=d.rect
  const dx=(e.clientX-d.sx)/rect.width*100, dy=(e.clientY-d.sy)/rect.height*100
    if(d.type==='move'){
    d.item.x=Math.max(0,Math.min(100-d.item.w,snap(d.ox+dx)))
    d.item.y=Math.max(0,Math.min(100-d.item.h,snap(d.oy+dy)))
    scheduleResize()
    return
  }
  let dw=0, dh=0
  if(d.axis!=='y'){
    const maxDw=d.right.length ? Math.min(...d.right.map(o=>o.w-o.overlap-MIN_SIZE)) : (100-d.item.x-d.ow)
    dw=snap(d.ow+dx)-d.ow
    dw=Math.max(MIN_SIZE-d.ow, Math.min(maxDw, dw))
  }
  if(d.axis!=='x'){
    let maxDh=100-d.item.y-d.oh
    let minDh=MIN_SIZE-d.oh
    if(d.below.length) maxDh=Math.min(maxDh, ...d.below.map(o=>o.h-o.overlap-MIN_SIZE))
    for(const o of d.rowmates){
      minDh=Math.max(minDh, MIN_SIZE-o.h)
      maxDh=Math.min(maxDh, 100-o.item.y-o.h)
    }
    for(const o of d.below) minDh=Math.max(minDh, -o.y)
    dh=snap(d.oh+dy)-d.oh
    dh=Math.max(minDh, Math.min(maxDh, dh))
  }
  d.item.w=snap(d.ow+dw)
  d.item.h=snap(d.oh+dh)
  if(d.axis!=='y'){
    const rightEdge=d.item.x+d.item.w
    for(const o of d.right){
      const edge=o.x+o.w
      o.item.x=snap(Math.min(rightEdge, edge-MIN_SIZE))
      o.item.w=snap(Math.max(MIN_SIZE, edge-o.item.x))
    }
  }
  if(d.axis!=='x'){
    const bottomEdge=d.item.y+d.item.h
    for(const o of d.rowmates) o.item.h=snap(Math.max(MIN_SIZE, bottomEdge-o.item.y))
    for(const o of d.below){
      const edge=o.y+o.h
      o.item.y=snap(Math.min(bottomEdge, edge-MIN_SIZE))
      o.item.h=snap(Math.max(MIN_SIZE, edge-o.item.y))
    }
  }
  scheduleResize()
}
/* 流式重排：按阅读顺序(y,x)把卡片从左到右摆放，一行放不下自动换行，永不重叠 */
function reflow(){
  const items=[...layout.value].sort((a,b)=>(a.y-b.y)||(a.x-b.x))
  let x=0,y=0,rowH=0
  for(const it of items){
    it.w=Math.min(it.w,100)
    if(x>0 && x+it.w>100.5){ x=0; y+=rowH; rowH=0 }
    it.x=Math.round(x*10)/10; it.y=Math.round(y*10)/10
    rowH=Math.max(rowH,it.h); x+=it.w
  }
  layout.value=items
  for(const k in chartInstances) chartInstances[k].resize()
}
function onUp(){
  window.removeEventListener('mousemove', onMove)
  if(!drag.value) return
  drag.value=null
  scheduleResize()
  reflow()
  saveLayout(true)
}
async function sumRange(item, range){
  const body=queryBody(item)
  body.startDate=range[0]
  body.endDate=range[1]
  const data=(await api.chartData(item.chartId, body)).data||[]
  return data.reduce((s,d)=>s+Number(d.value||0),0)
}
async function saveLayout(silent=false){
  saving.value=true
  try{
    stampDrill()
    await api.saveDashboard({id:currentId.value,name:dashboards.value.find(x=>x.id===currentId.value)?.name||'驾驶舱',layoutJson:JSON.stringify(layout.value),background:'#0f172a'})
    if(!silent) ElMessage.success('布局已保存')
  }
  finally{ saving.value=false }
}
function onWinResize(){ for(const k in chartInstances) chartInstances[k].resize() }
window.addEventListener('mouseup',onUp)
window.addEventListener('resize',onWinResize)
onBeforeUnmount(()=>{ window.removeEventListener('mouseup',onUp); window.removeEventListener('resize',onWinResize); for(const k in chartROs) chartROs[k]?.disconnect(); for(const k in chartInstances) chartInstances[k].dispose() })
onMounted(async()=>{ charts.value=(await api.charts()).data||[]; await loadDashboards(); await loadLayout() })
</script>

<style scoped>
.dashboard{
  position:relative;height:calc(100vh - 260px);min-height:480px;border-radius:12px;overflow:auto;margin-top:12px;
  background:
    radial-gradient(ellipse at 12% 8%, rgba(56,189,248,.14), transparent 42%),
    radial-gradient(ellipse at 88% 92%, rgba(168,85,247,.12), transparent 42%),
    radial-gradient(ellipse at 50% 50%, rgba(14,42,80,.5), transparent 75%),
    linear-gradient(160deg,#0c1e3c 0%,#0f172a 55%,#0a1226 100%);
  box-shadow:inset 0 0 60px rgba(2,8,20,.6);
}
.dashboard::before{content:'';position:absolute;inset:0;pointer-events:none;
  background-image:linear-gradient(rgba(56,189,248,.05) 1px,transparent 1px),linear-gradient(90deg,rgba(56,189,248,.05) 1px,transparent 1px);
  background-size:38px 38px;
  mask-image:radial-gradient(ellipse at center,black 40%,transparent 95%);
  -webkit-mask-image:radial-gradient(ellipse at center,black 40%,transparent 95%);
}
.dash-item{
  position:absolute;display:flex;flex-direction:column;overflow:hidden;border-radius:10px;
  background:linear-gradient(180deg,rgba(17,34,64,.88),rgba(9,18,38,.82));
  border:1px solid rgba(56,189,248,.22);
  box-shadow:0 10px 28px rgba(2,8,20,.5),inset 0 0 28px rgba(56,189,248,.045);
  transition:border-color .2s,box-shadow .2s;
}
.dash-item:hover{border-color:rgba(56,189,248,.5);box-shadow:0 12px 32px rgba(2,8,20,.6),0 0 18px rgba(56,189,248,.15),inset 0 0 28px rgba(56,189,248,.06)}
.dash-item::before,.dash-item::after{content:'';position:absolute;width:12px;height:12px;pointer-events:none;opacity:.85}
.dash-item::before{left:-1px;top:-1px;border-left:2px solid #38bdf8;border-top:2px solid #38bdf8;border-top-left-radius:10px}
.dash-item::after{right:-1px;bottom:-1px;border-right:2px solid #38bdf8;border-bottom:2px solid #38bdf8;border-bottom-right-radius:10px}
.dash-head{
  height:32px;display:flex;align-items:center;justify-content:space-between;gap:6px;padding:0 8px;cursor:move;user-select:none;
  color:#dbeafe;font-size:12px;font-weight:600;letter-spacing:.06em;
  background:linear-gradient(90deg,rgba(56,189,248,.14),rgba(56,189,248,.02) 60%,transparent);
  border-bottom:1px solid rgba(56,189,248,.16);
}
.dash-head :deep(.el-icon){color:rgba(148,163,184,.55);font-size:13px}
.dash-title{flex:1;min-width:0;overflow:hidden;text-overflow:ellipsis;white-space:nowrap}
.style-select{width:92px;flex:none}
.style-select :deep(.el-select__wrapper){background:rgba(15,23,42,.55);box-shadow:none}
.dash-chart{flex:1;min-height:0;padding:2px 4px 4px}
.kpi-wrap{flex:1;display:flex;flex-direction:column;align-items:center;justify-content:center;gap:4px}
.kpi{display:flex;align-items:center;justify-content:center;color:#f8fafc;font-size:28px;font-weight:700}
.kpi-sub{color:#94a3b8;font-size:12px}
.resize-r{position:absolute;right:0;top:0;bottom:12px;width:8px;cursor:ew-resize;z-index:3}
.resize-b{position:absolute;left:0;right:12px;bottom:0;height:8px;cursor:ns-resize;z-index:3}
.resize-handle{position:absolute;right:0;bottom:0;width:16px;height:16px;cursor:nwse-resize;z-index:4;background:linear-gradient(135deg,transparent 50%,#38bdf8 50%,#38bdf8 70%,transparent 70%);opacity:.6}
.resize-handle:hover{opacity:1}
.del-btn{color:#e2e8f0;padding:0;height:22px}
</style>
