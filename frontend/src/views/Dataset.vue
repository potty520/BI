<template>
  <div class="page-card">
    <div class="page-header">
      <div>
        <h3 class="page-title">数据集管理</h3>
        <div class="page-desc">SQL 数据集可直接做多表关联，查出订单行、订单、客户、商品后一起展示</div>
      </div>
      <div class="toolbar">
        <el-button type="primary" @click="openJoin"><el-icon><Connection /></el-icon>多表关联</el-button>
        <el-button @click="openDialog()"><el-icon><Plus /></el-icon>新建数据集</el-button>
        <el-button @click="load"><el-icon><Refresh /></el-icon>刷新</el-button>
      </div>
    </div>

    <el-table :data="list" border stripe v-loading="loading">
      <el-table-column prop="id" label="ID" width="70" />
      <el-table-column prop="name" label="数据集名称" min-width="160" />
      <el-table-column label="类型" width="110"><template #default="{row}"><el-tag effect="plain">{{ row.type }}</el-tag></template></el-table-column>
      <el-table-column label="数据源" width="140"><template #default="{row}">{{ sourceName(row.datasourceId) }}</template></el-table-column>
      <el-table-column prop="sqlText" label="SQL / 配置" min-width="320" show-overflow-tooltip />
      <el-table-column label="缓存" width="90"><template #default="{row}">{{ row.cacheSeconds ? row.cacheSeconds+'s' : '关闭' }}</template></el-table-column>
      <el-table-column label="操作" width="320" fixed="right">
        <template #default="{row}">
          <el-button link type="success" @click="preview(row)">预览数据</el-button>
          <el-button link @click="extract(row)">{{ row.type==='extract'?'直连':'抽取' }}</el-button>
          <el-button v-if="row.type==='extract'" link @click="refreshExtract(row)">刷新快照</el-button>
          <el-button link type="primary" @click="openDialog(row)">编辑</el-button>
          <el-button link type="danger" @click="del(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <!-- 编辑数据集 -->
    <el-dialog v-model="dialog" :title="form.id?'编辑数据集':'新建数据集'" width="820px" top="6vh">
      <el-form :model="form" label-width="100px">
        <el-row :gutter="12">
          <el-col :span="12"><el-form-item label="数据集名称" required><el-input v-model="form.name" /></el-form-item></el-col>
          <el-col :span="12"><el-form-item label="类型">
            <el-select v-model="form.type" style="width:100%">
              <el-option label="SQL 数据集" value="sql" /><el-option label="可视化数据集" value="visual" /><el-option label="API 数据集" value="api" /><el-option label="文件数据集" value="file" />
            </el-select>
          </el-form-item></el-col>
        </el-row>
        <el-row :gutter="12">
          <el-col :span="12"><el-form-item label="数据源">
            <el-select v-model="form.datasourceId" style="width:100%" clearable>
              <el-option v-for="s in sources" :key="s.id" :label="s.name" :value="s.id" />
            </el-select>
          </el-form-item></el-col>
          <el-col :span="12"><el-form-item label="缓存(秒)"><el-input-number v-model="form.cacheSeconds" :min="0" :max="86400" style="width:100%" /></el-form-item></el-col>
        </el-row>

        <template v-if="form.type==='sql'">
          <el-form-item label="SQL 语句">
            <el-input v-model="form.sqlText" type="textarea" :rows="7" class="mono" />
          </el-form-item>
          <el-alert type="info" :closable="false" style="margin-bottom:12px">
            <div class="hint">
              <b>参数占位符</b>：<code>${region}</code> 会按参数值安全转义为字面量；<code>${region_filter}</code> 等 <b>*_filter</b> 片段由白名单模板生成（如 <code>AND region='华东'</code>），杜绝SQL注入。<br/>
              示例：<code>SELECT * FROM demo_sales WHERE 1=1 ${region_filter} ${date_filter}</code>
            </div>
          </el-alert>
          <el-form-item label="数据集参数"><el-input v-model="form.paramsJson" type="textarea" :rows="3" class="mono" placeholder='[{"name":"region","label":"大区","type":"select","defaultValue":""}]' /></el-form-item>
        </template>
        <template v-else>
          <el-form-item label="配置JSON"><el-input v-model="form.configJson" type="textarea" :rows="8" class="mono" /></el-form-item>
        </template>
      </el-form>
      <template #footer>
        <el-button @click="runInDialog" :loading="previewLoading">试运行</el-button>
        <el-button @click="dialog=false">取消</el-button>
        <el-button type="primary" @click="save" :loading="saving">保存</el-button>
      </template>
      <div v-if="previewRows.length" style="margin-top:10px">
        <div class="section-title">试运行结果（前 8 行）</div>
        <el-table :data="previewRows.slice(0,8)" border size="small" max-height="260">
          <el-table-column v-for="c in previewCols" :key="c" :prop="c" :label="c" min-width="110" show-overflow-tooltip />
        </el-table>
      </div>
    </el-dialog>

    <!-- 多表关联 -->
    <el-dialog v-model="joinDialog" title="多表关联查询" width="1080px" top="4vh">
      <el-form label-width="88px">
        <el-row :gutter="12">
          <el-col :span="8">
            <el-form-item label="数据源">
              <el-select v-model="joinForm.datasourceId" style="width:100%" @change="reloadTables">
                <el-option v-for="s in sources" :key="s.id" :label="s.name" :value="s.id" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="主表">
              <el-select v-model="joinForm.base" filterable style="width:100%" @change="onBase">
                <el-option v-for="t in tables" :key="t" :label="t" :value="t" />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="8">
            <el-form-item label="别名"><el-input v-model="joinForm.alias" /></el-form-item>
          </el-col>
        </el-row>
        <div v-for="(j, i) in joinForm.joins" :key="i" class="join-row">
          <el-select v-model="j.type" style="width:100px">
            <el-option label="INNER" value="INNER" />
            <el-option label="LEFT" value="LEFT" />
          </el-select>
          <el-select v-model="j.table" filterable placeholder="关联表" style="width:180px" @change="onJoinTable(j)">
            <el-option v-for="t in tables" :key="t" :label="t" :value="t" />
          </el-select>
          <el-input v-model="j.alias" placeholder="别名" style="width:72px" />
          <span class="join-on">ON</span>
          <el-select v-model="j.left" filterable allow-create placeholder="已关联字段" style="width:200px">
            <el-option v-for="c in leftOptions(i)" :key="c" :label="c" :value="c" />
          </el-select>
          <span>=</span>
          <el-select v-model="j.right" filterable allow-create placeholder="新表字段" style="width:200px">
            <el-option v-for="c in rightOptions(j)" :key="c" :label="c" :value="c" />
          </el-select>
          <el-button link type="danger" @click="joinForm.joins.splice(i, 1)">移除</el-button>
        </div>
        <el-button link type="primary" @click="addJoin">加一张表</el-button>
        <div class="section-title" style="margin-top:12px">输出字段</div>
        <el-checkbox-group v-model="outputExprs">
          <el-checkbox v-for="f in fieldOptions" :key="f" :label="f">{{ f }}</el-checkbox>
        </el-checkbox-group>
      </el-form>
      <div class="toolbar" style="margin:12px 0">
        <el-button type="primary" :loading="joinLoading" @click="runJoin">查询并展示</el-button>
        <el-button :disabled="!joinSql" @click="saveJoin">保存为数据集</el-button>
        <span v-if="joinRows.length" class="hint">本次 {{ joinRows.length }} 行<span v-if="joinTruncated">，已到上限</span>，金额合计 {{ money(joinTotal) }}</span>
      </div>
      <div v-if="regionBars.length" class="join-bars">
        <div v-for="b in regionBars" :key="b.region" class="join-bar">
          <span class="join-bar-name">{{ b.region }}</span>
          <div class="join-bar-track"><div class="join-bar-fill" :style="{ width: b.pct + '%' }"></div></div>
          <span class="join-bar-val">{{ money(b.amount) }}</span>
        </div>
      </div>
      <el-input v-if="joinSql" :model-value="joinSql" type="textarea" :rows="5" readonly class="mono" style="margin:12px 0" />
      <el-table v-if="joinRows.length" :data="joinRows.slice(0, 80)" border size="small" max-height="320">
        <el-table-column type="index" label="#" width="50" />
        <el-table-column v-for="c in joinCols" :key="c" :prop="c" :label="c" min-width="110" show-overflow-tooltip />
      </el-table>
    </el-dialog>

    <!-- 预览 -->
    <el-dialog v-model="previewDialog" title="数据集预览" width="900px" top="5vh">
      <div class="toolbar" style="margin-bottom:12px">
        <span class="hint">共 {{ previewRows.length }} 行</span>
      </div>
      <el-table :data="previewRows.slice(0,100)" border size="small" max-height="560">
        <el-table-column type="index" label="#" width="50" />
        <el-table-column v-for="c in previewCols" :key="c" :prop="c" :label="c" min-width="110" show-overflow-tooltip />
      </el-table>
    </el-dialog>
  </div>
