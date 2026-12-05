import test from 'node:test';
import assert from 'node:assert/strict';
import {createHash} from 'node:crypto';
import {readFileSync} from 'node:fs';
import {DatabaseSync} from 'node:sqlite';
import worker from '../src/worker.mjs';
const migration = readFileSync(new URL('../migrations/0001_init.sql',import.meta.url),'utf8');
const admin='ab'.repeat(32), device='12'.repeat(32);
const payload={title:'Entrevista (teste)',subtitle:'Até seg., 18h',style:'dark',variant:'card'};
const sha=x=>createHash('sha256').update(x).digest('hex');
function suite(t) {
  const db=new DatabaseSync(':memory:'); t.after(()=>db.close()); db.exec(migration);
  const env={ADMIN_SHA256:sha(admin), DEVICE_SHA256:sha(device), WIDGET_DB:{prepare(sql){
    const stmt=db.prepare(sql); return {async first(){return stmt.get()||null;},bind(...params){return {async first(){return stmt.get(...params)||null;}};}};
  }}};
  const request=(method,token,body,extra={})=>worker.fetch(new Request('https://example.test/v1/widget'+(extra.query||''),{
    method, headers:{...(token?{authorization:'Bearer '+token}:{}),...(body===undefined?{}:{'content-type':extra.contentType||'application/json'})},
    body:body===undefined?undefined:typeof body==='string'?body:JSON.stringify(body)
  }),env);
  return {request,env};
}
test('isolates privileges and prevents caching',async t=>{
  const {request}=suite(t);
  assert.equal((await request('GET')).status,401);
  assert.equal((await request('GET','ff'.repeat(32))).status,401);
  assert.equal((await request('PUT',device,payload)).status,401);
  const r=await request('GET',device);
  assert.equal(r.status,200); assert.match(r.headers.get('cache-control'),/no-store/);
  assert.equal((await r.json()).version,0);
});
test('admin alone updates and device observes versioned replacement',async t=>{
  const {request}=suite(t);
  assert.deepEqual(await (await request('PUT',admin,payload)).json(),{version:1,...payload});
  const next={...payload,subtitle:'Até ter., 12h',style:'light'};
  assert.deepEqual(await (await request('PUT',admin,next)).json(),{version:2,...next});
  assert.deepEqual(await (await request('GET',device)).json(),{version:2,...next});
});
test('invalid data do not mutate card',async t=>{
  const {request}=suite(t);
  for(const invalid of [{...payload,title:'A'.repeat(43)},{...payload,subtitle:'x\ny'},{...payload,version:99},{...payload,url:'https://example.test'},{...payload,variant:'run'}]) {
    assert.equal((await request('PUT',admin,invalid)).status,400);
  }
  assert.equal((await request('PUT',admin,'{')).status,400);
  assert.equal((await request('PUT',admin,{...payload,subtitle:'X'.repeat(3000)})).status,413);
  assert.equal((await request('PUT',admin,payload,{contentType:'text/plain'})).status,415);
  assert.equal((await request('GET',device,undefined,{query:'?x=1'})).status,404);
  assert.equal((await request('POST',admin,payload)).status,405);
  assert.equal((await (await request('GET',device)).json()).version,0);
});
test('unconfigured secrets fail closed',async t=>{
  const {request,env}=suite(t); delete env.ADMIN_SHA256; delete env.DEVICE_SHA256;
  assert.equal((await request('GET',device)).status,401);
  assert.equal((await request('PUT',admin,payload)).status,401);
});
