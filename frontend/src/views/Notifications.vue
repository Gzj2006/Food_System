<script setup>
import { computed, ref } from 'vue'
import { currentUser, roleRequest } from '../account.js'
import { useRequest } from '../useRequest.js'
import RequestState from '../components/RequestState.vue'
const page=ref(1),busy=ref(false),notice=ref('')
const context=computed(()=>({user:currentUser.value?.id,page:page.value}))
const {data,loading,error,retry}=useRequest(context,(c,signal)=>currentUser.value?.role==='ADMIN'
  ?roleRequest('/admin/mail-tasks',{signal,params:{page:c.page,size:10}}):null)
const states={PENDING:'等待投递',SENDING:'投递中',SENT:'已投递到 SMTP',FAILED:'投递失败'}
const events={DELIVERING:'配送通知',COMPLETED:'收餐回执',REFUNDED:'拒单退款'}
async function resend(id){
  busy.value=true;notice.value=''
  try{await roleRequest('/admin/mail-tasks/'+id+'/retry',{method:'POST'});retry()}
  catch(e){notice.value=e.message}
  finally{busy.value=false}
}
</script>
<template>
  <section v-if="currentUser?.role==='ADMIN'" class="workspace">
    <div class="order-row"><h1>邮件通知任务</h1><RouterLink class="light-button" to="/admin">返回客户管理</RouterLink></div>
    <p v-if="data?.mode==='preview'" class="account-notice">当前为预览模式，任务已保存但不会向外发信。配置 SMTP 后才会实际投递。</p>
    <div class="toolbar"><button class="light-button" :disabled="loading" @click="retry">刷新队列</button><span v-if="notice" role="status">{{notice}}</span></div>
    <RequestState :loading="loading" :error="error" @retry="retry">
      <template v-if="data">
        <div class="table-wrap"><table><thead><tr><th>订单编号</th><th>通知</th><th>收件邮箱</th><th>状态</th><th>尝试次数</th><th>操作</th></tr></thead><tbody>
          <tr v-for="task in data.tasks.items" :key="task.id"><td>{{task.orderId}}</td><td>{{events[task.event]}}</td><td>{{task.recipient}}</td><td>{{states[task.state]}}</td><td>{{task.attempts}}</td>
            <td><button v-if="task.state==='FAILED'" class="light-button" :disabled="busy" @click="resend(task.id)">重新排队</button></td></tr>
        </tbody></table></div>
        <div class="order-row"><button class="light-button" :disabled="page===1" @click="page--">上一页</button><span>共 {{data.tasks.total}} 条</span><button class="light-button" :disabled="page*10>=data.tasks.total" @click="page++">下一页</button></div>
      </template>
    </RequestState>
  </section>
  <p v-else class="request-state">请使用管理员账号登录。</p>
</template>
