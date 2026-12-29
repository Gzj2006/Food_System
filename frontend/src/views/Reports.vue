<script setup>
import { computed, ref } from 'vue'
import { currentUser, roleRequest } from '../account.js'
import { yuan } from '../catalog.js'
import { useRequest } from '../useRequest.js'
import RequestState from '../components/RequestState.vue'
const dateString=d=>new Intl.DateTimeFormat('en-CA',{timeZone:'Asia/Shanghai',year:'numeric',month:'2-digit',day:'2-digit'}).format(d)
const from=ref(dateString(new Date(Date.now()-6*86400000))), to=ref(dateString(new Date(Date.now()+86400000)))
const storeId=ref('')
const chosen=ref({})
function search(){chosen.value={from:from.value,to:to.value,storeId:storeId.value}}
search()
const allowed=computed(()=>['MERCHANT','ADMIN'].includes(currentUser.value?.role))
const context=computed(()=>({user:currentUser.value?.id,role:currentUser.value?.role,...chosen.value}))
const {data,loading,error,retry}=useRequest(context,(c,signal)=>allowed.value?roleRequest(
  '/'+(c.role==='ADMIN'?'admin':'merchant')+'/reports/sales',
  {signal,params:{from:c.from,to:c.to,...(c.role==='ADMIN'?{storeId:c.storeId}:{})}}):null)
const max=computed(()=>Math.max(1,...(data.value?.daily??[]).map(d=>d.totalFen)))
</script>
<template>
  <section v-if="allowed" class="workspace">
    <div class="order-row"><h1>{{currentUser.role==='ADMIN'?'平台销售报表':'本店销售报表'}}</h1><RouterLink class="light-button" :to="currentUser.role==='ADMIN'?'/admin':'/merchant'">返回工作台</RouterLink></div>
    <p class="muted">按上海时区的完成日期统计，只计已确认收餐订单。金额包含每笔订单一次配送费。</p>
    <form class="toolbar" @submit.prevent="search">
      <label>开始日 <input v-model="from" type="date" required></label><label>截止日（不含）<input v-model="to" type="date" required></label>
      <label v-if="currentUser.role==='ADMIN'">门店编号 <input v-model="storeId" type="number" min="1" placeholder="留空为全平台"></label>
      <button class="primary-button" :disabled="loading">查询报表</button>
    </form>
    <RequestState :loading="loading" :error="error" @retry="retry">
      <template v-if="data">
        <div class="form-grid">
          <article class="order-card"><small>完成订单</small><h2>{{data.totals.orderCount}} 单</h2></article>
          <article class="order-card"><small>售出份数</small><h2>{{data.totals.portions}} 份</h2></article>
          <article class="order-card"><small>餐费 / 配送费</small><h2>{{yuan(data.totals.dishSalesFen)}} / {{yuan(data.totals.deliveryFeeFen)}}</h2></article>
          <article class="order-card"><small>实收合计（模拟）</small><h2>{{yuan(data.totals.totalFen)}}</h2></article>
        </div>
        <div class="order-card"><h2>每日实收</h2><div v-for="day in data.daily" :key="day.date" class="sales-day">
          <span>{{day.date}}</span><div class="sales-track"><div :style="{width:day.totalFen/max*100+'%'}"></div></div><b>{{yuan(day.totalFen)}}</b>
        </div></div>
        <div class="table-wrap"><table><thead><tr><th>日期</th><th>订单数</th><th>份数</th><th>餐费</th><th>配送费</th><th>实收</th></tr></thead><tbody>
          <tr v-for="day in data.daily" :key="day.date"><td>{{day.date}}</td><td>{{day.orderCount}}</td><td>{{day.portions}}</td><td>{{yuan(day.dishSalesFen)}}</td><td>{{yuan(day.deliveryFeeFen)}}</td><td>{{yuan(day.totalFen)}}</td></tr>
        </tbody></table></div>
        <h2>菜品销量</h2><div class="table-wrap"><table><thead><tr><th>门店编号</th><th>菜品</th><th>份数</th><th>餐费收入</th></tr></thead><tbody>
          <tr v-for="dish in data.byDish" :key="dish.storeId+':'+dish.dishId"><td>{{dish.storeId}}</td><td>{{dish.dishName}}</td><td>{{dish.portions}}</td><td>{{yuan(dish.dishSalesFen)}}</td></tr>
        </tbody></table></div>
      </template>
    </RequestState>
  </section>
  <p v-else class="request-state">请使用商家或管理员账号登录。</p>
</template>
