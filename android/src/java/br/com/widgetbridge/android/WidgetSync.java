package br.com.widgetbridge.android;

import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.net.ssl.HttpsURLConnection;

final class WidgetSync {
    static final int JOB_ID = 2170;
    private static final String ALIAS = "jack-widget-device";
    static final int MAX_BYTES = 8192;

    static SharedPreferences state(Context c) { return c.getSharedPreferences("widget", Context.MODE_PRIVATE); }

    private static SecretKey key() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        if (ks.containsAlias(ALIAS)) return (SecretKey) ks.getKey(ALIAS, null);
        KeyGenerator gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        gen.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return gen.generateKey();
    }
    private static boolean saveToken(Context c, String endpoint, String token) throws Exception {
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE,key());
        return state(c).edit().putString("endpoint",endpoint).putString("device_iv",Base64.encodeToString(cipher.getIV(),Base64.NO_WRAP))
            .putString("device_ct",Base64.encodeToString(cipher.doFinal(token.getBytes(StandardCharsets.US_ASCII)),Base64.NO_WRAP)).commit();
    }
    private static String readToken(Context c) throws Exception {
        String stored=state(c).getString("device_ct","");
        if (stored.isEmpty()) return "";
        byte[] iv=Base64.decode(state(c).getString("device_iv",""),Base64.NO_WRAP);
        Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,iv));
        return new String(cipher.doFinal(Base64.decode(stored,Base64.NO_WRAP)),StandardCharsets.US_ASCII);
    }
    static boolean paired(Context c) { return state(c).contains("device_ct"); }
    static CardSpec current(Context c) {
        try { return CardSpec.parse(state(c).getString("card","")); } catch(Exception ignored) { return null; }
    }
    static synchronized String pairLink(Context c, String code) {
        try {
            Pairing config=LinkInvitation.redeem(code);
            if (!saveToken(c,config.endpoint,config.token)) return "O Android não salvou a conexão.";
            String result=get(c,config.endpoint,config.token,true);
            if (result!=null) return "Conexão salva. Tentando receber o card: "+result;
            return null;
        } catch (LinkInvitation.Expired e) {
            return "Este convite expirou ou já foi usado. Peça outro no chat.";
        } catch (Exception e) {
            return "Não consegui abrir este convite. Confere a internet ou pede outro no chat.";
        }
    }
    static synchronized String fetch(Context c) {
        if (!paired(c)) return "Ainda não conectado.";
        try { String endpoint=state(c).getString("endpoint",BuildConfig.BRIDGE_ENDPOINT);
            if (!Pairing.validEndpoint(endpoint)) return "Endereço inválido. Desconecta e gera um novo código.";
            return get(c,endpoint,readToken(c),false); }
        catch(Exception ignored) { return "Não consegui recuperar a conexão. Desconecta e usa um novo convite."; }
    }

    private static String get(Context c,String endpoint,String token,boolean pairing) {
        HttpsURLConnection conn=null;
        try {
            conn=(HttpsURLConnection)new URL(endpoint).openConnection();
            conn.setInstanceFollowRedirects(false);
            conn.setConnectTimeout(6000);
            conn.setReadTimeout(8000);
            conn.setRequestMethod("GET");
            conn.setRequestProperty("Authorization","Bearer "+token);
            conn.setRequestProperty("Accept","application/json");
            conn.setUseCaches(false);
            int status=conn.getResponseCode();
            if(status==401 || status==403) return "Conexão não aceita pelo serviço. Pede um novo convite no ChatGPT.";
            if(status!=200) return "A conexão não respondeu. Tenta novamente.";
            String raw;
            try(InputStream in=conn.getInputStream();ByteArrayOutputStream bytes=new ByteArrayOutputStream()) {
                byte[] b=new byte[1024];
                for(int n;(n=in.read(b))!=-1;) {
                    if(n+bytes.size()>MAX_BYTES) return "Configuração acima do limite.";
                    bytes.write(b,0,n);
                }
                raw=new String(bytes.toByteArray(),StandardCharsets.UTF_8);
            }
            CardSpec incoming=CardSpec.parse(raw), old=current(c);
            
            SharedPreferences.Editor edit=state(c).edit().putLong("synced_at",System.currentTimeMillis());
            boolean changed=pairing || old==null || incoming.version>old.version;
            if(changed) edit.putString("card",raw);
            if(!edit.commit()) return "Não consegui salvar o widget.";
            if(changed) JackWidget.updateAll(c);
            return null;
        } catch(Exception ignored) { return "Não consegui sincronizar. Confere tua conexão e tenta de novo."; }
        finally { if(conn!=null) conn.disconnect(); }
    }
    static synchronized void disconnect(Context c) {
        state(c).edit().clear().commit();
        JobScheduler s=c.getSystemService(JobScheduler.class);
        if(s!=null) s.cancel(JOB_ID);
        JackWidget.updateAll(c);
    }
    static boolean schedule(Context c) {
        try {
            JobScheduler s=c.getSystemService(JobScheduler.class);
            if(s==null) return false;
            if(s.getPendingJob(JOB_ID)!=null) return true;
            int ok=s.schedule(new JobInfo.Builder(JOB_ID,new ComponentName(c,WidgetJob.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(15*60*1000L).setPersisted(true).build());
            return ok==JobScheduler.RESULT_SUCCESS;
        } catch (RuntimeException e) {
            // Background restrictions must not abort pairing or manual refresh.
            return false;
        }
    }
}
