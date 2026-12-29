import assert from 'node:assert/strict'
import net from 'node:net'
import { mkdir, writeFile } from 'node:fs/promises'
import { setTimeout as delay } from 'node:timers/promises'

// Run against a disposable local test database and the matching application settings.
const origin = process.env.WAIMAI_TEST_API_URL || 'http://127.0.0.1:8080'
if (!['127.0.0.1','localhost','[::1]'].includes(new URL(origin).hostname)) throw Error('综合验收只允许本地测试服务')
const received = []
const sockets = new Set()
const smtp = net.createServer(socket => {
  sockets.add(socket)
  socket.on('close', () => sockets.delete(socket))
  socket.on('error', () => {})
  socket.setEncoding('utf8')
  socket.write('220 local-test ESMTP\r\n')
  let buffer = '', content = '', data = false
  socket.on('data', chunk => {
    buffer += chunk
    let end
    while ((end = buffer.indexOf('\r\n')) >= 0) {
      const line = buffer.slice(0,end); buffer = buffer.slice(end+2)
      if (data) {
        if (line === '.') { received.push(content); content=''; data=false; socket.write('250 accepted\r\n') }
        else content += line + '\n'
      } else if (/^EHLO|^HELO/i.test(line)) socket.write('250-local-test\r\n250 8BITMIME\r\n')
      else if (/^DATA/i.test(line)) { data=true; socket.write('354 end with dot\r\n') }
      else if (/^QUIT/i.test(line)) { socket.end('221 bye\r\n') }
      else socket.write('250 ok\r\n')
    }
  })
})
await new Promise((resolve,reject) => { smtp.once('error',reject); smtp.listen(33451,'127.0.0.1',resolve) })
const checks=[]
function check(name,fn) { fn(); checks.push(name); console.log('PASS ' + name) }
async function api(path,{method='GET',data,token,key,expected=200}={}) {
  const res=await fetch(origin+'/api/v1'+path,{method,headers:{
    ...(data!==undefined?{'Content-Type':'application/json'}:{}),
    ...(token?{Authorization:'Bearer '+token}:{}),...(key?{'Idempotency-Key':key}:{}),
  },body:data===undefined?undefined:JSON.stringify(data)})
  const body=res.status===204?null:await res.json()
  if (Array.isArray(expected)) {
    assert.ok(expected.includes(res.status),method+' '+path+' '+JSON.stringify(body))
    return { status:res.status,body }
  }
  assert.equal(res.status,expected,method+' '+path+' '+JSON.stringify(body))
  return body
}
async function login(email,password) { return (await api('/auth/login',{method:'POST',data:{email,password}})).accessToken }
async function customer() {
  const data={email:'acceptance-'+crypto.randomUUID()+'@example.test',password:crypto.randomUUID()}
  await api('/auth/register',{method:'POST',data,expected:201})
  return login(data.email,data.password)
}
const parallel=fn=>Promise.all(Array.from({length:8},fn))
const post=(path,token,data)=>api(path,{method:'POST',token,data})
try {
  for (const key of ['WAIMAI_TEST_MERCHANT_EMAIL','WAIMAI_TEST_MERCHANT_PASSWORD','WAIMAI_TEST_ADMIN_EMAIL','WAIMAI_TEST_ADMIN_PASSWORD'])
    assert.ok(process.env[key], '缺少 '+key)
  const merchant=await login(process.env.WAIMAI_TEST_MERCHANT_EMAIL,process.env.WAIMAI_TEST_MERCHANT_PASSWORD)
  const admin=await login(process.env.WAIMAI_TEST_ADMIN_EMAIL,process.env.WAIMAI_TEST_ADMIN_PASSWORD)
  const c=await customer(), outsider=await customer()
  const user=await api('/auth/me',{token:c})
  const store=await api('/merchant/store',{token:merchant})
  const date=new Intl.DateTimeFormat('en-CA',{timeZone:'Asia/Shanghai',year:'numeric',month:'2-digit',day:'2-digit'})
  const from=date.format(new Date()),to=date.format(new Date(Date.now()+86400000))
  const reportPath='/merchant/reports/sales?from='+from+'&to='+to
  const baseline=await api(reportPath,{token:merchant})
  const item=await api('/merchant/dishes',{method:'POST',token:merchant,expected:201,data:{
    name:'综合验收餐品',category:'验收',priceFen:Math.max(2200,store.minOrderFen),stock:100,status:'ON_SALE',
  }})
  await api('/dishes/'+item.id,{token:c})
  await api('/carts/'+store.id+'/items/43',{method:'PUT',token:c,data:{quantity:1}})
  const input={storeId:store.id,items:[{dishId:item.id,quantity:2,priceFen:item.priceFen}],deliveryFeeFen:store.deliveryFeeFen,
    shipping:{recipient:'测试顾客',phone:'13800000000',address:'示例取餐点'},note:'自动验收'}
  async function place(key) {
    return api('/orders',{method:'POST',token:c,key,data:input,expected:201})
  }
  await api('/carts/'+store.id+'/items/'+item.id,{method:'PUT',token:c,data:{quantity:2}})
  const key=crypto.randomUUID()
  const order=await place(key)
  const repeats=await parallel(()=>api('/orders',{method:'POST',token:c,key,data:input}))
  check('重复下单只生成原订单',()=>assert.ok(repeats.every(o=>o.id===order.id)))
  const stock=await api('/dishes/'+item.id)
  check('只扣减两份库存',()=>assert.equal(stock.stock,98))
  const cart=await api('/carts/'+store.id,{token:c})
  assert.ok(cart.items.some(i=>i.dishId===43))
  await api('/orders/'+order.id,{token:outsider,expected:404})
  const payments=await parallel(()=>post('/orders/'+order.id+'/pay',c))
  check('八次并发付款只有一条流水',()=>assert.equal(new Set(payments.map(p=>p.paymentNo)).size,1))
  await api('/orders/'+order.id+'/confirm',{method:'POST',token:c,expected:409})
  await parallel(()=>post('/merchant/orders/'+order.id+'/accept',merchant))
  await post('/merchant/orders/'+order.id+'/dispatch',merchant,{courierName:'测试配送员',courierPhone:'13800000000'})
  await post('/merchant/orders/'+order.id+'/deliver',merchant)
  await parallel(()=>post('/orders/'+order.id+'/confirm',c))
  const finished=await api('/orders/'+order.id,{token:c})
  check('完整履约和重复收餐只保留六条状态事件',()=>assert.equal(finished.events.length,6))
  const logs=await api('/admin/customers/'+user.id+'/activities?type=PURCHASE',{token:admin})
  check('重复付款只记一条购买日志',()=>assert.equal(logs.total,1))
  const report=await api(reportPath,{token:merchant})
  check('完成订单进入报表且配送费只计一次',()=>{
    assert.equal(report.totals.totalFen-baseline.totals.totalFen,finished.totalFen)
    assert.equal(report.totals.deliveryFeeFen-baseline.totals.deliveryFeeFen,store.deliveryFeeFen)
    assert.equal(report.totals.orderCount-baseline.totals.orderCount,1)
    assert.equal(report.totals.portions-baseline.totals.portions,2)
  })
  await api('/carts/'+store.id+'/items/'+item.id,{method:'PUT',token:c,data:{quantity:2}})
  const rejected=await place(crypto.randomUUID())
  await post('/orders/'+rejected.id+'/pay',c)
  await parallel(()=>post('/merchant/orders/'+rejected.id+'/reject',merchant,{reason:'验收拒单退款'}))
  const refund=await api('/orders/'+rejected.id,{token:c})
  check('并发退款只有一条原额退款流水',()=>{
    assert.equal(refund.payments.filter(p=>p.kind==='REFUND').length,1)
    assert.equal(refund.payments.find(p=>p.kind==='REFUND').amountFen,refund.totalFen)
  })
  assert.equal((await api('/dishes/'+item.id)).stock,98)
  assert.deepEqual((await api(reportPath,{token:merchant})).totals,report.totals)
  const last=await api('/merchant/dishes',{method:'POST',token:merchant,expected:201,data:{
    name:'最后一份并发验收',category:'验收',priceFen:item.priceFen,stock:1,status:'ON_SALE',
  }})
  const competitors=[c,outsider]
  for(const token of competitors) await api('/carts/'+store.id+'/items/'+last.id,{method:'PUT',token,data:{quantity:1}})
  const competition=await Promise.all(competitors.map(token=>api('/orders',{
    method:'POST',token,key:crypto.randomUUID(),data:{...input,items:[{dishId:last.id,quantity:1,priceFen:last.priceFen}]},expected:[201,409],
  })))
  check('两人竞争最后一份只有一人下单成功',()=>assert.equal(competition.filter(r=>r.status===201).length,1))
  const winningIndex=competition.findIndex(r=>r.status===201), winning=competition[winningIndex].body
  const owner=competitors[winningIndex]
  const competingActions=await Promise.all(['pay','cancel'].map(action=>api('/orders/'+winning.id+'/'+action,{
    method:'POST',token:owner,expected:[200,409],
  })))
  check('付款和取消并发时只有一个操作生效',()=>assert.equal(competingActions.filter(r=>r.status===200).length,1))
  const final=await api('/orders/'+winning.id,{token:owner})
  assert.equal((await api('/dishes/'+last.id)).stock,final.state==='PAID'?0:1)
  assert.equal(final.payments.length,final.state==='PAID'?1:0)
  await api('/admin/customers/'+user.id,{method:'PATCH',token:admin,data:{enabled:false}})
  await api('/orders',{token:c,expected:401})
  check('禁用顾客立即撤销会话',()=>{})
  for(let i=0;i<40&&received.length<3;i++) await delay(500)
  check('本地 SMTP 实际接收配送、收餐和退款三封通知',()=>assert.equal(received.length,3))
  const texts=received.map(mail=>{
    const boundary=mail.indexOf('\n\n'),header=mail.slice(0,boundary),body=mail.slice(boundary+2)
    if(/Content-Transfer-Encoding: base64/i.test(header))return Buffer.from(body,'base64').toString('utf8')
    if(/Content-Transfer-Encoding: quoted-printable/i.test(header))
      return Buffer.from(body.replace(/=\n/g,'').replace(/=([0-9a-f]{2})/gi,(_,hex)=>String.fromCharCode(parseInt(hex,16))),'latin1').toString('utf8')
    return body
  })
  check('邮件内容与配送、收餐、退款事件对应',()=>{
    for(const phrase of ['商家已出餐配送','已收到您的收餐确认','商家已拒单'])
      assert.ok(texts.some(text=>text.includes(phrase)))
    assert.ok(texts.every(text=>text.includes('/orders/')))
  })
  await mkdir('artifacts',{recursive:true})
  await writeFile('artifacts/验收结果.json',JSON.stringify({at:new Date().toISOString(),checks,mailCount:received.length},null,2))
  console.log('综合验收完成，结果保存在 artifacts/验收结果.json')
} finally {
  if(!process.argv.includes('--keep-smtp')) {
    for(const socket of sockets)socket.destroy()
    await new Promise(resolve=>smtp.close(resolve))
  } else console.log('本地 SMTP 接收器继续运行在 127.0.0.1:33451，可用于页面验收。')
}
