<script setup>
import { computed, ref, watch } from 'vue'
import { currentUser, roleRequest } from '../account.js'
import { useRequest } from '../useRequest.js'
import RequestState from '../components/RequestState.vue'
const q=ref(''), enabled=ref(''), page=ref(1), selected=ref(null), type=ref(''), from=ref(''), to=ref(''), logPage=ref(1)
const busy=ref(false), notice=ref('')
const context=computed(()=>({user:currentUser.value?.id,q:q.value,enabled:enabled.value,page:page.value}))
const {data,loading,error,retry}=useRequest(context,(c,signal)=>currentUser.value?.role==='ADMIN'
  ?roleRequest('/admin/customers',{params:{q:c.q,enabled:c.enabled,page:c.page,size:10},signal}):null)
const logContext=computed(()=>({user:currentUser.value?.id,id:selected.value?.id,type:type.value,from:from.value,to:to.value,page:logPage.value}))
const logs=useRequest(logContext,(c,signal)=>c.id&&currentUser.value?.role==='ADMIN'
  ?roleRequest('/admin/customers/'+c.id+'/activities',{signal,params:{type:c.type,from:c.from,to:c.to,page:c.page,size:10}}):null)
watch([q,enabled],()=>{page.value=1})
watch([type,from,to,selected],()=>{logPage.value=1})
watch(()=>currentUser.value?.id,()=>{selected.value=null;notice.value=''})
async function toggle(user){
  if(busy.value)return
  busy.value=true;notice.value=''
  try{await roleRequest('/admin/customers/'+user.id,{method:'PATCH',data:{enabled:!user.enabled}});retry()}
  catch(e){notice.value=e.message}
  finally{busy.value=false}
}
</script>
<template>
  <section v-if="currentUser?.role==='ADMIN'" class="workspace">
    <div class="order-row"><h1>平台客户管理</h1><div class="toolbar"><RouterLink class="light-button" to="/admin/reports">销售报表</RouterLink><RouterLink class="light-button" to="/admin/notifications">邮件任务</RouterLink></div></div>
    <div class="toolbar"><input v-model.trim="q" placeholder="搜索顾客邮箱" aria-label="搜索顾客邮箱" maxlength="80">
      <select v-model="enabled" aria-label="账号状态"><option value="">全部账号</option><option value="true">已启用</option><option value="false">已停用</option></select></div>
    <p v-if="notice" role="status">{{notice}}</p>
    <RequestState :loading="loading" :error="error" @retry="retry">
      <template v-if="data">
        <div class="table-wrap"><table><thead><tr><th>编号</th><th>顾客邮箱</th><th>状态</th><th>操作</th></tr></thead><tbody>
          <tr v-for="user in data.items" :key="user.id"><td>{{user.id}}</td><td>{{user.email}}</td><td>{{user.enabled?'已启用':'已停用'}}</td>
            <td><button class="light-button" :disabled="busy" @click="toggle(user)">{{user.enabled?'停用账号':'启用账号'}}</button><button class="light-button" @click="selected=user">查看日志</button></td></tr>
        </tbody></table></div>
        <p v-if="!data.total">没有匹配的顾客。</p>
        <div class="order-row"><button class="light-button" :disabled="page===1" @click="page--">上一页</button><span>第 {{page}} 页 · 共 {{data.total}} 人</span><button class="light-button" :disabled="page*10>=data.total" @click="page++">下一页</button></div>
      </template>
    </RequestState>
    <section v-if="selected" class="order-card">
      <div class="order-row"><h2>顾客行为记录</h2><button class="light-button" @click="selected=null">收起</button></div>
      <p class="muted">{{selected.email}}</p>
      <div class="toolbar"><select v-model="type" aria-label="日志类型"><option value="">全部类型</option><option value="VIEW">浏览</option><option value="PURCHASE">购买</option></select>
        <label>开始日 <input v-model="from" type="date"></label><label>截止日（不含）<input v-model="to" type="date"></label></div>
      <RequestState :loading="logs.loading.value" :error="logs.error.value" @retry="logs.retry">
        <div v-if="logs.data.value" class="table-wrap"><table><thead><tr><th>时间</th><th>行为</th><th>菜品编号</th><th>订单 / 份数</th></tr></thead><tbody>
          <tr v-for="log in logs.data.value.items" :key="log.id"><td>{{new Date(log.at).toLocaleString('zh-CN')}}</td><td>{{log.type==='VIEW'?'浏览':'购买'}}</td><td>{{log.dishId}}</td><td>{{log.orderId||'—'}} / {{log.quantity||'—'}}</td></tr>
        </tbody></table></div>
        <div v-if="logs.data.value" class="order-row"><button class="light-button" :disabled="logPage===1" @click="logPage--">上一页</button><span>共 {{logs.data.value.total}} 条</span><button class="light-button" :disabled="logPage*10>=logs.data.value.total" @click="logPage++">下一页</button></div>
      </RequestState>
    </section>
  </section>
  <p v-else class="request-state">请使用管理员账号登录。</p>
</template>
