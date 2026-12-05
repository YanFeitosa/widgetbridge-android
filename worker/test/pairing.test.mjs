import test from 'node:test';
import assert from 'node:assert/strict';
import {createDecipheriv,createHash} from 'node:crypto';
import {execFileSync} from 'node:child_process';
import {mkdtempSync,readFileSync,writeFileSync,rmSync} from 'node:fs';
import {tmpdir} from 'node:os';
import {join} from 'node:path';
import {fileURLToPath} from 'node:url';
import {DatabaseSync} from 'node:sqlite';
import worker from '../src/worker.mjs';

test('issued invitation is encrypted, scoped, expiring and consumed once',async t=>{
  const tmp=mkdtempSync(join(tmpdir(),'widgetbridge-test-'));
  const db=new DatabaseSync(':memory:');
  t.after(()=>{db.close();rmSync(tmp,{recursive:true,force:true});});
  const origin='https://example.account.workers.dev', token='ae'.repeat(32);
  const tokenPath=join(tmp,'device.token'), sqlPath=join(tmp,'grant.sql');
  writeFileSync(tokenPath,token+'\n',{mode:0o600});
  const script=fileURLToPath(new URL('../scripts/mint-invite.mjs',import.meta.url));
  const link=new URL(execFileSync(process.execPath,[script,origin,tokenPath,sqlPath],{encoding:'utf8'}).trim());
  assert.equal(link.pathname,'/conectar');
  const [scope,secret]=link.hash.slice(1).split('.');
  assert.equal(Buffer.from(scope,'base64url').toString('ascii'),origin);
  assert.match(secret,/^[a-f0-9]{64}$/);
  const sql=readFileSync(sqlPath,'utf8');
  assert.ok(!sql.includes(secret) && !sql.includes(token) && !link.href.includes(token));
  db.exec(readFileSync(new URL('../migrations/0002_pair_grants.sql',import.meta.url),'utf8'));
  db.exec(sql);
  const env={WIDGET_DB:{prepare(sql){
    const stmt=db.prepare(sql);
    return {bind(...args){return {async first(){return stmt.get(...args)||null;}};}};
  }}};
  const req=(data)=>worker.fetch(new Request(origin+'/v1/pair/redeem',
    {method:'POST',headers:{'content-type':'application/json'},body:JSON.stringify(data)}),env);
  assert.equal((await req({code:secret,extra:true})).status,400);
  const pair=await Promise.all([req({code:secret}),req({code:secret})]);
  assert.deepEqual(pair.map(r=>r.status).sort(),[200,410]);
  const {box,iv}=await pair.find(r=>r.status===200).json();
  const bytes=Buffer.from(box,'base64url');
  const cipher=createDecipheriv('aes-256-gcm',Buffer.from(secret,'hex'),Buffer.from(iv,'base64url'));
  cipher.setAAD(Buffer.from('widgetbridge-invite-v1','ascii'));
  cipher.setAuthTag(bytes.subarray(-16));
  assert.equal(Buffer.concat([cipher.update(bytes.subarray(0,-16)),cipher.final()]).toString('utf8'),
    'jackwidgets:v1:'+origin+'/v1/widget|'+token);
  const expired='8c'.repeat(32), digest=createHash('sha256').update(expired).digest('hex');
  db.prepare('INSERT INTO widget_pair_grants VALUES(?,?,?,unixepoch()-1)').run(digest,iv,box);
  assert.equal((await req({code:expired})).status,410);
});