</template>

<script setup>
import { ref, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, Refresh, Connection } from '@element-plus/icons-vue'
import { api } from '../api'

const list = ref([]); const sources = ref([]); const loading = ref(false)
const dialog = ref(false); const previewDialog = ref(false)
const saving = ref(false); const previewLoading = ref(false)
const previewRows = ref([]); const previewCols = ref([])
const form = ref({ type:'sql', cacheSeconds:0 })

const AS_NAME = {
  'o.order_date': 'order_date', 'c.region': 'region', 'c.province': 'province', 'c.channel': 'channel',
  'c.level': 'customer_level', 'c.name': 'customer_name', 'p.category': 'category', 'p.name': 'product',
  'l.quantity': 'quantity', 'l.amount': 'amount', 'l.cost': 'cost'
}
const DEFAULT_FIELDS = Object.keys(AS_NAME)
const joinDialog = ref(false)
const joinLoading = ref(false)
const tables = ref([])
const colMap = ref({})
const joinSql = ref('')
const joinRows = ref([])
const joinCols = ref([])
const joinTruncated = ref(false)
const outputExprs = ref([...DEFAULT_FIELDS])
const joinForm = ref(defaultJoin())

function defaultJoin() {
  return {
    datasourceId: 1,
    base: 'demo_order_line',
    alias: 'l',
    joins: [
      { type: 'INNER', table: 'demo_order', alias: 'o', left: 'l.order_no', right: 'o.order_no' },
      { type: 'INNER', table: 'demo_customer', alias: 'c', left: 'o.customer_id', right: 'c.id' },
      { type: 'INNER', table: 'demo_product', alias: 'p', left: 'l.sku', right: 'p.sku' }
    ]
  }
}
const fieldOptions = computed(() => {
  const items = [{ alias: joinForm.value.alias, table: joinForm.value.base }]
  for (const j of joinForm.value.joins) items.push(j)
  const opts = []
  for (const it of items) {
    if (!it.alias || !it.table) continue
    for (const c of (colMap.value[it.table] || [])) opts.push(it.alias + '.' + c)
  }
  return opts
})
const joinTotal = computed(() => joinRows.value.reduce((s, r) => s + (Number(r.amount) || 0), 0))
const regionBars = computed(() => {
  const map = new Map()
  for (const r of joinRows.value) {
    const k = r.region || '未分区'
    map.set(k, (map.get(k) || 0) + (Number(r.amount) || 0))
  }
  const arr = [...map.entries()].map(([region, amount]) => ({ region, amount })).sort((a, b) => b.amount - a.amount)
  const max = arr[0]?.amount || 1
  return arr.map(x => ({ ...x, pct: Math.max(4, Math.round(x.amount / max * 100)) }))
})
const money = n => Math.round(Number(n) || 0).toLocaleString('zh-CN')

