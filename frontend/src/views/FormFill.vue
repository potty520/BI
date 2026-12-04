<template>
  <div>
    <div class="page-card">
      <div class="page-header">
        <div><h3 class="page-title">数据填报</h3>
          <div class="page-desc">表单录入、必填/类型/正则校验、批量提交入库事务、暂存</div></div>
        <div class="toolbar">
          <el-select v-model="formId" style="width:180px"><el-option :value="1" label="销售订单填报"/></el-select>
          <el-button @click="loadTableData"><el-icon><Refresh /></el-icon>刷新数据</el-button>
        </div>
      </div>
      <el-tabs v-model="tab">
        <el-tab-pane label="填报录入" name="fill">
          <el-alert type="info" :closable="false" style="margin-bottom:14px">
            录入后点「提交审核」。审核人在「审批」里通过后，数据才会写入业务表；驳回后可以改完再交。
          </el-alert>
          <el-table :data="records" border size="small">
            <el-table-column type="index" label="#" width="50"/>
            <el-table-column v-for="f in fields" :key="f.field" :label="f.label+(f.required?' *':'')" :min-width="f.type==='date'?150:130">
              <template #default="{row}">
                <el-select v-if="f.type==='select'" v-model="row[f.field]" style="width:100%" placeholder="请选择">
                  <el-option v-for="o in f.options||[]" :key="o" :label="o" :value="o"/>
                </el-select>
                <el-date-picker v-else-if="f.type==='date'" v-model="row[f.field]" type="date" value-format="YYYY-MM-DD" style="width:100%" placeholder="选择日期"/>
                <el-input-number v-else-if="f.type==='number'" v-model="row[f.field]" :min="f.min" style="width:100%" controls-position="right"/>
                <el-input v-else v-model="row[f.field]" placeholder="请输入"/>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="80" fixed="right"><template #default="{row,$index}"><el-button link type="danger" @click="records.splice($index,1)">删除</el-button></template></el-table-column>
          </el-table>
          <div class="toolbar" style="margin-top:14px">
            <el-button @click="addRow"><el-icon><Plus /></el-icon>添加一行</el-button>
            <el-button @click="saveDraft"><el-icon><FolderChecked /></el-icon>暂存草稿</el-button>
            <el-button @click="pickExcel">导入 Excel</el-button>
            <input ref="excelFile" type="file" accept=".xlsx" hidden @change="onImport" />
            <el-button type="primary" @click="submitReview" :loading="submitting"><el-icon><Upload /></el-icon>提交审核</el-button>
            <span class="hint">已录入 {{ records.length }} 行</span>
          </div>
        </el-tab-pane>
        <el-tab-pane label="审批" name="flow">
          <el-table :data="entries" border size="small">
            <el-table-column prop="id" label="单号" width="80"/>
            <el-table-column label="状态" width="100"><template #default="{row}">{{ statusText(row.status) }}</template></el-table-column>
            <el-table-column prop="submitter" label="提交人" width="120"/>
            <el-table-column prop="reviewer" label="审核人" width="120"/>
            <el-table-column prop="remark" label="意见" min-width="160"/>
            <el-table-column label="操作" width="220">
              <template #default="{row}">
                <el-button v-if="row.status==='submitted'" link type="success" @click="review(row,'approved')">通过并入库</el-button>
                <el-button v-if="row.status==='submitted'" link type="danger" @click="review(row,'rejected')">驳回</el-button>
                <el-button v-if="row.status==='draft'||row.status==='rejected'" link @click="editEntry(row)">改后再交</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
        <el-tab-pane label="已入库数据" name="data">
          <el-table :data="tableData.slice(0,100)" border size="small" max-height="560">
            <el-table-column v-for="c in tableCols" :key="c" :prop="c" :label="c" min-width="110" show-overflow-tooltip/>
          </el-table>
          <div class="hint" style="margin-top:8px">共 {{ tableData.length }} 条记录（LIMIT 200）</div>
        </el-tab-pane>
      </el-tabs>
    </div>
  </div>
</template>

<script setup>
import { ref, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, Refresh, FolderChecked, Upload } from '@element-plus/icons-vue'
import { api } from '../api'

const formId=ref(1), tab=ref('fill'), submitting=ref(false)
const fields=ref([]), records=ref([{}]), tableData=ref([]), tableCols=ref([]), entries=ref([])
const excelFile=ref(null)
function addRow(){ records.value.push({}) }
function pickExcel(){ excelFile.value && excelFile.value.click() }
async function saveDraft(){
  await api.saveFormEntry(formId.value,{status:'draft',payload:JSON.stringify(records.value),remark:'草稿'})
  ElMessage.success('草稿已保存')
  loadEntries()
}
async function onImport(e){
  const file=e.target.files && e.target.files[0]
  e.target.value=''
  if(!file) return
  const res=await api.importForm(formId.value, file)
  ElMessage.success(res.data.message || '已导入')
  loadTableData(); loadEntries()
}
function statusText(s){ return {draft:'草稿',submitted:'待审核',approved:'已入库',rejected:'已驳回'}[s]||s }
function editEntry(row){
  try{ const rows=JSON.parse(row.payloadJson||'[]'); records.value=rows.length?rows:[{}] }catch(e){ records.value=[{}] }
  tab.value='fill'
}
async function review(row, status){
  const title=status==='approved'?'通过并入库':'驳回'
  const { value } = await ElMessageBox.prompt(status==='approved'?'通过意见，确认后写入业务表':'驳回原因', title, { inputValue: status==='approved'?'通过':'请修改后重提' })
  await api.reviewFormEntry(row.id,{status, remark:value})
  ElMessage.success(status==='approved'?'已通过并入库':'已驳回')
  loadEntries()
  if(status==='approved') loadTableData()
}
async function loadEntries(){ entries.value=(await api.formEntries(formId.value)).data || [] }
async function loadForm(){
  const res=await api.form(formId.value)
  fields.value=JSON.parse(res.data.fieldsJson||'[]')
  const draft=localStorage.getItem('rbi_form_draft')
  if(draft){ try{ const d=JSON.parse(draft); if(d.length) records.value=d }catch(e){} }
}
async function submitReview(){
  if(!records.value.length){ ElMessage.warning('先录入一行'); return }
  submitting.value=true
  try{
    await api.saveFormEntry(formId.value,{status:'submitted', payload:JSON.stringify(records.value), remark:'提交审核'})
    ElMessage.success('已提交审核，通过后才会入库')
    localStorage.removeItem('rbi_form_draft')
    records.value=[{}]
    loadEntries()
  }catch(e){}finally{submitting.value=false}
}
async function loadTableData(){
  const res=await api.formTableData(formId.value)
  tableData.value=res.data.rows
  tableCols.value=res.data.rows.length?Object.keys(res.data.rows[0]):[]
}
onMounted(()=>{ loadForm(); loadEntries() })
</script>
