const EMPTY = {version:0,title:'Sem novidades',subtitle:'Aguardando retorno',style:'dark',variant:'card'};
const HEX = /^[0-9a-f]{64}$/;
const POLICY = /[\u0000-\u001F\u007F-\u009F\u2028-\u202E\u2066-\u2069]/u;
const enc = new TextEncoder();
const MAX_BODY = 2048;

function json(data, status=200, headers={}) {
  return new Response(JSON.stringify(data), {status,headers:{'content-type':'application/json; charset=utf-8',
    'cache-control':'private, no-store','x-content-type-options':'nosniff',...headers}});
}
function equal(a,b) {
  if (typeof b !== 'string' || !HEX.test(b)) return false;
  let d=0;
  for(let i=0;i<64;i++) d|=a.charCodeAt(i)^b.charCodeAt(i);
  return d===0;
}
async function access(req,env) {
  const match=/^Bearer ([a-f0-9]{64})$/i.exec(req.headers.get('authorization') || '');
  if (!match || !HEX.test(match[1])) return null;
  const digest=Array.from(new Uint8Array(await crypto.subtle.digest('SHA-256',enc.encode(match[1]))),
    x=>x.toString(16).padStart(2,'0')).join('');
  if (equal(digest,env.ADMIN_SHA256)) return 'admin';
  if (equal(digest,env.DEVICE_SHA256)) return 'device';
  return null;
}
function parse(value) {
  if (!value || typeof value!=='object' || Array.isArray(value) ||
      Object.keys(value).sort().join(',')!=='style,subtitle,title,variant') return null;
  if (typeof value.title!=='string' || typeof value.subtitle!=='string' ||
      !['dark','light'].includes(value.style) || !['card','avatar'].includes(value.variant)) return null;
  if (POLICY.test(value.title)||POLICY.test(value.subtitle)) return null;
  const title=value.title.trim(), subtitle=value.subtitle.trim();
  if (!title || title.length>42 || subtitle.length>90) return null;
  return {title,subtitle,style:value.style,variant:value.variant};
}
async function read(req,validate=parse) {
  const reported=Number(req.headers.get('content-length') || 0);
  if (reported>MAX_BODY) return {error:413};
  const reader=req.body?.getReader();
  if (!reader) return {error:400};
  const decoder=new TextDecoder('utf-8',{fatal:true}); let count=0,body='';
  try {
    for(;;){
      const {done,value}=await reader.read(); if(done) break;
      count+=value.byteLength;
      if(count>MAX_BODY){await reader.cancel();return {error:413};}
      body+=decoder.decode(value,{stream:true});
    }
    body+=decoder.decode();
    const value=validate(JSON.parse(body)); return value ? {value}:{error:400};
  } catch {return {error:400};}
  finally {reader.releaseLock();}
}
const digestHex = async code => Array.from(new Uint8Array(await crypto.subtle.digest('SHA-256',enc.encode(code))),
  b=>b.toString(16).padStart(2,'0')).join('');
function grantRequest(input) {
  return input && typeof input==='object' && !Array.isArray(input) &&
    Object.keys(input).length===1 && typeof input.code==='string' && HEX.test(input.code) ? input.code:null;
}
async function redeem(req,env) {
  if(req.method!=='POST') return json({error:'method_not_allowed'},405,{allow:'POST'});
  if(!/^application\/json(?:\s*;.*)?$/i.test(req.headers.get('content-type')||''))
    return json({error:'unsupported_content_type'},415);
  const {value:code,error}=await read(req,grantRequest);
  if(error) return json({error:error===413?'body_too_large':'invalid_invite'},error);
  try {
    const digest=await digestHex(code);
    const row=await env.WIDGET_DB.prepare(`DELETE FROM widget_pair_grants
      WHERE digest=? AND expires_at>=unixepoch() RETURNING iv,box`).bind(digest).first();
    return row ? json(row) : json({error:'expired_or_used'},410);
  } catch {return json({error:'unavailable'},503);}
}
export default {async fetch(req,env) {
  const url = new URL(req.url);
  if(url.pathname === "/v1/pair/redeem" && !url.search) return redeem(req,env);
  if(url.pathname!=='/v1/widget' || url.search) return json({error:'not_found'},404);
  if(!['GET','PUT'].includes(req.method)) return json({error:'method_not_allowed'},405,{allow:'GET, PUT'});
  const role=await access(req,env);
  if(!role || (req.method==='PUT' && role!=='admin')) return json({error:'unauthorized'},401);
  try {
    if(req.method==='GET') {
      const row=await env.WIDGET_DB.prepare('SELECT version,title,subtitle,style,variant FROM widget WHERE id=1').first();
      return json(row || EMPTY);
    }
    if(!/^application\/json(?:\s*;.*)?$/i.test(req.headers.get('content-type')||'')) return json({error:'unsupported_content_type'},415);
    const {value,error}=await read(req);
    if(error) return json({error:error===413?'body_too_large':'invalid_config'},error);
    const saved=await env.WIDGET_DB.prepare(`INSERT INTO widget (id,version,title,subtitle,style,variant)
      VALUES (1,1,?,?,?,?) ON CONFLICT(id) DO UPDATE SET version=widget.version+1,
      title=excluded.title,subtitle=excluded.subtitle,style=excluded.style,variant=excluded.variant
      RETURNING version,title,subtitle,style,variant`).bind(value.title,value.subtitle,value.style,value.variant).first();
    return saved ? json(saved):json({error:'unavailable'},503);
  } catch {return json({error:'unavailable'},503);}
}};
