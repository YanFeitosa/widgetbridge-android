import {createCipheriv,createHash,randomBytes} from 'node:crypto';
import {readFileSync,writeFileSync} from 'node:fs';
const [origin,tokenPath,sqlPath]=process.argv.slice(2);
const workersOrigin=/^https:\/\/[a-z0-9](?:[a-z0-9-]*[a-z0-9])?(?:\.[a-z0-9](?:[a-z0-9-]*[a-z0-9])?)+\.workers\.dev$/;
if(process.argv.length!==5 || typeof origin!=='string' || !workersOrigin.test(origin)){
  console.error('Uso: node scripts/mint-invite.mjs https://WORKER.CONTA.workers.dev arquivo-device.token caminho-novo.sql');
  process.exit(2);
}
try {
  const token=readFileSync(tokenPath,'utf8').trim();
  if(!/^[a-f0-9]{64}$/.test(token)) throw Error('invalid');
  const key=randomBytes(32), code=key.toString('hex'), iv=randomBytes(12);
  const digest=createHash('sha256').update(code,'ascii').digest('hex');
  const cipher=createCipheriv('aes-256-gcm',key,iv);
  cipher.setAAD(Buffer.from('widgetbridge-invite-v1','ascii'));
  const sealed=Buffer.concat([cipher.update('jackwidgets:v1:'+origin+'/v1/widget|'+token,'utf8'),cipher.final(),cipher.getAuthTag()]);
  const sql="DELETE FROM widget_pair_grants WHERE expires_at < unixepoch();\n"+
    "INSERT INTO widget_pair_grants (digest,iv,box,expires_at) VALUES ('"+digest+"','"+
    iv.toString('base64url')+"','"+sealed.toString('base64url')+"',unixepoch()+2700);\n";
  writeFileSync(sqlPath,sql,{flag:'wx',mode:0o600});
  const link='https://widgetbridge-link.yanfclaudio2002.workers.dev/conectar#'+Buffer.from(origin,'ascii').toString('base64url')+'.'+code;
  process.stdout.write(link+'\n');
} catch {
  console.error('Não consegui preparar convite. Confira a credencial do aparelho e escolha um arquivo SQL novo numa pasta privada.');
  process.exit(2);
}