function leftOptions(index) {
  const items = [{ alias: joinForm.value.alias, table: joinForm.value.base }]
  for (let i = 0; i < index; i++) items.push(joinForm.value.joins[i])
  const opts = []
  for (const it of items) {
    for (const c of (colMap.value[it.table] || [])) opts.push(it.alias + '.' + c)
  }
  return opts
}
function rightOptions(j) {
  return (colMap.value[j.table] || []).map(c => (j.alias || 't') + '.' + c)
}
async function ensureCols(table) {
  if (!table || colMap.value[table]) return
  const res = await api.dsColumns(joinForm.value.datasourceId, table)
  colMap.value = { ...colMap.value, [table]: res.data || [] }
}
async function reloadTables() {
  colMap.value = {}
  const res = await api.dsTables(joinForm.value.datasourceId)
  tables.value = res.data || []
}
async function onBase() { await ensureCols(joinForm.value.base) }
async function onJoinTable(j) { await ensureCols(j.table) }
function addJoin() {
  const n = joinForm.value.joins.length + 1
  joinForm.value.joins.push({ type: 'LEFT', table: '', alias: 't' + n, left: '', right: '' })
}
async function openJoin() {
  joinForm.value = defaultJoin()
  joinSql.value = ''
  joinRows.value = []
  joinCols.value = []
  outputExprs.value = [...DEFAULT_FIELDS]
  const ds = sources.value.find(s => s.jdbcUrl) || sources.value[0]
  if (ds) joinForm.value.datasourceId = ds.id
  joinDialog.value = true
  await reloadTables()
  const need = [joinForm.value.base, ...joinForm.value.joins.map(j => j.table)]
  for (const t of need) await ensureCols(t)
  await runJoin()
}
async function runJoin() {
  joinLoading.value = true
  try {
    const columns = outputExprs.value.map(expr => ({ expr, as: AS_NAME[expr] || expr.replace('.', '_') }))
    const res = await api.joinQuery({ ...joinForm.value, columns, limit: 1000 })
    joinSql.value = res.data.sql
    joinRows.value = res.data.rows || []
    joinTruncated.value = !!res.data.truncated
    joinCols.value = joinRows.value.length ? Object.keys(joinRows.value[0]) : columns.map(c => c.as)
    ElMessage.success('已查出 ' + joinRows.value.length + ' 行')
  } catch (e) {} finally { joinLoading.value = false }
}
async function saveJoin() {
  if (!joinSql.value) return
  const sql = 'SELECT * FROM (\n' + joinSql.value + '\n) t WHERE 1=1 ${region_filter} ${date_filter} ${row_filter}'
  const name = '四表关联：订单行×订单×客户×商品'
  const existing = list.value.find(d => d.name === name)
  await api.saveDataset({
    id: existing?.id,
    name,
    type: 'sql',
    datasourceId: joinForm.value.datasourceId,
    sqlText: sql,
    paramsJson: '[{"name":"region","label":"大区","type":"select","defaultValue":""},{"name":"startDate","label":"开始日期","type":"date","defaultValue":""},{"name":"endDate","label":"结束日期","type":"date","defaultValue":""}]',
    cacheSeconds: 0
  })
  ElMessage.success('已保存，可在列表里预览')
  load()
}

const sourceName = id => sources.value.find(s=>s.id===id)?.name || '内置演示库'

async function load() {
  loading.value = true
  try {
    const [d, s] = await Promise.all([api.datasets(), api.datasources()])
    list.value = d.data; sources.value = s.data
  } finally { loading.value=false }
}
function openDialog(row) {
  form.value = row ? {...row} : { type:'sql', cacheSeconds:0, sqlText:'', paramsJson:'[]' }
  previewRows.value = []
  dialog.value = true
}
async function runInDialog() {
  previewLoading.value = true
  try {
    let rows
    if (form.value.id) rows = (await api.queryDataset(form.value.id, {})).data
    // 新建时也要带上所选数据源，否则会落到平台默认测试库
    else rows = (await api.executeSql({ sql: form.value.sqlText, params:{}, datasourceId: form.value.datasourceId })).data
    previewRows.value = rows
    previewCols.value = rows.length ? Object.keys(rows[0]) : []
    ElMessage.success('执行成功')
  } catch(e){} finally { previewLoading.value=false }
}
async function preview(row) {
  const res = await api.queryDataset(row.id, {})
  previewRows.value = res.data
  previewCols.value = res.data.length ? Object.keys(res.data[0]) : []
  previewDialog.value = true
}
async function save() {
  saving.value = true
  try { await api.saveDataset(form.value); ElMessage.success('保存成功'); dialog.value=false; load() }
  catch(e){} finally { saving.value=false }
}
async function extract(row){
  if(row.type==='extract'){
    await api.directDataset(row.id)
    ElMessage.success('已切回直连')
  }else{
    const res=await api.extractDataset(row.id)
    const n=res.data&&res.data.rows!=null?res.data.rows:''
    ElMessage.success('已抽取 '+n+' 行。之后查询走快照，日期和大区筛选仍然生效。要更新快照，先切回直连再抽取')
  }
  load()
}
async function refreshExtract(row){
  const res=await api.extractDataset(row.id)
  ElMessage.success('快照已更新，'+(res.data.rows||0)+' 行，'+(res.data.extractedAt||''))
  load()
}
async function del(row) {
  await ElMessageBox.confirm(`确认删除数据集「${row.name}」？`,'提示',{type:'warning'})
  await api.delDataset(row.id); ElMessage.success('已删除'); load()
}
onMounted(load)
</script>

<style scoped>
.join-row { display:flex; align-items:center; gap:8px; margin-bottom:8px; flex-wrap:wrap; }
.join-on { color:#64748b; font-size:12px; }
.join-bars { display:flex; flex-direction:column; gap:6px; margin-bottom:8px; }
.join-bar { display:flex; align-items:center; gap:8px; }
.join-bar-name { width:48px; font-size:13px; }
.join-bar-track { flex:1; height:14px; background:#e2e8f0; border-radius:7px; overflow:hidden; }
.join-bar-fill { height:100%; background:#2563eb; }
.join-bar-val { width:110px; text-align:right; font-variant-numeric:tabular-nums; font-size:13px; }
</style>
